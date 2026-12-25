package kombimod.anruf;

import org.dsi.ifc.carplay.CallState;
import org.dsi.ifc.carplay.DSICarplay;

import kombimod.titel.Text;

/**
 * Unveraenderlicher Schnappschuss der CarPlay-Anrufe, schon in BAP-Werte uebersetzt (max. 7).
 * BAP Telephone CallState (CallState_Status): 0 idle, 1 ringing/waiting, 2 active, 3 dialing,
 * 5 on hold. CallInfo_Status: pbName BAPString(100) -> 99 Byte, telNumber BAPString(41) -> 40 Byte.
 */
final class Anrufe {
    static final int MAX = 7;
    static final int NAME_BYTES = 99;
    static final int NUMMER_BYTES = 40;
    static final int BAP_IDLE = 0;
    static final int BAP_RINGING = 1;
    static final int BAP_ACTIVE = 2;
    static final int BAP_DIALING = 3;
    static final int BAP_ON_HOLD = 5;
    static final int TYP_SPRACHE = 1;

    static final Anrufe KEINE = new Anrufe(new int[MAX], new String[MAX], new String[MAX]);

    final int[] zustand;
    final String[] name;
    final String[] nummer;

    private Anrufe(int[] zustand, String[] name, String[] nummer) {
        for (int i = 0; i < MAX; i++) {
            if (name[i] == null) {
                name[i] = "";
            }
            if (nummer[i] == null) {
                nummer[i] = "";
            }
        }
        this.zustand = zustand;
        this.name = name;
        this.nummer = nummer;
    }

    static int bapZustand(int status, int richtung) {
        switch (status) {
            case DSICarplay.CALLSTATE_ACTIVE:
                return BAP_ACTIVE;
            case DSICarplay.CALLSTATE_HOLDING:
                return BAP_ON_HOLD;
            case DSICarplay.CALLSTATE_CONNECTING:
                return richtung == DSICarplay.CALLDIRECTION_INCOMING ? BAP_RINGING : BAP_DIALING;
            default:
                return BAP_IDLE;
        }
    }

    /** Aus den DSI-Daten; ungueltig, null oder leer ergibt KEINE. Wirft nie. */
    static Anrufe von(CallState[] c, boolean gueltig) {
        try {
            if (!gueltig || c == null) {
                return KEINE;
            }
            int[] z = new int[MAX];
            String[] n = new String[MAX];
            String[] t = new String[MAX];
            int k = 0;
            for (int i = 0; i < c.length && i < 32 && k < MAX; i++) {
                if (c[i] == null) {
                    continue;
                }
                int b = bapZustand(c[i].status, c[i].direction);
                if (b == BAP_IDLE) {
                    continue;
                }
                z[k] = b;
                n[k] = Text.sauber(c[i].callerName, NAME_BYTES);
                t[k] = Text.sauber(c[i].phoneNumber, NUMMER_BYTES);
                k++;
            }
            return k == 0 ? KEINE : new Anrufe(z, n, t);
        } catch (Throwable e) {
            return KEINE;
        }
    }

    boolean leer() {
        return zustand[0] == BAP_IDLE;
    }

    boolean gleich(Anrufe o) {
        if (o == null) {
            return false;
        }
        for (int i = 0; i < MAX; i++) {
            if (zustand[i] != o.zustand[i] || !name[i].equals(o.name[i]) || !nummer[i].equals(o.nummer[i])) {
                return false;
            }
        }
        return true;
    }
}
