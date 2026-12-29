package kombimod;

import java.io.File;

import junit.framework.TestCase;

/**
 * Der Mod schaltet sich wegen kurzer Starts nie ab und setzt nie aus, egal was die Systemuhr des Radios zeigt:
 * bei jedem Start wieder 01.02.2015 07:00 UTC (so im Auto), richtig (Dezember 2026) oder von Start zu Start wechselnd.
 * Echte Klassen Waechter und Steuerung, die Module sind Attrappen (siehe Radio). Ersetzt UhrSchutzTest, UhrHeuteTest
 * und UhrWunschTest (Stand mit Absturzzaehler).
 * Weiter wirken muessen: Notschalter, Probestart, Neustart der Bedienoberflaeche im selben Boot, Selbstabschaltung.
 * Bewusst aufgegeben (Entscheidung des Fahrzeughalters, 26.12.2026): Eine echte Absturzschleife beendet der Mod nicht
 * mehr selbst, siehe testAbsturzschleifeEndetNurMitNotschalter.
 */
public class UhrTest extends TestCase {
    static final long SEK = Radio.SEK;
    static final long MIN = Radio.MIN;
    static final long STD = Radio.STD;
    static final long TAG = Radio.TAG;
    static final String[] UHR = {"Uhr bei jedem Start 2015", "Uhr richtig", "Uhr wechselt"};
    /** Uhr wechselt: bei welchen Starts sie falsch ist (falsch, falsch, richtig, falsch, richtig, richtig, ...). */
    static final boolean[] MUSTER = {true, true, false, true, false, false};
    Radio r;
    int art;
    int nr;

    protected void tearDown() {
        if (r != null) {
            r.weg();
        }
    }

    /** Neues Radio, alle drei Module eingeschaltet. art: 0 Uhr immer 2015, 1 richtig, 2 wechselnd. */
    Radio neu(int art) throws Exception {
        leer(art);
        return r.alleAn();
    }

    Radio leer(int art) throws Exception {
        if (r != null) {
            r.weg();
        }
        this.art = art;
        nr = 0;
        r = new Radio(art == 0);
        return r;
    }

    /** Kaltstart nach pause; stellt vorher die Uhr dieses Starts. */
    Radio start(long pause) throws Exception {
        r.uhrKaputt = art == 0 || art == 2 && MUSTER[nr % MUSTER.length];
        nr++;
        return r.start(pause);
    }

    String wo() {
        return UHR[art] + ", Start " + nr + " [" + r.stand() + "]";
    }

    void allesGestartet() {
        for (int k = 0; k < 3; k++) {
            if (r.grund[k] != null) {
                fail(wo() + ": " + Radio.M[k] + " nicht gestartet (" + r.grund[k] + ")");
            }
        }
    }

    /** Kein Zaehler, kein Abschaltgrund, alle drei eingeschaltet. (Meldung erst im Fehlerfall bauen, sonst langsam.) */
    void sauber() {
        for (int k = 0; k < 3; k++) {
            String m = Radio.M[k];
            if (r.da(m + "-fehlstarts") || r.da(m + "-zeigt-fehl") || r.da(m + "-aus-grund") || !r.da(m + "-an")) {
                fail(wo() + ": " + m + " nicht sauber");
            }
        }
    }

    public void testUhrDesRadios() {
        assertEquals(1422774000000L, Radio.T2015);
    }

    /** 51 normale Starts, Pausen 1 min, 2 h, 3 Tage: alles bleibt an, nichts bleibt liegen. */
    public void testNormaleStartsBleibenAn() throws Exception {
        for (int u = 0; u < 3; u++) {
            neu(u);
            long[] pause = {MIN, 2 * STD, 3 * TAG};
            for (int i = 0; i < 51; i++) {
                start(pause[i % 3]);
                allesGestartet();
                r.laufen(5 * MIN);
            }
            sauber();
            assertFalse(r.da("titel-busy"));
        }
    }

    /** Grenze: 29 Durchlaeufe (58 s) sind nicht eingeschwungen, 30 Durchlaeufe sind es. Haengt nicht an der Uhr. */
    public void testDreissigDurchlaeufe() throws Exception {
        for (int u = 0; u < 3; u++) {
            neu(u);
            start(MIN).laufen(58 * SEK);
            assertTrue(r.da("titel-busy"));
            neu(u);
            start(MIN).laufen(60 * SEK);
            assertFalse(r.da("titel-busy"));
            assertFalse(r.da("navi-busy"));
        }
    }

