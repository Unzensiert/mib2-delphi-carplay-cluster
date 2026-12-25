package kombimod;

import java.io.File;
import java.io.FileOutputStream;

/**
 * Protokoll nur im RAM (/dev/shmem), hart begrenzt.
 * - Statuszeile: immer, eine Zeile, wird ueberschrieben (hoechstens 200 Zeichen).
 * - Debug-Protokoll: nur wenn die Datei DEBUG_SCHALTER existiert, hoechstens 64 KiB, danach Ende.
 * Keine Titel, Namen oder Nummern im Protokoll (nur Laengen und Zustaende).
 */
public final class Log {
    static final String STATUS = "/dev/shmem/kombimod.status";
    static final String DEBUG_LOG = "/dev/shmem/kombimod.log";
    static final String DEBUG_SCHALTER = "/dev/shmem/kombimod-debug";
    private static final long DEBUG_MAX = 65536;
    private static final int STATUS_MAX = 200;

    private Log() {
    }

    public static void status(String text) {
        schreiben(STATUS, kurz(text), false);
        debug(text);
    }

    public static void debug(String text) {
        try {
            if (!new File(DEBUG_SCHALTER).exists()) {
                return;
            }
            File f = new File(DEBUG_LOG);
            if (f.exists() && f.length() >= DEBUG_MAX) {
                return;
            }
            schreiben(DEBUG_LOG, System.currentTimeMillis() + " " + kurz(text), true);
        } catch (Throwable t) {
            /* Protokoll darf nie stoeren. */
        }
    }

    private static String kurz(String text) {
        if (text == null) {
            return "";
        }
        String t = text.replace('\n', ' ').replace('\r', ' ');
        return t.length() > STATUS_MAX ? t.substring(0, STATUS_MAX) : t;
    }

    private static void schreiben(String pfad, String zeile, boolean anhaengen) {
        FileOutputStream out = null;
        try {
            out = new FileOutputStream(pfad, anhaengen);
            out.write((zeile + "\n").getBytes("UTF-8"));
        } catch (Throwable t) {
            /* ignorieren */
        } finally {
            if (out != null) {
                try {
                    out.close();
                } catch (Throwable t) {
                    /* ignorieren */
                }
            }
        }
    }
}
