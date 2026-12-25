package kombimod.anruf;

import org.dsi.ifc.carplay.AppState;
import org.dsi.ifc.carplay.CallState;
import org.dsi.ifc.carplay.DSICarplay;
import org.dsi.ifc.carplay.DSICarplayListener;
import org.dsi.ifc.carplay.DeviceInfo;
import org.dsi.ifc.carplay.PlaybackInfo;
import org.dsi.ifc.carplay.Resource;
import org.dsi.ifc.carplay.TelephonyState;
import org.dsi.ifc.carplay.TrackData;
import org.dsi.ifc.global.ResourceLocator;
import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceReference;

import kombimod.Lebenszyklus;
import kombimod.Log;

import de.vw.mib.bap.mqbab2.ServiceManager;
import de.vw.mib.genericevents.ThreadSwitchingTarget;

/**
 * Anruf-Modul: CarPlay-Anrufe (DSI CarPlay Attribut 8, CallState: Name, Nummer, Status, Richtung)
 * als BAP CallInfo/CallState ans Kombi. Gleiches Thread-Modell wie das Titel-Modul: der DSI-Listener
 * legt nur das neueste Feld ab, der Arbeitsthread entscheidet, gesendet wird auf dem BAP-Thread.
 * Keine Namen oder Nummern im Protokoll.
 *
 * Hinweis: Die VW-HMI abonniert Attribut 8 selbst. Das zusaetzliche Abo kann dazu fuehren, dass der
 * Dienst den aktuellen Wert erneut an alle Listener schickt; der Serien-Handler
 * (carplay.target.HsmTarget.dsiCarplayUpdateCallState) setzt dabei nur denselben Zustand erneut.
 */
public final class Kern implements Lebenszyklus, Runnable {
    static final int[] DSI_ATTRIBUTE = {DSICarplay.ATTR_CALLSTATE};
    static final int MAX_FEHLER = 20;
    static final long TAKT_MS = 300;

    private static volatile Kern aktuell;

    /** Vom Notifier-Thread als EIN fertiges, unveraenderliches Objekt veroeffentlicht. */
    volatile Anrufe dsiAnrufe;
    volatile int fehler;
    volatile int aboGeneration;
    volatile long letzterTakt;

    private volatile int steht;
    private volatile boolean beenden;
    private volatile boolean lebendig = true;
    private volatile boolean auftragLaeuft;
    private volatile String grund = "";
    private volatile Anrufe soll = Anrufe.KEINE;
    private volatile boolean ausstehend;
    /** Zuletzt wirklich gesendet (BAP-Thread schreibt, Arbeitsthread liest). */
    private volatile Anrufe gesendet;
    /** Es wurde mindestens einmal ein Senden versucht (dann am Ende "kein Anruf" melden). */
    private volatile boolean versucht;
    private volatile boolean fehlgeschlagen;
    private long naechsterVersuch;
    private long abstand = 1000;
    private Object gelesen;
    private BundleContext context;
    private DSICarplay dienst;
    private ServiceReference aboRef;
    private Hoerer hoerer;

    public void start(BundleContext ctx) throws Exception {
        synchronized (Kern.class) {
            Kern alt = aktuell;
            if (alt != null && alt.lebendig) {
                throw new IllegalStateException("Anruf-Modul laeuft bereits");
            }
            context = ctx;
            aktuell = this;
        }
        Thread t = new Thread(this, "kombimod-anruf");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        t.start();
    }

    public void stop(String warum) {
        try {
            if (!beenden) {
                grund = warum == null ? "" : warum;
            }
        } catch (Throwable t) {
            /* nichts */
        }
        beenden = true;
        /* Falls der Arbeitsthread steht und nicht selbst aufraeumt: Abschlussmeldung direkt einreihen. */
        try {
            ThreadSwitchingTarget ziel = bapFaden();
            if (ziel != null) {
                final Kern k = this;
                ziel.enqueue(new Runnable() {
                    public void run() {
                        try {
                            Anrufe g = k.gesendet;
                            if (aktuell == k && k.versucht && (g == null || !g.leer())
                                && Telefon.senden(Anrufe.KEINE)) {
                                k.gesendet = Anrufe.KEINE;
                            }
                        } catch (Throwable t) {
                            Log.debug("anruf stop: " + t);
                        }
                    }
                });
            }
        } catch (Throwable t) {
            /* nichts */
        }
    }

