package kombimod;

/**
 * Nachstellung "Systemuhr beginnt bei jedem Start wieder am 01.02.2015 07:00 UTC" mit den echten
 * Klassen Waechter und Steuerung. Ausgabe: je Fall, ab welchem Start welches Modul aus ist.
 * Aufruf: java kombimod.Nachstellung
 */
public final class Nachstellung {
    static final long SEK = Radio.SEK;
    static final long MIN = Radio.MIN;
    static final long STD = Radio.STD;
    static final long TAG = Radio.TAG;

    /** Ein Schritt: {Pause vor dem Start, Laufzeit, Anzeige ab (-1 keine), Anzeigedauer}. */
    static long[] kurz(long pause) {
        return new long[] {pause, 30 * SEK, -1, 0};
    }

    static long[] normal(long pause) {
        return new long[] {pause, 5 * MIN, -1, 0};
    }

    /** Fahrt von 10 min, Anzeige beginnt 30 s vor dem Ausschalten. */
    static long[] anzeigeBisAus(long pause) {
        return new long[] {pause, 10 * MIN, 10 * MIN - 30 * SEK, 10 * MIN};
    }

    /** Fahrt von 10 min, Route ab Minute 1 fuer 8 Minuten gezeigt. */
    static long[] mitRoute(long pause) {
        return new long[] {pause, 10 * MIN, MIN, 8 * MIN};
    }

    /** Fahrt von 10 min, 20 s Anzeige, regulaer zurueckgenommen, Radio bleibt an. */
    static long[] kurzeAnzeige(long pause) {
        return new long[] {pause, 10 * MIN, MIN, 20 * SEK};
    }

    static String lauf(String name, boolean kaputt, long[][] muster, int wiederholungen) throws Exception {
        Radio r = new Radio(kaputt).alleAn();
        try {
            String[] ausBei = new String[3];
            int n = 0;
            for (int w = 0; w < wiederholungen; w++) {
                for (int i = 0; i < muster.length; i++) {
                    long[] m = muster[i];
                    r.start(m[0]);
                    n++;
                    for (int k = 0; k < 3; k++) {
                        if (r.grund[k] != null && ausBei[k] == null) {
                            ausBei[k] = "Start " + n + " (" + r.grund[k] + ")";
                        }
                    }
                    if (m.length > 4) {
                        r.laufen(m[1], true);
                    } else {
                        r.fahrt(m[1], m[2], m[3]);
                    }
                }
            }
            StringBuffer b = new StringBuffer();
            b.append(name).append(": ").append(n).append(" Starts -> ");
            boolean alle = true;
            for (int k = 0; k < 3; k++) {
                alle &= ausBei[k] == null;
            }
            if (alle) {
                b.append("alles bleibt an");
            } else {
                for (int k = 0; k < 3; k++) {
                    b.append(Radio.M[k]).append(ausBei[k] == null ? " laeuft immer" : " zuerst nicht gestartet bei " + ausBei[k])
                        .append(k < 2 ? "; " : "");
                }
            }
            b.append("  [Ende: ").append(r.stand()).append("]");
            return b.toString();
        } finally {
            r.weg();
        }
    }

    static void zeile(String s) {
        System.out.println(s);
    }

