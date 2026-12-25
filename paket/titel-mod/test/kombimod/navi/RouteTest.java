package kombimod.navi;

import java.io.File;
import java.io.RandomAccessFile;
import java.util.Random;

import junit.framework.TestCase;

import kombimod.titel.Text;

/** Ringleser, Dekoder, Routenzustand und Abbildung, ohne Serienklassen; mit Fuzzing. */
public class RouteTest extends TestCase {
    Rahmen r;
    Ringleser leser;
    Route route;
    long t;

    protected void setUp() throws Exception {
        r = new Rahmen();
        leser = new Ringleser(r.datei.getPath());
        route = new Route();
        t = 0;
        assertTrue(lesen());
    }

    protected void tearDown() throws Exception {
        r.weg();
    }

    boolean lesen() {
        t += 250;
        return leser.lesen(route, t);
    }

    Anzeige zeige() {
        return Anzeige.von(route.stand(t));
    }

    void route1() throws Exception {
        r.senden(Route.MANOEVER, Rahmen.manoever(1, 1, "Hauptstraße"));
        r.senden(Route.MANOEVER, Rahmen.manoever(2, 2, "Ringweg"));
        r.senden(Route.STATUS, Rahmen.status(1, 1, 300, 12345, 754));
        assertTrue(lesen());
    }

    public void testNormaleRoute() throws Exception {
        assertNull(zeige());
        route1();
        Anzeige a = zeige();
        assertEquals(Anzeige.ABBIEGEN, a.element);
        assertEquals(64, a.richtung);
        assertEquals(300, a.meter);
        assertEquals("Hauptstraße", a.text);
        assertEquals(12300, a.zielMeter);
        assertEquals(12, a.restMinuten);
        /* Nur die Entfernung aendert sich. */
        r.senden(Route.STATUS, Rahmen.meter(120));
        lesen();
        assertEquals(120, zeige().meter);
        assertEquals(64, zeige().richtung);
        /* Schrittwechsel: alte Entfernung darf nicht uebernommen werden. */
        r.senden(Route.STATUS, Rahmen.zusammen(new byte[][] {Rahmen.zahl(0, 2, 30), Rahmen.zahl(13, 2, 2)}));
        lesen();
        assertEquals(-1, zeige().meter);
        assertEquals(192, zeige().richtung);
        assertEquals("Ringweg", zeige().text);
        /* Weit weg: Strasse folgen. */
        r.senden(Route.STATUS, Rahmen.meter(5230));
        lesen();
        assertEquals(Anzeige.FOLGEN, zeige().element);
        assertEquals(0, zeige().richtung);
        assertEquals(5200, zeige().meter);
        /* Ende der Fuehrung. */
        r.senden(Route.STATUS, Rahmen.zahl(1, 1, 0));
        lesen();
        assertNull(zeige());
    }

    public void testUnbekannterSchrittZeigtKeinenPfeil() throws Exception {
        r.senden(Route.STATUS, Rahmen.status(1, 9, 100, 1000, 60));
        lesen();
        assertEquals(Anzeige.KEINE_INFO, zeige().element);
        r.senden(Route.MANOEVER, Rahmen.manoever(9, 2, "Spät"));
        lesen();
        assertEquals(192, zeige().richtung);
    }

    public void testAnkunftFuenfSekunden() throws Exception {
        route1();
        r.senden(Route.STATUS, Rahmen.zahl(1, 1, 2));
        lesen();
        assertEquals(Anzeige.ZIEL, zeige().element);
        assertEquals(-1, zeige().meter);
        for (int i = 0; i < 21; i++) {
            r.herz++;
            r.senden(Route.STATUS, Rahmen.zahl(1, 1, 2));
            lesen();
        }
        assertNull("Wiederholung startet die 5 s nicht neu", zeige());
        route1();
        assertNotNull("neue Route nach der Ankunft", zeige());
    }

    public void testNeuberechnungNimmtZurueck() throws Exception {
        route1();
        r.senden(Route.STATUS, Rahmen.zahl(1, 1, 5));
        lesen();
        assertNull(zeige());
        assertEquals("alte Schritte weg", 0, route.anzahlFuerTest());
    }

