package kombimod;

import junit.framework.TestCase;

/**
 * SCHUTZ: Das muss heute gelten und nach jeder Aenderung am Waechter weiter gelten, mit richtiger Uhr
 * (Dezember 2026) und mit der Uhr, die bei jedem Start wieder am 01.02.2015 07:00 UTC beginnt.
 * Echte Klassen Waechter und Steuerung, die Module sind Attrappen (siehe Radio).
 */
public class UhrSchutzTest extends TestCase {
    static final long SEK = Radio.SEK;
    static final long MIN = Radio.MIN;
    static final long STD = Radio.STD;
    static final long TAG = Radio.TAG;
    Radio r;

    protected void tearDown() {
        if (r != null) {
            r.weg();
        }
    }

    Radio neu(boolean kaputt) throws Exception {
        if (r != null) {
            r.weg();
        }
        r = new Radio(kaputt).alleAn();
        return r;
    }

    void keineZaehler() {
        for (int i = 0; i < 3; i++) {
            assertFalse(r.stand(), r.da(Radio.M[i] + "-fehlstarts"));
            assertFalse(r.stand(), r.da(Radio.M[i] + "-zeigt-fehl"));
            assertFalse(r.stand(), r.da(Radio.M[i] + "-aus-grund"));
        }
    }

    public void testUhrDesRadios() {
        assertEquals(1422774000000L, Radio.T2015);
        r = null;
    }

    /** (a) 51 normale Starts, Pausen 1 min, 2 h, 3 Tage: alles bleibt an, kein Zaehler bleibt liegen. */
    public void testNormaleStartsBleibenAn() throws Exception {
        for (int u = 0; u < 2; u++) {
            neu(u == 0);
            long[] pause = {MIN, 2 * STD, 3 * TAG};
            for (int i = 0; i < 51; i++) {
                r.start(pause[i % 3]);
                for (int k = 0; k < 3; k++) {
                    assertNull("Start " + (i + 1) + " " + Radio.M[k], r.grund[k]);
                }
                r.laufen(5 * MIN);
            }
            assertTrue(r.alleAnGeblieben());
            keineZaehler();
            assertFalse(r.da("titel-busy"));
        }
    }

    /** Grenze: 29 Durchlaeufe (58 s) sind nicht eingeschwungen, 30 Durchlaeufe sind es. Haengt nicht an der Uhr. */
    public void testDreissigDurchlaeufe() throws Exception {
        for (int u = 0; u < 2; u++) {
            neu(u == 0);
            r.start(MIN).laufen(58 * SEK);
            assertTrue(r.da("titel-busy"));
            neu(u == 0);
            r.start(MIN).laufen(60 * SEK);
            assertFalse(r.da("titel-busy"));
            assertFalse(r.da("navi-busy"));
        }
    }

    /** (b) Ein normaler Start setzt den Zaehler sicher zurueck: kurz, kurz, normal, zehnmal. */
    public void testNormalerStartSetztZurueck() throws Exception {
        for (int u = 0; u < 2; u++) {
            neu(u == 0);
            for (int i = 0; i < 10; i++) {
                r.start(3 * TAG).laufen(30 * SEK);
                r.start(3 * TAG).laufen(30 * SEK);
                r.start(3 * TAG).laufen(5 * MIN);
                keineZaehler();
            }
            assertTrue(r.alleAnGeblieben());
        }
    }

    /** Echte Absturzschleife (Absturz 20 s nach dem Start, sofortiger Neustart): nie mehr als 3 Abstuerze in Folge. */
    public void testAbsturzschleifeHoechstensDreiInFolge() throws Exception {
        for (int u = 0; u < 2; u++) {
            neu(u == 0);
            int[] e = Nachstellung.absturzschleife(r, 0, 20, 0);
            assertTrue((u == 0 ? "falsche" : "richtige") + " Uhr: " + e[1] + " Abstuerze in Folge", e[1] <= 3);
        }
    }

    /** Dieselbe Schleife endet endgueltig: Modul dauerhaft aus, nach hoechstens 6 Abstuerzen insgesamt. */
    public void testAbsturzschleifeEndetEndgueltig() throws Exception {
        for (int u = 0; u < 2; u++) {
            neu(u == 0);
            int[] e = Nachstellung.absturzschleife(r, 0, 20, 0);
            String wo = (u == 0 ? "falsche" : "richtige") + " Uhr: ";
            assertTrue(wo + "nie endgueltig aus", e[2] > 0);
            assertTrue(wo + e[0] + " Abstuerze", e[0] <= 6);
            assertFalse(r.da("titel-an"));
            assertTrue(r.da("titel-aus-grund"));
            /* und bleibt aus */
            r.start(3 * TAG);
            assertNotNull(r.grund[0]);
            r.laufen(5 * MIN);
            r.start(3 * TAG);
            assertNotNull(r.grund[0]);
        }
    }

