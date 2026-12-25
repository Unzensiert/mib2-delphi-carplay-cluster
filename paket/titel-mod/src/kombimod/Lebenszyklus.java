package kombimod;

import org.osgi.framework.BundleContext;

/** Ein Modul (Titel, Anruf). Trennt den Aktivator von allen Klassen, die Serienklassen benutzen. */
public interface Lebenszyklus {
    void start(BundleContext context) throws Exception;

    /** Abschalten und Serienzustand wiederherstellen; darf nie werfen. */
    void stop(String grund);

    /** false, sobald sich das Modul selbst abgeschaltet hat (Fehlerzaehler, Notschalter). */
    boolean laeuft();
}
