package kombimod.navi;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

import de.vw.mib.asl.api.system.ASLSystemFactory;
import de.vw.mib.bap.datatypes.BAPEntity;
import de.vw.mib.bap.functions.Property;
import de.vw.mib.bap.functions.PropertyListener;
import de.vw.mib.bap.mqbab2.ServiceManager;
import de.vw.mib.bap.mqbab2.common.api.adapter.AbstractBAPDataPool;
import de.vw.mib.bap.mqbab2.common.api.stages.BAPStage;
import de.vw.mib.bap.mqbab2.common.api.stages.BAPStageContext;
import de.vw.mib.bap.mqbab2.common.api.stages.BAPStageObserver;
import de.vw.mib.bap.mqbab2.generated.navsd.serializer.ActiveRgType_Status;
import de.vw.mib.bap.mqbab2.generated.navsd.serializer.DistanceToDestination_Status;
import de.vw.mib.bap.mqbab2.generated.navsd.serializer.DistanceToNextManeuver_Status;
import de.vw.mib.bap.mqbab2.generated.navsd.serializer.InfoStates_Status;
import de.vw.mib.bap.mqbab2.generated.navsd.serializer.ManeuverDescriptor_Status;
import de.vw.mib.bap.mqbab2.generated.navsd.serializer.RG_Status_Status;
import de.vw.mib.bap.mqbab2.generated.navsd.serializer.TimeToDestination_Status;
import de.vw.mib.bap.mqbab2.generated.navsd.serializer.TurnToInfo_Status;
import de.vw.mib.bap.mqbab2.navsd.functions.RGStatus;

import kombimod.titel.Finder;

/**
 * Schreibt die CarPlay-Route ueber die Stages der Serie als BAP NavSD (LSG 50) und nimmt alles
 * wieder zurueck. Keine Serienklasse wird ersetzt, der Datenpool der Serie wird nicht beschrieben
 * (andere Nutzer der Werte 732/741/744/749-751 merken also nichts).
 *
 * Fundweg: RGStatus beobachtet Property 732 -> BAPStageObserver -> Stage -> ihr Kontext ist der
 * BAPNavSDDataPool -> getStage(Funktion). Senden wie die Serie: getPropertyListener(stage)
 * .statusProperty(...); dort vergleicht AbstractBAPDataPool mit dem letzten Wert und schickt nur
 * Aenderungen ans Kombi. LaneGuidance (24) bleibt unberuehrt (ohne 732 = 1 aus).
 * ALLES hier nur auf dem BAP-Thread (ServiceManager.threadSwitchingTarget) aufrufen.
 */
final class Ausgabe {
    static final int LSG_NAVSD = 50;
    /** 0 aus, 1 Zielfuehrung, 2 Berechnung (StateGuidanceActiveIdle, StateCalculationPrepare, ...). */
    static final int PROPERTY_WERKSNAVI = 732;
    static final int PROPERTY_EINHEIT = 1584;
    static final int PROPERTY_UHRFORMAT = 1643;
    static final int PROPERTY_ZEITART = 1110059;
    static final int FLAG_ENTFERNUNG_FEIN = 47;
    static final int[] FUNKTIONEN = {18, 20, 23, 21, 22, 39, 38, 17};
    /** Sendereihenfolge je Option (siehe Option). 1: RGStatus (17) zuletzt, damit das Kombi vollstaendige Daten hat. */
    private static final int[][] REIHENFOLGE = {FUNKTIONEN, FUNKTIONEN, {39, 38, 17, 23, 18, 20, 21, 22},
        {38, 17, 23, 18, 20, 21, 22, 39}, {39, 38, 17, 23, 18, 20, 21, 22}, {39, 38, 17, 23, 18, 20, 21, 22},
        {39, 38, 17, 23, 18, 20, 21, 22}};
    /** So viele Funktionen sendet Option 5 in Stufe 0, 1 und 2. Alle anderen Optionen senden immer Stufe 2. */
    private static final int[] JE_STUFE = {2, 3, 8};
    static final int STUFEN = 3;
    /** 1..6, siehe Option. */
    static volatile int option = 1;
    private static volatile int stufeJetzt = STUFEN - 1;
    /** Darf null sein. */
    static volatile Bericht bericht;