    /**
     * KERN: 50 kurze Starts in Folge (Radio je 30 s an, nie eingeschwungen), Abstand 0 s, 1 min, 11 min oder 3 Tage,
     * bei jeder Uhr: Bei jedem Start laufen alle drei Module. Mit dem alten Zaehler war beim 4. Start Schluss.
     */
    public void testFuenfzigKurzeStarts() throws Exception {
        long[] pause = {0, MIN, 11 * MIN, 3 * TAG};
        for (int u = 0; u < 3; u++) {
            for (int p = 0; p < pause.length; p++) {
                neu(u);
                for (int i = 0; i < 50; i++) {
                    start(pause[p]);
                    allesGestartet();
                    sauber();
                    r.laufen(30 * SEK);
                    assertTrue("nicht eingeschwungen: Startmarke liegt", r.da("titel-busy"));
                }
                start(pause[p]);
                allesGestartet();
                sauber();
            }
        }
    }

    /** Dasselbe mit Starts von 2 s, 20 s und 58 s und mit ordentlichem Stopp des Bundles davor. */
    public void testKurzeStartsJederLaenge() throws Exception {
        long[] dauer = {0, 2 * SEK, 20 * SEK, 58 * SEK};
        for (int u = 0; u < 3; u++) {
            neu(u);
            for (int i = 0; i < 50; i++) {
                start(i % 5 == 0 ? 3 * TAG : MIN);
                allesGestartet();
                r.laufen(dauer[i % 4], i % 3 == 0);
            }
            start(MIN);
            allesGestartet();
            sauber();
        }
    }

    /** kurz, kurz, normal, zehnmal: laeuft immer, nichts sammelt sich. */
    public void testKurzKurzNormal() throws Exception {
        for (int u = 0; u < 3; u++) {
            neu(u);
            for (int i = 0; i < 10; i++) {
                start(3 * TAG).laufen(30 * SEK);
                allesGestartet();
                start(3 * TAG).laufen(30 * SEK);
                allesGestartet();
                start(3 * TAG).laufen(5 * MIN);
                allesGestartet();
                sauber();
            }
        }
    }

    /**
     * 50-mal geht das Radio in den ersten 60 s einer Anzeige aus (Abstand 5 min oder 3 Tage): navi laeuft bei jedem
     * Start, die liegengebliebene Anzeige-Marke raeumt der naechste Start weg. Frueher: beim 4. Start dauerhaft aus.
     */
    public void testFuenfzigMalRadioAusBeimAnzeigen() throws Exception {
        long[] pause = {5 * MIN, 3 * TAG};
        for (int u = 0; u < 3; u++) {
            for (int p = 0; p < 2; p++) {
                neu(u);
                for (int i = 0; i < 50; i++) {
                    start(pause[p]);
                    allesGestartet();
                    if (r.da("navi-zeigt-busy")) {
                        fail(wo() + ": alte Anzeige-Marke liegt noch");
                    }
                    r.fahrt(10 * MIN, 10 * MIN - 30 * SEK, 10 * MIN);
                    assertTrue("Marke bleibt liegen", r.da("navi-zeigt-busy"));
                    sauber();
                }
                start(pause[p]);
                allesGestartet();
                assertFalse(r.da("navi-zeigt-busy"));
                sauber();
            }
        }
    }

    /** Abgebrochene Anzeigen mit Fahrten ohne Navi dazwischen: Frueher sammelte der Zaehler ueber Wochen, jetzt nichts. */
    public void testAbgebrocheneAnzeigenMitFahrtenOhneNavi() throws Exception {
        for (int u = 0; u < 3; u++) {
            neu(u);
            for (int i = 0; i < 10; i++) {
                start(3 * TAG).fahrt(10 * MIN, 10 * MIN - 30 * SEK, 10 * MIN);
                allesGestartet();
                start(3 * TAG).laufen(30 * MIN);
                allesGestartet();
                start(3 * TAG).laufen(30 * MIN);
                allesGestartet();
                sauber();
            }
        }
    }

