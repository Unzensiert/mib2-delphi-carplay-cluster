package kombimod;

import java.io.File;

import junit.framework.TestCase;

/**
 * HEUTE: haelt das Verhalten des Standes fest, der im Auto laeuft (gesamtpaket-20261226), wenn die Systemuhr
 * bei jedem Start wieder am 01.02.2015 07:00 UTC beginnt. Alle Tests laufen heute durch.
 * Die Tests "testHeute..." beschreiben den Mangel; nach einer Abhilfe MUESSEN sie scheitern und werden
 * durch UhrWunschTest ersetzt. Die uebrigen gelten weiter.
 */
public class UhrHeuteTest extends TestCase {
    static final long SEK = Radio.SEK;
    static final long MIN = Radio.MIN;
    static final long STD = Radio.STD;
    static final long TAG = Radio.TAG;
    Radio r;

    protected void setUp() throws Exception {
        r = new Radio(true).alleAn();
    }

    protected void tearDown() {
        r.weg();
    }

    /** (b) Drei kurze Starts mit je 3 Tagen Abstand: der 4. Start wird verweigert, alle drei Module dauerhaft aus. */
    public void testHeuteDreiKurzeStartsMitTagenAbstandSchaltenAllesAb() throws Exception {
        for (int i = 0; i < 3; i++) {
            r.start(3 * TAG);
            assertNull(r.grund[0]);
            r.laufen(30 * SEK);
        }
        r.start(3 * TAG);
        for (int k = 0; k < 3; k++) {
            assertEquals("3 Starts in Folge nicht eingeschwungen", r.grund[k]);
            assertFalse(r.da(Radio.M[k] + "-an"));
            assertEquals("3 Starts in Folge nicht eingeschwungen", r.inhalt(Radio.M[k] + "-aus-grund"));
        }
        r.laufen(5 * MIN);
        r.start(3 * TAG);
        assertEquals("abgeschaltet: 3 Starts in Folge nicht eingeschwungen", r.grund[0]);
    }

    /** (c) Dreimal Radio aus in den ersten 60 s einer Anzeige, je 3 Tage Abstand: Navi dauerhaft aus. */
    public void testHeuteDreiMalRadioAusBeimAnzeigenSchaltetNaviAb() throws Exception {
        for (int i = 0; i < 3; i++) {
            r.start(3 * TAG).fahrt(10 * MIN, 10 * MIN - 30 * SEK, 10 * MIN);
        }
        r.start(3 * TAG);
        assertEquals("3 Abstuerze in Folge beim Anzeigen", r.grund[2]);
        assertNull(r.grund[0]);
        assertNull(r.grund[1]);
        assertFalse(r.da("navi-an"));
    }

    /** (c) Normale Fahrten ohne Navi dazwischen setzen den Anzeige-Zaehler nicht zurueck: er sammelt ueber Wochen. */
    public void testHeuteFahrtenOhneNaviSetzenAnzeigeZaehlerNichtZurueck() throws Exception {
        for (int i = 0; i < 3; i++) {
            r.start(3 * TAG).fahrt(10 * MIN, 10 * MIN - 30 * SEK, 10 * MIN);
            r.start(3 * TAG).laufen(30 * MIN);
            if (i < 2) {
                assertNull(r.grund[2]);
                assertEquals(String.valueOf(i + 1), r.inhalt("navi-zeigt-fehl"));
                r.start(3 * TAG).laufen(30 * MIN);
                assertEquals("zweite Fahrt ohne Navi aendert nichts", String.valueOf(i + 1), r.inhalt("navi-zeigt-fehl"));
            }
        }
        assertFalse(r.da("navi-an"));
        assertEquals("3 Abstuerze in Folge beim Anzeigen", r.inhalt("navi-aus-grund"));
    }

    /** (e) Marke um 09:30 (lange Fahrt), naechster Start um 07:00: zaehlt, weil die Uhr zurueckgesprungen aussieht. */
    public void testHeuteMarkeSpaeterAlsNaechsterStartZaehlt() throws Exception {
        r.start(3 * TAG).fahrt(150 * MIN, 150 * MIN - 20 * SEK, STD);
        long marke = Waechter.zahl(r.inhalt("navi-zeigt-busy"), -1);
        assertTrue(marke > Radio.T2015 + 2 * STD);
        r.start(3 * TAG);
        assertTrue("naechster Start liegt fuer den Mod VOR der Marke", r.uhr() < marke);
        assertEquals("1", r.inhalt("navi-zeigt-fehl"));
    }

    /** Uhr wechselt: richtige Uhr -> falsche Uhr zaehlt; falsche -> richtige zaehlt nicht, auch nicht bei sofortigem Neustart. */
    public void testHeuteUhrWechsel() throws Exception {
        r.uhrKaputt = false;
        r.start(MIN).laufen(20 * SEK);
        r.uhrKaputt = true;
        r.start(3 * TAG);
        assertEquals("1", r.inhalt("titel-fehlstarts"));
        r.laufen(20 * SEK);
        r.uhrKaputt = false;
        r.start(0);
        assertFalse("Marke von 2015, Start 2026: sieht nach 11 Jahren Pause aus", r.da("titel-fehlstarts"));
    }

    /** (d) Probestart, Radio nach 30 s aus: Probe verbraucht, kein probe-ok; beim naechsten Start bleibt fehlstarts=1 liegen. */
    public void testHeuteZuKurzerProbestart() throws Exception {
        r.weg();
        r = new Radio(true);
        r.schreibe("navi-probe", "probe");
        r.start(MIN).laufen(30 * SEK);
        assertFalse(r.da("navi-probe"));
        assertFalse(r.da("navi-probe-ok"));
        r.start(3 * TAG);
        assertEquals("nicht eingeschaltet", r.grund[2]);
        assertEquals("1", r.inhalt("navi-fehlstarts"));
    }

    /* ---------- gilt auch nach einer Abhilfe ---------- */

    /** Steuerung.stop (Bundle gestoppt) laesst die Startmarke liegen: ein ordentlicher Stopp zaehlt wie ein Absturz. */
    public void testBundleStoppLaesstStartmarkeLiegen() throws Exception {
        r.start(MIN).laufen(30 * SEK, true);
        assertTrue(r.da("titel-busy"));
        assertTrue(r.da("anruf-busy"));
        assertTrue(r.da("navi-busy"));
    }

    /**
     * Beweis: Ohne brauchbare Uhr sieht der Waechter bei "drei harmlose kurze Starts mit 3 Tagen Abstand" und bei
     * "drei Abstuerze mit sofortigem Neustart" exakt dasselbe (gleiche Uhrzeit beim Start, gleiche Dateien, gleicher Inhalt).
     * Jede Regel, die nur Uhr und eigene Dateien benutzt, muss beide Faelle gleich behandeln.
     */
    public void testOhneUhrSindKurzstartUndAbsturzGleich() throws Exception {
        Radio a = r;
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