    public void testZustandSechsNurMitGerichtetemSchritt() throws Exception {
        r.senden(Route.MANOEVER, Rahmen.manoeverWinkel(1, 1, 0)); /* ohne Komponente */
        r.senden(Route.STATUS, Rahmen.status(6, 1, 200, 1000, 60));
        lesen();
        assertEquals("kein geratener Pfeil, aber sichtbar", Anzeige.FOLGEN, zeige().element);
        assertEquals(0, zeige().richtung);
        assertEquals(-1, zeige().meter);
        assertEquals("", zeige().text);
        r.senden(Route.MANOEVER, Rahmen.manoever(1, 1, "A"));
        lesen();
        assertEquals(64, zeige().richtung);
    }

    /** Auto steht neben der Strasse: Apple meldet Zustand 6 (oder 1) ohne brauchbaren Schritt. */
    public void testOhneSchrittStrasseFolgen() throws Exception {
        for (int z = 1; z <= 6; z += 5) {
            r.senden(Route.STATUS, Rahmen.zusammen(new byte[][] {Rahmen.zahl(0, 2, 30), Rahmen.zahl(1, 1, z),
                Rahmen.zahl(6, 8, 900), Rahmen.zahl(7, 4, 12000)}));
            lesen();
            assertEquals("Zustand " + z, Anzeige.FOLGEN, zeige().element);
            assertEquals(-1, zeige().meter);
            assertEquals(12000, zeige().zielMeter);
            r.senden(Route.STATUS, Rahmen.zahl(1, 1, 0));
            lesen();
            assertNull(zeige());
        }
        /* Zustand 3, 4, 5: weiter nichts. */
        for (int z = 3; z <= 5; z++) {
            r.senden(Route.STATUS, Rahmen.status(z, 1, 200, 1000, 60));
            lesen();
            assertNull("Zustand " + z, zeige());
        }
    }

    public void testStartmarkeZeigtErstesManoever() throws Exception {
        r.senden(Route.MANOEVER, Rahmen.manoever(0, 11, "Start"));
        r.senden(Route.MANOEVER, Rahmen.manoever(1, 2, "Erste"));
        r.senden(Route.STATUS, Rahmen.zusammen(new byte[][] {Rahmen.zahl(1, 1, 1), Rahmen.zahl(10, 4, 10),
            Rahmen.tlv(13, new byte[] {0, 0, 0, 1})}));
        lesen();
        assertEquals("Erste", zeige().text);
        assertEquals(500, zeige().meter);
    }

    public void testVerfallNachStille() throws Exception {
        route1();
        for (int i = 0; i < 479; i++) {
            r.lebt();
            assertTrue(lesen());
        }
        assertNotNull(zeige());
        r.lebt();
        lesen();
        assertNull("nach 120 s ohne Status", zeige());
    }

    public void testNachStilleReichtFolgemeldung() throws Exception {
        route1();
        for (int i = 0; i < 490; i++) {
            r.lebt();
            lesen();
        }
        assertNull(zeige());
        r.senden(Route.STATUS, Rahmen.meter(90));
        lesen();
        assertEquals("Zwischenspeicher blieb", 64, zeige().richtung);
        assertEquals(90, zeige().meter);
        assertEquals("Hauptstraße", zeige().text);
    }

    public void testStilleOhneFuehrungLoescht() throws Exception {
        r.senden(Route.MANOEVER, Rahmen.manoever(1, 1, "Alt"));
        lesen();
        for (int i = 0; i < 490; i++) {
            r.lebt();
            lesen();
        }
        r.senden(Route.MANOEVER, Rahmen.manoever(2, 2, "Neu"));
        lesen();
        assertEquals(1, route.anzahlFuerTest());
    }