    /** Lange Fahrt, Anzeige beginnt 20 s vor dem Aus: Die Marke (09:30) liegt fuer den Mod NACH dem naechsten Start (07:00). */
    public void testMarkeSpaeterAlsNaechsterStart() throws Exception {
        neu(0);
        for (int i = 0; i < 10; i++) {
            start(3 * TAG);
            allesGestartet();
            r.fahrt(150 * MIN, 150 * MIN - 20 * SEK, STD);
            long marke = Waechter.zahl(r.inhalt("navi-zeigt-busy"), -1);
            assertTrue(marke > Radio.T2015 + 2 * STD);
        }
        start(3 * TAG);
        assertTrue(r.uhr() < Radio.T2015 + STD);
        allesGestartet();
        sauber();
    }

    /** Ein gutes Anzeigen (60 s gezeigt oder regulaer zurueckgenommen) laesst keine Marke liegen. */
    public void testGuteAnzeigeLaesstNichtsLiegen() throws Exception {
        for (int u = 0; u < 3; u++) {
            neu(u);
            for (int i = 0; i < 10; i++) {
                start(5 * MIN).fahrt(10 * MIN, MIN, i % 2 == 0 ? 8 * MIN : 20 * SEK);
                allesGestartet();
                assertFalse(r.da("navi-zeigt-busy"));
                sauber();
            }
        }
    }

    /**
     * Erster Start nach dem Update: Im Auto liegen noch Marken und Zaehler des alten Standes, auch Zaehler auf 2
     * (ein weiterer kurzer Start haette frueher abgeschaltet). Alles startet, die Reste sind weg, danach 50 kurze Starts.
     */
    public void testResteDesAltenStandes() throws Exception {
        for (int u = 0; u < 3; u++) {
            neu(u);
            for (int k = 0; k < 3; k++) {
                r.schreibe(Radio.M[k] + "-busy", String.valueOf(Radio.T2015 + 40 * SEK));
                r.schreibe(Radio.M[k] + "-fehlstarts", "2");
                r.schreibe(Radio.M[k] + "-zeigt-busy", String.valueOf(Radio.T2015 + 9 * MIN));
                r.schreibe(Radio.M[k] + "-zeigt-fehl", "2");
            }
            start(MIN);
            allesGestartet();
            sauber();
            assertFalse(r.da("navi-zeigt-busy"));
            r.laufen(30 * SEK);
            for (int i = 0; i < 50; i++) {
                start(MIN).laufen(30 * SEK);
                allesGestartet();
            }
            sauber();
        }
    }

    /** Probestart: einmalig, probe-ok nach 30 Durchlaeufen, danach aus bis aktivieren.sh; haengt nicht an der Uhr. */
    public void testProbestart() throws Exception {
        for (int u = 0; u < 3; u++) {
            leer(u);
            r.schreibe("navi-probe", "probe");
            start(MIN);
            assertNull(r.grund[2]);
            assertFalse("Probe verbraucht", r.da("navi-probe"));
            r.laufen(3 * MIN);
            assertTrue(r.da("navi-probe-ok"));
            start(3 * TAG);
            assertEquals("nicht eingeschaltet", r.grund[2]);
            r.schreibe("navi-an", "an"); /* aktivieren.sh */
            start(3 * TAG);
            assertNull(r.grund[2]);
            r.laufen(3 * MIN);
            assertFalse(r.da("navi-fehlstarts"));
            assertFalse(r.da("navi-aus-grund"));
        }
    }

    /**
     * Zu kurzer Probestart (Radio nach 30 s aus): Probe verbraucht, NICHT bestaetigt, danach aus. Kurze Starts
     * bestaetigen auch spaeter nichts. Titel und Anruf laufen daneben weiter. Eine neue Probe (install.sh) geht normal.
     */
    public void testZuKurzerProbestartWirdNichtBestaetigt() throws Exception {
        for (int u = 0; u < 3; u++) {
            leer(u);
            r.schreibe("titel-an", "an");
            r.schreibe("anruf-an", "an");
            r.schreibe("navi-probe", "probe");
            start(MIN).laufen(30 * SEK);
            assertFalse(r.da("navi-probe"));
            assertFalse(r.da("navi-probe-ok"));
            for (int i = 0; i < 10; i++) {
                start(i % 2 == 0 ? MIN : 3 * TAG);
                assertNull(wo(), r.grund[0]);
                assertNull(wo(), r.grund[1]);
                assertEquals(wo(), "nicht eingeschaltet", r.grund[2]);
                r.laufen(i < 5 ? 30 * SEK : 5 * MIN);
                assertFalse(wo(), r.da("navi-probe-ok"));
                assertFalse(wo(), r.da("navi-fehlstarts"));
                assertFalse(wo(), r.da("navi-aus-grund"));
            }
            r.schreibe("navi-probe", "probe"); /* install.sh navi */
            start(MIN).laufen(3 * MIN);
            assertTrue(r.da("navi-probe-ok"));
            assertTrue(r.an("titel") && r.an("anruf"));
        }
    }