    static final int GEZEIGT = 0;
    static final int WERKSNAVI = 1;
    static final int NICHT_GEFUNDEN = 2;
    /** Alles gefunden, Werksnavigation ruht, aber noch nichts eingebaut (erst Absturzmarke schreiben). */
    static final int BEREIT = 3;
    /** Werk: CarPlay-Navigation aktiv (CarPlayModeHandling). Nur lesen und protokollieren. */
    static final int PROPERTY_CARPLAYNAVI = 3010002;

    /** Zuletzt gelesener Wert von 3010002, null = noch nie. */
    static volatile Boolean carplayNavi;

    /** Was die Stages gerade melden sollen; null = reine Serie. */
    private static volatile Anzeige gezeigt;
    /** {BAPStage, Field, Kontext}; ueber Laeufe hinweg. */
    private static final List eingebaut = new ArrayList();
    /** Eintraege wie oben: Kontext ist zurueck, aber die Werksmeldung ging noch nicht raus. Hoechstens RUECK_MAX Versuche. */
    private static final List rueckstand = new ArrayList();
    private static final int RUECK_MAX = 5;
    private static int rueckVersuche;

    private Ausgabe() {
    }

    /** NavSD-Datenbasis der Serie oder null (nicht gefunden oder nicht eindeutig). */
    static AbstractBAPDataPool datenbasis() throws Exception {
        AbstractBAPDataPool gefunden = null;
        List l = Finder.beobachter(PROPERTY_WERKSNAVI);
        for (int i = 0; i < l.size(); i++) {
            Object o = l.get(i);
            if (!(o instanceof BAPStageObserver)) {
                continue;
            }
            Object stage = Finder.feldMitWert(o, BAPStage.class);
            if (!(stage instanceof RGStatus)) {
                continue;
            }
            Object ctx = kontextFeld(stage).get(stage);
            if (ctx instanceof Kontext) {
                ctx = ((Kontext) ctx).serie;
            }
            if (!(ctx instanceof AbstractBAPDataPool)
                || ((AbstractBAPDataPool) ctx).getLogicalControlUnitID() != LSG_NAVSD) {
                continue;
            }
            if (gefunden != null && gefunden != ctx) {
                return null;
            }
            gefunden = (AbstractBAPDataPool) ctx;
        }
        return gefunden;
    }

    /** Das einzige Feld vom Typ BAPStageContext in der Klassenreihe der Stage. */
    static Field kontextFeld(Object stage) {
        Field gefunden = null;
        for (Class k = stage.getClass(); k != null && k != Object.class; k = k.getSuperclass()) {
            Field[] f = k.getDeclaredFields();
            for (int i = 0; i < f.length; i++) {
                if (!Modifier.isStatic(f[i].getModifiers()) && f[i].getType() == BAPStageContext.class) {
                    if (gefunden != null) {
                        throw new IllegalStateException("mehrere Kontextfelder");
                    }
                    gefunden = f[i];
                }
            }
        }
        if (gefunden == null) {
            throw new IllegalStateException("kein Kontextfeld");
        }
        gefunden.setAccessible(true);
        return gefunden;
    }

