package kombimod;

import java.io.File;

import junit.framework.TestCase;

/**
 * Waechter ohne Absturzzaehler (Stand 26.12.2026): Liegengebliebene Marken m-busy, m-fehlstarts, m-zeigt-busy,
 * m-zeigt-fehl werden beim Start nur geloescht. Kein Modul schaltet sich wegen kurzer Starts ab oder setzt aus.
 * Weiter gelten: Notschalter, Datenordner- und Schreibtest, aus-grund, Probestart, Neustart der Bedienoberflaeche
 * im selben Boot vor dem Einschwingen, Selbstabschaltung eines Moduls.
 * Alle Uhrzeiten liegen im Dezember 2026; UhrTest prueft dasselbe mit der Uhr, die bei jedem Start 2015 beginnt.
 */
public class WaechterTest extends TestCase {
    static final long B = 1798300800000L;
    static final String[] MARKEN = {"busy", "fehlstarts", "zeigt-busy", "zeigt-fehl"};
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
        loeschenBaum(basis);
    }

    static void loeschenBaum(File f) {
        File[] k = f.listFiles();
        for (int i = 0; k != null && i < k.length; i++) {
            loeschenBaum(k[i]);
        }
        f.delete();
    }

    void datei(File dir, String name) {
        assertTrue(Waechter.schreiben(new File(dir, name).getPath(), "x"));
    }

    void datei(String name, String inhalt) {
        assertTrue(Waechter.schreiben(new File(daten, name).getPath(), inhalt));
    }

    boolean da(File dir, String name) {
        return new File(dir, name).exists();
    }

    String inhalt(String name) {
        return Waechter.lesen(new File(daten, name).getPath());
    }

    /** Nicht loeschbare Marke: Ordner mit Inhalt. */
    void ordner(String name) {
        File f = new File(daten, name);
        assertTrue(f.mkdirs());
        datei(f, "x");
    }

    /** Neuer Boot: RAM-Marken weg. */
    void neuerBoot() {
        loeschenBaum(ram);
        ram.mkdirs();
    }

    void keineZaehler(String m) {
        assertFalse(da(daten, m + "-fehlstarts"));
        assertFalse(da(daten, m + "-zeigt-fehl"));
        assertFalse(inhalt(m + "-aus-grund"), da(daten, m + "-aus-grund"));
    }

    public void testNichtEingeschaltet() {
        assertEquals("nicht eingeschaltet", w.vorStart("titel", B + 1000));
        assertFalse(da(daten, "titel-busy"));
    }

    public void testProbestartEinmalig() {
        datei(daten, "titel-probe");
        assertNull(w.vorStart("titel", B + 1000));
        assertFalse("Probe wird verbraucht", da(daten, "titel-probe"));
        assertTrue(da(daten, "titel-busy"));
        assertFalse("ohne Einschwingen keine Bestaetigung", da(daten, "titel-probe-ok"));
        w.eingeschwungen("titel");
        assertTrue(da(daten, "titel-probe-ok"));
        assertFalse(da(daten, "titel-busy"));
        neuerBoot();
        assertEquals("nach der Probe aus, bis aktiviert", "nicht eingeschaltet", w.vorStart("titel", B + 2000000));
    }

    /** Probestart, Radio vor dem Einschwingen aus: Probe verbraucht, kein probe-ok, danach aus; nichts wird gezaehlt. */
    public void testZuKurzerProbestartBestaetigtNichts() {
        datei(daten, "navi-probe");
        assertNull(w.vorStart("navi", B + 1000));
        neuerBoot();
        assertEquals("nicht eingeschaltet", w.vorStart("navi", B + 31000));
        assertFalse(da(daten, "navi-probe"));
        assertFalse(da(daten, "navi-probe-ok"));
        assertFalse("Startmarke der Probe weg", da(daten, "navi-busy"));
        keineZaehler("navi");
        /* Ein Start mit "an" bestaetigt keine Probe. */
        datei(daten, "navi-an");
        neuerBoot();
        assertNull(w.vorStart("navi", B + 61000));
        w.eingeschwungen("navi");
        assertFalse(da(daten, "navi-probe-ok"));
    }

    /** Frueher: nach 3 nicht eingeschwungenen Starts binnen 10 min dauerhaft aus. Jetzt: 50 solche Starts, alles bleibt an. */
    public void testKurzeStartsSchaltenNieAb() {
        String[] m = {"titel", "anruf", "navi"};
        for (int k = 0; k < 3; k++) {
            datei(daten, m[k] + "-an");
        }
        long t = B + 1000000;
        for (int i = 0; i < 50; i++) {
            neuerBoot();
            for (int k = 0; k < 3; k++) {
                assertNull("Start " + (i + 1) + " " + m[k], w.vorStart(m[k], t));
                assertEquals("Startmarke traegt die Zeit dieses Starts", String.valueOf(t), inhalt(m[k] + "-busy"));
                keineZaehler(m[k]);
            }
            t += 30000; /* naechster Start nach 30 s, ohne Einschwingen */
        }
        for (int k = 0; k < 3; k++) {
            assertTrue(da(daten, m[k] + "-an"));
        }
    }

    public void testKurzeFahrtenZaehlenNicht() {
        datei(daten, "titel-an");
        long t = B + 1000000;
        for (int i = 0; i < 6; i++) {
            neuerBoot();
            assertNull(w.vorStart("titel", t));
            t += Waechter.FOLGE_MS + 1;
        }
        assertTrue(da(daten, "titel-an"));
        keineZaehler("titel");
    }

    /** Uhr springt zurueck, steht, springt vor: gezaehlt wird bei keiner Uhr. */
    public void testUhrEgal() {
        datei(daten, "titel-an");
        long[] uhr = {B + 5000000, B + 1000, B + 1000, 1422774040000L, 1422774040000L, 0, B, Long.MAX_VALUE, 1};
        for (int i = 0; i < uhr.length; i++) {
            neuerBoot();
            assertNull("Start " + (i + 1), w.vorStart("titel", uhr[i]));
            keineZaehler("titel");
        }
        assertTrue(da(daten, "titel-an"));
    }

    public void testEinschwingenRaeumtAuf() {
        datei(daten, "titel-an");
        neuerBoot();
        assertNull(w.vorStart("titel", B + 1000));
        neuerBoot();
        assertNull(w.vorStart("titel", B + 2000));
        datei("titel-fehlstarts", "2"); /* Rest aus dem alten Stand, waehrend des Laufs aufgetaucht */
        w.eingeschwungen("titel");
        assertFalse(da(daten, "titel-fehlstarts"));
        assertFalse(da(daten, "titel-busy"));
        assertTrue(da(ram, "kombimod-titel-ok"));
    }

    public void testHmiNeustartImSelbenBoot() {
        datei(daten, "titel-an");
        assertNull(w.vorStart("titel", B + 1000));
        /* kein Einschwingen, HMI startet im selben Boot neu */
        assertEquals("HMI-Neustart vor dem Einschwingen", w.vorStart("titel", B + 50000));
        assertFalse(da(daten, "titel-an"));
        assertEquals("HMI-Neustart vor dem Einschwingen", inhalt("titel-aus-grund"));
        neuerBoot();
        assertEquals("abgeschaltet: HMI-Neustart vor dem Einschwingen", w.vorStart("titel", B + 5000000));
    }

    /** Nach dem Einschwingen ist ein Neustart der Bedienoberflaeche im selben Boot kein Grund. */
    public void testHmiNeustartNachDemEinschwingen() {
        datei(daten, "titel-an");
        assertNull(w.vorStart("titel", B + 1000));
        w.eingeschwungen("titel");
        assertNull(w.vorStart("titel", B + 500000));
        assertTrue(da(daten, "titel-an"));
        /* Der zweite Lauf im selben Boot ist wieder nicht eingeschwungen: ein weiterer Neustart schaltet ab. */
        assertEquals("HMI-Neustart vor dem Einschwingen", w.vorStart("titel", B + 520000));
    }

    /** Auch der Probestart: Neustart im selben Boot vor dem Einschwingen schaltet ab, keine Bestaetigung. */
    public void testHmiNeustartImProbestart() {
        datei(daten, "navi-probe");
        assertNull(w.vorStart("navi", B + 1000));
        assertEquals("HMI-Neustart vor dem Einschwingen", w.vorStart("navi", B + 20000));
        assertFalse(da(daten, "navi-probe-ok"));
        assertTrue(da(daten, "navi-aus-grund"));
    }

    /** 60 s nach dem Start laengst eingeschwungen, dann geht das Radio beim Anzeigen aus (oder die HMI stirbt). */
    void endeBeimAnzeigen(long start) {
        neuerBoot();
        assertNull(w.vorStart("navi", start));
        w.eingeschwungen("navi");
        assertTrue(w.zeigtBeginn("navi", start + 100000));
        assertEquals(String.valueOf(start + 100000), inhalt("navi-zeigt-busy"));
    }

    /** Frueher: nach 3 Enden beim Anzeigen dauerhaft aus. Jetzt: 50-mal in Folge mit 200 s Abstand, navi bleibt an. */
    public void testEndeBeimAnzeigenSchaltetNieAb() {
        datei(daten, "navi-an");
        long t = B + 1000000;
        for (int i = 0; i < 50; i++) {
            endeBeimAnzeigen(t);
            t += 200000;
        }
        neuerBoot();
        assertNull(w.vorStart("navi", t));
        assertTrue(da(daten, "navi-an"));
        assertFalse("Marke des letzten Starts ist weg", da(daten, "navi-zeigt-busy"));
        keineZaehler("navi");
    }

    public void testZuendungAusBeimAnzeigenZaehltNicht() {
        datei(daten, "navi-an");
        long t = B + 1000000;
        for (int i = 0; i < 6; i++) {
            endeBeimAnzeigen(t);
            t += 100000 + Waechter.FOLGE_MS + 1;
        }
        assertTrue(da(daten, "navi-an"));
        keineZaehler("navi");
    }

    public void testUeberstandenesAnzeigenRaeumtAuf() {
        datei(daten, "navi-an");
        endeBeimAnzeigen(B + 1000000);
        endeBeimAnzeigen(B + 1200000);
        assertFalse("kein Zaehler mehr", da(daten, "navi-zeigt-fehl"));
        datei("navi-zeigt-fehl", "2"); /* Rest aus dem alten Stand */
        w.zeigtUeberstanden("navi");
        assertFalse(da(daten, "navi-zeigt-fehl"));
        assertFalse(da(daten, "navi-zeigt-busy"));
    }

    /** Erster Start nach dem Update: Im Auto liegen noch Marken und Zaehler des alten Standes (auch Zaehler = 2 oder mehr). */
    public void testResteDesAltenStandes() {
        String[] m = {"titel", "anruf", "navi"};
        String[] zaehler = {"2", "3", "99"};
        for (int k = 0; k < 3; k++) {
            datei(daten, m[k] + "-an");
            datei(m[k] + "-busy", "1422774040000");
            datei(m[k] + "-fehlstarts", zaehler[k]);
            datei(m[k] + "-zeigt-busy", "1422774100000");
            datei(m[k] + "-zeigt-fehl", zaehler[k]);
        }
        for (int k = 0; k < 3; k++) {
            assertNull(m[k], w.vorStart(m[k], 1422774040000L));
            assertTrue(da(daten, m[k] + "-an"));
            assertEquals("neue Startmarke", "1422774040000", inhalt(m[k] + "-busy"));
            assertFalse(da(daten, m[k] + "-zeigt-busy"));
            keineZaehler(m[k]);
        }
    }

    /** Reste bei einem nicht eingeschalteten Modul: aufgeraeumt, kein aus-grund (frueher konnte auch das abschalten). */
    public void testResteBeiNichtEingeschaltetemModul() {
        datei("anruf-busy", "abc");
        datei("anruf-fehlstarts", "2");
        datei("anruf-zeigt-busy", "abc");
        datei("anruf-zeigt-fehl", "2");
        assertEquals("nicht eingeschaltet", w.vorStart("anruf", B + 1));
        for (int i = 0; i < MARKEN.length; i++) {
            assertFalse(MARKEN[i], da(daten, "anruf-" + MARKEN[i]));
        }
        keineZaehler("anruf");
    }

    /** Probestart ueber Resten des alten Standes: laeuft und wird nach dem Einschwingen bestaetigt. */
    public void testProbestartUeberResten() {
        datei(daten, "navi-probe");
        datei("navi-busy", "1422774040000");
        datei("navi-fehlstarts", "2");
        datei("navi-zeigt-busy", "1422774040000");
        datei("navi-zeigt-fehl", "2");
        assertNull(w.vorStart("navi", 1422774040000L));
        assertFalse(da(daten, "navi-probe"));
        w.eingeschwungen("navi");
        assertTrue(da(daten, "navi-probe-ok"));
        keineZaehler("navi");
    }

    /** Ein aus-grund (auch einer des alten Zaehlers) bleibt wirksam, bis install.sh ihn loescht; nichts wird angefasst. */
    public void testAusGrundBleibt() {
        datei("titel-aus-grund", "3 Starts in Folge nicht eingeschwungen");
        datei(daten, "titel-an");
        datei("titel-fehlstarts", "3");
        datei("titel-busy", "1422774040000");
        for (int i = 0; i < 3; i++) {
            neuerBoot();
            assertEquals("abgeschaltet: 3 Starts in Folge nicht eingeschwungen", w.vorStart("titel", B + i * 1000000L));
        }
        assertTrue(da(daten, "titel-an"));
        assertTrue(da(daten, "titel-busy"));
        assertTrue(da(daten, "titel-fehlstarts"));
        assertFalse(da(ram, "kombimod-titel-lief"));
    }

    static final class Zaehlmodul implements Lebenszyklus {
        volatile int fragen;
        volatile boolean aus;
        volatile String gestoppt;

        public void start(org.osgi.framework.BundleContext c) {
        }

        public void stop(String g) {
            gestoppt = g;
        }

        public boolean laeuft() {
            fragen++;
            return !aus;
        }
    }

    Steuerung steuerung(int platz, Lebenszyklus m) throws Exception {
        Steuerung s = new Steuerung();
        java.lang.reflect.Field f = Steuerung.class.getDeclaredField("laufend");
        f.setAccessible(true);
        ((Lebenszyklus[]) f.get(s))[platz] = m;
        f = Steuerung.class.getDeclaredField("waechter");
        f.setAccessible(true);
        f.set(s, w);
        return s;
    }

    static void ueberwachen(Steuerung s) throws Exception {
        java.lang.reflect.Method u = Steuerung.class.getDeclaredMethod("ueberwachen", new Class[0]);
        u.setAccessible(true);
        u.invoke(s, new Object[0]);
    }

    /** Das Einschwingen haengt an 30 Durchlaeufen (je 2 s), nicht an der Systemuhr. */
    public void testEinschwingenZaehltDurchlaeufe() throws Exception {
        datei(daten, "titel-probe");
        assertNull(w.vorStart("titel", B + 1000));
        Zaehlmodul m = new Zaehlmodul();
        final Steuerung s = steuerung(0, m);
        assertEquals(2000, s.schlafMs);
        s.schlafMs = 20;
        Thread t = new Thread() {
            public void run() {
                try {
                    ueberwachen(s);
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

    /** Meldet ein Modul laeuft() == false, schaltet die Steuerung es dauerhaft ab (unveraendert). */
    public void testSelbstabschaltung() throws Exception {
        datei(daten, "navi-an");
        assertNull(w.vorStart("navi", B + 1000));
        assertTrue(w.zeigtBeginn("navi", B + 2000));
        Zaehlmodul m = new Zaehlmodul();
        m.aus = true;
        Steuerung s = steuerung(2, m);
        s.schlafMs = 0;
        ueberwachen(s);
        assertEquals("selbst abgeschaltet", m.gestoppt);
        assertEquals("Modul hat sich selbst abgeschaltet", inhalt("navi-aus-grund"));
        assertFalse(da(daten, "navi-an"));
        assertFalse(da(daten, "navi-zeigt-busy"));
        neuerBoot();
        assertEquals("abgeschaltet: Modul hat sich selbst abgeschaltet", w.vorStart("navi", B + 5000000));
    }

    public void testAbschaltenRaeumtAuf() {
        datei(daten, "navi-an");
        datei(daten, "navi-probe");
        datei(daten, "navi-probe-ok");
        datei(daten, "navi-zeigt-busy");
        datei(daten, "navi-zeigt-fehl");
        assertEquals("Grund", w.abschalten("navi", "Grund"));
        String[] weg = {"an", "probe", "probe-ok", "zeigt-busy", "zeigt-fehl"};
        for (int i = 0; i < weg.length; i++) {
            assertFalse(weg[i], da(daten, "navi-" + weg[i]));
        }
        assertEquals("Grund", inhalt("navi-aus-grund"));
    }

    public void testNotschalter() {
        datei(daten, "titel-an");
        datei("titel-busy", "1422774040000");
        datei("titel-fehlstarts", "2");
        datei(sd, Waechter.NOTSCHALTER);
        assertEquals("Notschalter auf SD-Karte", w.vorStart("titel", B + 1000));
        assertTrue("Notschalter loescht nichts", da(daten, "titel-an"));
        assertTrue(da(daten, "titel-busy"));
        assertTrue(da(daten, "titel-fehlstarts"));
        assertFalse(da(ram, "kombimod-titel-lief"));
        assertTrue(new File(sd, Waechter.NOTSCHALTER).delete());
        assertNull("ohne Notschalter geht es weiter", w.vorStart("titel", B + 2000));
    }

    /** Notschalter im laufenden Betrieb: die Steuerung stoppt das Modul, schaltet es aber nicht dauerhaft ab. */
    public void testNotschalterImBetrieb() throws Exception {
        datei(daten, "titel-an");
        assertNull(w.vorStart("titel", B + 1000));
        datei(sd, Waechter.NOTSCHALTER);
        Zaehlmodul m = new Zaehlmodul();
        Steuerung s = steuerung(0, m);
        s.schlafMs = 0;
        ueberwachen(s);
        assertEquals("Notschalter auf SD-Karte", m.gestoppt);
        assertEquals(0, m.fragen);
        assertTrue(da(daten, "titel-an"));
        assertFalse(da(daten, "titel-aus-grund"));
    }

    public void testDatenordnerFehlt() {
        Waechter x = new Waechter(new File(basis, "fehlt").getPath(), ram.getPath(), new String[0]);
        assertEquals("Datenordner fehlt", x.vorStart("titel", B + 1));
    }

    /** Unlesbare Marken und Zaehler: Start, alles weg, nichts gezaehlt. */
    public void testKaputteMarken() {
        String[] muell = {"abc", "", "99999999999999999999999", "-5", "9223372036854775807"};
        datei(daten, "titel-an");
        for (int i = 0; i < muell.length; i++) {
            for (int k = 0; k < MARKEN.length; k++) {
                datei("titel-" + MARKEN[k], muell[(i + k) % muell.length]);
            }
            neuerBoot();
            assertNull("Durchgang " + i, w.vorStart("titel", B + i));
            assertEquals(String.valueOf(B + i), inhalt("titel-busy"));
            assertFalse(da(daten, "titel-zeigt-busy"));
            keineZaehler("titel");
        }
        assertEquals(-1, Waechter.zahl("-5", -1));
        assertEquals(7, Waechter.zahl(" 7 ", -1));
        assertEquals(-1, Waechter.zahl(null, -1));
    }

    /**
     * Nicht loeschbare Marken (hier: Ordner mit Inhalt). Zaehler und Anzeige-Marke stoeren den Start nicht;
     * eine nicht ersetzbare Startmarke verhindert nur diesen Start ("Startmarke nicht schreibbar", wie bisher),
     * abgeschaltet wird nie.
     */
    public void testNichtLoeschbareMarken() {
        datei(daten, "titel-an");
        datei(daten, "navi-an");
        ordner("navi-fehlstarts");
        ordner("navi-zeigt-fehl");
        ordner("navi-zeigt-busy");
        ordner("titel-busy");
        for (int i = 0; i < 10; i++) {
            neuerBoot();
            assertNull("navi, Start " + (i + 1), w.vorStart("navi", B + i * 30000L));
            assertFalse("Anzeige-Marke nicht schreibbar: Kern zeigt dann nichts", w.zeigtBeginn("navi", B + i * 30000L + 5000));
            assertEquals("Startmarke nicht schreibbar", w.vorStart("titel", B + i * 30000L));
        }
        assertTrue(da(daten, "titel-an"));
        assertTrue(da(daten, "navi-an"));
        assertFalse(da(daten, "titel-aus-grund"));
        assertFalse(da(daten, "navi-aus-grund"));
        /* Marke wieder in Ordnung: laeuft sofort wieder. */
        loeschenBaum(new File(daten, "titel-busy"));
        neuerBoot();
        assertNull(w.vorStart("titel", B + 999000));
    }

    public void testAktivatorOhneModulklassen() throws Exception {
        /* Activator mit echtem Lauf: Datenordner /extbin/... gibt es auf dem PC nicht -> nichts startet, nichts wirft. */
        new Activator().start(null);
        new Activator().stop(null);
    }
}
