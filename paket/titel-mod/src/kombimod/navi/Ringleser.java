package kombimod.navi;

import java.io.File;
import java.io.RandomAccessFile;
import java.util.zip.CRC32;

/**
 * Liest /dev/shmem/kombinav.ring nach paket/navi-mod/SCHNITTSTELLE.md (nur lesend, Big Endian).
 * Je Aufruf von lesen() hoechstens so viele Slots, wie der Ring hat, also keine Endlosschleife. Wirft nie.
 * Nur vom Arbeitsthread benutzen. Zeit = die nie rueckwaerts laufende Uhr des Kerns (ms).
 */
class Ringleser {
    static final int KOPF_BYTES = 64;
    static final int DATEN_AB = 4096;
    /** Ringgroessen: 48 bis Treiberteil 4149014d, danach 128. */
    static final int SLOTS_ALT = 48;
    static final int SLOTS_NEU = 128;
    static final int SLOT_BYTES = 2048;
    static final int NUTZ_MAX = 2016;
    static final long DATEI_MIN = DATEN_AB + (long) SLOTS_ALT * SLOT_BYTES;
    static final long HERZ_FRIST_MS = 5000;
    /** So oft wird ein unfertiger Slot erneut versucht, danach gilt er als verloren. */
    static final int VERSUCHE = 3;

    /** Empfaenger der gelesenen Nachrichten (Route). */
    interface Empfaenger {
        /** Alles vergessen: neue Generation, Treiber weg oder neu. */
        void verwerfen();

        /** Es fehlen Nachrichten. */
        void luecke();

        /** Die bis hier gelieferten Nachrichten sind von unbekanntem Alter. */
        void vorratEnde();

        void nachricht(int id, byte[] puffer, int ab, int laenge, long jetzt);
    }

    private final String pfad;
    private final byte[] kopf = new byte[KOPF_BYTES];
    private final byte[] slot = new byte[SLOT_BYTES];
    private final CRC32 crc = new CRC32();

    private boolean verbunden;
    private long generation;
    private long pid;
    private long gesehen;
    private long verworfen;
    private long naechste;
    private int versuche;
    private int slots = SLOTS_ALT;
    private long schlag = -1;
    private long schlagSeit;

    /** Darf null sein. */
    Bericht bericht;

    /** Empfangszeit (ms, Uhr des Treibers) der gerade gelieferten Nachricht. */
    long treiberZeit;

    /** Letzter gelesener Treiberzustand (0..6), -1 = Ring ungueltig oder fehlt. */
    int zustand = -1;

    Ringleser(String pfad) {
        this.pfad = pfad;
    }