    /**
     * Zeigt a, ausser die Werksnavigation fuehrt oder rechnet: dann alles zuruecknehmen.
     * darf = false: nur pruefen, ob gezeigt werden koennte (BEREIT).
     */
    static int zeigen(Anzeige a, boolean darf, int wahl, int stufe) throws Exception {
        AbstractBAPDataPool pool = datenbasis();
        if (pool == null) {
            zurueckbauen();
            return NICHT_GEFUNDEN;
        }
        carplayNavi = pool.getBoolean(PROPERTY_CARPLAYNAVI, false) ? Boolean.TRUE : Boolean.FALSE;
        if (pool.getInteger(PROPERTY_WERKSNAVI, 0) != 0) {
            zurueckbauen();
            return WERKSNAVI;
        }
        BAPStage[] stages = new BAPStage[FUNKTIONEN.length];
        for (int i = 0; i < stages.length; i++) {
            stages[i] = pool.getStage(FUNKTIONEN[i]);
            if (!(stages[i] instanceof Property)) {
                zurueckbauen();
                return NICHT_GEFUNDEN;
            }
        }
        if (!darf) {
            return BEREIT;
        }
        einbauen(pool, stages);
        rueckstand.clear();
        option = wahl;
        stufeJetzt = stufe;
        gezeigt = a;
        int[] folge = REIHENFOLGE[wahl];
        for (int i = 0; i < JE_STUFE[stufe]; i++) {
            BAPStage s = pool.getStage(folge[i]);
            if (folge[i] == 39) {
                /* Von der Vorgabe des Kombis bzw. der Serie ausgehen; geht ueber den Kontext (fuelle). */
                s.process(-1);
            } else {
                melden(pool, s, a);
            }
        }
        return GEZEIGT;
    }

    private static void einbauen(AbstractBAPDataPool pool, BAPStage[] stages) throws Exception {
        boolean gleich = eingebaut.size() == stages.length;
        for (int i = 0; gleich && i < stages.length; i++) {
            Object[] e = (Object[]) eingebaut.get(i);
            gleich = e[0] == stages[i] && ((Field) e[1]).get(e[0]) == e[2] && ((Kontext) e[2]).serie == pool;
        }
        if (gleich) {
            return;
        }
        /* Erststart, oder die Serie hat ihre Stages neu angelegt. */
        kontexteZurueck();
        Field[] felder = new Field[stages.length];
        for (int i = 0; i < stages.length; i++) {
            felder[i] = kontextFeld(stages[i]);
            if (felder[i].get(stages[i]) != pool) {
                throw new IllegalStateException("fremder Kontext in Funktion " + stages[i].getFunctionId());
            }
        }
        for (int i = 0; i < stages.length; i++) {
            Kontext k = new Kontext(pool);
            /* Erst vermerken, dann einsetzen: so ist jeder Einbau rueckbaubar. */
            eingebaut.add(new Object[] {stages[i], felder[i], k});
            felder[i].set(stages[i], k);
        }
    }

    /** Serienkontexte zurueck; was nicht geht, bleibt vermerkt (und reicht nur noch durch). */
    private static void kontexteZurueck() {
        for (int i = eingebaut.size() - 1; i >= 0; i--) {
            Object[] e = (Object[]) eingebaut.get(i);
            try {
                Field f = (Field) e[1];
                if (f.get(e[0]) == e[2]) {
                    f.set(e[0], ((Kontext) e[2]).serie);
                }
                eingebaut.remove(i);
            } catch (Throwable t) {
                Kern.fehlerAktuell("Rueckbau", t);
            }
        }
    }

    /** Werkszustand: Kontexte zurueck, dann meldet jede Serienfunktion ihren eigenen Wert (17 zuerst). */
    static void zurueckbauen() {
        gezeigt = null;
        if (!eingebaut.isEmpty()) {
            rueckstand.clear();
            rueckstand.addAll(eingebaut);
            rueckVersuche = 0;
            kontexteZurueck();
            Bericht z = bericht;
            if (z != null) {
                z.zurueck();
            }
        } else if (rueckstand.isEmpty()) {
            return;
        }
        boolean letzter = ++rueckVersuche >= RUECK_MAX;
        Object[] alle = rueckstand.toArray();
        for (int i = alle.length - 1; i >= 0; i--) {
            Object[] e = (Object[]) alle[i];
            BAPStage s = (BAPStage) e[0];
            AbstractBAPDataPool pool = (AbstractBAPDataPool) ((Kontext) e[2]).serie;
            try {
                if (pool.getStage(s.getFunctionId()) != s) {
                    rueckstand.remove(e); /* Stage ist nicht mehr in Betrieb. */
                    continue;
                }
                s.process(-1);
                rueckstand.remove(e);
            } catch (Throwable t) {
                /* z. B. leere Werksliste: dann wenigstens den leeren Grundwert der Serie senden. Aber nie, waehrend die
                 * Werksnavigation fuehrt: "Zielfuehrung aus" wuerde sie verdecken. Dann spaeter noch einmal. */
                try {
                    if (pool.getInteger(PROPERTY_WERKSNAVI, 0) == 0) {
                        melden(pool, s, null);
                        rueckstand.remove(e);
                    }
                } catch (Throwable u) {
                    if (letzter) {
                        Kern.fehlerAktuell("Werkszustand", u);
                    }
                }
            }
        }
        if (letzter) {
            rueckstand.clear();
        }
    }

