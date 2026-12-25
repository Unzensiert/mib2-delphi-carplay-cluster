package kombimod;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.StringTokenizer;

/**
 * Schutzlogik, nur java.*: Notschalter, Schreibtest, Probestart, Absturzzaehler.
 *
 * Dateien im Datenordner (Standard /extbin/apps/kombimod/), je Modul m:
 *   m-an          dauerhaft eingeschaltet (legt aktivieren.sh an, nur nach erfolgreichem Probestart)
 *   m-probe       genau ein Probestart (legt install.sh an; wird beim Start sofort geloescht)
 *   m-probe-ok    der Probestart lief 60 s ohne Neustart der HMI
 *   m-busy        dieser Start ist noch nicht eingeschwungen (Inhalt: Startzeit in ms)
 *   m-fehlstarts  Anzahl nicht eingeschwungener Starts in Folge
 *   m-zeigt-busy  erstes Anzeigen im Kombi laeuft und ist noch nicht ueberstanden (Zeit in ms)
 *   m-zeigt-fehl  Anzahl Starts in Folge, die waehrend/kurz nach dem ersten Anzeigen endeten
 *   m-aus-grund   warum sich das Modul abgeschaltet hat
 * RAM (/dev/shmem): kombimod-m-lief (Modul lief in diesem Boot), kombimod-m-ok (eingeschwungen).
 */
public final class Waechter {
    public static final String NOTSCHALTER = "kombimod-aus";
    public static final int MAX_FEHLSTARTS = 3;
    /** Ein nicht eingeschwungener Start zaehlt nur, wenn der naechste Start binnen 10 min folgt. */
    public static final long FOLGE_MS = 600000L;
    public static final long EINSCHWING_MS = 60000L;

    private final String daten;
    private final String ram;
    private final String[] sdWurzeln;

    public Waechter(String daten, String ram, String[] sdWurzeln) {
        this.daten = daten.endsWith("/") ? daten : daten + "/";
        this.ram = ram.endsWith("/") ? ram : ram + "/";
        this.sdWurzeln = sdWurzeln;
    }

    /** SD-Wurzeln aus der Werks-Systemeigenschaft (runHMI.sh: /sdc1;/sdc2). */
    public static String[] sdWurzelnAusSystem() {
        String w = null;
        try {
            w = System.getProperty("ConfigurationManager.SdRoots");
        } catch (Throwable t) {
            /* ignorieren */
        }
        if (w == null || w.trim().length() == 0) {
            w = "/sdc1;/sdc2";
        }
        StringTokenizer st = new StringTokenizer(w, ";");
        String[] r = new String[Math.min(st.countTokens(), 8)];
        for (int i = 0; i < r.length; i++) {
            r[i] = st.nextToken().trim();
        }
        return r;
    }

    public boolean notschalter() {
        for (int i = 0; i < sdWurzeln.length; i++) {
            try {
                if (sdWurzeln[i].length() > 0 && new File(sdWurzeln[i], NOTSCHALTER).exists()) {
                    return true;
                }
            } catch (Throwable t) {
                /* ignorieren */
            }
        }
        return false;
    }

    public boolean beschreibbar() {
        File t = new File(daten + ".schreibtest");
        boolean ok = schreiben(t.getPath(), "x") && t.exists();
        loeschen(t.getPath());
        return ok;
    }

    /**
     * Entscheidet beim Bundle-Start, ob Modul m laufen darf, und fuehrt die Zaehler.
     * @return null = starten, sonst der Grund, warum nicht.
     */
    public String vorStart(String m, long jetzt) {
        if (notschalter()) {
            return "Notschalter auf SD-Karte";
        }
        if (!new File(daten).isDirectory()) {
            return "Datenordner fehlt";
        }
        if (!beschreibbar()) {
            return "Datenordner nicht beschreibbar";
        }
        if (existiert(daten + m + "-aus-grund")) {
            return "abgeschaltet: " + lesen(daten + m + "-aus-grund");
        }
        String an = daten + m + "-an";
        String probe = daten + m + "-probe";
        String busy = daten + m + "-busy";
        String zaehler = daten + m + "-fehlstarts";
        /* HMI im selben Boot neu gestartet, waehrend das Modul lief und noch nicht eingeschwungen war. */
        if (existiert(ram + "kombimod-" + m + "-lief") && !existiert(ram + "kombimod-" + m + "-ok")) {
            return abschalten(m, "HMI-Neustart vor dem Einschwingen");
        }
        if (existiert(busy)) {
            long t = zahl(lesen(busy), -1);
            boolean folge = t < 0 || jetzt < t || jetzt - t < FOLGE_MS;
            if (folge) {
                int n = (int) zahl(lesen(zaehler), 0) + 1;
                schreiben(zaehler, String.valueOf(n));
                if (n >= MAX_FEHLSTARTS) {
                    return abschalten(m, n + " Starts in Folge nicht eingeschwungen");
                }
            } else {
                loeschen(zaehler);
            }
            loeschen(busy);
        }
        /* Eigener Zaehler fuer Abstuerze beim Anzeigen: das Einschwingen (60 s) ist dann oft laengst vorbei.
           Dauerhaft, weil nach einem Absturz der HMI vermutlich das ganze Geraet neu startet (RAM leer). */
        String zeigt = daten + m + "-zeigt-busy";
        if (existiert(zeigt)) {
            long t = zahl(lesen(zeigt), -1);
            if (t < 0 || jetzt < t || jetzt - t < FOLGE_MS) {
                int n = (int) zahl(lesen(daten + m + "-zeigt-fehl"), 0) + 1;
                schreiben(daten + m + "-zeigt-fehl", String.valueOf(n));
                if (n >= MAX_FEHLSTARTS) {
                    return abschalten(m, n + " Abstuerze in Folge beim Anzeigen");
                }
            } else {
                loeschen(daten + m + "-zeigt-fehl");
            }
            loeschen(zeigt);
        }
        boolean istProbe = false;
        if (!existiert(an)) {
            if (!existiert(probe)) {
                return "nicht eingeschaltet";
            }
            loeschen(probe);
            if (existiert(probe)) {
                return "Probe-Datei nicht loeschbar";
            }
            istProbe = true;
        }
        if (!schreiben(busy, String.valueOf(jetzt))) {
            return "Startmarke nicht schreibbar";
        }
        schreiben(ram + "kombimod-" + m + "-lief", istProbe ? "probe" : "an");
        loeschen(ram + "kombimod-" + m + "-ok");
        return null;
    }