    public static void main(String[] a) throws Exception {
        zeile("Uhr des Mods am 01.02.2015 07:00:00 UTC = " + Radio.T2015 + " ms");
        for (int u = 0; u < 2; u++) {
            boolean k = u == 0;
            zeile("");
            zeile(k ? "===== UHR FALSCH: jeder Start beginnt am 01.02.2015 07:00 UTC ====="
                : "===== UHR RICHTIG: Dezember 2026, laeuft durch =====");
            zeile(lauf("a1 50 normale Starts (5 min), Pausen 1 min / 2 h / 3 Tage", k,
                new long[][] {normal(MIN), normal(2 * STD), normal(3 * TAG)}, 17));
            zeile(lauf("a2 50 Starts von je 62 s (31 Durchlaeufe), 3 Tage Abstand", k,
                new long[][] {{3 * TAG, 62 * SEK, -1, 0}}, 50));
            zeile(lauf("a3 Starts von je 58 s (29 Durchlaeufe), 3 Tage Abstand", k,
                new long[][] {{3 * TAG, 58 * SEK, -1, 0}}, 6));
            zeile(lauf("b1 nur kurze Starts (30 s), 3 Tage Abstand", k, new long[][] {kurz(3 * TAG)}, 6));
            zeile(lauf("b2 kurz, kurz, normal (3 Tage Abstand), 10-mal", k,
                new long[][] {kurz(3 * TAG), kurz(3 * TAG), normal(3 * TAG)}, 10));
            zeile(lauf("b3 kurz, normal im Wechsel, 20-mal", k, new long[][] {kurz(3 * TAG), normal(3 * TAG)}, 20));
            zeile(lauf("b4 kurze Starts (30 s), Abstand 11 Minuten", k, new long[][] {kurz(11 * MIN)}, 6));
            zeile(lauf("b5 kurze Starts (30 s), Abstand 1 Minute (Neustart ueber den Knopf)", k,
                new long[][] {kurz(MIN)}, 6));
            zeile(lauf("b6 echte Absturzschleife: Absturz nach 20 s, sofortiger Neustart", k,
                new long[][] {{0, 20 * SEK, -1, 0}}, 6));
            zeile(lauf("c1 Radio aus in den ersten 60 s Anzeige, 3 Tage Abstand", k,
                new long[][] {anzeigeBisAus(3 * TAG)}, 6));
            zeile(lauf("c2 wie c1, dazwischen je 2 normale Fahrten OHNE Navi", k,
                new long[][] {anzeigeBisAus(3 * TAG), normal(3 * TAG), normal(3 * TAG)}, 6));
            zeile(lauf("c3 wie c1, dazwischen je 1 Fahrt mit Route (8 min gezeigt)", k,
                new long[][] {anzeigeBisAus(3 * TAG), mitRoute(3 * TAG)}, 10));
            zeile(lauf("c4 wie c1, zweimal, dann Fahrt mit 20 s Anzeige und regulaerer Ruecknahme", k,
                new long[][] {anzeigeBisAus(3 * TAG), anzeigeBisAus(3 * TAG), kurzeAnzeige(3 * TAG)}, 10));
            zeile(lauf("c5 wie c1, Abstand 5 Minuten", k, new long[][] {anzeigeBisAus(5 * MIN)}, 6));
            zeile(lauf("e1 lange Fahrt 2,5 h, Anzeige beginnt 20 s vor dem Aus (Marke 09:30, naechster Start 07:00), 3 Tage", k,
                new long[][] {{3 * TAG, 150 * MIN, 150 * MIN - 20 * SEK, STD}}, 6));
            zeile(lauf("b7 kurze Starts (30 s), 3 Tage Abstand, Bundle wird vorher ordentlich gestoppt", k,
                new long[][] {{3 * TAG, 30 * SEK, -1, 0, 1}}, 6));
            probe(k);
            hmi(k);
            schleife(k, 0, "x1 Dauer-Absturz 20 s nach dem Start, sofortiger Neustart (titel)");
            schleife(k, 2, "x2 Dauer-Absturz beim Anzeigen, sofortiger Neustart (navi)");
            schleifeTage(k, "x3 nur noch kurze Starts (30 s) mit 3 Tagen Abstand (titel)");
        }
        zeile("");
        zeile("===== UHR WECHSELT =====");
        wechsel(false, true, 3 * TAG, "g1 Marke mit richtiger Uhr (2026) geschrieben, naechster Start mit falscher Uhr (2015), 3 Tage spaeter");
        wechsel(true, false, 3 * TAG, "g2 Marke mit falscher Uhr (2015) geschrieben, naechster Start mit richtiger Uhr (2026), 3 Tage spaeter");
        wechsel(true, false, 0, "g3 wie g2, aber sofortiger Neustart (Absturz)");
    }

