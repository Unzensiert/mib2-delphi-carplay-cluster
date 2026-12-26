package kombimod.navi;

import java.io.File;
import java.io.FileOutputStream;

/**
 * Protokoll des Navi-Moduls, immer an, nur im RAM (/dev/shmem) und hart begrenzt:
 *   kombimod-navi.log    Zeilen "Sekunden Text", hoechstens LOG_MAX Byte je Radiostart
 *   kombimod-navi.stand  Zusammenfassung, wird ueberschrieben
 * Keine Strassennamen, Anweisungen oder Orte: nur Zustaende, Nummern, Meter und Zaehler.
 * Aufrufe von jedem Thread; Dateien schreibt nur der Arbeitsthread (schreiben). Wirft nie.
 */
final class Bericht {
    static final int LOG_MAX = 49152;
    static final int PUFFER_MAX = 8192;
    static final String VOLL = "Protokoll voll, erst nach einem Radio-Neustart geht es weiter\n";
    static final long STAND_ABSTAND_MS = 2000;

    private final String log;
    private final String stand;
    private final StringBuffer puffer = new StringBuffer();
    private final String[] kombi = new String[64];
    private final int[] gesendet = new int[64];
    private final long[] gezeigtMs = new long[Option.ANZAHL + 1];
    private volatile long uhr;
    private long naechsterStand;
    private int geschrieben = -1;
    private boolean geaendert;
    private boolean voll;

    private int status;
    private int manoever;
    private int andere;
    private long beginn;
    private long ersteNachricht = -1;
    private long letzteNachricht = -1;
    private long groessteLuecke;
    private long ersteAnzeige = -1;
    private int letzterZustand = -1;
    private int letzterIndex = -1;
    private int zeilenStatus;
    private String werk39 = "?";
    private int staus;
    private int zusaetze;
    private String letzterZusatz = "";
    private boolean stau;
    private long[] treiber = new long[4];

    Bericht(String ram) {
        log = ram + "kombimod-navi.log";
        stand = ram + "kombimod-navi.stand";
    }

    synchronized void zeile(String text) {
        geaendert = true;
        if (puffer.length() < PUFFER_MAX) {
            puffer.append(uhr / 1000).append('.').append(uhr / 100 % 10).append(' ').append(text).append('\n');
        }
    }

    /** Neuer Treiberlauf oder neue Verbindung: Zeiten und Zaehler von vorn. */
    synchronized void neueVerbindung() {
        zeile("-- neue Verbindung");
        beginn = uhr;
        status = 0;
        manoever = 0;
        ersteNachricht = -1;
        letzteNachricht = -1;
        groessteLuecke = 0;
        ersteAnzeige = -1;
        letzterZustand = -1;
        letzterIndex = -1;
        zeilenStatus = 0;
        staus = 0;
        letzterZusatz = "";
        stau = false;
    }

    /** Nachrichten kommen nur noch im Wiederholungstakt des iPhones (Beginn/Ende). */
    synchronized void stau(boolean an) {
        stau = an;
        staus += an ? 1 : 0;
        zeile(an ? "STAU: Nachrichten nur noch alle 2 s, Entfernungen veraltet" : "Stau vorbei");
    }

    /** Zaehler aus dem Ringkopf: nachgeholte Pakete, meiste je Weckruf, Grenze erreicht, verworfen. */
    synchronized void treiber(long nachgeholt, long hoechst, long grenze, long verworfen) {
        if (treiber[0] != nachgeholt || treiber[1] != hoechst || treiber[2] != grenze || treiber[3] != verworfen) {
            if (treiber[0] == 0 && nachgeholt > 0) {
                zeile("Treiber holt liegengebliebene Pakete nach");
            }
            if (verworfen != treiber[3] && verworfen > 0) {
                zeile("Treiber verworfen " + verworfen);
            }
            treiber = new long[] {nachgeholt, hoechst, grenze, verworfen};
            geaendert = true;
        }
    }

    private void angekommen() {
        if (ersteNachricht < 0) {
            ersteNachricht = uhr;
        } else {
            groessteLuecke = Math.max(groessteLuecke, uhr - letzteNachricht);
        }
        letzteNachricht = uhr;
    }

    /** 0x5201. felder = Bitmaske der vorhandenen TLV, treiber = Empfangszeit im Treiber (ms). */
    synchronized void status(int zustand, int index, int meter, int felder, long treiber) {
        boolean pause = letzteNachricht >= 0 && uhr - letzteNachricht >= 5000;
        angekommen();
        status++;
        geaendert = true;
        if (zustand != letzterZustand || index != letzterIndex || pause || zeilenStatus < 40 || status % 30 == 0) {
            zeilenStatus++;
            zeile("Status " + zustand + " Schritt " + index + " Meter " + meter + " Felder "
                + Integer.toHexString(felder) + " T" + treiber);
        }
        letzterZustand = zustand;
        letzterIndex = index;
    }

    /** 0x5202. */
    synchronized void manoever(int nr, int typ, int winkel, int felder, long treiber, int linksverkehr) {
        angekommen();
        manoever++;
        if (manoever <= 150) {
            zeile("Manoever " + nr + " Typ " + typ + " Winkel " + winkel + " Felder " + Integer.toHexString(felder)
                + " T" + treiber + " Verkehr " + (linksverkehr < 0 ? "?" : linksverkehr == 1 ? "links" : "rechts"));
        }
    }

