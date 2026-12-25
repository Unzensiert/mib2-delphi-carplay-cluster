package kombimod.navi;

/**
 * Routenzustand aus den iAP2-Nachrichten 0x5201 (Status) und 0x5202 (Manoever).
 * TLV-Bedeutung, Schrittwechsel, Zwischenspeicher und Verfall folgen
 * tetesh/mst2-delphi-mod src/carplay/route_guidance.c (Copyright (c) 2026 tetesh,
 * PolyForm Noncommercial 1.0.0); hier neu in Java geschrieben. Nur nicht-kommerziell.
 *
 * Jede Laenge wird geprueft. Eine unstimmige Nachricht wird ganz verworfen und wie eine Luecke
 * behandelt (dann fehlt evtl. eine Aenderung). Nur vom Arbeitsthread benutzen.
 */
final class Route implements Ringleser.Empfaenger {
    static final int STATUS = 0x5201;
    static final int MANOEVER = 0x5202;
    static final int KEIN_WINKEL = 1000;
    static final int ANGEKOMMEN = 2;
    static final long STILLE_MS = 120000;
    static final long ANKUNFT_MS = 5000;
    /** So lange nach einem Schrittwechsel zaehlt die Anfangsentfernung des Schritts fuer die Schwelle. */
    static final long ANFANG_MS = 5000;
    /**
     * Rueckstau: Der Werkstreiber kann in einen Zustand geraten, in dem jede Nachricht auf die Wiederholung des iPhones
     * nach 2000 ms wartet (im Auto 2008 bis 2018 ms, selten ein Vielfaches). Dann sind alle Werte veraltet. Eine Quelle,
     * die von sich aus alle 2 s sendet, liegt im Mittel bei 2000 ms und faellt nicht darunter.
     */
    static final int STAU_AB = 3;
    static final int SCHRITTE = 32;
    static final int TEXT_BYTES = 512;
    private static final int FELDER = 14;
    private static final int KEIN_INDEX = 0xFFFF;
    /** Erwartete Datenlaenge je TLV: 0 = unbekannt/ignorieren, -1 = beliebig, -2 = gerade. */
    private static final int[] BREITE_STATUS = {2, 1, 0, -1, 0, 0, 8, 4, 0, 0, 4, 0, 0, -2};
    private static final int[] BREITE_MANOEVER = {2, 2, -1, 1, -1, 4, 0, 0, 1, 1, 0, 2, 0, 0};

    /** Ein Schritt der Route (aus 0x5202). */
    static final class Schritt {
        int index;
        int typ = -1;
        int winkel = KEIN_WINKEL;
        int linksverkehr = -1;
        int kreuzung = -1;
        int anfangsMeter = -1;
        String anweisung = "";
        String strasse = "";
        /** Bitmaske der Felder, die ausdruecklich an unsere Komponente gerichtet waren. */
        int gerichtet;
    }

    /** Momentaufnahme fuer die Anzeige; -1 = unbekannt, Winkel 1000 = unbekannt. */
    static final class Stand {
        boolean aktiv;
        boolean angekommen;
        int index = -1;
        int meter = -1;
        int zielMeter = -1;
        int restSekunden = -1;
        int typ = -1;
        int winkel = KEIN_WINKEL;
        boolean linksverkehr;
        /** Nur fuer die Naeherungsschwelle: bester bekannter Abstand, -1 = unbekannt. */
        int naehe = -1;
        String text = "";
        /** Zum naechsten Schritt ist nichts Verwertbares da. */
        boolean ohneSchritt;
    }

    /** Beide duerfen null sein (Tests). */
    Bericht bericht;
    Ringleser quelle;

    private final int[] ab = new int[FELDER];
    private final int[] laenge = new int[FELDER];
    private Schritt[] schritte = new Schritt[SCHRITTE];
    private int anzahl;
    private int zustand;
    private int index = -1;
    private int zweiter = -1;
    private int meter = -1;
    private int zielMeter = -1;
    private int restSekunden = -1;
    private long statusZeit;
    private long meterZeit;
    private long indexZeit;
    private long empfangen;
    private boolean brauchtFrisch;
    private long letzteTreiberZeit = -1;
    private int imTakt;

    /** Verworfene (unstimmige) Nachrichten, nur Diagnose. */
    int unstimmig;

    /* ---------- Ringleser.Empfaenger ---------- */

    public void verwerfen() {
        schritte = new Schritt[SCHRITTE];
        anzahl = 0;
        zustand = 0;
        indexWeg();
        zielMeter = -1;
        restSekunden = -1;
        brauchtFrisch = false;
    }

