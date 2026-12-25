package kombimod;

import java.io.File;

import junit.framework.TestCase;

public class WaechterTest extends TestCase {
    File basis;
    File daten;
    File ram;
    File sd;
    Waechter w;

    protected void setUp() throws Exception {
        basis = File.createTempFile("kombimod", "");
        basis.delete();
        daten = new File(basis, "daten");
        ram = new File(basis, "ram");
        sd = new File(basis, "sd");
        daten.mkdirs();
        ram.mkdirs();
        sd.mkdirs();
        w = new Waechter(daten.getPath(), ram.getPath(), new String[] {sd.getPath(), "/gibt/es/nicht"});
    }

    protected void tearDown() {
        loeschen(basis);
    }

    static void loeschen(File f) {
        File[] k = f.listFiles();
        for (int i = 0; k != null && i < k.length; i++) {
            loeschen(k[i]);
        }
        f.delete();
    }

    void datei(File dir, String name) {
        assertTrue(Waechter.schreiben(new File(dir, name).getPath(), "x"));
    }

    boolean da(File dir, String name) {
        return new File(dir, name).exists();
    }

    /** Neuer Boot: RAM-Marken weg. */
    void neuerBoot() {
        loeschen(ram);
        ram.mkdirs();
    }

    public void testNichtEingeschaltet() {
        assertEquals("nicht eingeschaltet", w.vorStart("titel", 1000));
        assertFalse(da(daten, "titel-busy"));
    }

    public void testProbestartEinmalig() {
        datei(daten, "titel-probe");
        assertNull(w.vorStart("titel", 1000));
        assertFalse("Probe wird verbraucht", da(daten, "titel-probe"));
        assertTrue(da(daten, "titel-busy"));
        w.eingeschwungen("titel");
        assertTrue(da(daten, "titel-probe-ok"));
        assertFalse(da(daten, "titel-busy"));
        neuerBoot();
        assertEquals("nach der Probe aus, bis aktiviert", "nicht eingeschaltet", w.vorStart("titel", 2000000));
    }

    public void testDreiFehlstarts() {
        datei(daten, "titel-an");
        long t = 1000000;
        for (int i = 0; i < 3; i++) { /* 3 nicht eingeschwungene Starts, der 4. wird verweigert */
            neuerBoot();
            assertNull(w.vorStart("titel", t));
            t += 30000; /* naechster Start nach 30 s, ohne Einschwingen */
        }
        neuerBoot();
        String g = w.vorStart("titel", t);
        assertNotNull(g);
        assertFalse(da(daten, "titel-an"));
        assertTrue(da(daten, "titel-aus-grund"));
    }

    public void testKurzeFahrtenZaehlenNicht() {
        datei(daten, "titel-an");
        long t = 1000000;
        for (int i = 0; i < 6; i++) {
            neuerBoot();
            assertNull(w.vorStart("titel", t));
            t += Waechter.FOLGE_MS + 1;
        }
        assertTrue(da(daten, "titel-an"));
    }

    public void testUhrUngueltigZaehlt() {
        datei(daten, "titel-an");
        neuerBoot();
        assertNull(w.vorStart("titel", 5000000));
        neuerBoot();
        assertNull(w.vorStart("titel", 1000)); /* Uhr zurueckgesprungen */
        assertEquals("1", Waechter.lesen(new File(daten, "titel-fehlstarts").getPath()));
    }

    public void testEinschwingenSetztZurueck() {
        datei(daten, "titel-an");
        neuerBoot();
        assertNull(w.vorStart("titel", 1000));
        neuerBoot();
        assertNull(w.vorStart("titel", 2000));
        w.eingeschwungen("titel");
        assertFalse(da(daten, "titel-fehlstarts"));
    }

    public void testHmiNeustartImSelbenBoot() {
        datei(daten, "titel-an");
        assertNull(w.vorStart("titel", 1000));
        /* kein Einschwingen, HMI startet im selben Boot neu */
        assertNotNull(w.vorStart("titel", 50000));
        assertFalse(da(daten, "titel-an"));
    }

    /** 60 s nach dem Start laengst eingeschwungen, dann stirbt die HMI beim Anzeigen. */
    void absturzBeimAnzeigen(long start) {
        neuerBoot();
        assertNull(w.vorStart("navi", start));
        w.eingeschwungen("navi");
        assertTrue(w.zeigtBeginn("navi", start + 100000));
    }