    /** @return true, wenn der Ring gueltig ist und der Treiber lebt. */
    boolean lesen(Empfaenger e, long jetzt) {
        RandomAccessFile f = null;
        try {
            File d = new File(pfad);
            if (!d.exists() || d.length() < DATEI_MIN) {
                return getrennt(e);
            }
            f = oeffnen(d);
            if (!voll(f, 0, kopf, KOPF_BYTES) || !kopfOk() || d.length() < DATEN_AB + (long) slots * SLOT_BYTES) {
                return getrennt(e);
            }
            long gen = u32(kopf, 4);
            long letzte = u32(kopf, 8);
            long herz = u32(kopf, 12);
            long z = u32(kopf, 16);
            long p = u32(kopf, 32);
            long w = u32(kopf, 28);
            if (herz != schlag) {
                schlag = herz;
                schlagSeit = jetzt;
            } else if (jetzt - schlagSeit > HERZ_FRIST_MS) {
                return getrennt(e);
            }
            zustand = (int) z;
            boolean vorrat = false;
            boolean verlust = verbunden && p == pid && w != verworfen;
            verworfen = w;
            if (!verbunden || p != pid || letzte < gesehen) {
                if (bericht != null) {
                    bericht.neueVerbindung();
                }
                e.verwerfen();
                verbunden = true;
                naechste = Math.max(1, letzte - (slots - 2));
                versuche = 0;
                vorrat = letzte > 0;
            } else if (gen != generation) {
                e.verwerfen();
            }
            pid = p;
            generation = gen;
            gesehen = letzte;
            if (naechste < letzte - (slots - 2)) {
                naechste = letzte - (slots - 2);
                versuche = 0;
                e.luecke();
            }
            for (int i = 0; i < slots && naechste <= letzte; i++) {
                int art = slotLesen(f, naechste, gen);
                if (art == UNFERTIG) {
                    if (++versuche < VERSUCHE) {
                        break;
                    }
                    e.luecke();
                } else if (art == GUT) {
                    treiberZeit = u32(slot, 8);
                    e.nachricht(u16(slot, 12), slot, 16, u16(slot, 14), jetzt);
                }
                versuche = 0;
                naechste++;
            }
            if (verlust) {
                /* Der Treiberteil hat Nachrichten verworfen; das hinterlaesst keine Nummernluecke. */
                e.luecke();
            }
            if (bericht != null) {
                bericht.treiber(u32(kopf, 36), u32(kopf, 40), u32(kopf, 44), w);
            }
            if (vorrat) {
                e.vorratEnde();
            }
            return true;
        } catch (Throwable t) {
            return getrennt(e);
        } finally {
            schliessen(f);
        }
    }

    /* Zum Ueberschreiben im Fuzz-Test (Oeffnen ist unter Windows sehr langsam). */

    RandomAccessFile oeffnen(File d) throws Exception {
        return new RandomAccessFile(d, "r");
    }

    void schliessen(RandomAccessFile f) {
        try {
            if (f != null) {
                f.close();
            }
        } catch (Throwable t) {
            /* nichts */
        }
    }

    private static final int GUT = 0;
    private static final int UNFERTIG = 1;
    private static final int ALT = 2;

    private int slotLesen(RandomAccessFile f, long s, long gen) throws Exception {
        long ab = DATEN_AB + ((s - 1) % slots) * SLOT_BYTES;
        if (!voll(f, ab, slot, SLOT_BYTES) || u32(slot, 0) != s || u32(slot, 2044) != s) {
            return UNFERTIG;
        }
        int len = u16(slot, 14);
        if (len > NUTZ_MAX) {
            return UNFERTIG;
        }
        crc.reset();
        crc.update(slot, 0, 16 + len);
        if (crc.getValue() != u32(slot, 2040)) {
            return UNFERTIG;
        }
        long g = u32(slot, 4);
        return g == gen ? GUT : g < gen ? ALT : UNFERTIG;
    }

    private boolean kopfOk() {
        long n = u32(kopf, 20);
        slots = n == SLOTS_NEU ? SLOTS_NEU : SLOTS_ALT;
        return kopf[0] == 'K' && kopf[1] == 'N' && kopf[2] == 'V' && kopf[3] == '1' && n == slots
            && u32(kopf, 24) == SLOT_BYTES && u32(kopf, 16) <= 6;
    }

    private boolean getrennt(Empfaenger e) {
        zustand = -1;
        verbunden = false;
        try {
            e.verwerfen();
        } catch (Throwable t) {
            /* nichts */
        }
        return false;
    }

    private static boolean voll(RandomAccessFile f, long ab, byte[] ziel, int n) throws Exception {
        f.seek(ab);
        int k = 0;
        while (k < n) {
            int r = f.read(ziel, k, n - k);
            if (r <= 0) {
                return false;
            }
            k += r;
        }
        return true;
    }

    static int u16(byte[] b, int i) {
        return (b[i] & 0xFF) << 8 | (b[i + 1] & 0xFF);
    }

    static long u32(byte[] b, int i) {
        return ((long) u16(b, i) << 16) | u16(b, i + 2);
    }
}