    /** Neuer Schritt ohne eigene Entfernung: 5 s lang zaehlt die Anfangsentfernung fuer die Schwelle. */
    public void testSchwelleNachSchrittwechsel() throws Exception {
        r.senden(Route.MANOEVER, Rahmen.manoever(1, 1, "Nah", 100));
        r.senden(Route.MANOEVER, Rahmen.manoever(2, 2, "Fern", 5000));
        r.senden(Route.STATUS, Rahmen.zusammen(new byte[][] {Rahmen.zahl(1, 1, 1), Rahmen.zahl(13, 2, 1)}));
        lesen();
        assertEquals("100 m", 64, zeige().richtung);
        assertEquals("Zahl bleibt unbekannt", -1, zeige().meter);
        r.senden(Route.STATUS, Rahmen.zahl(13, 2, 2));
        lesen();
        assertEquals("5000 m", Anzeige.FOLGEN, zeige().element);
        assertEquals(-1, zeige().meter);
        assertEquals("Fern", zeige().text);
        for (int i = 0; i < 18; i++) {
            r.lebt();
            lesen();
        }
        assertEquals("4,5 s", Anzeige.FOLGEN, zeige().element);
        for (int i = 0; i < 3; i++) {
            r.lebt();
            lesen();
        }
        assertEquals("nach 5 s wie bisher: Pfeil", 192, zeige().richtung);
        /* Bekannte Entfernung gewinnt, auch wenn sie fuer die Zahl zu alt ist. */
        r.senden(Route.STATUS, Rahmen.meter(3000));
        lesen();
        assertEquals(3000, zeige().meter);
        for (int i = 0; i < 500; i++) {
            r.herz++;
            r.senden(Route.STATUS, Rahmen.zahl(7, 4, 9000));
            lesen();
        }
        assertEquals(-1, zeige().meter);
        assertEquals(Anzeige.FOLGEN, zeige().element);
    }

    public void testSchwelleTausendMeter() throws Exception {
        route1();
        r.senden(Route.STATUS, Rahmen.meter(1001));
        lesen();
        assertEquals(Anzeige.FOLGEN, zeige().element);
        r.senden(Route.STATUS, Rahmen.meter(1000));
        lesen();
        assertEquals(64, zeige().richtung);
    }

    public void testHerzschlagSteht() throws Exception {
        route1();
        boolean ok = true;
        int n = 0;
        while (ok && n < 100) {
            ok = lesen();
            n++;
        }
        assertFalse(ok);
        assertTrue("nach gut 5 s, war " + n * 250, n * 250 >= 5000 && n * 250 <= 5750);
        assertNull(zeige());
        /* Treiber lebt wieder: Vorrat allein wird nicht gezeigt, erst ein frischer Status. */
        r.lebt();
        assertTrue(lesen());
        assertNull(zeige());
        r.senden(Route.STATUS, Rahmen.meter(90));
        lesen();
        assertEquals(64, zeige().richtung);
        assertEquals(90, zeige().meter);
    }

    public void testSpaeterStartZeigtNurFrisches() throws Exception {
        route1();
        Ringleser l2 = new Ringleser(r.datei.getPath());
        Route r2 = new Route();
        assertTrue(l2.lesen(r2, 0));
        assertNull(Anzeige.von(r2.stand(0)));
        r.senden(Route.STATUS, Rahmen.meter(80));
        assertTrue(l2.lesen(r2, 250));
        assertEquals("Hauptstraße", Anzeige.von(r2.stand(250)).text);
    }

    public void testGenerationswechsel() throws Exception {
        route1();
        r.gen = 2;
        r.kopf();
        assertTrue(lesen());
        assertNull(zeige());
        assertEquals(0, route.anzahlFuerTest());
        /* Nachricht der alten Generation wird uebergangen. */
        r.gen = 1;
        byte[] alt = r.slot(r.seq + 1, Route.STATUS, Rahmen.status(1, 1, 5, 5, 5));
        r.gen = 2;
        r.seq++;
        r.schreiben(r.slotAb(r.seq), alt);
        r.kopf();
        lesen();
        assertNull(zeige());
        route1();
        assertNotNull(zeige());
    }

    public void testTreiberNeustart() throws Exception {
        route1();
        r.pid = 78;
        r.neu();
        assertTrue(lesen());
        assertNull(zeige());
        route1();
        assertNotNull("lief ab Folgenummer 1 weiter", zeige());
    }

    public void testLuecke() throws Exception {
        route1();
        for (int i = 0; i < r.slots + 12; i++) {
            r.senden(Route.STATUS, Rahmen.meter(300 - i));
        }
        lesen();
        assertNull("Index nach Luecke unbekannt, kein Pfeil", zeige());
        r.senden(Route.STATUS, Rahmen.status(1, 2, 100, 900, 60));
        lesen();
        assertEquals("Zwischenspeicher bleibt", "Ringweg", zeige().text);
    }

