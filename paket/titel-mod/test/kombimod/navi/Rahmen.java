package kombimod.navi;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.RandomAccessFile;
import java.util.zip.CRC32;

/** Baut Ringdateien und iAP2-Nutzdaten wie der C-Teil (SCHNITTSTELLE.md). */
final class Rahmen {
    final File datei;
    private RandomAccessFile f;
    long gen = 1;
    long seq;
    long herz = 1;
    long pid = 77;
    int zustand = 4;
    long verworfen;
    /** Ringgroesse; vor neu() setzen. */
    int slots = 128;
    /** Empfangszeit im Treiber; -1 = Folgenummer * 100. */
    long zeit = -1;
    long[] zaehler = new long[3];

    Rahmen() throws Exception {
        datei = File.createTempFile("kombinav", ".ring");
        datei.deleteOnExit();
        neu();
    }

    void neu() throws Exception {
        if (f == null) {
            f = new RandomAccessFile(datei, "rw");
        }
        f.setLength(0);
        f.setLength(4096 + slots * 2048L);
        seq = 0;
        kopf();
    }

    static void u16(byte[] b, int i, int v) {
        b[i] = (byte) (v >> 8);
        b[i + 1] = (byte) v;
    }

    static void u32(byte[] b, int i, long v) {
        u16(b, i, (int) (v >> 16) & 0xFFFF);
        u16(b, i + 2, (int) v & 0xFFFF);
    }

    byte[] kopfBytes() {
        byte[] b = new byte[64];
        b[0] = 'K';
        b[1] = 'N';
        b[2] = 'V';
        b[3] = '1';
        u32(b, 4, gen);
        u32(b, 8, seq);
        u32(b, 12, herz);
        u32(b, 16, zustand);
        u32(b, 20, slots);
        u32(b, 24, 2048);
        u32(b, 28, verworfen);
        u32(b, 32, pid);
        for (int i = 0; i < 3; i++) {
            u32(b, 36 + 4 * i, zaehler[i]);
        }
        return b;
    }

    void kopf() throws Exception {
        schreiben(0, kopfBytes());
    }

    void schreiben(long ab, byte[] b) throws Exception {
        f.seek(ab);
        f.write(b);
    }

    RandomAccessFile griff() {
        return f;
    }

    boolean weg() throws Exception {
        f.close();
        f = null;
        return datei.delete();
    }

    long slotAb(long s) {
        return 4096 + ((s - 1) % slots) * 2048;
    }

    byte[] slot(long s, int id, byte[] nutz) {
        byte[] b = new byte[2048];
        u32(b, 0, s);
        u32(b, 4, gen);
        u32(b, 8, zeit < 0 ? s * 100 : zeit);
        u16(b, 12, id);
        u16(b, 14, nutz.length);
        System.arraycopy(nutz, 0, b, 16, nutz.length);
        CRC32 c = new CRC32();
        c.update(b, 0, 16 + nutz.length);
        u32(b, 2040, c.getValue());
        u32(b, 2044, s);
        return b;
    }

    void senden(int id, byte[] nutz) throws Exception {
        seq++;
        schreiben(slotAb(seq), slot(seq, id, nutz));
        kopf();
    }

    /** Ein Herzschlag. */
    void lebt() throws Exception {
        herz++;
        kopf();
    }

    static byte[] tlv(int id, byte[] d) {
        byte[] b = new byte[4 + d.length];
        u16(b, 0, b.length);
        u16(b, 2, id);
        System.arraycopy(d, 0, b, 4, d.length);
        return b;
    }

    static byte[] zahl(int id, int breite, long v) {
        byte[] d = new byte[breite];
        for (int i = breite - 1; i >= 0; i--) {
            d[i] = (byte) v;
            v >>= 8;
        }
        return tlv(id, d);
    }

    static byte[] text(int id, String s) throws Exception {
        return tlv(id, (s + "\0").getBytes("UTF-8"));
    }

    static byte[] zusammen(byte[][] t) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        for (int i = 0; i < t.length; i++) {
            o.write(t[i]);
        }
        return o.toByteArray();
    }

    static byte[] status(int zustand, int index, long meter, long ziel, long sek) throws Exception {
        return zusammen(new byte[][] {zahl(0, 2, 30), zahl(1, 1, zustand), text(3, "Jetztstraße"),
            zahl(6, 8, sek), zahl(7, 4, ziel), zahl(10, 4, meter), zahl(13, 2, index)});
    }

    static byte[] meter(long m) throws Exception {
        return zusammen(new byte[][] {zahl(0, 2, 30), zahl(10, 4, m)});
    }

    static byte[] manoever(int index, int typ, String strasse) throws Exception {
        return manoever(index, typ, strasse, 500);
    }

    static byte[] manoever(int index, int typ, String strasse, int anfang) throws Exception {
        return zusammen(new byte[][] {zahl(0, 2, 30), zahl(1, 2, index), text(2, "Anweisung " + index),
            zahl(3, 1, typ), text(4, strasse), zahl(5, 4, anfang), zahl(8, 1, 0)});
    }

    static byte[] manoeverWinkel(int index, int typ, int winkel) throws Exception {
        return zusammen(new byte[][] {zahl(1, 2, index), zahl(3, 1, typ), zahl(11, 2, winkel)});
    }
}
