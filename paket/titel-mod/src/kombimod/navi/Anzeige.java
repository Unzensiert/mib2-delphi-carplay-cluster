package kombimod.navi;

import java.util.Arrays;

import kombimod.titel.Text;

/**
 * Unveraenderliche Kombi-Werte (BAP NavSD), aus dem Routenstand abgebildet.
 *
 * Manoevertabelle: mst2-cluster-nav, Maneuvers.java (Copyright (c) 2026 Anton Perk,
 * CC BY-NC-SA 4.0). Naeherungsregel (weit weg: "Strasse folgen"): AAtoKombi (MrGame11,
 * CC BY-NC 4.0), hier mit 1000 m statt 400 m/30 s (bei 130 km/h rund 28 s). Nur nicht-kommerziell.
 *
 * Mono-Kombi: Belegt dargestellt werden nur die Richtungen 0, 64 (links) und 192 (rechts), 128 nicht.
 * Deshalb wird jede Richtung auf diese drei gerundet; "zurueck" wird zum Wende-Symbol.
 */
final class Anzeige {
    static final int NAH_METER = 1000;
    /** TurnToInfo_Status: BAPString(76), das Werk kuerzt auf 75 Byte. */
    static final int TEXT_BYTES = 75;

    static final int KEINE_INFO = 1;
    static final int ZIEL = 3;
    static final int FOLGEN = 11;
    static final int SPURWECHSEL = 12;
    static final int GABEL = 19;
    /** Ab hier zeigt Option 7 den Balken statt der Zahl; 100 % = diese Strecke. */
    static final int BALKEN_METER = 300;
    static final int ABBIEGEN = 13;
    static final int KREISEL_RECHTSVERKEHR = 21;
    static final int KREISEL_LINKSVERKEHR = 22;
    static final int WENDEN = 25;
    static final int KREISEL_AUS_RECHTSVERKEHR = 26;
    static final int KREISEL_AUS_LINKSVERKEHR = 27;

    static final int GERADE = 0;
    static final int LINKS = 64;
    static final int ZURUECK = 128;
    static final int RECHTS = 192;

    /** {Element, Richtung, Meter}, Texte dazu; fuer den Test im Stand ohne iPhone. */
    private static final int[][] TEST = {{ABBIEGEN, RECHTS, 300}, {ABBIEGEN, LINKS, 200}, {FOLGEN, GERADE, 1500},
        {KREISEL_RECHTSVERKEHR, LINKS, 150}, {WENDEN, LINKS, 100}, {ZIEL, GERADE, -1}};
    private static final String[] TEST_TEXT = {"TEST rechts", "TEST links", "TEST geradeaus", "TEST Kreisel",
        "TEST wenden", "TEST Ziel"};
    static final int TESTBILDER = 6;

    final int element;
    final int richtung;
    /** Meter bis zum Manoever (auf 10 m, ab 1 km auf 100 m gerundet), -1 = unbekannt. */
    final int meter;
    final int zielMeter;
    final int restMinuten;
    final String text;
    /** Nur Testschau: Nebenstrassen (ein Zeichen je Richtung, hoechstens 17), bis zu zwei weitere Manoever, Wegweiser. */
    final String neben;
    final int[] danach;
    final String schild;
    /** Nur Testschau: Hoehe (0 normal), Balken in Prozent (-1 = nach Option), Spuren wie in SpurKontext. */
    final int hoehe;
    final int balken;
    final int[] spuren;

    private Anzeige(int element, int richtung, int meter, int zielMeter, int restMinuten, String text) {
        this(element, richtung, meter, zielMeter, restMinuten, text, "", new int[0], "", 0, -1, new int[0]);
    }

    private Anzeige(int element, int richtung, int meter, int zielMeter, int restMinuten, String text, String neben,
        int[] danach, String schild, int hoehe, int balken, int[] spuren) {
        this.hoehe = hoehe;
        this.balken = balken;
        this.spuren = spuren;
        this.neben = neben;
        this.danach = danach;
        this.schild = schild;
        this.element = element;
        this.richtung = richtung;
        this.meter = meter;
        this.zielMeter = zielMeter;
        this.restMinuten = restMinuten;
        this.text = text;
    }