    /** Mit richtiger Uhr aendert sich nichts: genau 3 Abstuerze, der 4. Start wird verweigert, dauerhaft. */
    public void testRichtigeUhrGenauWieBisher() throws Exception {
        neu(false);
        int[] e = Nachstellung.absturzschleife(r, 0, 8, 0);
        assertEquals(3, e[0]);
        assertEquals(4, e[2]);
        assertEquals("3 Starts in Folge nicht eingeschwungen", r.inhalt("titel-aus-grund"));
        /* kurze Starts mit Tagen Abstand zaehlen bei richtiger Uhr nicht */
        neu(false);
        for (int i = 0; i < 8; i++) {
            r.start(3 * TAG).laufen(30 * SEK);
        }
        assertTrue(r.alleAnGeblieben());
        keineZaehler();
        /* Radio aus waehrend der ersten 60 s Anzeige, Tage Abstand: zaehlt bei richtiger Uhr nicht */
        neu(false);
        for (int i = 0; i < 8; i++) {
            r.start(3 * TAG).fahrt(10 * MIN, 10 * MIN - 30 * SEK, 10 * MIN);
        }
        assertTrue(r.alleAnGeblieben());
        keineZaehler();
    }

    /** Startet die Bedienoberflaeche im selben Boot neu, bevor eingeschwungen ist: sofort und dauerhaft aus. */
    public void testHmiNeustartImSelbenBoot() throws Exception {
        for (int u = 0; u < 2; u++) {
            neu(u == 0);
            r.start(MIN).laufen(20 * SEK);
            r.hmiNeustart(10 * SEK);
            for (int k = 0; k < 3; k++) {
                assertEquals("HMI-Neustart vor dem Einschwingen", r.grund[k]);
                assertFalse(r.da(Radio.M[k] + "-an"));
            }
            neu(u == 0);
            r.start(MIN).laufen(5 * MIN);
            r.hmiNeustart(10 * SEK);
            assertNull("nach dem Einschwingen ist ein Neustart der Bedienoberflaeche kein Grund", r.grund[0]);
        }
    }

    /** Notschalter: nichts startet, nichts wird geloescht oder gezaehlt; ohne ihn geht es weiter. */
    public void testNotschalter() throws Exception {
        neu(true);
        r.start(MIN).laufen(30 * SEK);
        assertTrue(Waechter.schreiben(new java.io.File(r.sd, Waechter.NOTSCHALTER).getPath(), "x"));
        for (int i = 0; i < 5; i++) {
            r.start(3 * TAG);
            for (int k = 0; k < 3; k++) {
                assertEquals("Notschalter auf SD-Karte", r.grund[k]);
            }
            r.laufen(30 * SEK);
        }
        assertTrue(r.alleAnGeblieben());
        assertFalse(r.da("titel-fehlstarts"));
        assertTrue(new java.io.File(r.sd, Waechter.NOTSCHALTER).delete());
        r.start(3 * TAG);
        assertNull(r.grund[0]);
        r.laufen(5 * MIN);
        keineZaehler();
    }

    /** Navi stuerzt bei jedem Anzeigen ab, sofortiger Neustart: hoechstens 3 in Folge, am Ende dauerhaft aus; Titel und Anruf bleiben. */
    public void testAnzeigeAbsturzschleife() throws Exception {
        for (int u = 0; u < 2; u++) {
            neu(u == 0);
            int[] e = Nachstellung.absturzschleife(r, 2, 20, 0);
            String wo = (u == 0 ? "falsche" : "richtige") + " Uhr: ";
            assertTrue(wo + e[1] + " in Folge", e[1] <= 3);
            assertTrue(wo + "nie endgueltig aus", e[2] > 0);
            assertTrue(wo + e[0] + " Abstuerze", e[0] <= 6);
            assertTrue(r.an("titel") && r.an("anruf"));
            assertFalse(r.da("navi-an"));
            assertFalse("Neuinstallation beginnt bei 0", r.da("navi-zeigt-fehl"));
        }
    }

    /** Ein ueberstandenes Anzeigen (60 s oder regulaer zurueckgenommen) setzt den Anzeige-Zaehler zurueck. */
    public void testGuteAnzeigeSetztZurueck() throws Exception {
        for (int u = 0; u < 2; u++) {
            neu(u == 0);
            for (int i = 0; i < 10; i++) {
                r.start(5 * MIN).fahrt(10 * MIN, 10 * MIN - 30 * SEK, 10 * MIN);
                r.start(5 * MIN).fahrt(10 * MIN, 10 * MIN - 30 * SEK, 10 * MIN);
                r.start(5 * MIN).fahrt(10 * MIN, MIN, i % 2 == 0 ? 8 * MIN : 20 * SEK);
                assertFalse(r.da("navi-zeigt-fehl"));
                assertFalse(r.da("navi-zeigt-busy"));
            }
            assertTrue(r.alleAnGeblieben());
        }
    }

    /** (d) Probestart: einmalig, probe-ok nach 30 Durchlaeufen, danach aus bis aktivieren.sh; alles ohne Uhr. */
    public void testProbestart() throws Exception {
        for (int u = 0; u < 2; u++) {
            if (r != null) {
                r.weg();
            }
            r = new Radio(u == 0);
            r.schreibe("navi-probe", "probe");
            r.start(MIN);
            assertNull(r.grund[2]);
            assertFalse("Probe verbraucht", r.da("navi-probe"));
            r.laufen(3 * MIN);
            assertTrue(r.da("navi-probe-ok"));
            r.start(3 * TAG);
            assertEquals("nicht eingeschaltet", r.grund[2]);
            r.schreibe("navi-an", "an"); /* aktivieren.sh */
            r.start(3 * TAG);
            assertNull(r.grund[2]);
            r.laufen(3 * MIN);
            assertFalse(r.da("navi-fehlstarts"));
        }
    }
}
