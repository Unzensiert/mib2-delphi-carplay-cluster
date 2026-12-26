package kombimod.navi;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Spurhinweise des iPhones (0x5204), nach ihrer eigenen Nummer gemerkt, denn sie kommen im Voraus und meist nur einmal.
 * Welcher gilt und ob er zu sehen ist, sagt allein der Status (0x5201, Felder 16 und 18), nicht die Entfernung.
 * Unstimmiges ergibt keine Spuren: Lieber keine als falsche. Nur vom Arbeitsthread benutzen, wirft nie.
 */
final class Spuren {
    static final int[] KEINE = new int[0];
    /** Das Kombi zeigt hoechstens sechs. */
    static final int HOECHSTENS = 6;
    /** Kurze Aussetzer ueberbruecken, sonst flackert die Zeile. */
    static final long HALTEN_MS = 2000;
    private static final int SPEICHER = 64;
    private static final int LESEN_MAX = 16;
    private static final int KEIN_WINKEL = Route.KEIN_WINKEL;

    /** Nummer -> {Integer laufende Empfangsnummer, int[] Spuren}. */
    private final Map hinweise = new HashMap();
    private int empfangen;
    private int aktuell = -1;
    private boolean zeigen;
    /** Seit dem letzten Manoeverwechsel hat das iPhone etwas zu den Spuren gesagt (Feld 16 oder 18). */
    private boolean bestaetigt;
    private int[] letzte = KEINE;
    /** Zu welchem Hinweis das Ueberbrueckte gehoert. */
    private int letzteNr = -1;
    private long letztesMal;

    /** Neue Verbindung oder verlorene Nachrichten: Gemerktes koennte veraltet sein. */
    void leeren() {
        hinweise.clear();
        routeEnde();
    }

    /**
     * Neuberechnung: nur die Auswahl vergessen. Die Hinweise bleiben, denn das iPhone schickt schon gelieferte nicht noch
     * einmal (Angabe aus zerlegtem iOS, nicht selbst gemessen). Gezeigt wird erst wieder, was der Status neu nennt.
     */
    void routeEnde() {
        aktuell = -1;
        zeigen = false;
        bestaetigt = false;
        letzte = KEINE;
        letzteNr = -1;
    }

    /** 0x5201: 16 aktueller Hinweis, 18 jetzt zeigen. Fehlt ein Feld, gilt der alte Wert; ein kaputtes heisst "nichts". */
    void status(byte[] b, int start, int len) {
        int ende = start + len;
        for (int p = start; ende - p >= 4;) {
            int l = Ringleser.u16(b, p);
            int id = Ringleser.u16(b, p + 2);
            if (l < 4 || l > ende - p) {
                return;
            }
            bestaetigt |= id == 16 || id == 18;
            if (id == 16) {
                int nr = l == 6 ? Ringleser.u16(b, p + 4) : 0xFFFF;
                aktuell = nr == 0xFFFF ? -1 : nr;
            } else if (id == 18) {
                zeigen = l == 5 && b[p + 4] == 1;
            }
            p += l;
        }
    }

    /** 0x5204. Ein neuer Inhalt zur selben Nummer ersetzt den alten, auch wenn er unbrauchbar ist. */
    void hinweis(byte[] b, int start, int len) {
        int nr = -1;
        int[][] s = new int[LESEN_MAX][];
        boolean gut = b != null && start >= 0 && len >= 0 && len <= b.length - start;
        int ende = start + len;
        int p = start;
        while (gut && p < ende) {
            if (ende - p < 4) {
                gut = false;
                break;
            }
            int l = Ringleser.u16(b, p);
            int id = Ringleser.u16(b, p + 2);
            if (l < 4 || l > ende - p) {
                gut = false;
                break;
            }
            if (id == 1 && l == 6) {
                nr = Ringleser.u16(b, p + 4);
            } else if (id == 2) {
                gut = spur(b, p + 4, l - 4, s);
            }
            p += l;
        }
        if (nr < 0 || nr == 0xFFFF) {
            /* Unklar, welcher Hinweis das war: nichts Altes mehr glauben. */
            leeren();
            return;
        }
        Integer k = new Integer(nr);
        if (hinweise.size() >= SPEICHER && !hinweise.containsKey(k)) {
            platzMachen();
        }
        hinweise.put(k, new Object[] {new Integer(empfangen++), gut ? ordnen(s) : KEINE});
        if (nr == letzteNr) {
            letzte = KEINE; /* neuer Inhalt: das Ueberbrueckte ist ueberholt */
        }
    }