    /** Auch wahr, solange noch eine Werksmeldung aussteht: Der Arbeitsthread ruft dann erneut zurueckbauen() auf. */
    static boolean istEingebaut() {
        return !eingebaut.isEmpty() || !rueckstand.isEmpty();
    }

    /** Option 5: Funktionen spaeterer Stufen bleiben bis dahin Werk. */
    private static boolean frei(int funktion) {
        int[] folge = REIHENFOLGE[option];
        for (int i = 0; i < JE_STUFE[stufeJetzt]; i++) {
            if (folge[i] == funktion) {
                return true;
            }
        }
        return false;
    }

    /** Eine Meldung bauen und wie die Serie abgeben; a == null: Grundwert. */
    private static void melden(AbstractBAPDataPool pool, BAPStage s, Anzeige a) {
        BAPEntity e = pool.dequeueBAPEntity(s, entityTyp(s.getFunctionId()));
        PropertyListener l = pool.getPropertyListener(s);
        if (e == null || l == null) {
            throw new IllegalStateException("kein Listener fuer Funktion " + s.getFunctionId());
        }
        if (a != null) {
            fuelle(e, a, pool);
            berichten(s.getFunctionId(), e);
        }
        l.statusProperty(e, (Property) s);
    }

    private static Class entityTyp(int funktion) {
        switch (funktion) {
            case 17:
                return RG_Status_Status.class;
            case 18:
                return DistanceToNextManeuver_Status.class;
            case 20:
                return TurnToInfo_Status.class;
            case 21:
                return DistanceToDestination_Status.class;
            case 22:
                return TimeToDestination_Status.class;
            case 23:
                return ManeuverDescriptor_Status.class;
            case 38:
                return InfoStates_Status.class;
            case 39:
                return ActiveRgType_Status.class;
            default:
                throw new IllegalArgumentException("Funktion " + funktion);
        }
    }

    /** Vom Kontext: Meldung der Serie ersetzen, solange eine Route gezeigt wird. */
    static void ersetzen(BAPEntity e, BAPStageContext serie, Property p) {
        Anzeige a = gezeigt;
        if (a == null || Kern.beendet()) {
            return;
        }
        if (serie.getInteger(PROPERTY_WERKSNAVI, 0) != 0) {
            /* Werksnavigation hat Vorrang: nichts anfassen, der Arbeitsthread baut zurueck. */
            Kern.neuSenden();
            return;
        }
        if (p instanceof BAPStage && !frei(((BAPStage) p).getFunctionId())) {
            return;
        }
        Bericht b = bericht;
        if (b != null && e instanceof ActiveRgType_Status) {
            b.werk39(((ActiveRgType_Status) e).rgtype);
        }
        fuelle(e, a, serie);
        if (p instanceof BAPStage) {
            berichten(((BAPStage) p).getFunctionId(), e);
        }
    }