    /** Schritte und Grundzustand behalten; Index, Entfernungen und Zeit erst wieder nach neuem Status. */
    public void luecke() {
        indexWeg();
        zielMeter = -1;
        restSekunden = -1;
        brauchtFrisch = true;
    }

    public void vorratEnde() {
        meter = -1;
        brauchtFrisch = true;
    }

    /** Zaehlt aufeinanderfolgende Abstaende (Uhr des Treibers, 32 Bit), die nach Wiederholungstakt aussehen. */
    private void takt() {
        if (quelle == null) {
            return;
        }
        long d = letzteTreiberZeit < 0 ? 0 : quelle.treiberZeit - letzteTreiberZeit & 0xFFFFFFFFL;
        letzteTreiberZeit = quelle.treiberZeit;
        boolean vorher = stau();
        /* Dazwischen koennen andere iPhone-Pakete (Titel) Plaetze belegen: auch das 2- bis 5-fache zaehlt. */
        long k = (d + 1000) / 2009;
        imTakt = k >= 1 && k <= 5 && d >= k * 2004 && d <= k * 2030 ? Math.min(imTakt + 1, STAU_AB) : 0;
        if (bericht != null && stau() != vorher) {
            bericht.stau(stau());
        }
    }

    /** Die Nachrichten kommen nur noch im Wiederholungstakt, Entfernungen sind also alt. */
    boolean stau() {
        return imTakt >= STAU_AB;
    }

    public void nachricht(int id, byte[] b, int start, int len, long jetzt) {
        takt();
        if (id != STATUS && id != MANOEVER) {
            if (bericht != null) {
                bericht.unbekannt(id);
            }
            return;
        }
        if (!zerlegen(b, start, len, id == STATUS ? BREITE_STATUS : BREITE_MANOEVER)) {
            unstimmig++;
            luecke();
            return;
        }
        if (id == STATUS) {
            status(b, jetzt);
        } else {
            manoever(b, jetzt);
        }
        melden(id, b);
    }

    /** Nur Zustaende und Zahlen, nie Texte. */
    private void melden(int id, byte[] b) {
        if (bericht == null) {
            return;
        }
        int felder = 0;
        for (int i = 0; i < FELDER; i++) {
            if (da(i)) {
                felder |= 1 << i;
            }
        }
        long t = quelle == null ? 0 : quelle.treiberZeit;
        if (id == STATUS) {
            bericht.status(da(1) ? b[ab[1]] & 0xFF : zustand, index, meter, felder, t);
        } else {
            Schritt s = da(1) ? finden(Ringleser.u16(b, ab[1])) : null;
            bericht.manoever(s == null ? -1 : s.index, s == null ? -1 : s.typ, s == null ? KEIN_WINKEL : s.winkel,
                felder, t, s == null ? -1 : s.linksverkehr);
        }
    }

    private void indexWeg() {
        index = -1;
        zweiter = -1;
        meter = -1;
    }

    /** Fuellt ab/laenge (-1 = fehlt). Jeder Durchlauf verbraucht mindestens 4 Byte. */
    private boolean zerlegen(byte[] b, int start, int len, int[] breite) {
        for (int i = 0; i < FELDER; i++) {
            laenge[i] = -1;
        }
        if (b == null || start < 0 || len < 0 || start > b.length || len > b.length - start) {
            return false;
        }
        int p = start;
        int ende = start + len;
        while (p < ende) {
            if (ende - p < 4) {
                return false;
            }
            int l = Ringleser.u16(b, p);
            int id = Ringleser.u16(b, p + 2);
            if (l < 4 || l > ende - p) {
                return false;
            }
            int n = l - 4;
            if (id < FELDER && breite[id] != 0) {
                /* Mehrere Komponenten-IDs (0) sind erlaubt, sonst ist jedes Feld nur einmal zulaessig. */
                if (id != 0 && laenge[id] >= 0 || breite[id] > 0 && n != breite[id]
                    || breite[id] == -2 && n % 2 != 0) {
                    return false;
                }
                ab[id] = p + 4;
                laenge[id] = n;
            }
            p += l;
        }
        return true;
    }

    private boolean da(int id) {
        return laenge[id] >= 0;
    }

