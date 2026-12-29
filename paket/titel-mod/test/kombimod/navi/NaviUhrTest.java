package kombimod.navi;

import java.io.File;

import junit.framework.Test;
import junit.framework.TestSuite;

import kombimod.Waechter;

/**
 * Echter navi.Kern mit echtem Waechter (Stand ohne Absturzzaehler): Geht das Radio waehrend der ersten 60 s einer
 * Anzeige aus, bleibt die Marke navi-zeigt-busy liegen. Der naechste Start loescht sie nur, bei jeder Uhr und
 * beliebig oft; navi bleibt eingeschaltet und zeigt wieder.
 * Die Marke schreibt der Kern selbst (System.currentTimeMillis des PCs); die Uhr des naechsten Starts wird
 * deshalb relativ zur Marke gewaehlt oder fest auf den 01.02.2015 07:00:40 UTC gestellt.
 */
public class NaviUhrTest extends NaviEinbauTest {
    static final long T2015 = 1422774040000L;

    public static Test suite() {
        TestSuite s = new TestSuite("NaviUhrTest");
        String[] n = {"testRadioAusBeimAnzeigenBeliebigOft", "testMarkeZaehltBeiKeinerUhr", "testResteDesAltenStandes",
            "testAlteMarkeStoertDasAnzeigenNicht", "testNachSechzigSekundenBleibtNichtsLiegen", "testOrdentlichesEndeRaeumtAuf"};
        for (int i = 0; i < n.length; i++) {
            NaviUhrTest t = new NaviUhrTest();
            t.setName(n[i]);
            s.addTest(t);
        }
        return s;
    }

    /** Waechter des naechsten Radiostarts: gleicher Datenordner, leeres RAM. */
    Waechter naechsterStart() throws Exception {
        File ram = new File(ordner, "ram-neu");
        File[] alt = ram.listFiles();
        for (int i = 0; alt != null && i < alt.length; i++) {
            alt[i].delete();
        }
        ram.mkdirs();
        datei("navi-an", "an\n");
        return new Waechter(ordner.getPath(), ram.getPath(), new String[0]);
    }

    void aufraeumen() {
        File ram = new File(ordner, "ram-neu");
        File[] alt = ram.listFiles();
        for (int i = 0; alt != null && i < alt.length; i++) {
            alt[i].delete();
        }
        ram.delete();
    }

    /**
     * Das Radio ist einfach aus (kein Aufraeumen) und startet neu: neuer Kern, frischer Serienzustand,
     * dieselben Dateien im Datenordner.
     */
    void radioAusUndWiederAn() throws Exception {
        aufraeumen();
        String[] n = ordner.list();
        String[] text = new String[n.length];
        for (int i = 0; i < n.length; i++) {
            text[i] = inhalt(n[i]);
        }
        tearDown();
        setUp();
        for (int i = 0; i < n.length; i++) {
            datei(n[i], text[i]);
        }
    }

    long marke() throws Exception {
        return Long.parseLong(inhalt("navi-zeigt-busy").trim());
    }

    void nichtsGezaehlt() {
        assertFalse(da("navi-zeigt-fehl"));
        assertFalse(da("navi-fehlstarts"));
        assertFalse(da("navi-aus-grund"));
        assertTrue(da("navi-an"));
    }

    /**
     * 8-mal in Folge: 12 s Anzeige, dann ist das Radio einfach aus. Der naechste Start (Uhr 5 s nach der Marke,
     * 2,5 h vor der Marke, 3 Tage danach oder 2015) laeuft, loescht die Marke, zaehlt nichts, und der neue Kern zeigt wieder.
     * Mit dem alten Zaehler war navi nach dem 3. Mal dauerhaft aus.
     */
    public void testRadioAusBeimAnzeigenBeliebigOft() throws Exception {
        for (int i = 0; i < 8; i++) {
            route();
            takte(48);
            assertEquals("Lauf " + (i + 1) + ": Route im Kombi", 1, rg());
            assertTrue(da("navi-zeigt-busy"));
            long m = marke();
            assertTrue(Math.abs(System.currentTimeMillis() - m) < 60000);
            long[] uhr = {m + 5000, m - 9000000L, m + 3 * 86400000L, T2015};
            radioAusUndWiederAn();
            assertTrue("Marke liegt beim naechsten Start noch", da("navi-zeigt-busy"));
            Waechter w = naechsterStart();
            assertNull("Start " + (i + 2), w.vorStart("navi", uhr[i % uhr.length]));
            assertFalse(da("navi-zeigt-busy"));
            nichtsGezaehlt();
        }
        aufraeumen();
    }

    /** Eine Marke, vier Uhren des naechsten Starts: nie ein Zaehler, immer Start. */
    public void testMarkeZaehltBeiKeinerUhr() throws Exception {
        route();
        takte(40);
        long m = marke();
        long[] uhr = {m + 5000, m - 9000000L, m + 3 * 86400000L, T2015, m, 0};
        for (int i = 0; i < uhr.length; i++) {
            datei("navi-zeigt-busy", m + "\n");
            Waechter w = naechsterStart();
            assertNull("Uhr " + i, w.vorStart("navi", uhr[i]));
            assertFalse(da("navi-zeigt-busy"));
            nichtsGezaehlt();
        }
        aufraeumen();
    }

    /** Erster Start nach dem Update: Zaehler des alten Standes steht auf 2, Marke liegt. Start, alles weg, Anzeige geht (neue Marke). */
    public void testResteDesAltenStandes() throws Exception {
        datei("navi-zeigt-busy", "1422774100000\n");
        datei("navi-zeigt-fehl", "2\n");
        datei("navi-busy", "1422774040000\n");
        datei("navi-fehlstarts", "2\n");
        Waechter w = naechsterStart();
        assertNull(w.vorStart("navi", T2015));
        assertFalse(da("navi-zeigt-busy"));
        nichtsGezaehlt();
        route();
        takte(40);
        assertEquals(1, rg());
        assertTrue(Math.abs(System.currentTimeMillis() - marke()) < 60000);
        nichtsGezaehlt();
        aufraeumen();
    }

    /** Liegt beim Anzeigen noch eine alte Marke (nicht geloescht), ersetzt der Kern sie, zeigt trotzdem und nimmt sie nach 60 s weg. */
    public void testAlteMarkeStoertDasAnzeigenNicht() throws Exception {
        datei("navi-zeigt-busy", "1422774100000\n");
        route();
        takte(40);
        assertEquals(1, rg());
        assertTrue(Math.abs(System.currentTimeMillis() - marke()) < 60000);
        takte(260);
        assertEquals(1, rg());
        assertFalse(da("navi-zeigt-busy"));
    }

    /** Nach 60 s Anzeige ist die Marke weg; geht das Radio danach aus, bleibt nichts liegen. */
    public void testNachSechzigSekundenBleibtNichtsLiegen() throws Exception {
        route();
        takte(260);
        assertEquals(1, rg());
        assertFalse(da("navi-zeigt-busy"));
        Waechter w = naechsterStart();
        assertNull(w.vorStart("navi", T2015));
        nichtsGezaehlt();
        aufraeumen();
    }

    /** Wuerde das Modul ordentlich gestoppt (Kern.stop + Aufraeumen), nimmt es die Marke selbst weg. */
    public void testOrdentlichesEndeRaeumtAuf() throws Exception {
        route();
        takte(40);
        assertTrue(da("navi-zeigt-busy"));
        kern.beendenFuerTest();
        assertFalse(da("navi-zeigt-busy"));
    }
}
