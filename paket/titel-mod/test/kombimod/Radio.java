package kombimod;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Calendar;
import java.util.TimeZone;

/**
 * Stellt Radiostarts am PC nach, mit den ECHTEN Klassen Waechter und Steuerung (nur die drei Module
 * sind Attrappen, die nichts tun). Jeder Start ist ein Kaltstart: RAM-Marken weg.
 *
 * Uhr: "echt" laeuft immer richtig. Die Uhr, die der Mod sieht (System.currentTimeMillis im Radio),
 * ist entweder die echte oder bei jedem Start wieder 01.02.2015 07:00:00 UTC plus Laufzeit.
 *
 * start() bildet Steuerung.start Zeile 30 bis 52 nach (dort ist der Datenordner fest verdrahtet),
 * die Ueberwachung selbst ist die echte Methode Steuerung.ueberwachen mit schlafMs = 0.
 * Die Anzeige-Marke des Navi-Moduls bildet navi.Kern Zeile 278 bis 281 und 327 bis 344 nach;
 * den echten navi.Kern prueft kombimod.navi.NaviUhrTest.
 */
final class Radio {
    static final String[] M = {"titel", "anruf", "navi"};
    static final long T2015 = utc(2015, 2, 1, 7, 0, 0);
    static final long SEK = 1000L;
    static final long MIN = 60000L;
    static final long STD = 3600000L;
    static final long TAG = 86400000L;

    final File basis;
    final File daten;
    final File ram;
    final File sd;
    final Waechter w;
    /** true = Uhr beginnt bei jedem Start wieder am 01.02.2015 07:00 UTC. */
    boolean uhrKaputt;
    /** Echte Zeit. */
    long echt = utc(2026, 12, 26, 16, 0, 0);
    /** Echte Zeit des letzten Systemstarts. */
    long boot = echt;
    /** Systemstart bis Start des Bundles (Annahme, im Auto nicht gemessen). */
    long verzug = 40 * SEK;
    /** Ergebnis von vorStart je Modul im laufenden Start (null = gestartet). */
    final String[] grund = new String[3];
    private Steuerung s;
    private Attrappe[] attrappen = new Attrappe[3];
    int starts;
    /** Modul (0..2), das sich im naechsten laufen() selbst abschaltet (laeuft() == false); -1 = keins. */
    int selbstAus = -1;
    /** Durchlauf, in dem das geschieht (1 = nach 2 s). */
    int selbstAusRunde = 5;

    Radio(boolean uhrKaputt) throws Exception {
        this.uhrKaputt = uhrKaputt;
        basis = File.createTempFile("kombimod-uhr", "");
        basis.delete();
        daten = new File(basis, "daten");
        ram = new File(basis, "ram");
        sd = new File(basis, "sd");
        daten.mkdirs();
        ram.mkdirs();
        sd.mkdirs();
        w = new Waechter(daten.getPath(), ram.getPath(), new String[] {sd.getPath()});
    }

    static long utc(int jahr, int monat, int tag, int h, int min, int sek) {
        Calendar k = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        k.clear();
        k.set(jahr, monat - 1, tag, h, min, sek);
        return k.getTime().getTime();
    }

    void weg() {
        loeschen(basis);
    }

    static void loeschen(File f) {
        File[] k = f.listFiles();
        for (int i = 0; k != null && i < k.length; i++) {
            loeschen(k[i]);
        }
        f.delete();
    }

    /** Wie nach aktivieren.sh fuer alle drei Module. */
    Radio alleAn() {
        for (int i = 0; i < M.length; i++) {
            schreibe(M[i] + "-an", "an");
        }
        return this;
    }

    void schreibe(String name, String text) {
        if (!Waechter.schreiben(new File(daten, name).getPath(), text)) {
            throw new IllegalStateException(name);
        }
    }

    boolean da(String name) {
        return new File(daten, name).exists();
    }

    String inhalt(String name) {
        return Waechter.lesen(new File(daten, name).getPath());
    }

    /** Was System.currentTimeMillis im Radio jetzt liefert. */
    long uhr() {
        return uhrKaputt ? T2015 + (echt - boot) : echt;
    }

    /** Radio war pauseMs lang aus, dann Kaltstart bis zum Start des Bundles. */
    Radio start(long pauseMs) throws Exception {
        echt += pauseMs;
        boot = echt;
        loeschen(ram);
        ram.mkdirs();
        echt += verzug;
        return bundleStart();
    }

    /** Die Bedienoberflaeche startet im selben Boot neu (RAM-Marken bleiben), ms nach ihrem Ende. */
    Radio hmiNeustart(long ms) throws Exception {
        echt += ms;
        return bundleStart();
    }