    /** Nummern und Zahlen fuer das Protokoll; vom Text nur die Laenge. Wirft nie. */
    private static void berichten(int funktion, BAPEntity e) {
        Bericht b = bericht;
        if (b == null) {
            return;
        }
        try {
            String w = "?";
            if (e instanceof RG_Status_Status) {
                w = String.valueOf(((RG_Status_Status) e).rg_Status);
            } else if (e instanceof ManeuverDescriptor_Status) {
                ManeuverDescriptor_Status s = (ManeuverDescriptor_Status) e;
                w = s.maneuver_1.mainElement + "/" + s.maneuver_1.direction;
            } else if (e instanceof DistanceToNextManeuver_Status) {
                DistanceToNextManeuver_Status s = (DistanceToNextManeuver_Status) e;
                /* Ohne die laufende Zahl, sonst wird jede Entfernung zur Zeile. */
                w = "Einheit " + s.distanceToNextManeuver.unit
                    + (s.validityInformation.distanceToNextManeuverValid ? " gueltig" : " ungueltig")
                    + " Balken " + s.bargraphInfo.bargraphOnOff;
            } else if (e instanceof TurnToInfo_Status) {
                w = ((TurnToInfo_Status) e).turnToInfo.toString().length() == 0 ? "leer" : "Text";
            } else if (e instanceof DistanceToDestination_Status) {
                w = ((DistanceToDestination_Status) e).validityInformation.distanceToDestinationValid ? "gueltig"
                    : "ungueltig";
            } else if (e instanceof TimeToDestination_Status) {
                w = ((TimeToDestination_Status) e).validityInformation.timeInfo_MinuteIsValid ? "gueltig"
                    : "ungueltig";
            } else if (e instanceof InfoStates_Status) {
                w = String.valueOf(((InfoStates_Status) e).states);
            } else if (e instanceof ActiveRgType_Status) {
                w = String.valueOf(((ActiveRgType_Status) e).rgtype);
            }
            b.kombi(funktion, w);
        } catch (Throwable t) {
            /* Protokoll darf nie stoeren. */
        }
    }

    static void fuelle(BAPEntity e, Anzeige a, BAPStageContext c) {
        if (e instanceof RG_Status_Status) {
            ((RG_Status_Status) e).rg_Status = RG_Status_Status.RG_STATUS_RG_ACTIVE;
        } else if (e instanceof ManeuverDescriptor_Status) {
            ManeuverDescriptor_Status s = (ManeuverDescriptor_Status) e;
            s.reset();
            s.maneuver_1.mainElement = a.element;
            s.maneuver_1.direction = a.richtung;
        } else if (e instanceof DistanceToNextManeuver_Status) {
            fuelleManoeverWeg((DistanceToNextManeuver_Status) e, a, c);
        } else if (e instanceof TurnToInfo_Status) {
            ((TurnToInfo_Status) e).turnToInfo.setContent(a.text);
            ((TurnToInfo_Status) e).signPost.setContent("");
        } else if (e instanceof DistanceToDestination_Status) {
            int[] w = new int[2];
            if (a.zielMeter >= 0) {
                if (c.getInteger(PROPERTY_EINHEIT, 0) == 1) {
                    ServiceManager.serviceManager.fixFormat.cnv2Distance1Miles(a.zielMeter, w);
                } else {
                    ServiceManager.serviceManager.fixFormat.cnv2Distance1Kilometers(a.zielMeter, w);
                }
            }
            DistanceToDestination_Status s = (DistanceToDestination_Status) e;
            s.distanceToDestination.distance = w[0];
            s.distanceToDestination.unit = w[1];
            s.validityInformation.distanceToDestinationValid = a.zielMeter >= 0;
        } else if (e instanceof TimeToDestination_Status) {
            fuelleZeit((TimeToDestination_Status) e, a.restMinuten, c);
        } else if (e instanceof InfoStates_Status) {
            /* Serie: 6 = "Navigation auf mobilem Geraet aktiv"; verdeckt die Pfeile. */
            ((InfoStates_Status) e).states = InfoStates_Status.STATES_NO_ERROR_NO_INFORMATION;
        } else if (e instanceof ActiveRgType_Status) {
            ActiveRgType_Status s = (ActiveRgType_Status) e;
            /* Kartenbild (3) kann es fuer CarPlay nicht geben. Sonst gilt die Einstellung der Serie. */
            if (option == 2 || option > 3 || c.getInteger(1110044, 0) != 0 || s.rgtype == ActiveRgType_Status.RG_TYPE_MOST_MAP) {
                s.rgtype = ActiveRgType_Status.RG_TYPE_RGI_FROM_BAP_FUNCTION_MANEUVER_DESCRIPTIOR;
            }
        }
    }

