package kombimod.titel;

/**
 * Reine Textfunktionen ohne HMI-Abhaengigkeit (auf dem PC mit Unit-Tests geprueft).
 */
public final class Text {
    /**
     * Groesse von primary/secondary/tertiaryInformation in CurrentStationInfo_Status ist BAPString(73);
     * BAPString kuerzt selbst auf 73 - 1 = 72 Byte UTF-8. Wir kappen vorher auf genau diese Grenze
     * an einer Zeichengrenze, damit der Serien-Code nie kuerzen muss.
     */
    static final int MAX_BYTES = 72;
    /** Obergrenze fuer eine PPS-Nachricht, die ueberhaupt gelesen wird. */
    static final int PPS_MAX = 16384;

    private Text() {
    }

    /**
     * Emojis, Symbole und unsichtbare Formatzeichen der BMP, die wie Leerraum behandelt werden.
     * Enthaelt E009, das BAPString selbst als Kuerzungszeichen benutzt.
     */
    static boolean symbol(char c) {
        return c >= 0x200B && c <= 0x200F || c >= 0x202A && c <= 0x202E || c >= 0x2060 && c <= 0x206F
            || c == 0x20E3 || c >= 0x2300 && c <= 0x23FF || c >= 0x2600 && c <= 0x27BF
            || c >= 0x2B00 && c <= 0x2BFF || c >= 0xFE00 && c <= 0xFE0F || c >= 0xE000 && c <= 0xF8FF;
    }

    /**
     * Steuerzeichen, Emojis und ungepaarte Surrogate raus, Leerraum zusammenfassen, auf maxBytes UTF-8 kappen.
     * Liefert nie null.
     */
    public static String sauber(String s, int maxBytes) {
        if (s == null || maxBytes <= 0) {
            return "";
        }
        int n = s.length();
        if (n > 4096) {
            n = 4096;
        }
        StringBuffer b = new StringBuffer(n < 128 ? n : 128);
        int bytes = 0;
        boolean leer = true;
        boolean luecke = false;
        for (int i = 0; i < n; i++) {
            char c = s.charAt(i);
            int laenge;
            if (c >= 0xD800 && c <= 0xDBFF) {
                if (i + 1 < n) {
                    char d = s.charAt(i + 1);
                    if (d >= 0xDC00 && d <= 0xDFFF) {
                        /* Zeichen ausserhalb der BMP (Emojis) kann das Kombi nicht: wie Leerraum. */
                        i++;
                        luecke = !leer;
                    }
                }
                continue;
            } else if (c >= 0xDC00 && c <= 0xDFFF) {
                continue;
            } else if (c < 0x20 || c == 0x7F || (c >= 0x80 && c < 0xA0) || c == 0x2028 || c == 0x2029
                || c == 0xFEFF || symbol(c)) {
                luecke = !leer;
                continue;
            } else if (c == ' ' || c == 0xA0) {
                luecke = !leer;
                continue;
            } else {
                laenge = c < 0x80 ? 1 : (c < 0x800 ? 2 : 3);
            }
            int extra = luecke ? 1 : 0;
            if (bytes + extra + laenge > maxBytes) {
                break;
            }
            if (luecke) {
                b.append(' ');
                bytes++;
                luecke = false;
            }
            b.append(c);
            bytes += laenge;
            leer = false;
        }
        return b.toString();
    }

    /** UTF-8-Laenge ohne Kodierer (fuer Tests und Pruefungen). */
    public static int utf8Laenge(String s) {
        int bytes = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 0xD800 && c <= 0xDBFF && i + 1 < s.length()) {
                bytes += 4;
                i++;
            } else {
                bytes += c < 0x80 ? 1 : (c < 0x800 ? 2 : 3);
            }
        }
        return bytes;
    }

    /**
     * Liest ein PPS-Objekt der Form "@nowplaying\nMediaItemTitle::Text\nPlaybackStatus:n:1\n...".
     * Liefert {Titel, Interpret, Album, Status} (Status "" wenn unbekannt) oder null, wenn die
     * Eingabe nicht passt. Werte sind noch nicht gesaeubert.
     */
    static String[] pps(String text) {
        if (text == null || text.length() == 0 || text.length() > PPS_MAX) {
            return null;
        }
        String titel = null;
        String interpret = "";
        String album = "";
        String status = "";
        int start = 0;
        int zeilen = 0;
        while (start < text.length() && zeilen < 400) {
            zeilen++;
            int ende = text.indexOf('\n', start);
            if (ende < 0) {
                ende = text.length();
            }
            String zeile = text.substring(start, ende);
            start = ende + 1;
            int a = zeile.indexOf(':');
            if (a <= 0) {
                continue;
            }
            int b = zeile.indexOf(':', a + 1);
            if (b < 0) {
                continue;
            }
            String schluessel = zeile.substring(0, a);
            String kodierung = zeile.substring(a + 1, b);
            String wert = zeile.substring(b + 1);
            if (kodierung.length() != 0 && !kodierung.equals("n")) {
                /* json, b64 usw. sind fuer diese Felder nicht vorgesehen: Feld ignorieren. */
                continue;
            }
            if (schluessel.equals("MediaItemTitle")) {
                titel = wert;
            } else if (schluessel.equals("MediaItemArtist")) {
                interpret = wert;
            } else if (schluessel.equals("MediaItemAlbumTitle")) {
                album = wert;
            } else if (schluessel.equals("PlaybackStatus")) {
                status = wert;
            }
        }
        if (titel == null) {
            return null;
        }
        return new String[] {titel, interpret, album, status};
    }
}