    public void testVomTreiberVerworfen() throws Exception {
        route1();
        r.verworfen = 1;
        r.lebt();
        lesen();
        assertNull(zeige());
        r.senden(Route.STATUS, Rahmen.meter(200));
        lesen();
        assertNull("Schritt koennte gewechselt haben", zeige());
        r.senden(Route.STATUS, Rahmen.status(1, 2, 100, 900, 60));
        lesen();
        assertEquals("Ringweg", zeige().text);
    }

    public void testKaputterSlotWirdUebersprungen() throws Exception {
        route1();
        r.seq++;
        byte[] b = r.slot(r.seq, Route.STATUS, Rahmen.meter(50));
        b[20] ^= 1;
        r.schreiben(r.slotAb(r.seq), b);
        r.kopf();
        lesen();
        assertEquals("erst abwarten", 300, zeige().meter);
        lesen();
        lesen();
        assertNull("verloren: nichts Altes zeigen", zeige());
        r.senden(Route.STATUS, Rahmen.status(1, 2, 100, 900, 60));
        lesen();
        assertEquals(192, zeige().richtung);
    }

    public void testKopfUngueltig() throws Exception {
        for (int i = 0; i < 4; i++) {
            route1();
            assertNotNull(zeige());
            byte[] k = r.kopfBytes();
            if (i == 0) {
                k[0] = 'X';
            } else if (i == 1) {
                k[23] = 47;
            } else if (i == 2) {
                k[19] = 7;
            }
            if (i == 3) {
                assertTrue(r.weg());
            } else {
                r.schreiben(0, k);
            }
            assertFalse(lesen());
            assertNull(zeige());
            r.neu();
            r.pid++;
            r.kopf();
            assertTrue(lesen());
        }
    }

    public void testLaengenfehler() throws Exception {
        byte[][] boese = {
            {0}, {0, 3, 0, 1}, {0, 4, 0}, {0, 9, 0, 1, 1}, {(byte) 0xFF, (byte) 0xFF, 0, 1, 1},
            {0, 0, 0, 0}, {0, 4, 0, 1}, {0, 6, 0, 1, 1, 1}, {0, 5, 0, 13, 1},
            {0, 5, 0, 1, 1, 0, 5, 0, 1, 1}, {0, 5, 0, 1, 9}
        };
        for (int i = 0; i < boese.length; i++) {
            route1();
            assertNotNull(zeige());
            r.herz++;
            r.senden(Route.STATUS, boese[i]);
            lesen();
            assertNull("Fall " + i, zeige());
        }
        assertEquals(boese.length, route.unstimmig);
    }

    public void testZahlen() throws Exception {
        r.senden(Route.STATUS, Rahmen.status(1, 1, 0xFFFFFFFFL, 0xFFFFFFFFL, -1));
        lesen();
        assertEquals(-1, zeige().meter);
        assertEquals(-1, zeige().zielMeter);
        assertEquals(-1, zeige().restMinuten);
        r.senden(Route.STATUS, Rahmen.status(1, 1, 0xFFFFFFFEL, 0x80000000L, Long.MIN_VALUE));
        lesen();
        Anzeige a = zeige();
        assertTrue(a.meter > 0 && a.zielMeter > 0);
        assertEquals(-1, a.restMinuten);
    }

    public void testTexte() throws Exception {
        r.senden(Route.MANOEVER, Rahmen.manoever(1, 1, "\uD83D\uDE97 Hauptstraße \u2764\uFE0F Süd"));
        r.senden(Route.STATUS, Rahmen.status(1, 1, 100, 1000, 60));
        lesen();
        assertEquals("Hauptstraße Süd", zeige().text);
        /* Strassenname nur aus Emojis: Text leer, Pfeil bleibt. */
        r.senden(Route.MANOEVER, Rahmen.zusammen(new byte[][] {Rahmen.zahl(1, 2, 1), Rahmen.zahl(0, 2, 30),
            Rahmen.text(4, "\uD83D\uDE97\uD83D\uDE97")}));
        lesen();
        assertEquals("", zeige().text);
        assertEquals(64, zeige().richtung);
        /* Ungueltiges UTF-8 -> leer; dann gilt die Anweisung. */
        r.senden(Route.MANOEVER, Rahmen.zusammen(new byte[][] {Rahmen.zahl(1, 2, 1), Rahmen.zahl(0, 2, 30),
            Rahmen.tlv(4, new byte[] {'A', (byte) 0xC3, 0})}));
        lesen();
        assertEquals("Anweisung 1", zeige().text);
        StringBuffer b = new StringBuffer();
        for (int i = 0; i < 400; i++) {
            b.append('ß');
        }
        r.senden(Route.MANOEVER, Rahmen.manoever(1, 1, b.toString()));
        lesen();
        assertEquals(74, Text.utf8Laenge(zeige().text));
    }

