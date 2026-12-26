package kombimod.navi;

import java.io.File;

import junit.framework.Test;
import junit.framework.TestSuite;

import kombimod.Waechter;

/**
 * Echter navi.Kern mit echtem Waechter: Was bleibt liegen, wenn das Radio waehrend der ersten 60 s einer
 * Anzeige ausgeht, und wie wertet der naechste Start das, wenn die Uhr dann wieder am 01.02.2015 07:00 UTC beginnt.
 * Die Marke schreibt der Kern selbst (System.currentTimeMillis des PCs); die Uhr des naechsten Starts wird
 * deshalb relativ zur Marke gewaehlt. Laeuft heute durch (haelt das heutige Verhalten fest).
 */
public class NaviUhrTest extends NaviEinbauTest {
    public static Test suite() {
        TestSuite s = new TestSuite("NaviUhrTest");
        String[] n = {"testRadioAusBeimAnzeigenLaesstMarke", "testMarkeSpaeterAlsNaechsterStartZaehlt",
            "testNachSechzigSekundenBleibtNichtsLiegen", "testOrdentlichesEndeRaeumtAuf"};
        for (int i = 0; i < n.length; i++) {
            NaviUhrTest t = new NaviUhrTest();
            t.setName(n[i]);
            s.addTest(t);
        }
        return s;
    }

    /** Naechster Radiostart: gleicher Datenordner, leeres RAM. */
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

    long marke() throws Exception {
        return Long.parseLong(inhalt("navi-zeigt-busy").trim());
    }

    /** 30 s Anzeige, dann ist das Radio einfach aus (kein Aufraeumen): Die Marke bleibt, der naechste Start zaehlt sie. */
    public void testRadioAusBeimAnzeigenLaesstMarke() throws Exception {
        route();
        takte(120);
        assertEquals(1, rg());
        assertTrue(da("navi-zeigt-busy"));
        long m = marke();
        assertTrue(Math.abs(System.currentTimeMillis() - m) < 60000);
        /* Uhr beginnt wieder bei 07:00: der naechste Start liegt z. B. 5 s nach der Marke, egal wie viele Tage vergangen sind. */
        Waechter w = naechsterStart();
        assertNull(w.vorStart("navi", m + 5000));
        assertEquals("1", inhalt("navi-zeigt-fehl").trim());
        assertFalse(da("navi-zeigt-busy"));
        aufraeumen();
    }

    /** Dieselbe Marke, der naechste Start liegt fuer den Mod 2,5 Stunden VOR der Marke: zaehlt ebenfalls. */
    public void testMarkeSpaeterAlsNaechsterStartZaehlt() throws Exception {
        route();
        takte(40);
        long m = marke();
        Waechter w = naechsterStart();
        assertNull(w.vorStart("navi", m - 9000000L));
        assertEquals("1", inhalt("navi-zeigt-fehl").trim());
        /* Zum Vergleich richtige Uhr, 3 Tage spaeter: zaehlt nicht und loescht den Zaehler. */
        datei("navi-zeigt-busy", m + "\n");
        w = naechsterStart();
        assertNull(w.vorStart("navi", m + 3 * 86400000L));
        assertFalse(da("navi-zeigt-fehl"));
        aufraeumen();
    }

    /** Nach 60 s Anzeige ist die Marke weg; geht das Radio danach aus, bleibt nichts liegen. */
    public void testNachSechzigSekundenBleibtNichtsLiegen() throws Exception {
        route();
        takte(260);
        assertEquals(1, rg());
        assertFalse(da("navi-zeigt-busy"));
        Waechter w = naechsterStart();
        assertNull(w.vorStart("navi", 1422774040000L));
        assertFalse(da("navi-zeigt-fehl"));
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