    /** Nachrichten, die noch nicht ausgewertet werden (0x5204 Spuren); text ohne Namen, darf leer sein. */
    synchronized void andere(int id, String text) {
        angekommen();
        if (andere++ < 60) {
            zeile("Nachricht " + Integer.toHexString(id) + text);
        }
    }

    /** Felder, die Route noch nicht auswertet: im Status nur bei Aenderung, begrenzt je Radiostart. */
    synchronized void zusatz(boolean istStatus, String text) {
        if (text.length() == 0 || istStatus && text.equals(letzterZusatz) || zusaetze >= 200) {
            return;
        }
        if (istStatus) {
            letzterZusatz = text;
        }
        zusaetze++;
        zeile((istStatus ? "  Status +" : "  Manoever +") + text);
    }

    /** Wert, der ans Kombi geht (nach dem Ersetzen); nur Aenderungen werden zur Zeile. */
    synchronized void kombi(int funktion, String wert) {
        if (funktion < 0 || funktion >= kombi.length) {
            return;
        }
        gesendet[funktion]++;
        if (!wert.equals(kombi[funktion])) {
            kombi[funktion] = wert;
            zeile("Kombi " + funktion + " = " + wert);
        }
    }

    /** Was das Werk bei Funktion 39 (Anzeigeart) gemeldet haette. */
    synchronized void werk39(int wert) {
        String w = String.valueOf(wert);
        if (!w.equals(werk39)) {
            werk39 = w;
            zeile("Werkswert 39 = " + w);
        }
    }

    synchronized void zurueck() {
        for (int i = 0; i < kombi.length; i++) {
            kombi[i] = null;
        }
        zeile("Kombi wieder Werk");
    }

    synchronized void gezeigt(int option, long vergangen) {
        if (ersteAnzeige < 0) {
            ersteAnzeige = uhr;
            zeile("erste Anzeige");
        }
        if (option >= 0 && option < gezeigtMs.length) {
            gezeigtMs[option] += vergangen;
        }
        geaendert = true;
    }

    /** Sekunden seit dem Anstecken. */
    private String sekunden(long ms) {
        return ms < 0 ? "nie" : (ms - beginn) / 1000 + "s";
    }

    private String zusammenfassung(int unstimmig) {
        StringBuffer b = new StringBuffer();
        b.append("Nachrichten: Status ").append(status).append(", Manoever ").append(manoever).append(", andere ")
            .append(andere).append(", unstimmig ").append(unstimmig).append('\n');
        b.append("Erste Nachricht: ").append(sekunden(ersteNachricht)).append(", erste Anzeige: ")
            .append(sekunden(ersteAnzeige)).append(", groesste Pause: ").append(groessteLuecke / 1000).append("s\n");
        b.append("Rueckstau: ").append(staus).append("-mal").append(stau ? ", gerade JA" : "")
            .append(". Treiber: nachgeholt ").append(treiber[0]).append(", hoechstens ").append(treiber[1])
            .append(" je Weckruf, Grenze ").append(treiber[2]).append("-mal, verworfen ").append(treiber[3]).append('\n');
        b.append("Letzter Routenzustand: ").append(letzterZustand).append(" (1 Fuehrung, 6 auf dem Weg zur Route)\n");
        b.append("Gezeigt je Option:");
        for (int i = 1; i < gezeigtMs.length; i++) {
            b.append(' ').append(i).append('=').append(gezeigtMs[i] / 1000).append('s');
        }
        b.append('\n');
        b.append("Werkswert der Anzeigeart (39): ").append(werk39).append('\n');
        b.append("Meldungen ans Kombi:");
        for (int i = 0; i < gesendet.length; i++) {
            if (gesendet[i] > 0) {
                b.append(' ').append(i).append('x').append(gesendet[i]);
            }
        }
        return b.append('\n').toString();
    }

    /** Nur Arbeitsthread. */
    void schreiben(long jetzt, int unstimmig) {
        String neu = null;
        String s = null;
        synchronized (this) {
            uhr = jetzt;
            if (!geaendert || jetzt < naechsterStand) {
                return;
            }
            naechsterStand = jetzt + STAND_ABSTAND_MS;
            geaendert = false;
            if (puffer.length() > 0) {
                neu = puffer.toString();
                puffer.setLength(0);
            }
            s = zusammenfassung(unstimmig);
        }
        try {
            if (geschrieben < 0) {
                File f = new File(log);
                geschrieben = f.exists() ? (int) Math.min(f.length(), LOG_MAX) : 0;
            }
            if (neu != null && !voll) {
                if (geschrieben + neu.length() > LOG_MAX - VOLL.length()) {
                    /* Ab hier passt nichts mehr: einmal sagen statt still zu enden. */
                    voll = true;
                    neu = geschrieben + VOLL.length() <= LOG_MAX ? VOLL : "";
                }
                datei(log, neu, true);
                geschrieben += neu.length();
            }
            datei(stand, voll ? VOLL + s : s, false);
        } catch (Throwable t) {
            /* Protokoll darf nie stoeren. */
        }
    }

    private static void datei(String pfad, String text, boolean anhaengen) {
        FileOutputStream out = null;
        try {
            out = new FileOutputStream(pfad, anhaengen);
            out.write(text.getBytes("UTF-8"));
        } catch (Throwable t) {
            /* nichts */
        } finally {
            try {
                if (out != null) {
                    out.close();
                }
            } catch (Throwable t) {
                /* nichts */
            }
        }
    }
}