    /** Ganzzahl des Feldes; "alles FF" = unbekannt (-1), zu gross = Integer.MAX_VALUE. */
    private int zahl(byte[] b, int id) {
        long v = 0;
        boolean ff = true;
        for (int i = 0; i < laenge[id]; i++) {
            int x = b[ab[id] + i] & 0xFF;
            ff &= x == 0xFF;
            v = v << 8 | x;
        }
        return ff ? -1 : v < 0 || v > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) v;
    }

    private String text(byte[] b, int id) {
        int n = 0;
        while (n < laenge[id] && n < TEXT_BYTES && b[ab[id] + n] != 0) {
            n++;
        }
        /* Nicht mitten in einem UTF-8-Zeichen aufhoeren. */
        while (n > 0 && n < laenge[id] && (b[ab[id] + n] & 0xC0) == 0x80) {
            n--;
        }
        try {
            String s = new String(b, ab[id], n, "UTF-8");
            return s.indexOf('\uFFFD') >= 0 ? "" : s;
        } catch (Throwable t) {
            return "";
        }
    }

    private boolean abgelaufen(long jetzt) {
        long seit = zustand != 0 ? statusZeit : empfangen;
        return (zustand != 0 || anzahl > 0) && jetzt - seit >= (zustand == ANGEKOMMEN ? ANKUNFT_MS : STILLE_MS);
    }

    private void status(byte[] b, long jetzt) {
        int roh = da(1) ? b[ab[1]] & 0xFF : -1;
        if (roh > 6) {
            unstimmig++;
            luecke();
            return;
        }
        int neu = roh < 0 ? zustand : roh;
        if (neu == 6 && !da(0) || !da(1) && !da(3) && !da(6) && !da(7) && !da(10) && !da(13)) {
            return;
        }
        /* Ankunft ist EINE Anzeige von 5 s; Wiederholungen starten sie nicht neu. */
        if (zustand == ANGEKOMMEN && (roh < 0 || roh == ANGEKOMMEN)) {
            return;
        }
        /* Stille bei laufender Fuehrung blendet nur aus (stand()); der naechste Status bringt sie zurueck. */
        if (abgelaufen(jetzt) && (zustand == ANGEKOMMEN || zustand == 0)) {
            verwerfen();
        }
        if (roh < 0 && zustand == 0) {
            return;
        }
        empfangen = jetzt;
        if (roh == 0) {
            verwerfen();
            return;
        }
        boolean ankunft = neu == ANGEKOMMEN || zustand == ANGEKOMMEN;
        if (neu != zustand && (ankunft || (neu == 3 || neu == 5) && zustand != 0 || neu == 4 && zustand == 6)) {
            verwerfen();
        }
        if (neu == 6 && zustand != 6) {
            indexWeg();
        }
        zustand = neu;
        brauchtFrisch = false;
        statusZeit = jetzt;
        if (da(13)) {
            int erster = laenge[13] >= 2 ? Ringleser.u16(b, ab[13]) : KEIN_INDEX;
            erster = erster == KEIN_INDEX ? -1 : erster;
            if (erster != index || erster < 0) {
                meter = -1;
                indexZeit = jetzt;
            }
            index = erster;
            zweiter = erster >= 0 && laenge[13] >= 4 ? Ringleser.u16(b, ab[13] + 2) : -1;
            zweiter = zweiter == KEIN_INDEX || zweiter == index ? -1 : zweiter;
        }
        if (da(10) && index >= 0) {
            meter = zahl(b, 10);
            meterZeit = jetzt;
        }
        if (da(6)) {
            restSekunden = zahl(b, 6);
        }
        if (da(7)) {
            zielMeter = zahl(b, 7);
        }
    }

    private void manoever(byte[] b, long jetzt) {
        if (!da(1) || Ringleser.u16(b, ab[1]) == KEIN_INDEX) {
            unstimmig++;
            return;
        }
        int maske = 0;
        for (int i = 2; i < FELDER; i++) {
            if (da(i)) {
                maske |= 1 << i;
            }
        }
        if (maske == 0) {
            return;
        }
        if (abgelaufen(jetzt) && (zustand == ANGEKOMMEN || zustand == 0)) {
            verwerfen();
        }
        empfangen = jetzt;
        int nr = Ringleser.u16(b, ab[1]);
        Schritt s = finden(nr);
        if (s == null) {
            s = platz(nr);
            if (s == null) {
                return;
            }
        }
        if (da(0)) {
            s.gerichtet |= maske;
        } else {
            maske &= ~s.gerichtet;
        }
        if ((maske & 1 << 2) != 0) {
            s.anweisung = text(b, 2);
        }
        if ((maske & 1 << 3) != 0) {
            int t = b[ab[3]] & 0xFF;
            s.typ = t <= 53 ? t : -1;
        }
        if ((maske & 1 << 4) != 0) {
            s.strasse = text(b, 4);
        }
        if ((maske & 1 << 5) != 0) {
            int m = zahl(b, 5);
            s.anfangsMeter = m > 0 && m < Integer.MAX_VALUE ? m : -1;
        }
        if ((maske & 1 << 8) != 0) {
            int l = b[ab[8]] & 0xFF;
            s.linksverkehr = l <= 1 ? l : -1;
        }
        if ((maske & 1 << 9) != 0) {
            s.kreuzung = b[ab[9]] & 0xFF;
        }
        if ((maske & 1 << 11) != 0) {
            int w = (short) Ringleser.u16(b, ab[11]);
            s.winkel = w >= -180 && w <= 180 ? w : KEIN_WINKEL;
        }
    }

    private Schritt finden(int nr) {
        for (int i = 0; nr >= 0 && i < anzahl; i++) {
            if (schritte[i].index == nr) {
                return schritte[i];
            }
        }
        return null;
    }

    /** Neuer Eintrag; ist alles belegt, weicht der am wenigsten gebrauchte (vorbeigefahren, dann fern). */
    private Schritt platz(int nr) {
        int wo = anzahl;
        if (anzahl == SCHRITTE) {
            wo = -1;
            int schlimmster = rang(nr);
            for (int i = 0; i < SCHRITTE; i++) {
                int r = rang(schritte[i].index);
                if (r > schlimmster) {
                    schlimmster = r;
                    wo = i;
                }
            }
            if (wo < 0) {
                return null;
            }
        } else {
            anzahl++;
        }
        Schritt s = new Schritt();
        s.index = nr;
        schritte[wo] = s;
        return s;
    }

    private int rang(int nr) {
        if (nr == index) {
            return 0;
        }
        if (nr == zweiter) {
            return 1;
        }
        return index < 0 ? 2 + nr : nr > index ? 2 + nr - index : 2 + KEIN_INDEX + index - nr;
    }

    /** Was jetzt gilt. aktiv=false: nichts anzeigen. */
    Stand stand(long jetzt) {
        Stand o = new Stand();
        if (brauchtFrisch || abgelaufen(jetzt)) {
            return o;
        }
        Schritt s = finden(index);
        boolean meterFrisch = meter >= 0 && jetzt - meterZeit < STILLE_MS;
        if (zustand == ANGEKOMMEN) {
            o.aktiv = true;
            o.angekommen = true;
            return o;
        }
        if (stau() && (zustand == 1 || zustand == 6)) {
            /* Lieber "Strasse folgen" ohne Meter und Text als ein Pfeil, der stehen bleibt. */
            o.aktiv = true;
            o.ohneSchritt = true;
            o.index = Math.max(index, 0);
            return o;
        }
        if (zustand == 6) {
            if (!meterFrisch || s == null || s.typ < 0 || (s.gerichtet & 1 << 3) == 0) {
                /* Auf dem Weg zur Route, Schritt noch unvollstaendig: zeigen, dass gefuehrt wird, ohne Pfeil zu raten. */
                o.aktiv = true;
                o.ohneSchritt = true;
                o.zielMeter = zielMeter;
                o.restSekunden = restSekunden;
                return o;
            }
        } else if (zustand != 1) {
            return o;
        }
        o.aktiv = true;
        o.zielMeter = zielMeter;
        o.restSekunden = restSekunden;
        o.index = index;
        o.meter = meterFrisch ? meter : -1;
        o.naehe = meter;
        if (s == null) {
            o.ohneSchritt = true;
            return o;
        }
        if (meter < 0 && jetzt - indexZeit < ANFANG_MS) {
            o.naehe = s.anfangsMeter;
        }
        Schritt n = finden(zweiter);
        if (zustand == 1 && s.typ == 11 && s.winkel == KEIN_WINKEL && s.kreuzung != 1 && meterFrisch
            && meter <= 30 && n != null && n.typ >= 0 && n.typ != 11 && n.anfangsMeter >= 0) {
            /* Startmarke ohne Richtung: gleich das erste echte Manoever zeigen. */
            s = n;
            o.index = n.index;
            o.meter = n.anfangsMeter;
            o.naehe = n.anfangsMeter;
        }
        o.typ = s.typ;
        o.winkel = s.winkel;
        o.linksverkehr = s.linksverkehr == 1;
        o.text = s.strasse.trim().length() != 0 ? s.strasse : s.anweisung;
        return o;
    }

    int anzahlFuerTest() {
        return anzahl;
    }
}