    /** d: Probestart nach install.sh / aktualisieren.sh. */
    static void probe(boolean k) throws Exception {
        Radio r = new Radio(k);
        try {
            r.schreibe("titel-an", "an");
            r.schreibe("anruf-an", "an");
            r.schreibe("navi-probe", "probe");
            r.start(MIN).laufen(3 * MIN);
            String s = "d1 Probestart navi 3 min: probe-ok=" + r.da("navi-probe-ok") + ", probe verbraucht=" + !r.da("navi-probe");
            r.start(3 * TAG);
            s += "; naechster Start ohne aktivieren: " + r.grund[2];
            r.laufen(3 * MIN);
            r.schreibe("navi-an", "an");
            r.start(3 * TAG).laufen(3 * MIN);
            zeile(s + "; nach aktivieren: " + (r.grund[2] == null ? "gestartet" : r.grund[2]) + "  [" + r.stand() + "]");
        } finally {
            r.weg();
        }
        r = new Radio(k);
        try {
            r.schreibe("navi-probe", "probe");
            r.start(MIN).laufen(30 * SEK);
            String s = "d2 Probestart navi nur 30 s: probe-ok=" + r.da("navi-probe-ok") + ", probe verbraucht=" + !r.da("navi-probe");
            r.start(3 * TAG);
            zeile(s + "; naechster Start (3 Tage): " + r.grund[2] + "  [" + r.stand() + "]");
        } finally {
            r.weg();
        }
        /* Drei Probestarts, die jeweils zu kurz waren (install.sh loescht die Zaehler dazwischen NICHT in diesem Fall:
           hier ohne erneutes install.sh, nur neue Probe-Datei wie aktualisieren.sh ohne Loeschen). */
    }

    /** Neustart der Bedienoberflaeche im selben Boot. */
    static void hmi(boolean k) throws Exception {
        Radio r = new Radio(k).alleAn();
        try {
            r.start(MIN).laufen(20 * SEK);
            r.hmiNeustart(10 * SEK);
            zeile("h1 Bedienoberflaeche startet im selben Boot nach 20 s neu: titel " + r.grund[0] + "  [" + r.stand() + "]");
        } finally {
            r.weg();
        }
        r = new Radio(k).alleAn();
        try {
            r.start(MIN).laufen(5 * MIN);
            r.hmiNeustart(10 * SEK);
            zeile("h2 Bedienoberflaeche startet im selben Boot nach 5 min neu: titel "
                + (r.grund[0] == null ? "gestartet" : r.grund[0]) + "  [" + r.stand() + "]");
        } finally {
            r.weg();
        }
    }

    /**
     * Modul k stuerzt bei jedem Start ab, an dem es laeuft (k = 2: beim Anzeigen nach 3 min, sonst nach 20 s),
     * das Radio startet sofort neu. @return {Abstuerze gesamt, laengste Folge, Start, ab dem endgueltig aus (0 = nie)}.
     */
    static int[] absturzschleife(Radio r, int k, int starts, long pause) throws Exception {
        int gesamt = 0;
        int folge = 0;
        int laengste = 0;
        int aus = 0;
        for (int i = 1; i <= starts; i++) {
            r.start(pause);
            if (r.grund[k] == null) {
                gesamt++;
                folge++;
                laengste = Math.max(laengste, folge);
            } else {
                folge = 0;
            }
            if (aus == 0 && r.da(Radio.M[k] + "-aus-grund")) {
                aus = i;
            }
            if (k == 2) {
                r.fahrt(3 * MIN, 3 * MIN - 20 * SEK, MIN);
            } else {
                r.laufen(20 * SEK);
            }
        }
        return new int[] {gesamt, laengste, aus};
    }

    static void schleife(boolean k, int modul, String name) throws Exception {
        Radio r = new Radio(k).alleAn();
        try {
            int[] e = absturzschleife(r, modul, 20, 0);
            zeile(name + ": Abstuerze gesamt " + e[0] + ", laengste Folge " + e[1] + ", "
                + (e[2] == 0 ? "NIE endgueltig aus" : "endgueltig aus ab Start " + e[2]) + "  [" + r.stand() + "]");
        } finally {
            r.weg();
        }
    }

    static void schleifeTage(boolean k, String name) throws Exception {
        Radio r = new Radio(k).alleAn();
        try {
            int[] e = absturzschleife(r, 0, 20, 3 * TAG);
            zeile(name + ": Starts mit Modul " + e[0] + ", laengste Folge " + e[1] + ", "
                + (e[2] == 0 ? "nie endgueltig aus" : "endgueltig aus ab Start " + e[2]) + "  [" + r.stand() + "]");
        } finally {
            r.weg();
        }
    }

    static void wechsel(boolean erst, boolean dann, long pause, String name) throws Exception {
        Radio r = new Radio(erst).alleAn();
        try {
            r.start(MIN).laufen(20 * SEK);
            r.uhrKaputt = dann;
            r.start(pause);
            zeile(name + ": [" + r.stand() + "]");
        } finally {
            r.weg();
        }
    }
}