    public boolean laeuft() {
        long t = letzterTakt;
        if (!lebendig || beenden) {
            return false;
        }
        if (t == 0 || System.currentTimeMillis() - t < 15000) {
            steht = 0;
            return true;
        }
        /* Springt die Systemuhr vor (GPS-Zeit), sieht der Takt einmal alt aus: erst beim 3. Mal glauben. */
        return ++steht < 3;
    }

    public void run() {
        long takt = 0;
        try {
            Log.status("anruf: Arbeitsthread laeuft");
            while (!beenden) {
                try {
                    Thread.sleep(TAKT_MS);
                } catch (Throwable t) {
                    /* weiter */
                }
                takt++;
                letzterTakt = System.currentTimeMillis();
                if (beenden) {
                    break;
                }
                try {
                    if (takt % 17 == 1) {
                        abonnieren();
                    }
                    if (beenden) {
                        break;
                    }
                    takt();
                } catch (Throwable t) {
                    fehler++;
                    Log.debug("anruf: " + t);
                }
                if (fehler >= MAX_FEHLER) {
                    stop("zu viele Fehler (" + fehler + ")");
                }
            }
        } finally {
            aufraeumen();
        }
    }

    /** Ein Arbeitsschritt (auch fuer Tests). */
    void takt() {
        Anrufe neu = dsiAnrufe;
        if (neu != gelesen) {
            gelesen = neu;
            if (neu != null && !neu.gleich(soll)) {
                soll = neu;
                ausstehend = true;
                abstand = 1000;
                naechsterVersuch = 0;
            }
        }
        if (fehlgeschlagen) {
            /* Senden ging nicht (Controller/Platzhalter fehlen): mit wachsendem Abstand erneut. */
            fehlgeschlagen = false;
            ausstehend = true;
            naechsterVersuch = System.currentTimeMillis() + abstand;
            abstand = Math.min(abstand * 2, 30000);
        }
        if (ausstehend && !auftragLaeuft && System.currentTimeMillis() >= naechsterVersuch) {
            auftrag(soll, false);
        }
    }

    /** DSI-Abo wie im Titel-Modul: neue Referenz -> neue Generation, alte freigeben, Wegfall -> kein Anruf. */
    private void abonnieren() {
        ServiceReference ref = null;
        try {
            ServiceReference[] refs = context.getServiceReferences(DSICarplay.class.getName(), null);
            ref = refs == null || refs.length == 0 ? null : refs[0];
        } catch (Throwable t) {
            fehler++;
            return;
        }
        if (ref == aboRef && (ref == null || dienst != null)) {
            return;
        }
        if (aboRef != null) {
            abmelden();
            dsiAnrufe = Anrufe.KEINE;
            Log.status("anruf: DSI CarPlay weg/gewechselt");
        }
        if (ref == null) {
            return;
        }
        Object o = null;
        try {
            o = context.getService(ref);
            if (!(o instanceof DSICarplay)) {
                if (o != null) {
                    context.ungetService(ref);
                }
                return;
            }
            int gen = aboGeneration + 1;
            aboGeneration = gen;
            Hoerer h = new Hoerer(this, gen);
            ((DSICarplay) o).setNotification(DSI_ATTRIBUTE, h);
            hoerer = h;
            dienst = (DSICarplay) o;
            aboRef = ref;
            Log.status("anruf: DSI CarPlay abonniert");
        } catch (Throwable t) {
            fehler++;
            aboGeneration++;
            try {
                if (o != null) {
                    context.ungetService(ref);
                }
            } catch (Throwable u) {
                /* nichts */
            }
        }
    }

    private void abmelden() {
        DSICarplay d = dienst;
        ServiceReference r = aboRef;
        Hoerer h = hoerer;
        dienst = null;
        aboRef = null;
        hoerer = null;
        aboGeneration++;
        try {
            if (d != null && h != null) {
                d.clearNotification(DSI_ATTRIBUTE, h);
            }
        } catch (Throwable t) {
            Log.debug("anruf clearNotification: " + t);
        }
        try {
            if (r != null && context != null) {
                context.ungetService(r);
            }
        } catch (Throwable t) {
            Log.debug("anruf ungetService: " + t);
        }
    }

