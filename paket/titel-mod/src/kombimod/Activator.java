/*
 * kombimod: CarPlay-Musiktitel im Kombi (VW MIB2 Standard Delphi, HMI H25.14.89).
 * Im Auto benutzt seit 25.12.2026. Nur fuer den nicht-kommerziellen Gebrauch.
 */
package kombimod;

import org.osgi.framework.BundleActivator;
import org.osgi.framework.BundleContext;

/**
 * Einstieg des Bundles 57 (bundles.properties, Lateload, letztes Bundle der Liste).
 *
 * Diese Klasse referenziert nur java.* und org.osgi.framework, auch nicht ueber Feld- oder
 * Array-Typen: Der Bundle-Lader der Serie (de.vw.mib.osgi.internal.BundleInfo) faengt nur
 * Exception; ein Error beim Laden einer eigenen Klasse wuerde sonst den Lateload-Thread beenden,
 * bevor das Startup-Ereignis 9 gesendet wird. start() startet nur einen Daemon-Thread und kehrt
 * sofort zurueck; Datei- und SD-Zugriffe, Klassenladen und alles Weitere laufen dort.
 */
public final class Activator implements BundleActivator {
    private volatile Object steuerung;
    private volatile boolean gestoppt;

    public void start(final BundleContext context) {
        try {
            gestoppt = false;
            Thread t = new Thread("kombimod-start") {
                public void run() {
                    try {
                        Object s = Class.forName("kombimod.Steuerung").newInstance();
                        steuerung = s;
                        if (!gestoppt) {
                            s.getClass().getMethod("start", new Class[] {Object.class}).invoke(s, new Object[] {context});
                        }
                    } catch (Throwable e) {
                        notiz("Start: " + e);
                    }
                }
            };
            t.setDaemon(true);
            t.start();
        } catch (Throwable e) {
            notiz("Thread: " + e);
        }
    }

    public void stop(BundleContext context) {
        try {
            gestoppt = true;
            Object s = steuerung;
            steuerung = null;
            if (s != null) {
                s.getClass().getMethod("stop", new Class[0]).invoke(s, new Object[0]);
            }
        } catch (Throwable e) {
            notiz("Stop: " + e);
        }
    }

    private static void notiz(String text) {
        try {
            System.out.println("[kombimod] " + text);
        } catch (Throwable e) {
            /* nichts */
        }
    }
}
