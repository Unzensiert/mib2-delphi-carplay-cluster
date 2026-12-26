package kombimod.navi;

import java.io.File;
import java.io.FileInputStream;

/**
 * Wie die Route ans Kombi gemeldet wird, umschaltbar ohne neue Klassen (navi-option.sh):
 *   1        wie bisher: Anzeigeart (39) bleibt wie vom Werk, Zielfuehrung (17) zuletzt
 *   2        wie AAtoKombi (Android Auto): Anzeigeart fest 0, Zielfuehrung zuerst, Annaeherungsbalken
 *   3        wie die Werksnavigation: Anzeigeart vom Werk, Zielfuehrung zuerst, Balken statt Zahl
 *   4        wie 2, aber ohne Balken (nur die Meterzahl)
 *   5        wie 2, aber in drei Schritten mit je gut 1 s Pause: Ansicht, Zielfuehrung, Pfeil
 *   6        wie 2, aber der Pfeil kommt immer, nicht erst ab 1000 m
 *   7        neu: feine Pfeile, Nebenstrassen, Spuren, Pfeil nach Tempo, unter 300 m Balken statt Zahl (Anzeige.von)
 *   wechsel  alle reihum, die Nummer steht vor dem Strassennamen
 * Datei navi-option im RAM (gilt bis zum Neustart), sonst im Datenordner. Fehlt sie: 1.
 * Testbilder im Stand: solange die RAM-Datei kombimod-navi-test existiert, hoechstens TEST_MS.
 * Inhalt 1 bis 6: nur dieses Bild, "s" die Testschau (Schau), "s12" nur deren Bild 12, sonst alle reihum.
 * "m" = mithoeren, was die eingebaute Navigation sendet (Ausgabe.werkswerte), ohne etwas anzuzeigen.
 * Ein anderer Inhalt startet neu.
 * Nur vom Arbeitsthread benutzen.
 */
final class Option {
    static final int WECHSEL = 0;
    static final int ANZAHL = 7;
    static final int NEU = 7;
    static final long LESE_ABSTAND_MS = 2000;
    static final long TESTBILD_MS = 5000;
    /** Jede Option zeigt im Wechsel einmal alle Testbilder. */
    static final long WECHSEL_MS = TESTBILD_MS * Anzeige.TESTBILDER;
    static final long TEST_MS = WECHSEL_MS * ANZAHL * 2;
    /** Ab hier zaehlt die Testschau: SCHAU alle, SCHAU + n nur Bild n. */
    static final int SCHAU = 100;
    static final int MITHOEREN = 1000;

    private final String ram;
    private final String daten;
    private long naechstes;
    private long testSeit = -1;
    private long gezeigt;
    private int wahl = 1;
    /** -1 keine Testdatei, 0 alle Bilder, 1..6 nur dieses, ab SCHAU die Testschau. */
    private int test = -1;
    /** Aenderungszeit der Testdatei: derselbe Auftrag noch einmal startet neu. */
    private long testStempel;

    Option(String ram, String daten) {
        this.ram = ram;
        this.daten = daten;
    }

    void lesen(long uhr) {
        if (uhr < naechstes) {
            return;
        }
        naechstes = uhr + LESE_ABSTAND_MS;
        int w = datei(ram + "kombimod-navi-option");
        if (w < 0) {
            w = datei(daten + "navi-option");
        }
        wahl = w < 0 ? 1 : w;
        int t;
        long stempel = 0;
        try {
            File f = new File(ram + "kombimod-navi-test");
            t = f.exists() ? testDatei(f.getPath()) : -1;
            stempel = t < 0 ? 0 : f.lastModified();
        } catch (Throwable u) {
            t = -1;
        }
        if (t != test || stempel != testStempel) {
            test = t;
            testStempel = stempel;
            testSeit = t < 0 ? -1 : uhr;
        }
    }

    /** Eine echte Zielfuehrung beendet den Test; erst ein neuer Auftrag startet wieder einen. */
    void echteRoute() {
        testSeit = -1;
    }

    /** Bis die Datei weg ist oder das Radio neu startet. */
    boolean mithoeren() {
        return test == MITHOEREN;
    }

    /** Testbild oder null. */
    Anzeige testbild(long uhr) {
        if (mithoeren()) {
            return null;
        }
        if (testSeit >= 0 && test >= SCHAU) {
            long t = uhr - testSeit;
            return t >= Schau.DAUER_MS ? null
                : test > SCHAU ? Schau.einzeln(test - SCHAU, t) : Schau.lauf(t);
        }
        return testSeit < 0 || uhr - testSeit >= TEST_MS ? null : test > 0 ? Anzeige.testbild(test - 1)
            : Anzeige.testbild((int) ((uhr - testSeit) / TESTBILD_MS % Anzeige.TESTBILDER));
    }

    /** Nur waehrend etwas gezeigt wird, laeuft der Wechsel weiter. */
    void zeigt(long vergangen) {
        gezeigt = (gezeigt + vergangen) % (WECHSEL_MS * ANZAHL);
    }

    boolean wechselt() {
        return wahl == WECHSEL;
    }

    int nummer() {
        return wahl == WECHSEL ? 1 + (int) (gezeigt / WECHSEL_MS) : wahl;
    }

    /** 0..6, SCHAU, SCHAU + Bildnummer oder MITHOEREN; Unsinn = 0. */
    private static int testDatei(String pfad) {
        FileInputStream in = null;
        try {
            in = new FileInputStream(pfad);
            int art = in.read();
            if (art == 'm') {
                return MITHOEREN;
            }
            if (art == 's') {
                int n = 0;
                int c;
                while ((c = in.read()) >= '0' && c <= '9' && n < SCHAU) {
                    n = n * 10 + c - '0';
                }
                return SCHAU + (n <= Schau.ANZAHL ? n : 0);
            }
        } catch (Throwable t) {
            return 0;
        } finally {
            try {
                if (in != null) {
                    in.close();
                }
            } catch (Throwable t) {
                /* nichts */
            }
        }
        int n = datei(pfad);
        return n > Anzeige.TESTBILDER ? 0 : Math.max(0, n);
    }

    /** 0..6 oder -1 (fehlt, unlesbar, unbekannter Inhalt). */
    private static int datei(String pfad) {
        FileInputStream in = null;
        try {
            File f = new File(pfad);
            if (!f.exists()) {
                return -1;
            }
            in = new FileInputStream(f);
            int c = in.read();
            return c >= '1' && c <= '0' + ANZAHL ? c - '0' : c == 'w' ? WECHSEL : -1;
        } catch (Throwable t) {
            return -1;
        } finally {
            try {
                if (in != null) {
                    in.close();
                }
            } catch (Throwable t) {
                /* nichts */
            }
        }
    }
}