    /** Eine Spur an ihren Platz: {Richtung, Nebenrichtung oder -1, Empfehlung}. */
    private static boolean spur(byte[] b, int start, int len, int[][] s) {
        int platz = -1;
        int empfehlung = 0;
        int erster = KEIN_WINKEL;
        int anderer = KEIN_WINKEL;
        int hervor = KEIN_WINKEL;
        boolean hervorDa = false;
        int ende = start + len;
        for (int p = start; p < ende;) {
            if (ende - p < 4) {
                return false;
            }
            int l = Ringleser.u16(b, p);
            int id = Ringleser.u16(b, p + 2);
            if (l < 4 || l > ende - p) {
                return false;
            }
            if (id == 0) {
                if (l != 6 || platz >= 0) {
                    return false;
                }
                platz = Ringleser.u16(b, p + 4);
            } else if (id == 1) {
                if (l != 5) {
                    return false;
                }
                empfehlung = b[p + 4];
            } else if (id == 2 || id == 3) {
                if ((l & 1) != 0 || id == 3 && (l != 6 || hervorDa)) {
                    return false;
                }
                hervorDa |= id == 3;
                for (int i = p + 4; i + 1 < p + l; i += 2) {
                    int w = (short) Ringleser.u16(b, i);
                    if (w < -180 || w > 180) {
                        continue;
                    }
                    if (id == 3) {
                        hervor = w;
                    } else if (erster == KEIN_WINKEL) {
                        erster = w;
                    } else if (anderer == KEIN_WINKEL) {
                        anderer = w;
                    }
                }
            }
            p += l;
        }
        if (platz < 0 || platz >= s.length || s[platz] != null) {
            return false;
        }
        int haupt = richtung(hervor != KEIN_WINKEL ? hervor : erster);
        int neben = richtung(erster);
        if (neben == haupt || neben == 255) {
            neben = richtung(anderer);
        }
        s[platz] = new int[] {haupt, neben == 255 || neben == haupt ? -1 : neben,
            empfehlung == 1 || empfehlung == 2 ? empfehlung : 0};
        return true;
    }

    /** 45-Grad-Stufen; 255 = keine. Zurueck (128) zeichnet das Kombi bei Pfeilen nicht: scharf zur selben Seite. */
    static int richtung(int winkel) {
        if (winkel < -180 || winkel > 180) {
            return 255;
        }
        int r = (int) Math.floor(-winkel / 45.0 + 0.5) * 32 & 0xFF;
        return r != 128 ? r : winkel > 0 ? 160 : 96;
    }

    /** Lueckenlos von links nach rechts; zu viele: erst nicht empfohlene links weg, dann rechts (wie das Werk). */
    private static int[] ordnen(int[][] s) {
        int n = 0;
        while (n < s.length && s[n] != null) {
            n++;
        }
        for (int i = n; i < s.length; i++) {
            if (s[i] != null) {
                return KEINE;
            }
        }
        int ab = 0;
        while (n - ab > HOECHSTENS && s[ab][2] == 0) {
            ab++;
        }
        for (int i = ab + HOECHSTENS; i < n; i++) {
            if (s[i][2] != 0) {
                return KEINE; /* eine empfohlene Spur fiele weg */
            }
        }
        n = Math.min(n - ab, HOECHSTENS);
        int[] r = new int[n * 3];
        for (int i = 0; i < n; i++) {
            System.arraycopy(s[ab + i], 0, r, i * 3, 3);
        }
        return r;
    }

    /** Der am laengsten nicht empfangene geht. Nicht nach Nummer: Nach einer Neuberechnung zaehlt sie wieder ab 0. */
    private void platzMachen() {
        Integer weg = null;
        int alt = 0;
        for (Iterator i = hinweise.keySet().iterator(); i.hasNext();) {
            Integer k = (Integer) i.next();
            int n = ((Integer) ((Object[]) hinweise.get(k))[0]).intValue();
            if (k.intValue() != aktuell && (weg == null || n < alt)) {
                weg = k;
                alt = n;
            }
        }
        hinweise.remove(weg);
    }

    /** Neues Manoever: Bis das iPhone sich neu aeussert, koennten die Spuren noch zur alten Kreuzung gehoeren. */
    void neuerSchritt() {
        letzte = KEINE;
        bestaetigt = false;
    }

    private int[] gueltig() {
        Object[] e = zeigen && bestaetigt ? (Object[]) hinweise.get(new Integer(aktuell)) : null;
        return e == null ? KEINE : (int[]) e[1];
    }

    /** Das iPhone will gerade Spuren zeigen (nicht nur ueberbrueckt). */
    boolean aktiv() {
        return gueltig().length > 0;
    }

    /** Was jetzt zu zeigen ist; leer = nichts. */
    int[] jetzt(long zeit) {
        int[] s = gueltig();
        if (s.length > 0) {
            letzte = s;
            letzteNr = aktuell;
            letztesMal = zeit;
        } else if (aktuell != letzteNr || zeit - letztesMal > HALTEN_MS) {
            /* Ueberbrueckt wird nur ein kurzes "nicht zeigen" desselben Hinweises, kein Wechsel auf einen anderen. */
            letzte = KEINE;
        }
        return letzte;
    }
}