    public void testVieleSchritte() throws Exception {
        r.senden(Route.STATUS, Rahmen.status(1, 5, 100, 1000, 60));
        for (int i = 0; i < 200; i++) {
            r.herz++;
            r.senden(Route.MANOEVER, Rahmen.manoever(i, 1, "S" + i));
            lesen();
        }
        assertEquals(Route.SCHRITTE, route.anzahlFuerTest());
        assertEquals("aktueller Schritt bleibt", "S5", zeige().text);
    }

    /** Wenden geht nach der Verkehrsseite, nie nach dem Vorzeichen des Winkels (Aufgabe 25.12.2026). */
    public void testWendenNachVerkehrsseite() throws Exception {
        int[] typen = {4, 18, 19, 26};
        int[] w = {Route.KEIN_WINKEL, -180, -170, -90, 0, 90, 170, 180};
        for (int i = 0; i < typen.length; i++) {
            for (int j = 0; j < w.length; j++) {
                {
                    int[] m = Anzeige.manoever(typen[i], w[j], false);
                    assertEquals("Typ " + typen[i] + " Winkel " + w[j], "25/64", m[0] + "/" + m[1]);
                    m = Anzeige.manoever(typen[i], w[j], true);
                    assertEquals("Linksverkehr", "25/192", m[0] + "/" + m[1]);
                }
            }
        }
        /* Ganze Nachrichten wie vom iPhone: Rechtsverkehr (Feld 8 = 0) und Feld 8 fehlt, Winkel 180 und -180. */
        for (int k = 0; k < 4; k++) {
            byte[] winkel = Rahmen.zahl(11, 2, k % 2 == 0 ? 180 : -180);
            byte[] kopf = Rahmen.zusammen(new byte[][] {Rahmen.zahl(0, 2, 16), Rahmen.zahl(1, 2, k), Rahmen.zahl(3, 1, 4),
                Rahmen.text(4, "B999"), Rahmen.zahl(5, 4, 400), winkel});
            r.senden(Route.MANOEVER, k < 2 ? Rahmen.zusammen(new byte[][] {kopf, Rahmen.zahl(8, 1, 0)}) : kopf);
            r.senden(Route.STATUS, Rahmen.status(k == 1 ? 6 : 1, k, 120, 1000, 60));
            lesen();
            assertEquals("25/64", zeige().element + "/" + zeige().richtung);
            assertEquals(120, zeige().meter);
        }
    }

    private void status(int meter, long abstand) throws Exception {
        r.zeit += abstand;
        r.herz++;
        r.senden(Route.STATUS, Rahmen.status(1, 1, meter, 5000, 300));
        t += Math.max(0, Math.min(abstand - 250, 4000));
        lesen();
    }

    public void testRueckstauZeigtKeinenStehendenPfeil() throws Exception {
        route.quelle = leser;
        r.zeit = 0xFFFFFFFFL - 5000; /* Uhr laeuft mittendrin ueber */
        r.senden(Route.MANOEVER, Rahmen.manoever(1, 1, "Ringweg"));
        r.senden(Route.STATUS, Rahmen.status(1, 1, 300, 5000, 300));
        lesen();
        /* Abstaende wie im Auto gemessen. */
        long[] auto = {2008, 2009, 2010, 2009, 4012, 2018, 6027, 2009, 8036, 10045, 2009};
        for (int i = 0; i < auto.length; i++) {
            status(300, auto[i]);
            r.zeit &= 0xFFFFFFFFL;
            assertEquals("Abstand " + i, i >= 2, route.stau());
            assertEquals(i >= 2 ? Anzeige.FOLGEN : Anzeige.ABBIEGEN, zeige().element);
            assertEquals(i >= 2 ? -1 : 300, zeige().meter);
            assertEquals(i >= 2 ? "" : "Ringweg", zeige().text);
        }
        /* Der erste normale Abstand hebt es auf. */
        status(140, 300);
        assertFalse(route.stau());
        assertEquals(Anzeige.ABBIEGEN, zeige().element);
        assertEquals(140, zeige().meter);
        /* Auf dem Weg zur Route (6) genauso, Ankunft bleibt Ankunft. */
        for (int i = 0; i < 3; i++) {
            r.zeit += 2009;
            r.herz++;
            r.senden(Route.STATUS, Rahmen.status(6, 1, 90, 5000, 300));
            lesen();
        }
        assertEquals(Anzeige.FOLGEN, zeige().element);
        r.zeit += 2009;
        r.senden(Route.STATUS, Rahmen.zahl(1, 1, 2));
        lesen();
        assertEquals(Anzeige.ZIEL, zeige().element);
    }

