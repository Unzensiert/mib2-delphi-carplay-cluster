package kombimod.navi;

import org.osgi.framework.BundleContext;

import kombimod.Lebenszyklus;
import kombimod.Log;
import kombimod.Steuerung;
import kombimod.Waechter;

import de.vw.mib.bap.mqbab2.ServiceManager;
import de.vw.mib.genericevents.ThreadSwitchingTarget;

/**
 * Navi-Modul: CarPlay-Abbiegepfeile im Kombi. Gleiches Muster wie Titel- und Anruf-Modul:
 * - Arbeitsthread "kombimod-navi": liest den Ring (alle 250 ms), fuehrt den Routenzustand,
 *   entscheidet und reiht hoechstens alle 500 ms EINEN Auftrag ein.
 * - BAP-Thread der Serie: Ausgabe (Einbau, Senden, Rueckbau).
 * Der native Teil (libkombinav) ist ein eigenes Paket. Fehlt der Ring, passiert nichts.
 * Keine Strassennamen im Protokoll.
 */
public final class Kern implements Lebenszyklus, Runnable {
    static final String RING = "/dev/shmem/kombinav.ring";
    static final int MAX_FEHLER = 20;
    static final long TAKT_MS = 250;
    static final long SENDE_ABSTAND_MS = 500;
    /** So oft wird eine unveraenderte Anzeige nachgeprueft (neue Stages, Werksnavigation fertig). */
    static final long PRUEF_ABSTAND_MS = 2000;

    /** So lange muss insgesamt angezeigt worden sein, bis das Anzeigen als ueberstanden gilt. */
    static final long BEWAEHRT_MS = 60000;
    /** Nach der Ruecknahme so lange warten, bis die Absturzmarke verschwindet. */
    static final long NACHLAUF_MS = 5000;

    private static volatile Kern aktuell;

    volatile int fehler;
    volatile long letzterTakt;

    private final Route route = new Route();
    private final Ringleser leser;
    private final Option option;
    private final Bericht bericht;
    private volatile int steht;
    private volatile boolean beenden;
    private volatile boolean lebendig = true;
    private volatile boolean auftragLaeuft;
    private volatile boolean nochmal;
    private volatile String grund = "";
    /** Ergebnis des letzten Auftrags (Ausgabe.*), -1 = Fehler oder noch keiner. */
    private volatile int ergebnis = -1;
    /** Es wurde mindestens einmal eingebaut und noch nicht zurueckgenommen. */
    private volatile boolean offen;

    /* Nur Arbeitsthread. */
    private Anzeige beauftragt;
    private long uhr;
    private long letzteSystemzeit;
    private long letzterAuftrag = -PRUEF_ABSTAND_MS;
    private long abstand = PRUEF_ABSTAND_MS;
    private int gemeldeterZustand = -2;
    /** Nur Option 5: 0 Ansicht, 1 Zielfuehrung, 2 alles. */
    private int stufe;
    /** Seit wann diese Stufe laeuft (nicht der letzte Auftrag, sonst haelt jede neue Entfernung sie auf). */
    private long stufeSeit;
    private static final long STUFE_MS = 1000;
    /** Option der laufenden Anzeige (1..7); schreibt nur der Arbeitsthread. */
    private volatile int gewaehlt = 1;
    /** Absturzschutz: Marke navi-zeigt-busy liegt / Anzeigen in diesem Start schon bewaehrt. */
    private boolean marke;
    private boolean bewaehrt;
    private long gezeigtMs;
    private long ruheMs;

    /* Nur BAP-Thread. */
    private String gemeldet;

    /** Mithoeren (nur lesen): letzter Stand, Abstand, Schutz gegen Stau und Dauerfehler. */
    private static final long HOER_ABSTAND_MS = 1000;
    private static final int HOER_FEHLER = 5;
    private long letztesHoeren = -HOER_ABSTAND_MS;
    private volatile boolean hoertGerade;
    private volatile int hoerFehler;
    private String gehoert;

    private final Waechter waechter;

    public Kern() {
        this(RING, new Waechter(Steuerung.DATEN, Steuerung.RAM, new String[0]), Steuerung.RAM, Steuerung.DATEN);
    }

    Kern(String pfad, Waechter waechter, String ram, String daten) {
        this.waechter = waechter;
        leser = new Ringleser(pfad);
        option = new Option(ram, daten);
        bericht = new Bericht(ram);
        route.bericht = bericht;
        route.quelle = leser;
        leser.bericht = bericht;
    }

