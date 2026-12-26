package kombimod.navi;

/**
 * Testschau im Stand: Was zeichnet dieses Kombi? Jedes Bild traegt seine Nummer und "Element/Richtung" als Text,
 * damit sich ein Video davon auswerten laesst. Nur Elemente, die die Werksschnittstelle selbst kennt; die Richtungen
 * folgen der Paartabelle des Werks (Pfeilzeichner im Radio), dazu wenige Gegenproben (8 bis 10).
 * Richtung: 0 geradeaus, 64 links, 128 zurueck, 192 rechts, dazwischen in Schritten von 16 (22,5 Grad).
 * Spuren laufen ueber die Serienfunktion 24 (SpurKontext). Nicht dabei: alles, wofuer CarPlay keine Daten hat.
 * Zwischen zwei Spurbildern steht immer eines ohne: so schaltet das Werk jedes Mal ganz um.
 */
final class Schau {
    static final long BILD_MS = 3000;
    /** Danach folgen Nebenstrassen (Richtungen), weitere Manoever (Element, Richtung), der Wegweisertext,
     *  die Hoehe (1, 2), der Balken (Prozent) oder Spuren (Richtung, Nebenrichtung oder -1, Empfehlung). */
    private static final int N = -1;
    private static final int M = -2;
    private static final int W = -3;
    private static final int Z = -4;
    private static final int B = -5;
    private static final int S = -6;

    private static final int[][] BILDER = {
        /* 1-10 Abbiegen: Bezug, leicht, scharf, Gegenproben */
        {13, 64}, {13, 192}, {13, 0}, {13, 32}, {13, 224}, {13, 96}, {13, 160}, {13, 16}, {13, 240}, {13, 128},
        /* 11-22 Kreisverkehr, von rechts herum */
        {21, 160}, {21, 192}, {21, 208}, {21, 224}, {21, 240}, {21, 0}, {21, 16}, {21, 32}, {21, 48}, {21, 64}, {21, 96},
        {21, 128},
        /* 23-29 mit Nebenstrassen */
        {13, 64, N, 192, 0}, {13, 192, N, 64, 0}, {13, 224, N, 0}, {13, 32, N, 0}, {21, 64, N, 192, 0},
        {21, 0, N, 192, 64}, {11, 0, N, 192, 64},
        /* 30-42 Ausfahrt, Gabelung, Hauptstrasse, Nebenfahrbahn */
        {15, 224}, {15, 192}, {16, 32}, {16, 64}, {19, 64}, {19, 192}, {20, 64}, {20, 0}, {20, 192}, {14, 64}, {14, 192},
        {17, 0}, {18, 0},
        /* 43-52 Spurwechsel, Ankuendigung, Doppelabbiegung, Kreisel verlassen, Platz */
        {12, 64}, {12, 192}, {28, 64}, {28, 192}, {29, 0}, {31, 64}, {35, 64}, {35, 192}, {26, 192}, {23, 64},
        /* 53-60 Wenden, Ziel, neu berechnen */
        {25, 64}, {25, 192}, {3, 0}, {3, 64}, {3, 192}, {4, 0}, {2, 32}, {10, 0},
        /* 61-65 weitere Manoever, Wegweiser, Strasse folgen */
        {13, 192, M, 13, 64}, {13, 64, M, 21, 192}, {13, 192, M, 13, 64, 21, 0}, {13, 224, W}, {11, 0},
        /* 66 = echtes Beispiel von Apple Karten (oeffentliches Issue macheteHot/DiPlay Nr. 6); 72 = dasselbe in der anderen Schreibweise (SpurKontext.ANDERE_ART) */
        /* 66-76 Spuren, dazwischen Balken und Hoehe (Unter-/Ueberfuehrung) */
        {13, 192, S, 64, -1, 0, 0, -1, 0, 192, 0, 2}, {13, 192, B, 100}, {13, 0, S, 64, -1, 0, 0, -1, 2, 0, 192, 1},
        {13, 192, B, 50}, {15, 224, S, 0, -1, 0, 0, -1, 0, 0, -1, 0, 224, -1, 1}, {13, 192, B, 10},
        {13, 192, S, 64, -1, 16, 0, -1, 16, 192, 0, 18}, {15, 224, Z, 1}, {13, 0, S, 64, -1, 0, 64, -1, 0, 0, -1, 1, 0, -1, 1, 0, -1, 0,
        192, -1, 0}, {15, 224, Z, 2}, {13, 64, Z, 1}};