    public void testProtokollZeigtStauUndTreiber() throws Exception {
        File ordner = File.createTempFile("bericht", "");
        assertTrue(ordner.delete() && ordner.mkdir());
        String ram = ordner.getPath() + "/";
        Bericht b = new Bericht(ram);
        route.quelle = leser;
        route.bericht = b;
        leser.bericht = b;
        r.zeit = 1000;
        r.senden(Route.MANOEVER, Rahmen.manoever(1, 1, "Geheimweg"));
        r.senden(Route.STATUS, Rahmen.status(1, 1, 80, 5000, 300));
        lesen();
        for (int i = 0; i < 5; i++) {
            status(80, 2009);
        }
        b.schreiben(t, 0);
        String stand = inhalt(ram + "kombimod-navi.stand");
        assertTrue(stand, stand.indexOf("Rueckstau: 1-mal, gerade JA. Treiber: nachgeholt 0,") >= 0);
        r.zaehler = new long[] {7, 3, 0};
        status(60, 300);
        b.schreiben(t += 5000, 0);
        stand = inhalt(ram + "kombimod-navi.stand");
        assertTrue(stand, stand.indexOf("Rueckstau: 1-mal. Treiber: nachgeholt 7, hoechstens 3 je Weckruf, Grenze 0-mal, verworfen 0") >= 0);
        String log = inhalt(ram + "kombimod-navi.log");
        assertTrue(log, log.indexOf("STAU: ") >= 0 && log.indexOf("Stau vorbei") > log.indexOf("STAU: ")
            && log.indexOf("Treiber holt liegengebliebene Pakete nach") >= 0 && log.indexOf(" Verkehr rechts") >= 0);
        assertTrue("keine Strassennamen", log.indexOf("Geheimweg") < 0 && stand.indexOf("Geheimweg") < 0);
        File[] f = ordner.listFiles();
        for (int i = 0; i < f.length; i++) {
            assertTrue(f[i].delete());
        }
        assertTrue(ordner.delete());
    }

    private static String inhalt(String pfad) throws Exception {
        RandomAccessFile f = new RandomAccessFile(pfad, "r");
        byte[] b = new byte[(int) f.length()];
        f.readFully(b);
        f.close();
        return new String(b, "UTF-8");
    }

    public void testKeinFalscherStau() throws Exception {
        route.quelle = leser;
        r.zeit = 1000;
        r.senden(Route.MANOEVER, Rahmen.manoever(1, 1, "Ringweg"));
        r.senden(Route.STATUS, Rahmen.status(1, 1, 80, 5000, 300));
        lesen();
        Random z = new Random(4);
        long[] takte = {100, 300, 1000, 2000, 6000, 0, 45000};
        for (int k = 0; k < takte.length; k++) {
            for (int i = 0; i < 60; i++) {
                /* Ampel: gleiche Entfernung, regelmaessiger Takt mit etwas Streuung; 0 = unregelmaessig. */
                status(80, takte[k] == 0 ? 500 + z.nextInt(7500) : takte[k] + z.nextInt(7) - 3);
                assertFalse("Takt " + takte[k] + " Nr " + i, route.stau());
                assertEquals(Anzeige.ABBIEGEN, zeige().element);
                assertEquals(80, zeige().meter);
            }
        }
        /* Ein einzelner oder doppelter 2-s-Abstand reicht nicht. */
        status(80, 2009);
        status(80, 2009);
        status(80, 700);
        status(80, 2009);
        assertFalse(route.stau());
    }