    /** Einheiten, Rundung und Gueltigkeit wie DistanceToNextManeuver der Serie; Balken nicht bei Option 1 und 4. */
    private static void fuelleManoeverWeg(DistanceToNextManeuver_Status s, Anzeige a, BAPStageContext c) {
        int meter = a.meter;
        int[] w = {-1, 255};
        boolean ok = meter > 0;
        if (ok) {
            if (c.getInteger(PROPERTY_EINHEIT, 0) == 1) {
                ServiceManager.serviceManager.fixFormat.cnv2Distance2withMinDistanceMiles(meter, w);
            } else if (ServiceManager.serviceManager.configurationManager.isFeatureFlagSet(FLAG_ENTFERNUNG_FEIN)) {
                ServiceManager.serviceManager.fixFormat.cnvDistance2KilometersExt(meter, w);
            } else {
                ServiceManager.serviceManager.fixFormat.cnv2Distance2withMinDistanceKilometers(meter, w);
            }
            ok = w[1] == 0 || w[1] == 3 || w[0] <= (w[1] == 4 ? 125 : 200);
        }
        s.distanceToNextManeuver.distance = w[0];
        s.distanceToNextManeuver.unit = w[1];
        /* Bei H25 gilt die Entfernung als ungueltig, sobald der Balken an ist (Option 3). AAtoKombi sendet beides
         * (Option 2, 5, 6), Option 1 und 4 nur die Zahl. */
        boolean balken = option != 1 && option != 4 && a.nah();
        s.bargraphInfo.bargraphOnOff = balken ? 1 : 0;
        s.bargraphInfo.bargraph = balken ? Math.min(100, meter * 100 / 300) : 0;
        s.validityInformation.distanceToNextManeuverValid = ok && !(balken && option == 3);
    }

    /** Restzeit oder Ankunftszeit, je nach Werkseinstellung (1110059), wie TimeToDestination der Serie. */
    private static void fuelleZeit(TimeToDestination_Status s, int minuten, BAPStageContext c) {
        int art = c.getInteger(PROPERTY_ZEITART, 0) == 1 ? 1 : 0;
        int h = minuten < 0 ? 0 : minuten / 60;
        int m = minuten < 0 ? 0 : minuten % 60;
        int tag = 0;
        int monat = 0;
        int jahr = 0;
        if (minuten >= 0 && art == 1) {
            try {
                /* Wie ASLNavBAPAPIImpl.bo: Fahrzeuguhr plus Restzeit. */
                Calendar k = ASLSystemFactory.getSystemApi().getCurrentCalendar(minuten * 60 * 1000);
                h = k.get(Calendar.HOUR_OF_DAY);
                m = k.get(Calendar.MINUTE);
                tag = k.get(Calendar.DAY_OF_MONTH);
                monat = k.get(Calendar.MONTH) + 1;
                jahr = k.get(Calendar.YEAR) % 1000;
            } catch (Throwable t) {
                art = 0;
            }
        }
        s.timeInfo.navigationTimeFormat = c.getInteger(PROPERTY_UHRFORMAT, 1) == 0 ? 1 : 0;
        s.timeInfo.timeInfoType = art;
        s.timeInfo.hour = h;
        s.timeInfo.minute = m;
        s.timeInfo.day = tag;
        s.timeInfo.month = monat;
        s.timeInfo.year = jahr;
        s.validityInformation.timeInfo_HourIsValid = minuten >= 0;
        s.validityInformation.timeInfo_MinuteIsValid = minuten >= 0;
        s.validityInformation.timeInfo_DayIsAvailableToBeDisplayed = tag > 0;
        s.validityInformation.timeInfo_MonthIsAvailableToBeDisplayed = monat > 0;
        s.validityInformation.timeInfo_YearIsAvailableToBeDisplayed = jahr > 0;
    }

    /* ---------- nur fuer PC-Tests ---------- */

    static void leerenFuerTest() {
        carplayNavi = null;
        option = 1;
        bericht = null;
        gezeigt = null;
        eingebaut.clear();
        rueckstand.clear();
        stufeJetzt = STUFEN - 1;
    }
}