    public void testDreiAbstuerzeBeimAnzeigen() {
        datei(daten, "navi-an");
        long t = 1000000;
        for (int i = 0; i < 3; i++) {
            absturzBeimAnzeigen(t);
            t += 200000;
        }
        neuerBoot();
        assertNotNull(w.vorStart("navi", t));
        assertTrue(da(daten, "navi-aus-grund"));
        assertFalse(da(daten, "navi-an"));
        assertFalse("Neuinstallation beginnt bei 0", da(daten, "navi-zeigt-fehl"));
        assertFalse(da(daten, "navi-zeigt-busy"));
    }

    public void testZuendungAusBeimAnzeigenZaehltNicht() {
        datei(daten, "navi-an");
        long t = 1000000;
        for (int i = 0; i < 6; i++) {
            absturzBeimAnzeigen(t);
            t += 100000 + Waechter.FOLGE_MS + 1;
        }
        assertTrue(da(daten, "navi-an"));
    }

    public void testUeberstandenesAnzeigenSetztZurueck() {
        datei(daten, "navi-an");
        absturzBeimAnzeigen(1000000);
        absturzBeimAnzeigen(1200000);
        assertEquals("1", Waechter.lesen(new File(daten, "navi-zeigt-fehl").getPath()));
        w.zeigtUeberstanden("navi");
        assertFalse(da(daten, "navi-zeigt-fehl"));
        assertFalse(da(daten, "navi-zeigt-busy"));
    }

    static final class Zaehlmodul implements Lebenszyklus {
        volatile int fragen;
        volatile boolean aus;

        public void start(org.osgi.framework.BundleContext c) {
        }

        public void stop(String g) {
        }

        public boolean laeuft() {
            fragen++;
            return !aus;
        }
    }

    /** Das Einschwingen haengt an 30 Durchlaeufen (je 2 s), nicht an der Systemuhr. */
    public void testEinschwingenZaehltDurchlaeufe() throws Exception {
        datei(daten, "titel-probe");
        assertNull(w.vorStart("titel", 1000));
        final Steuerung s = new Steuerung();
        assertEquals(2000, s.schlafMs);
        s.schlafMs = 20;
        Zaehlmodul m = new Zaehlmodul();
        java.lang.reflect.Field f = Steuerung.class.getDeclaredField("laufend");
        f.setAccessible(true);
        ((Lebenszyklus[]) f.get(s))[0] = m;
        f = Steuerung.class.getDeclaredField("waechter");
        f.setAccessible(true);
        f.set(s, w);
        final java.lang.reflect.Method u = Steuerung.class.getDeclaredMethod("ueberwachen", new Class[0]);
        u.setAccessible(true);
        Thread t = new Thread() {
            public void run() {
                try {
                    u.invoke(s, new Object[0]);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        };
        t.start();
        while (!da(daten, "titel-probe-ok") && m.fragen < 500) {
            Thread.sleep(1);
        }
        assertTrue("nach " + m.fragen, m.fragen >= 30 && m.fragen <= 40);
        m.aus = true;
        t.join(5000);
        assertFalse(t.isAlive());
    }

    public void testNotschalter() {
        datei(daten, "titel-an");
        datei(sd, Waechter.NOTSCHALTER);
        assertEquals("Notschalter auf SD-Karte", w.vorStart("titel", 1000));
        assertTrue("Notschalter loescht nichts", da(daten, "titel-an"));
    }

    public void testDatenordnerFehlt() {
        Waechter x = new Waechter(new File(basis, "fehlt").getPath(), ram.getPath(), new String[0]);
        assertEquals("Datenordner fehlt", x.vorStart("titel", 1));
    }

    public void testKaputteZaehler() {
        datei(daten, "titel-an");
        assertTrue(Waechter.schreiben(new File(daten, "titel-busy").getPath(), "abc"));
        assertTrue(Waechter.schreiben(new File(daten, "titel-fehlstarts").getPath(), "99999999999999999999999"));
        assertNull("unlesbarer Zaehler zaehlt als 0+1, ungueltige Zeit als Folge", w.vorStart("titel", 1));
        assertEquals("1", Waechter.lesen(new File(daten, "titel-fehlstarts").getPath()));
        assertEquals(-1, Waechter.zahl("-5", -1));
        assertEquals(7, Waechter.zahl(" 7 ", -1));
        assertEquals(-1, Waechter.zahl(null, -1));
    }

    public void testAktivatorOhneModulklassen() throws Exception {
        /* Activator mit echtem Lauf: Datenordner /extbin/... gibt es auf dem PC nicht -> nichts startet, nichts wirft. */
        new Activator().start(null);
        new Activator().stop(null);
    }
}