    public void testAlterUndNeuerRing() throws Exception {
        int[] n = {48, 128};
        for (int k = 0; k < 2; k++) {
            r.slots = n[k];
            r.pid++;
            r.neu();
            lesen();
            /* Mehr als ein Ring voll, in Schueben: der ganze Schub kommt an. */
            for (int s = 0; s < 5; s++) {
                for (int i = 0; i < n[k] - 2; i++) {
                    r.senden(Route.MANOEVER, Rahmen.manoever(i % 27, 1, "S" + i));
                }
                r.senden(Route.STATUS, Rahmen.status(1, 5, 100 + s * 10, 1000, 60));
                lesen();
                assertEquals(n[k] + " Schub " + s, 100 + s * 10, zeige().meter);
            }
        }
        r.slots = 64; /* unbekannte Groesse */
        r.kopf();
        assertFalse(lesen());
        assertNull(zeige());
        r.slots = 128; /* Kopf verspricht mehr, als da ist */
        r.griff().setLength(4096 + 100 * 2048);
        r.kopf();
        assertFalse(lesen());
    }

    public void testAlleTypenNurSichereRichtungen() {
        int[] w = {Route.KEIN_WINKEL, -180, -135, -90, -45, -10, 0, 10, 45, 90, 135, 180};
        for (int typ = -1; typ < 256; typ++) {
            for (int i = 0; i < w.length; i++) {
                for (int lv = 0; lv < 2; lv++) {
                    int[] m = Anzeige.manoever(typ, w[i], lv == 1);
                    assertTrue(m[1] == 0 || m[1] == 64 || m[1] == 192);
                    assertTrue(m[0] >= 1 && m[0] <= 27);
                    if (typ < 0 || typ > 53) {
                        assertEquals(1, m[0]);
                    }
                    if (m[0] == Anzeige.WENDEN) {
                        assertTrue(m[1] != 0);
                    }
                }
            }
        }
    }

    private static void ist(int element, int richtung, int typ, int winkel) {
        int[] m = Anzeige.manoever(typ, winkel, false);
        assertEquals("Typ " + typ + " Winkel " + winkel, element + "/" + richtung, m[0] + "/" + m[1]);
    }

    public void testTabelle() {
        int k = Route.KEIN_WINKEL;
        ist(13, 64, 1, k);
        ist(13, 192, 2, k);
        ist(13, 0, 3, k);
        ist(25, 64, 4, k);
        ist(25, 64, 4, 170);
        ist(13, 64, 13, k);
        ist(13, 192, 14, k);
        ist(13, 192, 23, k);
        ist(13, 64, 47, k);
        ist(13, 192, 21, 10);
        ist(3, 0, 12, k);
        ist(3, 64, 24, k);
        ist(21, 192, 28, k);
        ist(21, 0, 29, k);
        ist(21, 64, 30, k);
        ist(21, 192, 28, 90);
        ist(21, 192, 28, 45);
        ist(21, 0, 29, 5);
        ist(21, 64, 30, -100);
        ist(25, 64, 31, 180);
        ist(25, 64, 31, k);
        ist(25, 64, 31, 0);
        ist(25, 64, 46, k);
        ist(13, 192, 6, -90);
        ist(13, 192, 6, 90);
        ist(13, 192, 6, 180);
        ist(13, 192, 6, 0);
        ist(13, 192, 6, k);
        ist(13, 0, 3, 0);
        ist(13, 0, 3, -90);
        ist(13, 64, 1, 90);
        assertEquals(22, Anzeige.manoever(28, -90, true)[0]);
        assertEquals(192, Anzeige.manoever(31, k, true)[1]);
        ist(25, 64, 19, k);
        ist(26, 192, 7, k);
        ist(12, 64, 52, k);
        assertEquals(22, Anzeige.manoever(28, k, true)[0]);
        assertEquals(64, Anzeige.manoever(28, k, true)[1]);
    }

    private void pruefe(Anzeige a) {
        if (a != null) {
            assertTrue(a.richtung == 0 || a.richtung == 64 || a.richtung == 192);
            assertTrue(a.meter >= -1 && a.zielMeter >= -1 && a.restMinuten >= -1 && a.restMinuten < 256 * 60);
            assertTrue(Text.utf8Laenge(a.text) <= Anzeige.TEXT_BYTES);
        }
    }

