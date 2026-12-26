package kombimod.navi;

/**
 * Was liefert CarPlay ausser dem, was Route schon auswertet? Nur fuers Protokoll, aendert nichts an der Anzeige.
 * Zahlen im Klartext, von Texten (Ziel, Strasse, Ausfahrt) nur die Laenge. Einzige Ausnahme: der Name der App.
 * Jede Laenge wird geprueft, Unsinn beendet die Zeile. Wirft nie.
 */
final class Mitschrift {
    private static final int ZEILE_MAX = 160;

    private Mitschrift() {
    }

    /** 0x5201: 2 Phase, 14-18 Manoever- und Spurzaehler, 19 App, 20 App fuehrt. Laufende Werte (5, 8-12) weglassen. */
    static String status(byte[] b, int start, int len) {
        return felder(b, start, len, "\2\16\17\20\21\22\24\26", "\23", "");
    }

    /** 0x5202: 10 Winkel der uebrigen Strassen, 12 Spurhinweis; 13 Ausfahrt nur Laenge. */
    static String manoever(byte[] b, int start, int len) {
        return felder(b, start, len, "\12\14", "", "\15");
    }

    /** 0x5204: 1 Nummer, 2 je Spur eine Gruppe (0 Platz, 1 Empfehlung, 2 Winkel, 3 hervorgehoben), 3 Text. */
    static String spuren(byte[] b, int start, int len) {
        StringBuffer z = new StringBuffer();
        try {
            int ende = start + len;
            for (int p = start; ende - p >= 4 && z.length() < ZEILE_MAX;) {
                int l = Ringleser.u16(b, p);
                int id = Ringleser.u16(b, p + 2);
                if (l < 4 || l > ende - p) {
                    return z.append(" ?").toString();
                }
                if (id == 2) {
                    z.append(" [").append(felder(b, p + 4, l - 4, "\0\1\2\3", "", "").trim()).append(']');
                } else if (id == 1) {
                    z.append(" Nr").append(zahlen(b, p + 4, l - 4));
                } else if (id != 0) {
                    z.append(' ').append(id).append(":L").append(l - 4);
                }
                p += l;
            }
        } catch (Throwable t) {
            z.append(" ?");
        }
        return z.toString();
    }

    /** Die drei Listen enthalten Feldnummern als Zeichen. */
    private static String felder(byte[] b, int start, int len, String zahl, String name, String laenge) {
        StringBuffer z = new StringBuffer();
        try {
            int ende = start + len;
            for (int p = start; ende - p >= 4 && z.length() < ZEILE_MAX;) {
                int l = Ringleser.u16(b, p);
                int id = Ringleser.u16(b, p + 2);
                if (l < 4 || l > ende - p) {
                    return z.append(" ?").toString();
                }
                if (zahl.indexOf(id) >= 0) {
                    z.append(' ').append(id).append(':').append(zahlen(b, p + 4, l - 4));
                } else if (name.indexOf(id) >= 0) {
                    z.append(' ').append(id).append(':');
                    for (int i = 0; i < l - 4 && i < 20; i++) {
                        int c = b[p + 4 + i];
                        z.append(c == 0 ? "" : c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z' ? String.valueOf((char) c) : "_");
                    }
                } else if (laenge.indexOf(id) >= 0) {
                    z.append(' ').append(id).append(":L").append(l - 4);
                }
                p += l;
            }
        } catch (Throwable t) {
            z.append(" ?");
        }
        return z.toString();
    }

    /** Ein Byte ohne, sonst 16-Bit-Werte mit Vorzeichen, hoechstens acht. */
    private static String zahlen(byte[] b, int ab, int n) {
        if (n == 1) {
            return String.valueOf(b[ab] & 0xFF);
        }
        StringBuffer z = new StringBuffer(n == 0 ? "leer" : "");
        for (int i = 0; i + 1 < n && i < 16; i += 2) {
            z.append(i > 0 ? "," : "").append((short) Ringleser.u16(b, ab + i));
        }
        return z.toString();
    }
}