    /** Nach EINSCHWING_MS ohne Neustart: Zaehler zuruecksetzen, Probestart bestaetigen. */
    public void eingeschwungen(String m) {
        schreiben(ram + "kombimod-" + m + "-ok", "ok");
        loeschen(daten + m + "-busy");
        loeschen(daten + m + "-fehlstarts");
        if ("probe".equals(lesen(ram + "kombimod-" + m + "-lief"))) {
            schreiben(daten + m + "-probe-ok", "ok");
        }
    }

    /** Unmittelbar vor dem ersten Anzeigen. false = Marke nicht sicher geschrieben, dann nicht anzeigen. */
    public boolean zeigtBeginn(String m, long jetzt) {
        FileOutputStream out = null;
        try {
            out = new FileOutputStream(daten + m + "-zeigt-busy");
            out.write((jetzt + "\n").getBytes("UTF-8"));
            out.flush();
            out.getFD().sync();
            return true;
        } catch (Throwable t) {
            /* Halbe Marke nicht liegen lassen, sonst zaehlt sie beim naechsten Start als Absturz. */
            schliessen(out);
            loeschen(daten + m + "-zeigt-busy");
            return false;
        } finally {
            schliessen(out);
        }
    }

    /** Anzeigen ueberstanden oder regulaer zurueckgenommen. */
    public void zeigtUeberstanden(String m) {
        loeschen(daten + m + "-zeigt-busy");
        loeschen(daten + m + "-zeigt-fehl");
    }

    public String abschalten(String m, String grund) {
        loeschen(daten + m + "-an");
        loeschen(daten + m + "-probe");
        loeschen(daten + m + "-probe-ok");
        zeigtUeberstanden(m);
        schreiben(daten + m + "-aus-grund", grund);
        return grund;
    }

    /* ---------- kleine Dateihelfer, werfen nie ---------- */

    static boolean existiert(String p) {
        try {
            return new File(p).exists();
        } catch (Throwable t) {
            return false;
        }
    }

    static long zahl(String s, long standard) {
        if (s == null) {
            return standard;
        }
        String t = s.trim();
        if (t.length() == 0 || t.length() > 19) {
            return standard;
        }
        for (int i = 0; i < t.length(); i++) {
            if (t.charAt(i) < '0' || t.charAt(i) > '9') {
                return standard;
            }
        }
        try {
            return Long.parseLong(t);
        } catch (Throwable e) {
            return standard;
        }
    }

    static String lesen(String p) {
        FileInputStream in = null;
        try {
            File f = new File(p);
            if (!f.exists() || f.length() > 256) {
                return null;
            }
            in = new FileInputStream(f);
            byte[] b = new byte[256];
            int n = 0;
            int r;
            while (n < b.length && (r = in.read(b, n, b.length - n)) > 0) {
                n += r;
            }
            return new String(b, 0, n, "UTF-8").trim();
        } catch (Throwable t) {
            return null;
        } finally {
            schliessen(in);
        }
    }

    static boolean schreiben(String p, String text) {
        FileOutputStream out = null;
        try {
            out = new FileOutputStream(p);
            out.write((text + "\n").getBytes("UTF-8"));
            return true;
        } catch (Throwable t) {
            return false;
        } finally {
            schliessen(out);
        }
    }

    static void loeschen(String p) {
        try {
            new File(p).delete();
        } catch (Throwable t) {
            /* ignorieren */
        }
    }

    private static void schliessen(Object o) {
        try {
            if (o instanceof FileInputStream) {
                ((FileInputStream) o).close();
            } else if (o instanceof FileOutputStream) {
                ((FileOutputStream) o).close();
            }
        } catch (Throwable t) {
            /* ignorieren */
        }
    }
}