    /** Dekoder: rein zufaellige und mutierte gueltige Nachrichten. */
    public void testFuzzDekoder() throws Exception {
        Random z = new Random(4711);
        byte[][] vorlage = {Rahmen.status(1, 1, 300, 12345, 754), Rahmen.manoever(1, 28, "Straße"),
            Rahmen.status(6, 2, 30, 1, 1), Rahmen.manoeverWinkel(2, 30, -90), Rahmen.meter(5)};
        int gezeigt = 0;
        long uhr = 0;
        for (int n = 0; n < 60000; n++) {
            byte[] b;
            int id = z.nextBoolean() ? Route.STATUS : Route.MANOEVER;
            if (n % 3 == 0) {
                b = new byte[z.nextInt(n % 50 == 0 ? 2017 : 80)];
                z.nextBytes(b);
            } else {
                int v = z.nextInt(vorlage.length);
                b = (byte[]) vorlage[v].clone();
                id = v == 0 || v == 2 || v == 4 ? Route.STATUS : Route.MANOEVER;
                for (int k = z.nextInt(4); k > 0; k--) {
                    b[z.nextInt(b.length)] = (byte) z.nextInt(256);
                }
                if (z.nextInt(8) == 0) {
                    byte[] c = new byte[z.nextInt(b.length + 1)];
                    System.arraycopy(b, 0, c, 0, c.length);
                    b = c;
                }
            }
            uhr += z.nextInt(500);
            /* Absichtlich ohne try: jede Ausnahme laesst den Test scheitern. */
            route.nachricht(id, b, 0, b.length, uhr);
            Anzeige a = Anzeige.von(route.stand(uhr));
            pruefe(a);
            if (a != null) {
                gezeigt++;
            }
        }
        assertTrue("Fuzz erreicht auch die Anzeige: " + gezeigt, gezeigt > 5000);
        route.nachricht(Route.STATUS, null, 0, 5, uhr);
        route.nachricht(Route.STATUS, new byte[3], 2, 9, uhr);
        route.nachricht(Route.STATUS, new byte[3], -1, 2, uhr);
        route.nachricht(Route.STATUS, new byte[3], Integer.MAX_VALUE, Integer.MAX_VALUE, uhr);
    }

    /** Ringleser: zufaellige/mutierte Dateien, mit gueltiger CRC auch bis in den Dekoder. */
    public void testFuzzRing() throws Exception {
        Random z = new Random(815);
        leser = new Ringleser(r.datei.getPath()) {
            RandomAccessFile oeffnen(File d) {
                return r.griff();
            }

            void schliessen(RandomAccessFile f) {
            }
        };
        int gut = 0;
        for (int n = 0; n < 25000; n++) {
            int art = z.nextInt(10);
            if (art < 4) {
                byte[] b = art < 2 ? Rahmen.status(1, z.nextInt(4), z.nextInt(900), 1000, 60)
                    : Rahmen.manoever(z.nextInt(4), z.nextInt(60), "X");
                if (z.nextInt(3) == 0) {
                    b[z.nextInt(b.length)] = (byte) z.nextInt(256);
                }
                r.herz++;
                r.senden(art < 2 ? Route.STATUS : Route.MANOEVER, b);
            } else if (art < 6) {
                byte[] b = new byte[1 + z.nextInt(64)];
                z.nextBytes(b);
                r.schreiben(z.nextInt(4096 + r.slots * 2048 - 64), b);
            } else if (art < 7) {
                byte[] k = r.kopfBytes();
                k[z.nextInt(36)] = (byte) z.nextInt(256);
                r.schreiben(0, k);
            } else if (art < 8) {
                byte[] s = r.slot(r.seq + 1, Route.STATUS, new byte[z.nextInt(2017)]);
                Rahmen.u16(s, 14, z.nextInt(65536));
                r.schreiben(r.slotAb(r.seq + 1), s);
                r.seq += z.nextInt(100);
                r.kopf();
            } else if (art < 9) {
                r.gen += z.nextInt(3) - 1;
                r.kopf();
            } else if (n % 40 == 0) {
                r.neu();
            } else if (n % 41 == 0) {
                r.schreiben(0, new byte[64]);
            }
            if (leser.lesen(route, t += z.nextInt(400))) {
                gut++;
            }
            pruefe(zeige());
        }
        assertTrue("gueltige Lesungen: " + gut, gut > 5000);
    }
}