    static Anzeige testbild(int nr) {
        int[] t = TEST[nr];
        return new Anzeige(t[0], t[1], t[2], 5000, 7, TEST_TEXT[nr]);
    }

    /** Bild der Testschau: Werte gehen ungerundet ans Kombi. */
    static Anzeige schaubild(int element, int richtung, int meter, String neben, int[] danach, String schild, int hoehe,
        int balken, int[] spuren, String text) {
        return new Anzeige(element, richtung, meter, 5000, 7, text, neben, danach, schild, hoehe, balken, spuren);
    }

    /** Gleiche Anzeige, Text mit der Nummer der Option davor. */
    Anzeige mitNummer(int nr) {
        return new Anzeige(element, richtung, meter, zielMeter, restMinuten, Text.sauber(nr + ": " + text, TEXT_BYTES),
            neben, danach, schild, hoehe, balken, spuren);
    }

    /** Ein wirkliches Manoever steht an (dann zeigt das Werk den Annaeherungsbalken). */
    boolean nah() {
        return meter > 0 && element != FOLGEN && element != KEINE_INFO;
    }

    /** null = nichts anzeigen. */
    static Anzeige von(Route.Stand s) {
        return von(s, false);
    }

    /** pfeilImmer: das Manoever auch weiter als NAH_METER vorher zeigen. */
    static Anzeige von(Route.Stand s, boolean pfeilImmer) {
        if (s == null || !s.aktiv) {
            return null;
        }
        if (s.angekommen) {
            return new Anzeige(ZIEL, GERADE, -1, -1, -1, "");
        }
        if (s.index < 0 && s.zielMeter < 0 && s.restSekunden < 0) {
            return null;
        }
        /* Fuehrung laeuft, aber der naechste Schritt fehlt noch: der Strasse folgen statt "keine Information". */
        int[] m = s.naehe > NAH_METER && !pfeilImmer || s.ohneSchritt && s.naehe < 0 ? new int[] {FOLGEN, GERADE}
            : manoever(s.typ, s.winkel, s.linksverkehr);
        int minuten = s.restSekunden < 0 || s.restSekunden >= 256 * 3600 ? -1 : s.restSekunden / 60;
        return new Anzeige(m[0], m[1], runden(s.meter), s.zielMeter < 0 ? -1 : s.zielMeter / 100 * 100, minuten,
            Text.sauber(s.text, TEXT_BYTES));
    }

    /** Option 7 zeigt, was das Mono-Kombi laut Testschau (26.12.2026) alles zeichnet; sonst wie bisher. */
    static Anzeige von(Route.Stand s, int option) {
        if (option != Option.NEU || s == null || !s.aktiv || s.angekommen) {
            return von(s, option == 6);
        }
        if (s.index < 0 && s.zielMeter < 0 && s.restSekunden < 0) {
            return null;
        }
        boolean folgen = s.ohneSchritt ? s.naehe < 0 || s.naehe > NAH_METER : !s.pfeil;
        int[] m = folgen ? new int[] {FOLGEN, GERADE} : fein(s);
        String neben = folgen ? "" : nebenstrassen(m[0], m[1], s);
        int meter = runden(s.meter);
        int balken = meter > 0 && meter <= BALKEN_METER && mitBalken(m[0]) ? Math.max(1, meter * 100 / BALKEN_METER) : -1;
        int minuten = s.restSekunden < 0 || s.restSekunden >= 256 * 3600 ? -1 : s.restSekunden / 60;
        return new Anzeige(m[0], m[1], meter, s.zielMeter < 0 ? -1 : s.zielMeter / 100 * 100, minuten,
            Text.sauber(ausfahrt(s.ausfahrt) + s.text, TEXT_BYTES), neben, new int[0], "", 0, balken,
            folgen || m[0] == FOLGEN || m[0] == KEINE_INFO ? Spuren.KEINE : s.spuren);
    }