    public void start(BundleContext ctx) throws Exception {
        synchronized (Kern.class) {
            Kern alt = aktuell;
            if (alt != null && alt.lebendig) {
                throw new IllegalStateException("Navi-Modul laeuft bereits");
            }
            aktuell = this;
            Ausgabe.bericht = bericht;
        }
        Thread t = new Thread(this, "kombimod-navi");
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
        /* Falls der Arbeitsthread steht und nicht selbst aufraeumt: Rueckbau direkt einreihen. */
        try {
            ThreadSwitchingTarget ziel = bapFaden();
            if (ziel != null) {
                final Kern k = this;
                ziel.enqueue(new Runnable() {
                    public void run() {
                        try {
                            if (aktuell == k) {
                                Ausgabe.zurueckbauen();
                                k.offen = Ausgabe.istEingebaut();
                            }
                        } catch (Throwable t) {
                            fehlerAktuell("Stopp", t);
                        }
                    }
                });
            }
        } catch (Throwable t) {
            /* nichts */
        }
    }

    /** Fuer Ausgabe.ersetzen (BAP-Thread): der wirkende Lauf ist beendet. */
    static boolean beendet() {
        Kern k = aktuell;
        return k == null || k.beenden;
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

    /** Von fremden Threads: nur zaehlen, nie werfen. */
    static void fehlerAktuell(String wo, Throwable t) {
        try {
            Kern k = aktuell;
            if (k != null) {
                k.fehler++;
            }
            Log.debug("navi: Fehler in " + wo + ": " + t);
        } catch (Throwable u) {
            /* nichts */
        }
    }

    /** Vom BAP-Thread: Werksnavigation hat sich gemeldet, bitte gleich pruefen. */
    static void neuSenden() {
        Kern k = aktuell;
        if (k != null) {
            k.nochmal = true;
        }
    }

    public void run() {
        try {
            Log.status("navi: Arbeitsthread laeuft");
            letzteSystemzeit = System.currentTimeMillis();
            while (!beenden) {
                try {
                    Thread.sleep(TAKT_MS);
                } catch (Throwable t) {
                    /* weiter */
                }
                long jetzt = System.currentTimeMillis();
                letzterTakt = jetzt;
                long d = jetzt - letzteSystemzeit;
                letzteSystemzeit = jetzt;
                if (beenden) {
                    break;
                }
                try {
                    /* Die Systemuhr kann springen (GPS-Zeit): Schritte begrenzen, nie rueckwaerts. */
                    takt(d < 0 ? TAKT_MS : Math.min(d, 2000));
                } catch (Throwable t) {
                    fehler++;
                    Log.debug("navi: " + t);
                }
                if (fehler >= MAX_FEHLER) {
                    stop("zu viele Fehler (" + fehler + ")");
                }
            }
        } finally {
            aufraeumen();
        }
    }

    /** Ein Arbeitsschritt; vergangen = ms seit dem letzten. */
    void takt(long vergangen) {
        uhr += vergangen;
        bericht.schreiben(uhr, route.unstimmig);
        option.lesen(uhr);
        boolean gueltig = leser.lesen(route, uhr);
        if (leser.zustand != gemeldeterZustand) {
            bericht.zeile("Treiberzustand " + leser.zustand);
            gemeldeterZustand = leser.zustand;
            Log.status("navi: Treiberzustand " + gemeldeterZustand);
        }
        /* 5 = vom iPhone abgelehnt, 6 = Fehler */
        Route.Stand stand = gueltig && leser.zustand < 5 ? route.stand(uhr) : null;
        if (stand != null && stand.aktiv) {
            option.echteRoute();
        }
        Anzeige soll = Anzeige.von(stand, option.nummer());
        if (soll == null) {
            soll = option.testbild(uhr); /* eine echte Route geht immer vor */
        }
        if (option.mithoeren()) {
            mithoeren();
        }
        if (auftragLaeuft) {
            return;
        }
        if (offen && ergebnis == Ausgabe.GEZEIGT) {
            option.zeigt(vergangen);
            bericht.gezeigt(gewaehlt, vergangen);
        }
        absturzschutz(vergangen);
        if (soll == null) {
            if (offen) {
                boolean neu = beauftragt != null;
                beauftragt = null;
                if (neu || uhr - letzterAuftrag >= PRUEF_ABSTAND_MS) {
                    auftrag(null, false);
                }
            }
            beauftragt = null;
            return;
        }
        if (option.nummer() != gewaehlt) {
            gewaehlt = option.nummer();
            bericht.zeile("Option " + gewaehlt);
            if (offen) {
                /* Jede Option faengt wie eine neue Zielfuehrung an: erst Werkszustand, beim naechsten Mal zeigen. */
                beauftragt = null;
                auftrag(null, false);
                return;
            }
        }
        if (option.wechselt()) {
            soll = soll.mitNummer(gewaehlt);
        }
        if (ergebnis == Ausgabe.BEREIT) {
            /* Vor dem ersten Einbau die Marke dauerhaft schreiben (hier, nicht auf dem BAP-Thread). */
            if (!marke && !bewaehrt) {
                marke = waechter.zeigtBeginn("navi", System.currentTimeMillis());
                ruheMs = 0;
            }
            if (marke || bewaehrt) {
                stufe = gewaehlt == 5 ? 0 : Ausgabe.STUFEN - 1;
                stufeSeit = uhr;
                beauftragt = soll;
                auftrag(soll, false);
                return;
            }
            ergebnis = -1;
            letzterAuftrag = uhr;
            Log.status("navi: Absturzmarke nicht schreibbar, zeige nichts");
        }
        long seit = uhr - letzterAuftrag;
        if (gewaehlt != 5) {
            stufe = Ausgabe.STUFEN - 1;
        } else if (!offen) {
            stufe = 0;
            stufeSeit = uhr;
        } else if (stufe < Ausgabe.STUFEN - 1 && ergebnis == Ausgabe.GEZEIGT && uhr - stufeSeit >= STUFE_MS) {
            stufe++;
            stufeSeit = uhr;
            nochmal = true;
        }
        boolean anders = !soll.gleich(beauftragt);
        boolean ok = ergebnis == Ausgabe.GEZEIGT;
        if (ok || beauftragt == null) {
            abstand = PRUEF_ABSTAND_MS;
        }
        if (seit < SENDE_ABSTAND_MS) {
            return;
        }
        if (anders && (ok || beauftragt == null) || nochmal || seit >= abstand) {
            if (!ok && beauftragt != null && ergebnis != Ausgabe.WERKSNAVI) {
                /* Nicht gefunden oder Fehler: mit wachsendem Abstand erneut. */
                abstand = Math.min(abstand * 2, 30000);
            }
            nochmal = false;
            beauftragt = soll;
            auftrag(soll, false);
        }
    }

    /**
     * Marke wieder entfernen, sobald insgesamt 60 s angezeigt wurde oder die Anzeige regulaer
     * zurueckgenommen und 5 s lang nichts passiert ist. Zaehlt auf der gebremsten Uhr des Kerns.
     */
    private void absturzschutz(long vergangen) {
        if (!marke) {
            return;
        }
        if (offen && ergebnis == Ausgabe.GEZEIGT) {
            ruheMs = 0;
            gezeigtMs += vergangen;
            if (gezeigtMs >= BEWAEHRT_MS) {
                bewaehrt = true;
            }
        } else if (!offen) {
            ruheMs += vergangen;
        }
        if (bewaehrt || ruheMs >= NACHLAUF_MS) {
            marke = false;
            waechter.zeigtUeberstanden("navi");
        }
    }

    /** Hoechstens einmal je Sekunde ein Leseauftrag auf dem BAP-Thread. Fehler beenden nur das Mithoeren. */
    private void mithoeren() {
        ThreadSwitchingTarget ziel = bapFaden();
        if (ziel == null || hoertGerade || hoerFehler >= HOER_FEHLER || uhr - letztesHoeren < HOER_ABSTAND_MS) {
            return;
        }
        letztesHoeren = uhr;
        hoertGerade = true;
        final Kern k = this;
        try {
            ziel.enqueue(new Runnable() {
                public void run() {
                    try {
                        String w = k.beenden ? null : Ausgabe.werkswerte();
                        if (w == null && !k.beenden) {
                            w = "Mithoeren: Navigationsfunktion nicht gefunden";
                        }
                        if (w != null && !w.equals(k.gehoert)) {
                            k.gehoert = w;
                            k.bericht.zeile(w);
                        }
                    } catch (Throwable t) {
                        if (++k.hoerFehler >= HOER_FEHLER) {
                            k.bericht.zeile("Mithoeren beendet: " + t.getClass().getName());
                        }
                    } finally {
                        k.hoertGerade = false;
                    }
                }
            });
        } catch (Throwable t) {
            hoertGerade = false;
            hoerFehler++;
        }
    }

    private static ThreadSwitchingTarget bapFaden() {
        ServiceManager sm = ServiceManager.serviceManager;
        return sm == null ? null : sm.threadSwitchingTarget;
    }

    /** Auf dem BAP-Thread: a zeigen oder (null) Werkszustand wiederherstellen. */
    private void auftrag(final Anzeige a, final boolean ende) {
        letzterAuftrag = uhr;
        ThreadSwitchingTarget ziel = bapFaden();
        if (ziel == null) {
            ergebnis = -1;
            return;
        }
        final Kern k = this;
        final boolean darf = marke || bewaehrt;
        final int wahl = gewaehlt;
        final int bis = stufe;
        auftragLaeuft = true;
        try {
            ziel.enqueue(new Runnable() {
                public void run() {
                    try {
                        if (a == null) {
                            /* Der Abschlussauftrag steht immer vor allen Auftraegen eines neuen Laufs. */
                            if (ende || aktuell == k) {
                                Ausgabe.zurueckbauen();
                                k.offen = Ausgabe.istEingebaut();
                            }
                        } else if (aktuell == k && !k.beenden) {
                            k.ergebnis = Ausgabe.zeigen(a, darf, wahl, bis);
                            k.offen = Ausgabe.istEingebaut();
                        }
                    } catch (Throwable t) {
                        k.ergebnis = -1;
                        fehlerAktuell("Auftrag", t);
                        try {
                            Ausgabe.zurueckbauen();
                            k.offen = Ausgabe.istEingebaut();
                        } catch (Throwable u) {
                            /* nichts */
                        }
                    } finally {
                        k.auftragLaeuft = false;
                        k.melden(a);
                    }
                }
            });
        } catch (Throwable t) {
            auftragLaeuft = false;
            ergebnis = -1;
            fehler++;
        }
    }

    private void melden(Anzeige a) {
        try {
            int e = a == null ? 9 : ergebnis;
            if (e == Ausgabe.BEREIT) {
                return;
            }
            String s = (e == 9 ? "navi: Werkszustand" : e == Ausgabe.GEZEIGT ? "navi: Route im Kombi"
                    : e == Ausgabe.WERKSNAVI ? "navi: Werksnavigation hat Vorrang"
                    : e == Ausgabe.NICHT_GEFUNDEN ? "navi: NavSD nicht gefunden" : "navi: Fehler beim Senden")
                + (e == 9 || Ausgabe.carplayNavi == null ? "" : Ausgabe.carplayNavi.booleanValue() ? " (3010002 an"
                : " (3010002 aus") + (e == 9 || Ausgabe.carplayNavi == null ? "" : ", Option " + gewaehlt + ")");
            if (!s.equals(gemeldet)) {
                gemeldet = s;
                Log.status(s);
                bericht.zeile(s);
            }
        } catch (Throwable t) {
            /* nichts */
        }
    }

    private void aufraeumen() {
        try {
            Log.status("navi: aus (" + grund + ")");
            auftrag(null, true);
            /* Regulaeres Ende: Marke weg, sobald der Rueckbau wirklich durch ist (hoechstens 3 s warten). */
            for (int i = 0; marke && (auftragLaeuft || offen) && i < 30; i++) {
                Thread.sleep(100);
            }
            if (marke && !auftragLaeuft && !offen) {
                marke = false;
                waechter.zeigtUeberstanden("navi");
            }
        } catch (Throwable t) {
            Log.debug("navi aufraeumen: " + t);
        } finally {
            lebendig = false;
        }
    }

    /* ---------- nur fuer PC-Tests ---------- */

    static Kern fuerTest(String pfad, Waechter w) {
        return fuerTest(pfad, w, "/gibt-es-nicht/", "/gibt-es-nicht/");
    }

    static Kern fuerTest(String pfad, Waechter w, String ram, String daten) {
        Kern k = new Kern(pfad, w, ram, daten);
        aktuell = k;
        Ausgabe.bericht = k.bericht;
        return k;
    }

    void beendenFuerTest() {
        stop("Test");
        aufraeumen();
    }

    Route routeFuerTest() {
        return route;
    }
}