    /**
     * Danach simulierte Anfahrten mit laufender Entfernung: {Element, Richtung, Art}. Im Auto stand die Zahl beim Balken
     * zu dicht am Balken (Option 2); hier die Alternativen zum Vergleich.
     */
    private static final int ZAHL = 0;
    private static final int NUR_BALKEN = 1;
    private static final int BALKEN_UND_TEXT = 2;
    private static final int BEIDES = 3;
    private static final int ERST_ZAHL_DANN_BALKEN = 4;
    private static final int[][] ANFAHRTEN = {{13, 192, ZAHL}, {13, 64, NUR_BALKEN}, {13, 192, BALKEN_UND_TEXT},
        {21, 192, BEIDES}, {13, 64, ERST_ZAHL_DANN_BALKEN}};
    private static final String[] ART = {"Zahl", "nur Balken", "", "Balken und Zahl", "erst Zahl, dann Balken"};
    private static final int[] WEG = {1200, 1000, 800, 600, 400, 300, 250, 200, 150, 100, 50, 20};
    static final long SCHRITT_MS = 1000;
    static final long ANFAHRT_MS = SCHRITT_MS * WEG.length;

    static final int STANDBILDER = BILDER.length;
    static final int ANZAHL = STANDBILDER + ANFAHRTEN.length;
    static final long RUNDE_MS = BILD_MS * STANDBILDER + ANFAHRT_MS * ANFAHRTEN.length;
    static final String WEGWEISER = "Ausfahrt 12";
    /** Zwei volle Runden, dann von selbst Schluss. */
    static final long DAUER_MS = RUNDE_MS * 2;

    private Schau() {
    }

    /** Ganze Schau, ms seit Beginn. */
    static Anzeige lauf(long ms) {
        long t = ms % RUNDE_MS;
        if (t < BILD_MS * STANDBILDER) {
            return bild(1 + (int) (t / BILD_MS));
        }
        t -= BILD_MS * STANDBILDER;
        return anfahrt((int) (t / ANFAHRT_MS), t);
    }

    /** Ein Bild halten bzw. eine Anfahrt wiederholen. nr = 1..ANZAHL. */
    static Anzeige einzeln(int nr, long ms) {
        return nr <= STANDBILDER ? bild(nr) : anfahrt(nr - STANDBILDER - 1, ms);
    }

    private static Anzeige anfahrt(int i, long ms) {
        int[] a = ANFAHRTEN[i];
        int meter = WEG[(int) (ms % ANFAHRT_MS / SCHRITT_MS)];
        boolean nah = meter <= Anzeige.NAH_METER;
        boolean balken = nah && a[2] != ZAHL && (a[2] != ERST_ZAHL_DANN_BALKEN || meter <= 300);
        boolean zahl = !balken || a[2] == BEIDES;
        String text = "Nr " + (STANDBILDER + 1 + i) + ": " + (a[2] == BALKEN_UND_TEXT ? meter + " m Musterweg" : ART[a[2]]);
        return Anzeige.schaubild(nah ? a[0] : Anzeige.FOLGEN, nah ? a[1] : Anzeige.GERADE, zahl ? meter : -1, "", new int[0],
            "", 0, balken ? Math.min(100, meter * 100 / 300) : -1, new int[0], text);
    }

    /** nr = 1..STANDBILDER. */
    static Anzeige bild(int nr) {
        int[] b = BILDER[nr - 1];
        int art = b.length > 2 ? b[2] : 0;
        StringBuffer neben = new StringBuffer();
        for (int i = 3; art == N && i < b.length; i++) {
            neben.append((char) b[i]);
        }
        int[] danach = rest(b, art == M);
        int[] spuren = rest(b, art == S);
        return Anzeige.schaubild(b[0], b[1], 200, neben.toString(), danach, art == W ? WEGWEISER : "",
            art == Z ? b[3] : 0, art == B ? b[3] : -1, spuren,
            "Nr " + nr + ": " + b[0] + "/" + b[1] + (art == N ? " N" : art == M ? " +" + danach.length / 2
            : art == W ? " W" : art == Z ? " Z" + b[3] : art == B ? " B" + b[3] : art == S ? " S" + spuren.length / 3
            : ""));
    }

    private static int[] rest(int[] b, boolean ja) {
        int[] r = new int[ja ? b.length - 3 : 0];
        for (int i = 0; i < r.length; i++) {
            r[i] = b[i + 3];
        }
        return r;
    }
}