    /** Probestart direkt nach vielen kurzen Starts der anderen Module und ueber Resten des alten Zaehlers: laeuft. */
    public void testProbestartNachKurzenStarts() throws Exception {
        for (int u = 0; u < 3; u++) {
            leer(u);
            r.schreibe("titel-an", "an");
            r.schreibe("anruf-an", "an");
            for (int i = 0; i < 10; i++) {
                start(MIN).laufen(30 * SEK);
            }
            r.schreibe("navi-probe", "probe");
            r.schreibe("navi-fehlstarts", "2");
            r.schreibe("navi-busy", String.valueOf(Radio.T2015 + 40 * SEK));
            start(MIN);
            assertNull(wo(), r.grund[2]);
            r.laufen(3 * MIN);
            assertTrue(r.da("navi-probe-ok"));
            assertFalse(r.da("navi-aus-grund"));
        }
    }

    /**
     * Startet die Bedienoberflaeche im selben Boot neu, bevor eingeschwungen ist: sofort und dauerhaft aus.
     * Unveraendert, haengt nicht an der Uhr; gilt auch nach 50 kurzen Starts noch.
     */
    public void testHmiNeustartImSelbenBoot() throws Exception {
        for (int u = 0; u < 3; u++) {
            neu(u);
            for (int i = 0; i < 50; i++) {
                start(MIN).laufen(30 * SEK);
            }
            sauber();
            start(MIN).laufen(20 * SEK);
            r.hmiNeustart(10 * SEK);
            for (int k = 0; k < 3; k++) {
                assertEquals("HMI-Neustart vor dem Einschwingen", r.grund[k]);
                assertFalse(r.da(Radio.M[k] + "-an"));
                assertEquals("HMI-Neustart vor dem Einschwingen", r.inhalt(Radio.M[k] + "-aus-grund"));
            }
            start(3 * TAG);
            assertEquals("abgeschaltet: HMI-Neustart vor dem Einschwingen", r.grund[0]);
            neu(u);
            start(MIN).laufen(5 * MIN);
            r.hmiNeustart(10 * SEK);
            assertNull("nach dem Einschwingen ist ein Neustart der Bedienoberflaeche kein Grund", r.grund[0]);
            assertTrue(r.alleAnGeblieben());
        }
    }

    /** Notschalter: nichts startet, nichts wird geloescht oder abgeschaltet; ohne ihn geht es weiter. */
    public void testNotschalter() throws Exception {
        for (int u = 0; u < 3; u++) {
            neu(u);
            start(MIN).laufen(30 * SEK);
            File schalter = new File(r.sd, Waechter.NOTSCHALTER);
            assertTrue(Waechter.schreiben(schalter.getPath(), ""));
            for (int i = 0; i < 5; i++) {
                start(i % 2 == 0 ? 0 : 3 * TAG);
                for (int k = 0; k < 3; k++) {
                    assertEquals("Notschalter auf SD-Karte", r.grund[k]);
                }
                r.laufen(30 * SEK);
            }
            assertTrue(r.alleAnGeblieben());
            assertTrue("Notschalter laesst die alte Startmarke liegen", r.da("titel-busy"));
            assertTrue(schalter.delete());
            start(3 * TAG);
            allesGestartet();
            r.laufen(5 * MIN);
            sauber();
        }
    }

    /** Notschalter waehrend des Betriebs: die Steuerung stoppt alle Module, schaltet aber nichts dauerhaft ab. */
    public void testNotschalterImBetrieb() throws Exception {
        neu(0);
        start(MIN);
        allesGestartet();
        File schalter = new File(r.sd, Waechter.NOTSCHALTER);
        assertTrue(Waechter.schreiben(schalter.getPath(), ""));
        r.laufen(5 * MIN);
        for (int k = 0; k < 3; k++) {
            assertEquals("Notschalter auf SD-Karte", r.gestoppt(k));
        }
        sauber();
        assertTrue(schalter.delete());
        start(MIN);
        allesGestartet();
    }