    private Radio bundleStart() throws Exception {
        starts++;
        s = new Steuerung();
        s.schlafMs = 0;
        feld("waechter").set(s, w);
        Lebenszyklus[] laufend = (Lebenszyklus[]) feld("laufend").get(s);
        long jetzt = uhr();
        for (int i = 0; i < M.length; i++) {
            grund[i] = w.vorStart(M[i], jetzt);
            attrappen[i] = null;
            if (grund[i] == null) {
                attrappen[i] = new Attrappe();
                laufend[i] = attrappen[i];
            }
        }
        return this;
    }

    /**
     * Das Radio laeuft ms lang (ab Start des Bundles) und geht dann aus. Je 2 s ein Durchlauf der
     * echten Ueberwachung. ordentlich = die Bedienoberflaeche ruft vorher Steuerung.stop auf.
     */
    Radio laufen(long ms, boolean ordentlich) throws Exception {
        int runden = (int) Math.min(ms / Steuerung.RUNDE_MS, 45);
        boolean einer = false;
        for (int i = 0; i < M.length; i++) {
            if (attrappen[i] != null) {
                attrappen[i].ziel = runden;
                attrappen[i].stoppen = ordentlich && !einer ? s : null;
                attrappen[i].ausBei = i == selbstAus ? selbstAusRunde : Integer.MAX_VALUE;
                einer = true;
            }
        }
        Method u = Steuerung.class.getDeclaredMethod("ueberwachen", new Class[0]);
        u.setAccessible(true);
        u.invoke(s, new Object[0]);
        echt += ms;
        selbstAus = -1;
        return this;
    }

    Radio laufen(long ms) throws Exception {
        return laufen(ms, false);
    }

    /**
     * Fahrt von ms Dauer; das Navi-Modul zeigt ab zeigtAb fuer zeigtDauer etwas im Kombi (Route oder Testbild).
     * Reicht die Anzeige bis ans Ende der Fahrt, geht das Radio waehrend der Anzeige aus.
     */
    Radio fahrt(long ms, long zeigtAb, long zeigtDauer) throws Exception {
        long anfang = echt;
        laufen(ms, false);
        if (grund[2] == null && zeigtAb >= 0 && zeigtAb < ms) {
            long sichern = echt;
            echt = anfang + zeigtAb;
            boolean marke = w.zeigtBeginn("navi", uhr());
            echt = sichern;
            long gezeigt = Math.min(zeigtDauer, ms - zeigtAb);
            boolean bewaehrt = gezeigt >= 60000;
            boolean nachlauf = zeigtAb + zeigtDauer + 5000 <= ms;
            if (marke && (bewaehrt || nachlauf)) {
                w.zeigtUeberstanden("navi");
            }
        }
        return this;
    }

    boolean an(String m) {
        return da(m + "-an") && !da(m + "-aus-grund");
    }

    boolean alleAnGeblieben() {
        return an("titel") && an("anruf") && an("navi");
    }

    /** Kurzer Zustand je Modul, z. B. "titel an busy | anruf an | navi AUS(Modul hat sich selbst abgeschaltet)". */
    String stand() {
        StringBuffer b = new StringBuffer();
        for (int i = 0; i < M.length; i++) {
            String m = M[i];
            b.append(i > 0 ? " | " : "").append(m).append(' ');
            b.append(da(m + "-aus-grund") ? "AUS(" + inhalt(m + "-aus-grund") + ")" : da(m + "-an") ? "an" : "nicht an");
            if (da(m + "-fehlstarts")) {
                b.append(" fehlstarts=").append(inhalt(m + "-fehlstarts"));
            }
            if (da(m + "-zeigt-fehl")) {
                b.append(" zeigt-fehl=").append(inhalt(m + "-zeigt-fehl"));
            }
            if (da(m + "-busy")) {
                b.append(" busy");
            }
            if (da(m + "-zeigt-busy")) {
                b.append(" zeigt-busy");
            }
        }
        return b.toString();
    }

    private static Field feld(String name) throws Exception {
        Field f = Steuerung.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    /** Warum die Steuerung das Modul im letzten laufen() gestoppt hat (null = nie gestartet oder nicht gestoppt). */
    String gestoppt(int modul) {
        return attrappen[modul] == null ? null : attrappen[modul].gestoppt;
    }

    /**
     * Modul, das nichts tut. Nach "ziel" vollen Durchlaeufen endet der Prozess (Strom weg).
     * Ab Durchlauf "ausBei" meldet es laeuft() == false (Selbstabschaltung).
     */
    static final class Attrappe implements Lebenszyklus {
        int fragen;
        int ziel = Integer.MAX_VALUE;
        int ausBei = Integer.MAX_VALUE;
        Steuerung stoppen;
        String gestoppt;

        public void start(org.osgi.framework.BundleContext c) {
        }

        public void stop(String g) {
            if (gestoppt == null) {
                gestoppt = g;
            }
        }

        public boolean laeuft() {
            if (++fragen > ziel) {
                if (stoppen != null) {
                    stoppen.stop();
                }
                throw new Error("Radio aus");
            }
            return fragen < ausBei;
        }
    }
}