    /** Balken wie im Werk (DistanceToNextManeuver), ohne Spurwechsel und Ankuendigungen. */
    private static boolean mitBalken(int e) {
        return e == ZIEL || e == ABBIEGEN || e == GABEL || e == KREISEL_RECHTSVERKEHR || e == KREISEL_LINKSVERKEHR
            || e >= WENDEN && e <= KREISEL_AUS_LINKSVERKEHR;
    }

    /** iAP2-Typ und Winkel -> {Hauptelement, Richtung}: Abbiegen in 45-, Kreisel in 22,5-Grad-Stufen. */
    static int[] fein(Route.Stand s) {
        int w = s.winkel;
        boolean bekannt = w >= -180 && w <= 180;
        boolean lv = s.linksverkehr;
        int typ = s.typ;
        if (typ >= 28 && typ <= 46 && bekannt && (w != 0 || geradeausEcht(s.andere))) {
            return paar(lv ? KREISEL_LINKSVERKEHR : KREISEL_RECHTSVERKEHR, stufe(w));
        }
        int[] m = genau(typ, w, lv);
        if (m[0] == KREISEL_RECHTSVERKEHR || m[0] == KREISEL_LINKSVERKEHR) {
            return m;
        }
        switch (typ) {
            case 47:
                return paar(ABBIEGEN, 96);
            case 48:
                return paar(ABBIEGEN, 160);
            case 49: case 22:
                return paar(ABBIEGEN, 32);
            case 50: case 23:
                return paar(ABBIEGEN, 224);
            case 13: case 52:
                return paar(GABEL, LINKS);
            case 14: case 53:
                return paar(GABEL, RECHTS);
            case 8: case 9:
                return paar(ABBIEGEN, m[1] == LINKS ? 32 : 224);
            case 11: case 16: case 51:
                return paar(ABBIEGEN, bekannt ? Spuren.richtung(w) : GERADE);
            case 19:
                return paar(lv ? KREISEL_LINKSVERKEHR : KREISEL_RECHTSVERKEHR, ZURUECK);
            default:
                return m;
        }
    }

    private static int stufe(int winkel) {
        return ((int) Math.floor(-winkel / 22.5 + 0.5) * 16) & 0xFF;
    }

    /** Winkel 0 heisst nur dann wirklich geradeaus, wenn die App andere Strassen nennt und keine davon dort liegt. */
    private static boolean geradeausEcht(int[] andere) {
        for (int i = 0; i < andere.length; i++) {
            if (Math.abs(andere[i]) < 10) {
                return false;
            }
        }
        return andere.length > 0;
    }

    /** Ein Zeichen je Strasse. Die eigene Zufahrt (128) und der eigene Weg gehoeren nicht hinein. */
    private static String nebenstrassen(int element, int richtung, Route.Stand s) {
        boolean kreisel = element == KREISEL_RECHTSVERKEHR || element == KREISEL_LINKSVERKEHR;
        if (!kreisel && element != ABBIEGEN) {
            return "";
        }
        StringBuffer b = new StringBuffer();
        if (s.typ == 8 || s.typ == 22 || s.typ == 23) {
            b.append((char) GERADE); /* Ausfahrt: die Autobahn laeuft weiter */
        }
        for (int i = 0; i < s.andere.length && b.length() < 8; i++) {
            int w = s.andere[i];
            int r = kreisel ? stufe(w) : ((int) Math.floor(-w / 45.0 + 0.5) * 32) & 0xFF;
            if (r != ZURUECK && r != richtung && b.toString().indexOf((char) r) < 0) {
                b.append((char) r);
            }
        }
        return b.toString();
    }

    /** "Exit 12" -> "Ausf. 12 "; ohne Ziffer oder zu lang: nichts, der Platz reicht nur fuer rund 18 Zeichen. */
    static String ausfahrt(String t) {
        String s = Text.sauber(t, TEXT_BYTES).trim();
        int ab = 0;
        while (ab < s.length() && !(s.charAt(ab) >= '0' && s.charAt(ab) <= '9')) {
            ab++;
        }
        s = s.substring(ab);
        return s.length() == 0 || s.length() > 6 ? "" : "Ausf. " + s + " ";
    }

