package kombimod;

import org.osgi.framework.BundleContext;

/**
 * Laeuft komplett auf dem Thread "kombimod-start": Schutzpruefungen (Waechter), Modulstart,
 * danach Ueberwachung (Einschwingen nach 60 s, Notschalter alle 2 s, Selbstabschaltung).
 * Alle Zugriffe auf die Modulliste sind synchronisiert.
 */
public final class Steuerung {
    public static final String DATEN = "/extbin/apps/kombimod/";
    public static final String RAM = "/dev/shmem/";
    static final String[][] MODULE = {
        {"titel", "kombimod.titel.Kern"},
        {"anruf", "kombimod.anruf.Kern"},
        {"navi", "kombimod.navi.Kern"},
    };

    /** Abstand der Pruefungen. Einschwingen zaehlt Durchlaeufe, weil die Systemuhr springen kann. */
    static final long RUNDE_MS = 2000;
    /** Nur Tests verkuerzen das. */
    long schlafMs = RUNDE_MS;

    private final Lebenszyklus[] laufend = new Lebenszyklus[MODULE.length];
    private boolean beendet;
    private Waechter waechter;

    public void start(Object ctx) {
        try {
            waechter = new Waechter(DATEN, RAM, Waechter.sdWurzelnAusSystem());
            long jetzt = System.currentTimeMillis();
            for (int i = 0; i < MODULE.length; i++) {
                String m = MODULE[i][0];
                try {
                    String grund = waechter.vorStart(m, jetzt);
                    if (grund != null) {
                        Log.status(m + ": nicht gestartet (" + grund + ")");
                        continue;
                    }
                    Lebenszyklus l = (Lebenszyklus) Class.forName(MODULE[i][1]).newInstance();
                    synchronized (this) {
                        if (beendet) {
                            return;
                        }
                        l.start((BundleContext) ctx);
                        laufend[i] = l;
                    }
                    Log.status(m + ": gestartet");
                } catch (Throwable t) {
                    Log.status(m + ": Start fehlgeschlagen: " + t);
                }
            }
            ueberwachen();
        } catch (Throwable t) {
            Log.status("Steuerung: " + t);
            stop();
        }
    }

    private void ueberwachen() {
        int runden = 0;
        boolean geschwungen = false;
        while (true) {
            try {
                Thread.sleep(schlafMs);
                runden++;
            } catch (Throwable t) {
                /* weiter */
            }
            boolean notschalter = waechter.notschalter();
            boolean einschwingen = !geschwungen && runden >= Waechter.EINSCHWING_MS / RUNDE_MS;
            boolean irgendeins = false;
            synchronized (this) {
                if (beendet) {
                    return;
                }
                for (int i = 0; i < laufend.length; i++) {
                    Lebenszyklus l = laufend[i];
                    if (l == null) {
                        continue;
                    }
                    try {
                        if (notschalter) {
                            laufend[i] = null;
                            l.stop("Notschalter auf SD-Karte");
                        } else if (!l.laeuft()) {
                            laufend[i] = null;
                            l.stop("selbst abgeschaltet");
                            waechter.abschalten(MODULE[i][0], "Modul hat sich selbst abgeschaltet");
                        } else {
                            irgendeins = true;
                            if (einschwingen) {
                                waechter.eingeschwungen(MODULE[i][0]);
                                Log.status(MODULE[i][0] + ": eingeschwungen");
                            }
                        }
                    } catch (Throwable t) {
                        laufend[i] = null;
                        Log.status("Ueberwachung " + MODULE[i][0] + ": " + t);
                        try {
                            l.stop("Fehler in der Ueberwachung");
                        } catch (Throwable u) {
                            /* nichts */
                        }
                    }
                }
            }
            if (einschwingen) {
                geschwungen = true;
            }
            if (!irgendeins) {
                return;
            }
        }
    }

    public synchronized void stop() {
        beendet = true;
        for (int i = 0; i < laufend.length; i++) {
            Lebenszyklus l = laufend[i];
            laufend[i] = null;
            if (l != null) {
                try {
                    l.stop("Bundle gestoppt");
                } catch (Throwable t) {
                    Log.status("stop: " + t);
                }
            }
        }
    }
}