    /** Selbstabschaltung (Modul meldet laeuft() == false): dieses Modul dauerhaft aus, die anderen laufen weiter. */
    public void testSelbstabschaltung() throws Exception {
        for (int u = 0; u < 3; u++) {
            neu(u);
            for (int i = 0; i < 5; i++) {
                start(MIN).laufen(30 * SEK);
            }
            start(MIN);
            r.selbstAus = 2;
            r.laufen(30 * SEK);
            assertEquals("selbst abgeschaltet", r.gestoppt(2));
            assertEquals("Modul hat sich selbst abgeschaltet", r.inhalt("navi-aus-grund"));
            assertFalse(r.da("navi-an"));
            for (int i = 0; i < 5; i++) {
                start(i % 2 == 0 ? MIN : 3 * TAG);
                assertNull(wo(), r.grund[0]);
                assertNull(wo(), r.grund[1]);
                assertEquals(wo(), "abgeschaltet: Modul hat sich selbst abgeschaltet", r.grund[2]);
                r.laufen(i % 2 == 0 ? 30 * SEK : 5 * MIN);
            }
            assertTrue(r.an("titel") && r.an("anruf"));
        }
    }

    /** Steuerung.stop (Bundle gestoppt) laesst die Startmarke liegen; der naechste Start raeumt sie weg und laeuft. */
    public void testBundleStoppLaesstStartmarkeLiegen() throws Exception {
        neu(0);
        start(MIN).laufen(30 * SEK, true);
        assertTrue(r.da("titel-busy"));
        assertTrue(r.da("anruf-busy"));
        assertTrue(r.da("navi-busy"));
        start(MIN);
        allesGestartet();
        sauber();
    }

    /**
     * Begruendung der Entscheidung: Ohne brauchbare Uhr sieht der Waechter bei "harmlose kurze Starts mit 3 Tagen Abstand"
     * und bei "Abstuerze mit sofortigem Neustart" exakt dasselbe (gleiche Uhrzeit beim Start, gleiche Dateien, gleicher
     * Inhalt). Jede Regel, die nur Uhr und eigene Dateien benutzt, muss beide Faelle gleich behandeln.
     */
    public void testOhneUhrSindKurzstartUndAbsturzGleich() throws Exception {
        Radio a = neu(0);
        Radio b = new Radio(true).alleAn();
        try {
            for (int i = 0; i < 5; i++) {
                a.start(3 * TAG);
                b.start(0);
                assertEquals("Uhr beim Start " + (i + 1), a.uhr(), b.uhr());
                assertEquals("Dateien nach vorStart " + (i + 1), abbild(a.daten), abbild(b.daten));
                for (int k = 0; k < 3; k++) {
                    assertEquals(a.grund[k], b.grund[k]);
                }
                a.laufen(30 * SEK);
                b.laufen(30 * SEK);
                assertEquals("Dateien am Ende von Start " + (i + 1), abbild(a.daten), abbild(b.daten));
            }
        } finally {
            b.weg();
        }
    }

    /**
     * GEWOLLTE FOLGE des Ausbaus: Eine echte Absturzschleife (Absturz 20 s nach dem Start bzw. bei jedem Anzeigen,
     * sofortiger Neustart) beendet der Mod nicht mehr selbst; frueher war nach 3 Abstuerzen Schluss.
     * Sie endet mit dem Notschalter (leere Datei kombimod-aus auf der SD-Karte) oder ueber Telnet.
     */
    public void testAbsturzschleifeEndetNurMitNotschalter() throws Exception {
        for (int u = 0; u < 2; u++) {
            for (int modul = 0; modul < 3; modul += 2) {
                neu(u);
                int[] e = Nachstellung.absturzschleife(r, modul, 20, 0);
                assertEquals(UHR[u] + ": Starts mit laufendem Modul", 20, e[0]);
                assertEquals(UHR[u] + ": nie von selbst aus", 0, e[2]);
                assertTrue(Waechter.schreiben(new File(r.sd, Waechter.NOTSCHALTER).getPath(), ""));
                start(0);
                for (int k = 0; k < 3; k++) {
                    assertEquals("Notschalter auf SD-Karte", r.grund[k]);
                }
            }
        }
    }

    static String abbild(File ordner) {
        String[] n = ordner.list();
        java.util.Arrays.sort(n);
        StringBuffer b = new StringBuffer();
        for (int i = 0; i < n.length; i++) {
            b.append(n[i]).append('=').append(Waechter.lesen(new File(ordner, n[i]).getPath())).append(';');
        }
        return b.toString();
    }
}