    private static int runden(int m) {
        return m <= 0 ? -1 : m < 1000 ? Math.max(1, (m / 10) * 10) : m / 100 * 100;
    }

    boolean gleich(Anzeige o) {
        return o != null && element == o.element && richtung == o.richtung && meter == o.meter
            && zielMeter == o.zielMeter && restMinuten == o.restMinuten && text.equals(o.text)
            && neben.equals(o.neben) && Arrays.equals(danach, o.danach) && schild.equals(o.schild)
            && hoehe == o.hoehe && balken == o.balken && Arrays.equals(spuren, o.spuren);
    }

    /** iAP2-Typ (0..53), Winkel (Grad, negativ = links) -> {Hauptelement, Richtung 0/64/192}. */
    static int[] manoever(int typ, int winkel, boolean linksverkehr) {
        int[] m = genau(typ, winkel, linksverkehr);
        int r = m[1];
        if (r == GERADE) {
            return m;
        }
        boolean kreisel = m[0] == KREISEL_RECHTSVERKEHR || m[0] == KREISEL_LINKSVERKEHR;
        if (kreisel && r > 104 && r < 152) {
            return paar(WENDEN, linksverkehr ? RECHTS : LINKS);
        }
        m[1] = r < 32 || r > 224 ? GERADE : r <= ZURUECK ? LINKS : RECHTS;
        return m;
    }

    private static int[] genau(int typ, int winkel, boolean lv) {
        boolean bekannt = winkel >= -180 && winkel <= 180;
        /* Winkel 0 ist bei manchen Apps nur ein Platzhalter. */
        boolean seite = bekannt && winkel != 0;
        int ring = lv ? KREISEL_LINKSVERKEHR : KREISEL_RECHTSVERKEHR;
        if (seite && typ >= 28 && typ <= 46) {
            return paar(ring, ((int) Math.floor(-winkel / 22.5 + 0.5) * 16) & 0xFF);
        }
        switch (typ) {
            case 0: case 5: case 15: case 17:
                return paar(FOLGEN, GERADE);
            case 1: case 13: case 20: case 22: case 47: case 49:
                return paar(ABBIEGEN, LINKS);
            case 2: case 14: case 21: case 23: case 48: case 50:
                return paar(ABBIEGEN, RECHTS);
            case 3:
                return paar(ABBIEGEN, GERADE);
            case 6:
                return paar(ABBIEGEN, lv ? LINKS : RECHTS);
            case 7:
                return lv ? paar(KREISEL_AUS_LINKSVERKEHR, LINKS) : paar(KREISEL_AUS_RECHTSVERKEHR, RECHTS);
            case 8: case 9:
                return paar(ABBIEGEN, (seite ? winkel < 0 : lv) ? LINKS : RECHTS);
            case 10: case 12: case 27:
                return paar(ZIEL, GERADE);
            case 11: case 16: case 51:
                return paar(ABBIEGEN, bekannt ? grob(winkel) : GERADE);
            case 4: case 18: case 19: case 26:
                /* Nur nach der Verkehrsseite: Bei rund 180 Grad sagt das Vorzeichen nichts ueber die Seite. */
                return paar(WENDEN, lv ? RECHTS : LINKS);
            case 24:
                return paar(ZIEL, LINKS);
            case 25:
                return paar(ZIEL, RECHTS);
            case 52:
                return paar(SPURWECHSEL, LINKS);
            case 53:
                return paar(SPURWECHSEL, RECHTS);
            default:
                break;
        }
        if (typ < 28 || typ > 46) {
            return paar(KEINE_INFO, GERADE);
        }
        int ausfahrt = typ - 27;
        return paar(ring, ausfahrt == 1 ? (lv ? LINKS : RECHTS) : ausfahrt == 2 ? GERADE
            : ausfahrt == 3 ? (lv ? RECHTS : LINKS) : ZURUECK);
    }

    private static int grob(int winkel) {
        return Math.abs(winkel) <= 22 ? GERADE : winkel < 0 ? LINKS : RECHTS;
    }

    private static int[] paar(int element, int richtung) {
        return new int[] {element, richtung};
    }
}
