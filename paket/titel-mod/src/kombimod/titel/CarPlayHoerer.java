package kombimod.titel;

import org.dsi.ifc.carplay.AppState;
import org.dsi.ifc.carplay.CallState;
import org.dsi.ifc.carplay.DSICarplayListener;
import org.dsi.ifc.carplay.DeviceInfo;
import org.dsi.ifc.carplay.PlaybackInfo;
import org.dsi.ifc.carplay.Resource;
import org.dsi.ifc.carplay.TelephonyState;
import org.dsi.ifc.carplay.TrackData;
import org.dsi.ifc.global.ResourceLocator;

/**
 * Eigener DSI-Listener, aufgerufen vom Delphi-Notifier-Thread. Der ListenerContainer faengt keine
 * Ausnahmen je Listener; eine Ausnahme hier wuerde nachfolgende Serienlistener ueberspringen.
 * Darum: nur Felder setzen (keine Datei-, Log- oder HMI-Aufrufe), alles in try/catch(Throwable).
 */
final class CarPlayHoerer implements DSICarplayListener {
    private static final int GUELTIG = 1;
    private final Kern kern;
    private final int generation;

    CarPlayHoerer(Kern kern, int generation) {
        this.kern = kern;
        this.generation = generation;
    }

    public void updateNowPlayingData(TrackData d, int gueltig) {
        try {
            if (kern.aboGeneration != generation) {
                return;
            }
            boolean ok = d != null && gueltig == GUELTIG;
            /* Ein Objekt, eine volatile Zuweisung: atomarer Schnappschuss, keine fremden Objekte behalten. */
            kern.dsiTitel = ok ? new String[] {d.title, d.artist, d.album} : Kern.UNGUELTIG;
        } catch (Throwable t) {
            try {
                kern.fehler++;
            } catch (Throwable u) {
                /* nichts */
            }
        }
    }

    public void updatePlaybackState(PlaybackInfo p, int gueltig) {
        try {
            if (kern.aboGeneration != generation) {
                return;
            }
            kern.dsiStatus = new Integer(p != null && gueltig == GUELTIG ? p.status : -1);
        } catch (Throwable t) {
            try {
                kern.fehler++;
            } catch (Throwable u) {
                /* nichts */
            }
        }
    }

    public void asyncException(int a, String b, int c) {
    }

    public void updateMode(Resource[] r, AppState[] s, int g) {
    }

    public void responseModeChange(Resource[] r, AppState[] s, int g) {
    }

    public void requestBTDeactivation(String s, int g) {
    }

    public void updateDeviceInfo(DeviceInfo d, int g) {
    }

    public void updateCallState(CallState[] c, int g) {
    }

    public void updateTelephonyState(TelephonyState t, int g) {
    }

    public void updatePlayposition(int p, int g) {
    }

    public void updateCoverArtUrl(ResourceLocator r, int g) {
    }

    public void updateTextInputState(int s, int g) {
    }

    public void duckAudio(int a, double d) {
    }

    public void unduckAudio(int a) {
    }

    public void oemAppSelected() {
    }

    public void updateMainAudioType(int a, int g) {
    }
}
