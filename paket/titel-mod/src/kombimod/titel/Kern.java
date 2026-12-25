package kombimod.titel;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import org.dsi.ifc.carplay.DSICarplay;
import org.osgi.framework.BundleContext;
import org.osgi.framework.ServiceReference;

import kombimod.Lebenszyklus;
import kombimod.Log;

import de.vw.mib.bap.mqbab2.ServiceManager;
import de.vw.mib.bap.mqbab2.audiosd.functions.CurrentStationInfo;
import de.vw.mib.bap.mqbab2.common.api.stages.BAPStageContext;
import de.vw.mib.genericevents.ThreadSwitchingTarget;

/**
 * Titel-Modul. Threads und wer was tut:
 * - Delphi-Notifier-Thread (CarPlayHoerer): legt nur die neuesten DSI-Werte in volatile Felder.
 * - Arbeitsthread "kombimod-titel" (dieser Kern): einziger Ort fuer Entscheidungen, DSI-An-/Abmeldung,
 *   PPS-Lesen, Stopp-Frist, Fehlerzaehler, Einreihen von Auftraegen auf den BAP-Thread.
 * - BAP-Thread der Serie (ServiceManager.threadSwitchingTarget): Einbau/Rueckbau des Kontexts und
 *   process(-1); Kontext.statusProperty liest die aktuelle Spur.
 * Jeder Lauf ist eine eigene Kern-Instanz; nur die in "aktuell" eingetragene wirkt (Generation).
 *
 * Quelle 1: DSI CarPlay Attribut 3 (NOWPLAYINGDATA) und 4 (PLAYBACKSTATE), von der VW-HMI ab Werk
 * nicht abonniert (HsmTarget: 8,7,8,2,9,12). Quelle 2 nur solange DSI nie gueltige Daten lieferte:
 * PPS-Objekt nowplaying des iAP2-Treibers.
 */
public final class Kern implements Lebenszyklus, Runnable {
    static final String AUS_MARKE = "/dev/shmem/kombimod-titel-aus";
    static final String[] PPS_PFADE = {"/pps/iap2/nowplaying", "/pps/services/multimedia/iap2/nowplaying"};
    static final int[] DSI_ATTRIBUTE = {DSICarplay.ATTR_NOWPLAYINGDATA, DSICarplay.ATTR_PLAYBACKSTATE};
    static final long STOP_FRIST_MS = 3000;
    static final int MAX_FEHLER = 20;
    static final long TAKT_MS = 500;

    /** Der wirkende Lauf (oder null). */
    private static volatile Kern aktuell;

    /** Eingebaute Kontexte {CurrentStationInfo, Kontext}; nur BAP-Thread; ueber Laeufe hinweg. */
    static final List eingebaut = new ArrayList();

    /** Markiert ungueltige DSI-Titeldaten. */
    static final String[] UNGUELTIG = new String[0];

    /* Vom Notifier-Thread als je EIN neues Objekt veroeffentlicht (atomarer Schnappschuss). */
    volatile String[] dsiTitel;
    volatile Integer dsiStatus;
    volatile int fehler;
    /** Nur Hoerer dieser Generation werden beachtet (je Abo eine neue). */
    volatile int aboGeneration;
    /** Herzschlag des Arbeitsthreads (ms). */
    volatile long letzterTakt;

    /* Arbeitsthread. */
    private volatile Spur spur;
    private volatile int steht;
    private volatile boolean beenden;
    private volatile boolean lebendig = true;
    private volatile boolean ausstehend;
    private volatile boolean bapAuftragLaeuft;
    private volatile String grund = "";
    private boolean dsiDaten;
    private boolean ppsSpur;
    private long stopSeit;
    private Object gelesenerTitel;
    private Object gelesenerStatus;
    private BundleContext context;
    private DSICarplay dsiDienst;
    private ServiceReference aboRef;
    private CarPlayHoerer hoerer;