    private static ThreadSwitchingTarget bapFaden() {
        ServiceManager sm = ServiceManager.serviceManager;
        return sm == null ? null : sm.threadSwitchingTarget;
    }

    /** Sendet a auf dem BAP-Thread. ende=true: Abschlussmeldung (nur wenn vorher etwas gesendet wurde). */
    private void auftrag(final Anrufe a, final boolean ende) {
        ThreadSwitchingTarget ziel = bapFaden();
        if (ziel == null) {
            return;
        }
        final Kern k = this;
        auftragLaeuft = true;
        ausstehend = false;
        try {
            ziel.enqueue(new Runnable() {
                public void run() {
                    try {
                        if (ende || (aktuell == k && !k.beenden)) {
                            Anrufe g = k.gesendet;
                            if (ende && !k.versucht) {
                                return;
                            }
                            if (ende && g != null && g.leer()) {
                                return;
                            }
                            if (!k.versucht && a.leer()) {
                                return; /* nie etwas gesendet und nichts zu melden: Serie unberuehrt */
                            }
                            k.versucht = true;
                            if (Telefon.senden(a)) {
                                k.gesendet = a;
                            } else if (!ende) {
                                k.fehlgeschlagen = true;
                            }
                        }
                    } catch (Throwable t) {
                        try {
                            k.fehler++;
                            if (!ende) {
                                k.fehlgeschlagen = true;
                            }
                        } catch (Throwable u) {
                            /* nichts */
                        }
                    } finally {
                        k.auftragLaeuft = false;
                    }
                }
            });
        } catch (Throwable t) {
            auftragLaeuft = false;
            ausstehend = !ende;
            fehler++;
        }
    }

    private void aufraeumen() {
        try {
            abmelden();
            Log.status("anruf: aus (" + grund + ")");
            auftrag(Anrufe.KEINE, true);
        } catch (Throwable t) {
            Log.debug("anruf aufraeumen: " + t);
        } finally {
            lebendig = false;
        }
    }

    /* ---------- DSI-Listener (Delphi-Notifier-Thread): nur ein Objekt veroeffentlichen ---------- */

    static final class Hoerer implements DSICarplayListener {
        private final Kern kern;
        private final int generation;

        Hoerer(Kern kern, int generation) {
            this.kern = kern;
            this.generation = generation;
        }

        public void updateCallState(CallState[] c, int gueltig) {
            try {
                if (kern.aboGeneration == generation) {
                    /* Kopiert sofort (keine fremden Objekte behalten), wirft nie. */
                    kern.dsiAnrufe = Anrufe.von(c, gueltig == 1);
                }
            } catch (Throwable t) {
                try {
                    kern.fehler++;
                } catch (Throwable u) {
                    /* nichts */
                }
            }
        }

        public void asyncException(int a, String b, int c) {
        }

        public void updateMode(Resource[] r, AppState[] s, int g) {
        }

        public void responseModeChange(Resource[] r, AppState[] s, int g) {
        }

        public void requestBTDeactivation(String s, int g) {
        }

        public void updateDeviceInfo(DeviceInfo d, int g) {
        }

        public void updateTelephonyState(TelephonyState t, int g) {
        }

        public void updateNowPlayingData(TrackData d, int g) {
        }

        public void updatePlaybackState(PlaybackInfo p, int g) {
        }

        public void updatePlayposition(int p, int g) {
        }

        public void updateCoverArtUrl(ResourceLocator r, int g) {
        }

        public void updateTextInputState(int s, int g) {
        }

        public void duckAudio(int a, double d) {
        }

        public void unduckAudio(int a) {
        }

        public void oemAppSelected() {
        }

        public void updateMainAudioType(int a, int g) {
        }
    }

    /* ---------- nur fuer PC-Tests ---------- */

    static Kern fuerTest() {
        Kern k = new Kern();
        aktuell = k;
        return k;
    }

    void beendenFuerTest() {
        stop("Test");
        aufraeumen();
    }
}