    /* ---------- Lebenszyklus ---------- */

    public void start(BundleContext ctx) throws Exception {
        synchronized (Kern.class) {
            Kern alt = aktuell;
            if (alt != null && alt.lebendig) {
                throw new IllegalStateException("Titel-Modul laeuft bereits");
            }
            context = ctx;
            aktuell = this;
        }
        Thread t = new Thread(this, "kombimod-titel");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        t.start();
    }

    /** Darf nie werfen und nie blockieren: setzt nur das Flag; der Arbeitsthread baut zurueck. */
    public void stop(String warum) {
        try {
            if (!beenden) {
                grund = warum == null ? "" : warum;
            }
        } catch (Throwable t) {
            /* nichts */
        }
        beenden = true;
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

    /** Fuer Kontext (BAP-Thread): die anzuzeigende Spur oder null. */
    static Spur spurFuerKombi() {
        Kern k = aktuell;
        return k != null && k.lebendig && !k.beenden ? k.spur : null;
    }

    /** Von fremden Threads: nur zaehlen, nie werfen. */
    static void fehler(Kern k, String wo, Throwable t) {
        try {
            if (k != null) {
                k.fehler++;
            }
            Log.debug("Fehler in " + wo + ": " + t);
        } catch (Throwable u) {
            /* nichts */
        }
    }

    static void fehlerAktuell(String wo, Throwable t) {
        fehler(aktuell, wo, t);
    }

    /* ---------- Arbeitsthread ---------- */

    public void run() {
        long takt = 0;
        try {
            Log.status("titel: Arbeitsthread laeuft");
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
                    if (takt % 10 == 1) {
                        abonnieren();
                    }
                    if (beenden) {
                        break;
                    }
                    auswerten();
                    if (!dsiDaten && takt % 4 == 0) {
                        ppsLesen();
                    }
                    if (stopSeit != 0 && System.currentTimeMillis() - stopSeit > STOP_FRIST_MS) {
                        stopSeit = 0;
                        setze(null);
                    }
                    if (ausstehend && !bapAuftragLaeuft) {
                        bapAuftrag(false);
                    }
                } catch (Throwable t) {
                    fehler++;
                    Log.debug("Arbeitsthread: " + t);
                }
                if (fehler >= MAX_FEHLER) {
                    stop("zu viele Fehler (" + fehler + ")");
                }
            }
        } finally {
            aufraeumen();
        }
    }

    /**
     * DSI-Abo (nur Arbeitsthread): getService nur bei neuer Referenz, Abo gilt erst nach Erfolg,
     * alte Referenz wird freigegeben. Verschwindet der Dienst, gelten die Daten als ungueltig.
     */
    private void abonnieren() {
        ServiceReference ref = null;
        try {
            ServiceReference[] refs = context.getServiceReferences(DSICarplay.class.getName(), null);
            ref = refs == null || refs.length == 0 ? null : refs[0];
        } catch (Throwable t) {
            fehler++;
            Log.debug("Referenzen: " + t);
            return;
        }
        if (ref == aboRef && (ref == null || dsiDienst != null)) {
            return;
        }
        if (aboRef != null) {
            abmelden();
            dsiTitel = UNGUELTIG;
            Log.status("titel: DSI CarPlay weg/gewechselt");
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
            CarPlayHoerer h = new CarPlayHoerer(this, gen);
            ((DSICarplay) o).setNotification(DSI_ATTRIBUTE, h);
            hoerer = h;
            dsiDienst = (DSICarplay) o;
            aboRef = ref;
            Log.status("titel: DSI CarPlay abonniert");
        } catch (Throwable t) {
            fehler++;
            Log.debug("abonnieren: " + t);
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
        DSICarplay d = dsiDienst;
        ServiceReference r = aboRef;
        CarPlayHoerer h = hoerer;
        dsiDienst = null;
        aboRef = null;
        hoerer = null;
        aboGeneration++;
        try {
            if (d != null && h != null) {
                d.clearNotification(DSI_ATTRIBUTE, h);
            }
        } catch (Throwable t) {
            Log.debug("clearNotification: " + t);
        }
        try {
            if (r != null && context != null) {
                context.ungetService(r);
            }
        } catch (Throwable t) {
            Log.debug("ungetService: " + t);
        }
    }

    /** Neueste DSI-Werte uebernehmen (nur Arbeitsthread). */
    void auswerten() {
        String[] t = dsiTitel;
        if (t != gelesenerTitel) {
            gelesenerTitel = t;
            if (t != null && t.length == 3) {
                dsiDaten = true;
                ppsSpur = false;
                setze(Spur.von(t[0], t[1], t[2]));
            } else if (t != null) {
                setze(null);
            }
        }
        Integer st = dsiStatus;
        if (st != gelesenerStatus) {
            gelesenerStatus = st;
            if (st != null) {
                status(st.intValue());
            }
        }
    }

    void status(int wert) {
        if (wert == DSICarplay.PLAYBACKSTATE_STOPPED) {
            if (stopSeit == 0) {
                stopSeit = System.currentTimeMillis();
            }
        } else {
            stopSeit = 0;
        }
    }

    private void ppsLesen() {
        String inhalt = null;
        for (int i = 0; i < PPS_PFADE.length && inhalt == null; i++) {
            inhalt = lesen(PPS_PFADE[i], Text.PPS_MAX);
        }
        String[] w = Text.pps(inhalt);
        if (w == null) {
            if (ppsSpur) {
                ppsSpur = false;
                setze(null);
            }
            return;
        }
        ppsSpur = true;
        status("0".equals(w[3]) ? DSICarplay.PLAYBACKSTATE_STOPPED : DSICarplay.PLAYBACKSTATE_PLAYING);
        setze(Spur.von(w[0], w[1], w[2]));
    }

    static String lesen(String pfad, int max) {
        FileInputStream in = null;
        try {
            File f = new File(pfad);
            if (!f.exists()) {
                return null;
            }
            in = new FileInputStream(f);
            byte[] puffer = new byte[max];
            int n = 0;
            while (n < max) {
                int r = in.read(puffer, n, max - n);
                if (r <= 0) {
                    break;
                }
                n += r;
            }
            if (n >= max) {
                return null;
            }
            return new String(puffer, 0, n, "UTF-8");
        } catch (Throwable t) {
            return null;
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable t) {
                    /* nichts */
                }
            }
        }
    }

    void setze(Spur neu) {
        Spur alt = spur;
        if (neu == null ? alt == null : neu.gleich(alt)) {
            return;
        }
        spur = neu;
        ausstehend = true;
        Log.debug(neu == null ? "kein Titel" : "Titel mit " + neu.titel.length() + " Zeichen");
    }

    /* ---------- BAP-Thread ---------- */

    private static ThreadSwitchingTarget bapFaden() {
        ServiceManager sm = ServiceManager.serviceManager;
        return sm == null ? null : sm.threadSwitchingTarget;
    }

    /** Reiht Einbau+Senden (oder Rueckbau) auf dem BAP-Thread ein; Fehler werden nur gezaehlt. */
    private void bapAuftrag(final boolean rueckbau) {
        ThreadSwitchingTarget ziel = bapFaden();
        if (ziel == null) {
            return;
        }
        final Kern k = this;
        bapAuftragLaeuft = true;
        ausstehend = false;
        try {
            ziel.enqueue(new Runnable() {
                public void run() {
                    try {
                        if (rueckbau) {
                            zurueckbauen();
                        } else if (aktuell == k && !k.beenden) {
                            if (k.spur != null || !eingebaut.isEmpty()) {
                                einbauen();
                            }
                            senden();
                        }
                    } catch (Throwable t) {
                        fehler(k, "BAP-Auftrag", t);
                        if (!rueckbau) {
                            k.ausstehend = true;
                        }
                    } finally {
                        k.bapAuftragLaeuft = false;
                    }
                }
            });
        } catch (Throwable t) {
            bapAuftragLaeuft = false;
            ausstehend = !rueckbau;
            fehler++;
            Log.debug("einreihen: " + t);
        }
    }

    /** BAP-Thread: Kontext der gefundenen Funktionen einhuellen, falls noch nicht geschehen. */
    static void einbauen() throws Exception {
        Field feld = Finder.kontextFeld();
        List funktionen = Finder.funktionen();
        for (int i = 0; i < funktionen.size(); i++) {
            CurrentStationInfo f = (CurrentStationInfo) funktionen.get(i);
            Object jetzt = feld.get(f);
            if (jetzt == null || jetzt instanceof Kontext) {
                continue;
            }
            for (int k = eingebaut.size() - 1; k >= 0; k--) {
                if (((Object[]) eingebaut.get(k))[0] == f) {
                    eingebaut.remove(k);
                }
            }
            Kontext neu = new Kontext((BAPStageContext) jetzt);
            eingebaut.add(new Object[] {f, neu});
            feld.set(f, neu);
            Log.status("titel: eingebaut (" + eingebaut.size() + ")");
        }
    }

    static void senden() {
        for (int i = 0; i < eingebaut.size(); i++) {
            ((CurrentStationInfo) ((Object[]) eingebaut.get(i))[0]).process(-1);
        }
    }

    /** BAP-Thread: Serienkontext zurueck, dann einmal neu senden. Fehlgeschlagene bleiben vermerkt. */
    static void zurueckbauen() {
        for (int i = eingebaut.size() - 1; i >= 0; i--) {
            Object[] e = (Object[]) eingebaut.get(i);
            try {
                Field feld = Finder.kontextFeld();
                if (feld.get(e[0]) == e[1]) {
                    feld.set(e[0], ((Kontext) e[1]).serie);
                }
                eingebaut.remove(i);
                ((CurrentStationInfo) e[0]).process(-1);
            } catch (Throwable t) {
                Log.status("titel: Rueckbau: " + t);
            }
        }
    }

    /** Ende des Arbeitsthreads: abmelden, Rueckbau einreihen, Generation freigeben. */
    private void aufraeumen() {
        try {
            spur = null;
            abmelden();
            Log.status("titel: aus (" + grund + ")");
            schreiben(AUS_MARKE, grund);
            bapAuftrag(true);
        } catch (Throwable t) {
            Log.debug("aufraeumen: " + t);
        } finally {
            lebendig = false;
        }
    }

    private static void schreiben(String pfad, String text) {
        FileOutputStream out = null;
        try {
            out = new FileOutputStream(pfad);
            out.write((text + "\n").getBytes("UTF-8"));
        } catch (Throwable t) {
            /* nichts */
        } finally {
            if (out != null) {
                try {
                    out.close();
                } catch (Throwable t) {
                    /* nichts */
                }
            }
        }
    }

    /* ---------- nur fuer PC-Tests ---------- */

    static Kern fuerTest() {
        Kern k = new Kern();
        aktuell = k;
        eingebaut.clear();
        return k;
    }

    /** Ein Takt ohne Schlaf, ohne DSI-Anmeldung und ohne PPS (Tests). */
    void taktFuerTest() {
        auswerten();
        if (stopSeit != 0 && System.currentTimeMillis() - stopSeit > STOP_FRIST_MS) {
            stopSeit = 0;
            setze(null);
        }
        if (ausstehend && !bapAuftragLaeuft) {
            bapAuftrag(false);
        }
    }

    void beendenFuerTest() {
        stop("Test");
        aufraeumen();
    }

    long stopSeitFuerTest() {
        return stopSeit;
    }

    void stopSeitSetzenFuerTest(long t) {
        stopSeit = t;
    }
}
