package kombimod.navi;

import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;

import junit.framework.TestCase;

import kombimod.Waechter;

import de.vw.mib.asl.api.bap.dispatcher.BAPDispatcher;
import de.vw.mib.bap.functions.Property;
import de.vw.mib.bap.mqbab2.ServiceManager;
import de.vw.mib.bap.mqbab2.common.HsmContextDelegate;
import de.vw.mib.bap.mqbab2.common.api.BAPFunctionControlUnitExt;
import de.vw.mib.bap.mqbab2.common.api.adapter.properties.IntegerIterator;
import de.vw.mib.bap.mqbab2.common.api.adapter.properties.StringIterator;
import de.vw.mib.bap.mqbab2.common.api.stages.BAPStage;
import de.vw.mib.bap.mqbab2.generated.navsd.BAPNavSDDataPool;
import de.vw.mib.bap.mqbab2.generated.navsd.serializer.*;
import de.vw.mib.bap.mqbab2.navsd.functions.*;
import de.vw.mib.bap.stream.BitStream;
import de.vw.mib.collections.ints.IntLongMap;
import de.vw.mib.configuration.ConfigurationManager;
import de.vw.mib.datapool.internal.ASLDatapoolImpl;
import de.vw.mib.format.internal.FixFormatImpl;
import de.vw.mib.genericevents.ThreadSwitchingTarget;

/**
 * Laesst den ECHTEN H25-Bytecode laufen: BAPNavSDDataPool/AbstractBAPDataPool (Vergleich mit dem
 * letzten Wert, Weitergabe an den Dispatcher), alle acht NavSD-Funktionen, BAPStageObserver,
 * ASLDatapoolImpl, die Statusklassen samt serialize() und die Entfernungsumrechnung (FixFormatImpl).
 * Nachgebildet: Dispatcher, Thread-Umschalter, Konfiguration, Inhalt der Werkslisten 741/744/749/750/751.
 */
public class NaviEinbauTest extends TestCase {
    /** Echte Datenbasis; nur die Listenzugriffe kommen aus "listen". */
    static final class Pool extends BAPNavSDDataPool {
        final Map listen = new HashMap();
        boolean leereListenWerfen;

        Pool(HsmContextDelegate d) {
            super(d);
        }

        void stage(BAPStage s, int typ, String name) {
            a(s, typ, 1, name);
            s.init(this);
        }

        public void observeAslPropertiesAndLists(BAPStage s, int[] werte, int[] l, int id) {
            super.observeAslPropertiesAndLists(s, werte, null, id);
        }

        private Object wert(int l, int spalte, Object standard) {
            Object[] z = (Object[]) listen.get(new Integer(l));
            if (z == null) {
                if (leereListenWerfen) {
                    throw new NullPointerException("leere Werksliste " + l);
                }
                return standard;
            }
            return z[spalte];
        }

        public int getIntegerListValue(int l, int s) {
            return ((Integer) wert(l, s, new Integer(0))).intValue();
        }

        public String getStringListValue(int l, int s) {
            return (String) wert(l, s, "");
        }

        public IntegerIterator getIntegerListIterator(final int l, final int s) {
            return new IntegerIterator() {
                public int size() {
                    return listen.get(new Integer(l)) == null ? 0 : 1;
                }

                public int nextInteger() {
                    return getIntegerListValue(l, s);
                }
            };
        }

        public StringIterator getStringListIterator(final int l, final int s) {
            return new StringIterator() {
                public String nextString() {
                    return getStringListValue(l, s);
                }
            };
        }
    }

    Rahmen ring;
    File ordner;
    Waechter waechter;
    Kern kern;
    Pool pool;
    ASLDatapoolImpl daten;
    IntLongMap werte;
    /** {Integer Funktion, Entity, Bytes}. */
    final List gesendet = new ArrayList();
    /** Zuletzt gesendete Bytes je Funktion: was das Kombi gerade weiss. */
    final Map kombi = new HashMap();
    final LinkedList schlange = new LinkedList();
    int auftraege;
    boolean sofort = true;
    boolean dispatcherWirft;
    boolean feineEntfernung;
    ThreadSwitchingTarget faden;

    static Object proxy(Class c, InvocationHandler h) {
        return Proxy.newProxyInstance(NaviEinbauTest.class.getClassLoader(), new Class[] {c}, h);
    }

    static Object standard(Class t) {
        return t == Boolean.TYPE ? (Object) Boolean.FALSE : t == Integer.TYPE ? (Object) new Integer(0)
            : t == Long.TYPE ? (Object) new Long(0) : null;
    }

    static Object roh(Class c) throws Exception {
        Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        return ((sun.misc.Unsafe) f.get(null)).allocateInstance(c);
    }

    /** Was serialize() der echten Statusklasse in den BAP-Strom schreibt. */
    static String bytes(Object e) {
        final StringBuffer b = new StringBuffer();
        ((de.vw.mib.bap.datatypes.BAPEntity) e).serialize((BitStream) proxy(BitStream.class, new InvocationHandler() {
            public Object invoke(Object p, Method m, Object[] a) {
                b.append(m.getName()).append('=');
                for (int i = 0; a != null && i < a.length; i++) {
                    b.append(a[i] instanceof byte[] ? new String((byte[]) a[i]) : String.valueOf(a[i])).append(',');
                }
                b.append(' ');
                return standard(m.getReturnType());
            }
        }));
        return b.toString();
    }

    protected void setUp() throws Exception {
        Ausgabe.leerenFuerTest();
        ring = new Rahmen();
        ordner = File.createTempFile("kombimod", "");
        assertTrue(ordner.delete() && ordner.mkdirs());
        waechter = new Waechter(ordner.getPath(), ordner.getPath(), new String[0]);
        ServiceManager.createNewInstance();
        final ServiceManager sm = ServiceManager.serviceManager;
        daten = new ASLDatapoolImpl(null, null);
        sm.dataPool = daten;
        Field[] f = ASLDatapoolImpl.class.getDeclaredFields();
        for (int i = 0; i < f.length; i++) {
            if (IntLongMap.class.isAssignableFrom(f[i].getType())) {
                f[i].setAccessible(true);
                werte = (IntLongMap) f[i].get(daten);
            }
        }
        int[][] start = {{732, 0}, {733, 0}, {734, 1}, {3937, 0}, {3010002, 0}, {3110002, 0}, {1110044, 0},
            {1584, 0}, {1643, 1}, {1110059, 0}};
        for (int i = 0; i < start.length; i++) {
            werte.put(start[i][0], start[i][1]);
        }
        sm.fixFormat = (FixFormatImpl) roh(FixFormatImpl.class);
        sm.configurationManager = (ConfigurationManager) proxy(ConfigurationManager.class, new InvocationHandler() {
            public Object invoke(Object p, Method m, Object[] a) {
                if (m.getName().equals("isFeatureFlagSet")) {
                    return Boolean.valueOf(((Integer) a[0]).intValue() == 47 && feineEntfernung);
                }
                return standard(m.getReturnType());
            }
        });
        sm.bapDispatcher = (BAPDispatcher) proxy(BAPDispatcher.class, new InvocationHandler() {
            public Object invoke(Object p, Method m, Object[] a) throws Throwable {
                if (m.getName().equals("transmitData")) {
                    if (dispatcherWirft) {
                        throw new IllegalStateException("Test: Dispatcher kaputt");
                    }
                    assertEquals(50, ((Integer) a[0]).intValue());
                    assertEquals(1, ((Integer) a[2]).intValue());
                    gesendet.add(a[1]);
                    kombi.put(a[1], new Object[] {a[3], bytes(a[3])});
                } else if (m.getName().startsWith("processDatapoolChange")) {
                    pool.getStage(((Integer) a[1]).intValue()).process(((Integer) a[2]).intValue());
                }
                return standard(m.getReturnType());
            }
        });
        faden = (ThreadSwitchingTarget) proxy(ThreadSwitchingTarget.class, new InvocationHandler() {
            public Object invoke(Object p, Method m, Object[] a) {
                if (m.getName().equals("enqueue")) {
                    auftraege++;
                    if (sofort) {
                        ((Runnable) a[0]).run();
                    } else {
                        schlange.add(a[0]);
                    }
                }
                return standard(m.getReturnType());
            }
        });
        sm.threadSwitchingTarget = faden;
        final Object lcu = proxy(BAPFunctionControlUnitExt.class, new InvocationHandler() {
            public Object invoke(Object p, Method m, Object[] a) {
                return m.getName().equals("getLogicalControlUnitID") ? new Integer(50) : standard(m.getReturnType());
            }
        });
        pool = new Pool((HsmContextDelegate) proxy(HsmContextDelegate.class, new InvocationHandler() {
            public Object invoke(Object p, Method m, Object[] a) {
                return m.getName().equals("getLogicalControlUnit") ? lcu : standard(m.getReturnType());
            }
        }));
        stages();
        kern = Kern.fuerTest(ring.datei.getPath(), waechter);
        takt();
        gesendet.clear();
    }

    void stages() {
        pool.stage(new RGStatus(), 0, "RGStatus");
        pool.stage(new DistanceToNextManeuver(), 3, "DistanceToNextManeuver");
        pool.stage(new TurnToInfo(), 3, "TurnToInfo");
        pool.stage(new DistanceToDestination(), 3, "DistanceToDestination");
        pool.stage(new TimeToDestination(), 3, "TimeToDestination");
        pool.stage(new ManeuverDescriptor(), 3, "ManeuverDescriptor");
        pool.stage(new InfoStates(), 0, "InfoStates");
        pool.stage(new ActiveRgType(), 0, "ActiveRgType");
    }

    protected void tearDown() throws Exception {
        ring.weg();
        File[] d = ordner.listFiles();
        for (int i = 0; d != null && i < d.length; i++) {
            d[i].delete();
        }
        ordner.delete();
        Ausgabe.leerenFuerTest();
    }

    /** Wie ASLDatapoolImpl.setInteger: Wert setzen, echte Beobachter der Serie benachrichtigen. */
    void setze(int id, int wert) throws Exception {
        werte.put(id, wert);
        List l = kombimod.titel.Finder.beobachter(id);
        for (int i = 0; i < l.size(); i++) {
            ((de.vw.mib.datapool.ASLDatapoolObserver) l.get(i)).datapoolValueChanged(id);
        }
    }

    void takt() throws Exception {
        ring.lebt();
        kern.takt(250);
    }

    void takte(int n) throws Exception {
        for (int i = 0; i < n; i++) {
            takt();
        }
    }

    Object kombi(int fkt) {
        Object[] o = (Object[]) kombi.get(new Integer(fkt));
        return o == null ? null : o[0];
    }

    String alles() {
        StringBuffer b = new StringBuffer();
        for (int i = 0; i < Ausgabe.FUNKTIONEN.length; i++) {
            Object[] o = (Object[]) kombi.get(new Integer(Ausgabe.FUNKTIONEN[i]));
            b.append(Ausgabe.FUNKTIONEN[i]).append(':').append(o == null ? "-" : o[1]).append('\n');
        }
        return b.toString();
    }

    void route() throws Exception {
        ring.senden(Route.MANOEVER, Rahmen.manoever(1, 1, "Hauptstraße"));
        ring.senden(Route.MANOEVER, Rahmen.manoever(2, 2, "Ringweg"));
        ring.senden(Route.STATUS, Rahmen.status(1, 1, 300, 12345, 754));
        takte(3);
    }

    int rg() {
        return ((RG_Status_Status) kombi(17)).rg_Status;
    }

    int info() {
        return ((InfoStates_Status) kombi(38)).states;
    }

    void serieHatAlles() throws Exception {
        for (int i = 0; i < Ausgabe.FUNKTIONEN.length; i++) {
            Object s = pool.getStage(Ausgabe.FUNKTIONEN[i]);
            assertSame("Serienkontext in " + Ausgabe.FUNKTIONEN[i], pool, Ausgabe.kontextFeld(s).get(s));
        }
        assertFalse(Ausgabe.istEingebaut());
    }

    /** Alle acht Serienfunktionen einmal selbst senden lassen: Vergleichsstand "Werk". */
    String werksstand() {
        for (int i = 0; i < Ausgabe.FUNKTIONEN.length; i++) {
            pool.getStage(Ausgabe.FUNKTIONEN[i]).process(-1);
        }
        return alles();
    }

    public void testFindetDatenbasis() throws Exception {
        assertSame(pool, Ausgabe.datenbasis());
    }

    public void testOhneRouteBleibtAllesUnberuehrt() throws Exception {
        takte(40);
        assertEquals(0, gesendet.size());
        serieHatAlles();
        kern.beendenFuerTest();
        assertEquals(0, gesendet.size());
    }

    public void testRouteImKombi() throws Exception {
        setze(3010002, 1);
        assertEquals("Werk: Navigation auf mobilem Geraet", 6, info());
        route();
        assertEquals(1, rg());
        assertEquals(0, info());
        ManeuverDescriptor_Status m = (ManeuverDescriptor_Status) kombi(23);
        assertEquals(13, m.maneuver_1.mainElement);
        assertEquals(64, m.maneuver_1.direction);
        assertEquals("", m.maneuver_1.sidestreets.toString());
        assertEquals(0, m.maneuver_2.mainElement);
        assertEquals("Hauptstraße", ((TurnToInfo_Status) kombi(20)).turnToInfo.toString());
        DistanceToNextManeuver_Status d = (DistanceToNextManeuver_Status) kombi(18);
        assertEquals("300,0 m", 3000, d.distanceToNextManeuver.distance);
        assertEquals(0, d.distanceToNextManeuver.unit);
        assertTrue(d.validityInformation.distanceToNextManeuverValid);
        assertEquals(0, d.bargraphInfo.bargraphOnOff);
        DistanceToDestination_Status z = (DistanceToDestination_Status) kombi(21);
        assertEquals("12 km", 120, z.distanceToDestination.distance);
        assertEquals(1, z.distanceToDestination.unit);
        assertTrue(z.validityInformation.distanceToDestinationValid);
        TimeToDestination_Status t = (TimeToDestination_Status) kombi(22);
        assertEquals(12, t.timeInfo.minute);
        assertEquals(0, t.timeInfo.hour);
        assertTrue(t.validityInformation.timeInfo_MinuteIsValid);
        assertEquals("Vorgabe des Kombis bleibt", 255, ((ActiveRgType_Status) kombi(39)).rgtype);
        assertEquals("RGStatus kommt zuletzt", new Integer(17), gesendet.get(gesendet.size() - 1));
    }

    public void testNurAenderungenUndHoechstensZweiProSekunde() throws Exception {
        route();
        gesendet.clear();
        takte(40);
        assertEquals("gleicher Stand: nichts ans Kombi", 0, gesendet.size());
        auftraege = 0;
        for (int i = 0; i < 20; i++) { /* 5 s lang alle 250 ms eine neue Entfernung */
            ring.senden(Route.STATUS, Rahmen.meter(390 - i * 10));
            takt();
        }
        assertTrue("war " + auftraege, auftraege >= 8 && auftraege <= 10);
        assertTrue(gesendet.size() >= 1);
        for (int i = 0; i < gesendet.size(); i++) {
            assertEquals("nur die Entfernung", new Integer(18), gesendet.get(i));
        }
    }

    public void testRuecknahmeStelltWerkszustandHer() throws Exception {
        pool.listen.put(new Integer(744), new Object[] {"Werksstraße", "A 99"});
        setze(3010002, 1);
        String werk = werksstand();
        route();
        assertFalse(werk.equals(alles()));
        ring.senden(Route.STATUS, Rahmen.zahl(1, 1, 0));
        takte(2);
        assertEquals(werk, alles());
        serieHatAlles();
        assertEquals(6, info());
        assertEquals("Werksstraße", ((TurnToInfo_Status) kombi(20)).turnToInfo.toString());
        gesendet.clear();
        takte(20);
        assertEquals(0, gesendet.size());
        /* Neue Route danach geht wieder. */
        route();
        assertEquals(1, rg());
    }

    public void testRuecknahmeBeiTreiberendeVerfallGeneration() throws Exception {
        String werk = werksstand();
        route();
        assertEquals(1, rg());
        for (int i = 0; i < 24; i++) { /* Herzschlag steht */
            kern.takt(250);
        }
        assertEquals("Herzschlag", werk, alles());
        serieHatAlles();
        takt();
        route();
        assertEquals(1, rg());
        ring.gen++;
        takte(2);
        assertEquals("Generation", werk, alles());
        route();
        assertEquals(1, rg());
        ring.zustand = 5;
        takte(2);
        assertEquals("vom iPhone abgelehnt", werk, alles());
        ring.zustand = 4;
        takte(2);
        ring.senden(Route.STATUS, Rahmen.status(1, 1, 300, 12345, 754));
        takte(3);
        assertEquals(1, rg());
        takte(481);
        assertEquals("120 s Stille", werk, alles());
        route();
        assertEquals(1, rg());
        kern.beendenFuerTest();
        assertEquals("Modul beendet", werk, alles());
        serieHatAlles();
        takte(3);
        assertEquals("nach dem Ende nichts mehr", werk, alles());
    }

    public void testWerksnaviHatVorrang() throws Exception {
        /* Werksnavigation fuehrt schon: gar nicht erst einbauen. */
        werksRoute();
        setze(732, 1);
        String werk = werksstand();
        assertEquals(14, ((ManeuverDescriptor_Status) kombi(23)).maneuver_1.mainElement);
        gesendet.clear();
        route();
        takte(20);
        assertEquals(0, gesendet.size());
        assertEquals(werk, alles());
        serieHatAlles();
        /* Werksnavigation fertig: CarPlay kommt binnen gut 2 s. */
        pool.listen.clear();
        setze(732, 0);
        assertEquals(0, rg());
        takte(10);
        assertEquals(1, rg());
        assertEquals("Hauptstraße", ((TurnToInfo_Status) kombi(20)).turnToInfo.toString());
    }

    void werksRoute() {
        pool.listen.put(new Integer(751), new Object[] {new Integer(14), new Integer(32), new Integer(0), ""});
        pool.listen.put(new Integer(741), new Object[] {new Integer(150), new Integer(0), new Integer(1), new Integer(40)});
        pool.listen.put(new Integer(744), new Object[] {"Werksstraße", ""});
        pool.listen.put(new Integer(749), new Object[] {new Integer(5000), new Integer(255)});
        pool.listen.put(new Integer(1110060), new Object[] {Boolean.TRUE, new Integer(7), new Integer(1)});
    }

    public void testWerksnaviUebernimmtWaehrendDerRoute() throws Exception {
        for (int zustand = 2; zustand >= 1; zustand--) { /* 2 = Berechnung, 1 = Fuehrung */
            route();
            assertEquals(1, rg());
            werksRoute();
            setze(732, zustand);
            /* Schon vor dem naechsten Takt gelten fuer alle 732-Beobachter Werkswerte. */
            assertEquals(14, ((ManeuverDescriptor_Status) kombi(23)).maneuver_1.mainElement);
            takte(3);
            String ist = alles();
            assertEquals("alle Funktionen wie vom Werk", werksstand(), ist);
            assertEquals("Werksstraße", ((TurnToInfo_Status) kombi(20)).turnToInfo.toString());
            serieHatAlles();
            pool.listen.clear();
            setze(732, 0);
            takte(10);
            assertEquals(1, rg());
        }
    }

    public void testSerieUeberschreibtRouteNicht() throws Exception {
        route();
        String ist = alles();
        setze(3010002, 1);
        assertEquals("InfoStates 6 unterdrueckt", 0, info());
        setze(734, 0);
        setze(733, 1);
        setze(1110044, 1);
        assertEquals(1, rg());
        assertEquals("kein Kartenbild", 0, ((ActiveRgType_Status) kombi(39)).rgtype);
        setze(1110044, 0);
        assertEquals(ist, alles());
    }

    public void testNeueStagesDerSerie() throws Exception {
        route();
        BAPStage alt = pool.getStage(23);
        stages(); /* Serie legt ihre Funktionen neu an (z. B. Sprachwechsel) */
        kombi.clear();
        takte(10);
        assertEquals(1, rg());
        assertEquals(13, ((ManeuverDescriptor_Status) kombi(23)).maneuver_1.mainElement);
        assertSame("alte Stage hat wieder ihren Kontext", pool, Ausgabe.kontextFeld(alt).get(alt));
        ring.senden(Route.STATUS, Rahmen.zahl(1, 1, 0));
        takte(3);
        serieHatAlles();
        assertEquals(0, rg());
    }

    public void testMeilenFeinUndAnkunftszeit() throws Exception {
        werte.put(1584, 1);
        werte.put(1643, 0);
        werte.put(1110059, 1); /* Ankunftszeit: Systemdienst fehlt am PC -> Restzeit */
        route();
        assertEquals(4, ((DistanceToNextManeuver_Status) kombi(18)).distanceToNextManeuver.unit);
        assertEquals(4, ((DistanceToDestination_Status) kombi(21)).distanceToDestination.unit);
        TimeToDestination_Status t = (TimeToDestination_Status) kombi(22);
        assertEquals(1, t.timeInfo.navigationTimeFormat);
        assertEquals(0, t.timeInfo.timeInfoType);
        assertEquals(12, t.timeInfo.minute);
        werte.put(1584, 0);
        feineEntfernung = true;
        ring.senden(Route.STATUS, Rahmen.meter(60));
        takte(3);
        assertEquals(600, ((DistanceToNextManeuver_Status) kombi(18)).distanceToNextManeuver.distance);
        ring.senden(Route.STATUS, Rahmen.meter(45000));
        takte(3);
        assertFalse("ueber 20 km ungueltig wie ab Werk",
            ((DistanceToNextManeuver_Status) kombi(18)).validityInformation.distanceToNextManeuverValid);
        assertEquals(11, ((ManeuverDescriptor_Status) kombi(23)).maneuver_1.mainElement);
    }

    public void testNichtGefundenOderKaputt() throws Exception {
        ServiceManager gut = ServiceManager.serviceManager;
        ServiceManager.serviceManager = null;
        route();
        takte(10);
        ServiceManager.serviceManager = gut;
        gut.threadSwitchingTarget = null;
        takte(20);
        assertEquals(0, gesendet.size());
        gut.threadSwitchingTarget = faden;
        gut.dataPool = null;
        takte(40);
        assertEquals(0, gesendet.size());
        assertEquals("fehlt nur: kein Fehler", 0, kern.fehler);
        gut.dataPool = daten;
        for (int i = 0; i < 130; i++) {
            takt();
        }
        assertEquals("spaeter gefunden", 1, rg());
    }

    public void testDispatcherWirft() throws Exception {
        dispatcherWirft = true;
        route();
        takte(400);
        assertTrue("Fehler gezaehlt, aber gebremst: " + kern.fehler, kern.fehler > 3);
        for (int i = 0; i < Ausgabe.FUNKTIONEN.length; i++) {
            Object s = pool.getStage(Ausgabe.FUNKTIONEN[i]);
            assertSame(pool, Ausgabe.kontextFeld(s).get(s));
        }
        dispatcherWirft = false;
    }

    /** Werksnavigation startet, ihre Listen sind noch leer: "Zielfuehrung aus" darf sie nie verdecken. */
    public void testWerksnaviMitLeerenListen() throws Exception {
        route();
        assertEquals(1, rg());
        pool.leereListenWerfen = true;
        werte.put(732, 1); /* ohne die Beobachter: die Meldung der Serie kommt erst noch */
        ring.senden(Route.STATUS, Rahmen.zahl(1, 1, 0));
        for (int i = 0; i < 8; i++) {
            takt();
            assertEquals("Werksfuehrung bleibt an", "1", String.valueOf(rg()));
        }
        for (int i = 0; i < Ausgabe.FUNKTIONEN.length; i++) {
            Object s = pool.getStage(Ausgabe.FUNKTIONEN[i]);
            assertSame("Kontext sofort zurueck", pool, Ausgabe.kontextFeld(s).get(s));
        }
        pool.leereListenWerfen = false;
        werksRoute();
        takte(12);
        /* 20 warf vorher; 23 liest leere Listen ohne Fehler, die Serie meldet es selbst, sobald ihre Liste kommt. */
        assertEquals("wird nachgeholt", "Werksstraße", ((TurnToInfo_Status) kombi(20)).turnToInfo.toString());
        serieHatAlles();
        assertEquals(0, kern.fehler);
    }

    public void testLeereWerkslistenBeimRueckbau() throws Exception {
        route();
        pool.leereListenWerfen = true;
        ring.senden(Route.STATUS, Rahmen.zahl(1, 1, 0));
        takte(3);
        assertEquals(0, rg());
        assertEquals("", ((TurnToInfo_Status) kombi(20)).turnToInfo.toString());
        assertFalse(((DistanceToNextManeuver_Status) kombi(18)).validityInformation.distanceToNextManeuverValid);
        serieHatAlles();
        assertEquals(0, kern.fehler);
    }

    /** BAP-Thread haengt: es stapelt sich nichts; spaet ausgefuehrte Auftraege schaden nicht. */
    public void testLangsamerBapFaden() throws Exception {
        String werk = werksstand();
        sofort = false;
        route();
        takte(40);
        assertEquals("hoechstens ein Auftrag", 1, schlange.size());
        kern.beendenFuerTest();
        assertEquals("dazu Rueckbau aus stop() und aus dem Arbeitsthread", 3, schlange.size());
        while (!schlange.isEmpty()) {
            ((Runnable) schlange.removeFirst()).run();
        }
        assertEquals(werk, alles());
        serieHatAlles();
        /* Ende, waehrend noch angezeigt wird. */
        kern = Kern.fuerTest(ring.datei.getPath(), waechter);
        sofort = true;
        takt();
        route();
        assertEquals(1, rg());
        sofort = false;
        kern.beendenFuerTest();
        Kern neu = Kern.fuerTest(ring.datei.getPath(), waechter);
        while (!schlange.isEmpty()) {
            ((Runnable) schlange.removeFirst()).run();
        }
        assertEquals("Rueckbau auch, wenn schon ein neuer Lauf da ist", werk, alles());
        serieHatAlles();
        assertNotNull(neu);
    }

    boolean da(String name) {
        return new File(ordner, name).exists();
    }

    public void testStehenderArbeitsthread() throws Exception {
        String werk = werksstand();
        route();
        assertEquals(1, rg());
        /* Nur stop(), der Arbeitsthread raeumt nicht auf. */
        sofort = false;
        kern.stop("steht");
        setze(3010002, 1);
        assertEquals("nach stop() wird nichts mehr ersetzt", 6, info());
        setze(3010002, 0);
        assertEquals(1, schlange.size());
        ((Runnable) schlange.removeFirst()).run();
        assertEquals(werk, alles());
        serieHatAlles();
        /* Ein stop() eines alten Laufs darf dem neuen nichts wegnehmen. */
        Kern alt = kern;
        sofort = true;
        kern = Kern.fuerTest(ring.datei.getPath(), waechter);
        takt();
        route();
        assertEquals(1, rg());
        alt.stop("nochmal");
        assertEquals(1, rg());
    }

    public void testAbsturzmarkeLiegtVorDemErstenZeigen() throws Exception {
        werksRoute();
        setze(732, 1);
        route();
        takte(12);
        assertFalse("Werksnavigation: keine Marke noetig", da("navi-zeigt-busy"));
        pool.listen.clear();
        setze(732, 0);
        final boolean[] lag = {false};
        final ThreadSwitchingTarget echt = faden;
        ServiceManager.serviceManager.threadSwitchingTarget = (ThreadSwitchingTarget) proxy(
            ThreadSwitchingTarget.class, new InvocationHandler() {
                public Object invoke(Object p, Method m, Object[] a) {
                    boolean vorher = da("navi-zeigt-busy");
                    echt.enqueue((Runnable) a[0]);
                    if (Ausgabe.istEingebaut() && !lag[0]) {
                        assertTrue("Marke vor dem Einbau", vorher);
                        lag[0] = true;
                    }
                    return null;
                }
            });
        takte(12);
        assertTrue(lag[0]);
        assertEquals(1, rg());
        /* 60 s ueberstanden: Marke weg, kommt in diesem Start nicht wieder. */
        takte(230);
        assertTrue(da("navi-zeigt-busy"));
        assertTrue(new File(ordner, "navi-zeigt-fehl").createNewFile());
        takte(20);
        assertFalse(da("navi-zeigt-busy"));
        assertFalse(da("navi-zeigt-fehl"));
        ring.senden(Route.STATUS, Rahmen.zahl(1, 1, 0));
        takte(3);
        route();
        assertEquals(1, rg());
        assertFalse(da("navi-zeigt-busy"));
    }

    public void testAbsturzmarkeNachRegulaererRuecknahme() throws Exception {
        route();
        assertTrue(da("navi-zeigt-busy"));
        ring.senden(Route.STATUS, Rahmen.zahl(1, 1, 0));
        takte(10);
        assertEquals(0, rg());
        assertTrue("Nachlauf 5 s", da("navi-zeigt-busy"));
        takte(15);
        assertFalse(da("navi-zeigt-busy"));
        route();
        assertTrue("noch nicht bewaehrt: neue Marke", da("navi-zeigt-busy"));
        assertEquals(1, rg());
        kern.beendenFuerTest();
        assertFalse("regulaeres Ende", da("navi-zeigt-busy"));
    }

    public void testOhneMarkeWirdNichtGezeigt() throws Exception {
        /* Nicht beschreibbar und auch nicht loeschbar: ein Ordner mit Inhalt. */
        File sperre = new File(ordner, "navi-zeigt-busy");
        assertTrue(sperre.mkdir() && new File(sperre, "x").createNewFile());
        route();
        takte(40);
        assertEquals(0, gesendet.size());
        serieHatAlles();
        assertEquals(0, kern.fehler);
        assertTrue(new File(sperre, "x").delete() && sperre.delete());
        takte(130);
        assertEquals(1, rg());
    }

    public void testUhrsprungSchaltetNichtAb() {
        kern.letzterTakt = System.currentTimeMillis() - 3600000;
        assertTrue(kern.laeuft());
        assertTrue(kern.laeuft());
        assertFalse("steht wirklich", kern.laeuft());
        kern.letzterTakt = System.currentTimeMillis();
        assertTrue(kern.laeuft());
    }

    void datei(String name, String inhalt) throws Exception {
        java.io.FileOutputStream o = new java.io.FileOutputStream(new File(ordner, name));
        o.write(inhalt.getBytes("UTF-8"));
        o.close();
    }

    String inhalt(String name) throws Exception {
        java.io.RandomAccessFile f = new java.io.RandomAccessFile(new File(ordner, name), "r");
        byte[] b = new byte[(int) f.length()];
        f.readFully(b);
        f.close();
        return new String(b, "UTF-8");
    }

    /** Neuer Lauf mit Options- und Protokolldateien im Testordner. */
    void mitOrdner() throws Exception {
        kern.beendenFuerTest();
        Ausgabe.leerenFuerTest();
        String o = ordner.getPath().replace(File.separatorChar, '/') + "/";
        kern = Kern.fuerTest(ring.datei.getPath(), waechter, o, o);
        werksstand();
        takt();
        gesendet.clear();
    }

    int stelle(int fkt) {
        return gesendet.indexOf(new Integer(fkt));
    }

    public void testOptionZweiWieAndroidAuto() throws Exception {
        String werk = werksstand();
        datei("navi-option", "2\n");
        mitOrdner();
        setze(3010002, 1);
        gesendet.clear();
        route();
        assertEquals(1, rg());
        assertEquals("Pfeile aus dem Manoever", 0, ((ActiveRgType_Status) kombi(39)).rgtype);
        assertEquals(0, info());
        assertTrue("39 vor 17 vor 23", stelle(39) >= 0 && stelle(39) < stelle(17) && stelle(17) < stelle(23));
        DistanceToNextManeuver_Status d = (DistanceToNextManeuver_Status) kombi(18);
        assertEquals(1, d.bargraphInfo.bargraphOnOff);
        assertEquals(100, d.bargraphInfo.bargraph);
        assertTrue(d.validityInformation.distanceToNextManeuverValid);
        ring.senden(Route.STATUS, Rahmen.meter(150));
        takte(3);
        assertEquals(50, ((DistanceToNextManeuver_Status) kombi(18)).bargraphInfo.bargraph);
        ring.senden(Route.STATUS, Rahmen.meter(1500));
        takte(3);
        assertEquals("weit weg: kein Balken", 0, ((DistanceToNextManeuver_Status) kombi(18)).bargraphInfo.bargraphOnOff);
        /* Das Kombi wuenscht sich waehrenddessen den Kompass (2): binnen gut 2 s gilt wieder 0. */
        ActiveRgType_SetGet w = new ActiveRgType_SetGet();
        w.rgtype = 2;
        ActiveRgType s = (ActiveRgType) pool.getStage(39);
        s.setGetProperty(w, pool.getPropertyListener(s));
        takte(12);
        assertEquals(0, ((ActiveRgType_Status) kombi(39)).rgtype);
        assertTrue(inhalt("kombimod-navi.log").indexOf("Werkswert 39 = 2") >= 0);
        w.rgtype = 255;
        s.setGetProperty(w, pool.getPropertyListener(s));
        setze(3010002, 0);
        ring.senden(Route.STATUS, Rahmen.zahl(1, 1, 0));
        takte(3);
        assertEquals("danach wieder Werk", werk, alles());
        serieHatAlles();
    }

    public void testOptionDreiWieWerksnavigation() throws Exception {
        datei("navi-option", "3\n");
        mitOrdner();
        route();
        assertEquals(255, ((ActiveRgType_Status) kombi(39)).rgtype);
        assertTrue(stelle(17) >= 0 && stelle(17) < stelle(23));
        DistanceToNextManeuver_Status d = (DistanceToNextManeuver_Status) kombi(18);
        assertEquals(1, d.bargraphInfo.bargraphOnOff);
        assertFalse("wie H25: Balken statt Zahl", d.validityInformation.distanceToNextManeuverValid);
    }

    /** Dieselbe Abbiegung einmal von der ECHTEN Werksnavigation, einmal von Option 3: gleiche Bytes ans Kombi. */
    public void testOptionDreiIstBytegleichMitDemWerk() throws Exception {
        int[][] f = {{13, 192, 300, 100}, {13, 64, 150, 50}, {25, 64, 90, 30}, {21, 64, 240, 80}};
        int[] typ = {2, 1, 4, 30};
        datei("navi-option", "3\n");
        mitOrdner();
        for (int i = 0; i < f.length; i++) {
            pool.listen.put(new Integer(751), new Object[] {new Integer(f[i][0]), new Integer(f[i][1]), new Integer(0), ""});
            pool.listen.put(new Integer(741), new Object[] {new Integer(f[i][2]), new Integer(0), new Integer(1), new Integer(f[i][3])});
            pool.listen.put(new Integer(744), new Object[] {"Hauptstraße", ""});
            pool.listen.put(new Integer(749), new Object[] {new Integer(12300), new Integer(255)});
            pool.listen.put(new Integer(1110060), new Object[] {Boolean.TRUE, new Integer(12), new Integer(0)});
            setze(732, 1);
            String werk = werksstand();
            assertEquals("Vergleich ist echt", f[i][0], ((ManeuverDescriptor_Status) kombi(23)).maneuver_1.mainElement);
            pool.listen.clear();
            setze(732, 0);
            werksstand();
            ring.senden(Route.MANOEVER, Rahmen.manoever(1, typ[i], "Hauptstraße"));
            ring.senden(Route.STATUS, Rahmen.status(1, 1, f[i][2], 12345, 754));
            takte(12);
            assertEquals("Fall " + i, werk, alles());
            ring.senden(Route.STATUS, Rahmen.zahl(1, 1, 0));
            takte(3);
        }
    }

    public void testOptionVierFuenfSechs() throws Exception {
        String werk = werksstand();
        datei("navi-option", "4\n");
        mitOrdner();
        route();
        assertEquals(0, ((ActiveRgType_Status) kombi(39)).rgtype);
        DistanceToNextManeuver_Status d = (DistanceToNextManeuver_Status) kombi(18);
        assertEquals(0, d.bargraphInfo.bargraphOnOff);
        assertTrue(d.validityInformation.distanceToNextManeuverValid);
        /* 5: Ansicht, gut 1 s spaeter Zielfuehrung, gut 1 s spaeter Pfeil. */
        datei("navi-option", "5\n");
        gesendet.clear();
        int t39 = -1;
        int t17 = -1;
        int t23 = -1;
        for (int i = 0; i < 40; i++) {
            takt();
            if (t39 < 0 && ((ActiveRgType_Status) kombi(39)).rgtype == 0 && rg() == 0) {
                t39 = i;
            }
            if (t39 >= 0 && t17 < 0 && rg() == 1) {
                t17 = i;
                assertEquals("noch kein Pfeil", 0, ((ManeuverDescriptor_Status) kombi(23)).maneuver_1.mainElement);
            }
            if (t17 >= 0 && t23 < 0 && ((ManeuverDescriptor_Status) kombi(23)).maneuver_1.mainElement == 13) {
                t23 = i;
            }
        }
        assertTrue(t39 + " " + t17 + " " + t23, t39 >= 0 && t17 - t39 >= 4 && t17 - t39 <= 6 && t23 - t17 >= 4 && t23 - t17 <= 6);
        /* Waehrend der Fahrt aendert sich die Entfernung dauernd: die Stufen muessen trotzdem durchlaufen,
           und die Serie darf spaetere Funktionen nicht vorziehen. */
        ring.senden(Route.STATUS, Rahmen.zahl(1, 1, 0));
        takte(4);
        assertEquals(0, rg());
        ring.senden(Route.MANOEVER, Rahmen.manoever(1, 1, "Hauptstraße"));
        int arg = -1;
        for (int i = 0; i < 24; i++) {
            ring.senden(Route.STATUS, Rahmen.status(1, 1, 900 - i * 10, 12345, 754));
            takt();
            pool.getStage(23).process(-1);
            if (rg() == 0) {
                assertEquals("Pfeil nicht vor der Zielfuehrung", 0,
                    ((ManeuverDescriptor_Status) kombi(23)).maneuver_1.mainElement);
            } else if (arg < 0) {
                arg = i;
            }
        }
        assertTrue("Zielfuehrung nach " + arg, arg > 3 && arg < 12);
        assertEquals("Pfeil trotz laufender Entfernung", 13, ((ManeuverDescriptor_Status) kombi(23)).maneuver_1.mainElement);
        ring.senden(Route.MANOEVER, Rahmen.manoever(1, 1, "Hauptstraße"));
        /* 6: Pfeil auch weit vorher, sonst "Strasse folgen". */
        ring.senden(Route.STATUS, Rahmen.meter(4000));
        takte(4);
        assertEquals(11, ((ManeuverDescriptor_Status) kombi(23)).maneuver_1.mainElement);
        datei("navi-option", "6\n");
        takte(20);
        assertEquals(13, ((ManeuverDescriptor_Status) kombi(23)).maneuver_1.mainElement);
        assertEquals(64, ((ManeuverDescriptor_Status) kombi(23)).maneuver_1.direction);
        assertEquals(0, kern.fehler);
        ring.senden(Route.STATUS, Rahmen.zahl(1, 1, 0));
        takte(3);
        assertEquals(werk, alles());
        serieHatAlles();
    }

    public void testWechselZeigtAlleOptionenNacheinander() throws Exception {
        String werk = werksstand();
        datei("navi-option", "wechsel\n");
        mitOrdner();
        boolean[] da = new boolean[Option.ANZAHL + 1];
        int aus = 0;
        int vorher = 0;
        for (int i = 0; i < 1500 && aus < Option.ANZAHL; i++) { /* ein Umlauf dauert gut 180 s */
            if (i % 40 == 0) {
                ring.senden(Route.MANOEVER, Rahmen.manoever(1, 1, "Hauptstraße"));
                ring.senden(Route.STATUS, Rahmen.status(1, 1, 300, 12345, 754));
            }
            takt();
            if (rg() == 1) {
                String t = ((TurnToInfo_Status) kombi(20)).turnToInfo.toString();
                if (t.length() == 0) {
                    continue; /* Option 5 schickt den Text erst in der letzten Stufe */
                }
                int nr = t.charAt(0) - '0';
                assertEquals(nr + ": Hauptstraße", t);
                da[nr] = true;
                assertEquals("Option " + nr, nr == 1 || nr == 3 ? 255 : 0,
                    ((ActiveRgType_Status) kombi(39)).rgtype);
            } else if (vorher == 1) {
                aus++;
                assertEquals("dazwischen echter Werkszustand", werk, alles());
            }
            vorher = rg();
        }
        for (int i = 1; i <= Option.ANZAHL; i++) {
            assertTrue("Option " + i, da[i]);
        }
        assertEquals("einmal ganz herum", Option.ANZAHL, aus);
        assertEquals(0, kern.fehler);
        ring.senden(Route.STATUS, Rahmen.zahl(1, 1, 0));
        takte(3);
        assertEquals(werk, alles());
        serieHatAlles();
        String s = inhalt("kombimod-navi.stand");
        for (int i = 1; i <= Option.ANZAHL; i++) {
            assertTrue(s, s.indexOf(" " + i + "=") > 0 && s.indexOf(" " + i + "=0s") < 0);
        }
    }

    /** Ohne iPhone und ohne Ring: Testbilder ueber die RAM-Datei, begrenzt, Werksnavi geht vor. */
    public void testTestbilderImStand() throws Exception {
        String werk = werksstand();
        mitOrdner();
        ring.zustand = 9; /* Ring ungueltig = kein iPhone */
        ring.kopf();
        for (int i = 0; i < 20; i++) {
            kern.takt(250);
        }
        assertEquals(0, gesendet.size());
        datei("kombimod-navi-test", "");
        for (int i = 0; i < 20; i++) {
            kern.takt(250);
        }
        assertEquals(1, rg());
        assertEquals("TEST rechts", ((TurnToInfo_Status) kombi(20)).turnToInfo.toString());
        assertEquals(192, ((ManeuverDescriptor_Status) kombi(23)).maneuver_1.direction);
        for (int i = 0; i < 20; i++) {
            kern.takt(250);
        }
        assertEquals("TEST links", ((TurnToInfo_Status) kombi(20)).turnToInfo.toString());
        werksRoute();
        setze(732, 1);
        for (int i = 0; i < 4; i++) {
            kern.takt(250);
        }
        assertEquals("Werksnavigation geht vor", "Werksstraße", ((TurnToInfo_Status) kombi(20)).turnToInfo.toString());
        pool.listen.clear();
        setze(732, 0);
        for (int i = 0; i < 12; i++) {
            kern.takt(250);
        }
        assertEquals(1, rg());
        /* Echte Route geht vor. */
        ring.zustand = 4;
        takt();
        route();
        assertEquals("Hauptstraße", ((TurnToInfo_Status) kombi(20)).turnToInfo.toString());
        ring.senden(Route.STATUS, Rahmen.zahl(1, 1, 0));
        takte(40);
        assertEquals("nach einer echten Route kein Testbild von selbst", werk, alles());
        serieHatAlles();
        assertTrue(new File(ordner, "kombimod-navi-test").setLastModified(1000000000000L));
        takte(20);
        assertEquals("neuer Auftrag", 1, rg());
        for (long ms = 0; ms < Option.TEST_MS; ms += 250) {
            takt();
        }
        assertEquals("endet von selbst, obwohl die Datei noch da ist", werk, alles());
        assertTrue(new File(ordner, "kombimod-navi-test").setLastModified(1100000000000L));
        takte(20);
        assertEquals("derselbe Auftrag noch einmal", 1, rg());
        /* Loeschen und neu anlegen startet wieder, Loeschen beendet sofort. */
        assertTrue(new File(ordner, "kombimod-navi-test").delete());
        takte(10);
        datei("kombimod-navi-test", "");
        takte(20);
        assertEquals(1, rg());
        /* Ein Bild gezielt ausloesen und halten, dazu eine Option nur im RAM. */
        String[] text = {"rechts", "links", "geradeaus", "Kreisel", "wenden", "Ziel"};
        for (int i = 0; i < text.length; i++) {
            datei("kombimod-navi-test", (i + 1) + "\n");
            datei("kombimod-navi-option", (i + 1) + "\n");
            takte(24);
            assertEquals("TEST " + text[i], ((TurnToInfo_Status) kombi(20)).turnToInfo.toString());
            assertEquals(i == 0 || i == 2 ? 255 : 0, ((ActiveRgType_Status) kombi(39)).rgtype);
            takte(40);
            assertEquals("bleibt stehen", "TEST " + text[i], ((TurnToInfo_Status) kombi(20)).turnToInfo.toString());
        }
        assertTrue(new File(ordner, "kombimod-navi-option").delete());
        assertTrue(new File(ordner, "kombimod-navi-test").delete());
        takte(12);
        assertEquals(werk, alles());
        assertEquals(0, kern.fehler);
    }

    public void testOptionsdateien() throws Exception {
        mitOrdner();
        String[] inhalt = {"", "x", "0", "7", "9\n", "-1"};
        for (int i = 0; i < inhalt.length; i++) {
            datei("navi-option", inhalt[i]);
            Option o = new Option(ordner.getPath() + "/", ordner.getPath() + "/");
            o.lesen(0);
            assertEquals("'" + inhalt[i] + "'", 1, o.nummer());
            assertFalse(o.wechselt());
        }
        datei("navi-option", "2\n");
        datei("kombimod-navi-option", "3\n");
        Option o = new Option(ordner.getPath() + "/", ordner.getPath() + "/");
        o.lesen(0);
        assertEquals("RAM geht vor", 3, o.nummer());
        assertTrue(new File(ordner, "kombimod-navi-option").delete());
        o.lesen(1000);
        assertEquals("erst nach 2 s neu gelesen", 3, o.nummer());
        o.lesen(2000);
        assertEquals(2, o.nummer());
    }

    /** Protokoll: aussagekraeftig, ohne Strassennamen, begrenzt. */
    public void testProtokollOhneNamenUndBegrenzt() throws Exception {
        datei("navi-option", "2\n");
        mitOrdner();
        route();
        takte(20);
        String l = inhalt("kombimod-navi.log");
        String s = inhalt("kombimod-navi.stand");
        assertTrue(l, l.indexOf("Status 1 Schritt 1 Meter 300") >= 0);
        assertTrue(l, l.indexOf("Manoever 2 Typ 2") >= 0);
        assertTrue(l, l.indexOf("Kombi 23 = 13/64") >= 0);
        assertTrue(l, l.indexOf("Kombi 39 = 0") >= 0);
        assertTrue(l, l.indexOf("Werkswert 39 = 255") >= 0);
        assertTrue(l, l.indexOf("Kombi 17 = 1") >= 0);
        assertTrue(s, s.indexOf("Status 1, Manoever 2") >= 0);
        for (int i = 0; i < 6000; i++) {
            ring.senden(Route.MANOEVER, Rahmen.manoever(i % 9, i % 50, "Geheimweg"));
            ring.senden(Route.STATUS, Rahmen.status(1, i % 9, i % 900, 12345, 754));
            takt();
        }
        l = inhalt("kombimod-navi.log");
        s = inhalt("kombimod-navi.stand");
        assertTrue("war " + l.length(), l.length() <= Bericht.LOG_MAX && l.length() > 10000);
        String[] geheim = {"Hauptstra", "Ringweg", "Geheimweg", "Anweisung", "Jetztstra"};
        for (int i = 0; i < geheim.length; i++) {
            assertTrue(geheim[i], l.indexOf(geheim[i]) < 0 && s.indexOf(geheim[i]) < 0);
        }
        assertTrue(s.length() < 700);
        assertEquals(0, kern.fehler);
    }

    /** Echter Arbeitsthread: Start, Anzeige, Stopp, Rueckbau. */
    public void testMitEchtemThread() throws Exception {
        String werk = werksstand();
        kern.beendenFuerTest();
        Kern k = new Kern(ring.datei.getPath(), waechter, "/gibt-es-nicht/", "/gibt-es-nicht/");
        k.start(null);
        try {
            new Kern(ring.datei.getPath(), waechter, "/gibt-es-nicht/", "/gibt-es-nicht/").start(null);
            fail("zweiter Start");
        } catch (IllegalStateException e) {
            /* erwartet */
        }
        Thread.sleep(600);
        /* Grosszuegig: auf einem ausgelasteten PC kommt der Arbeitsthread sekundenlang nicht dran. */
        for (int i = 0; i < 900 && rg() != 1; i++) {
            if (i % 20 == 0) {
                /* Wiederholen, sonst faellt es bei Ueberlast aus dem Ring (48 Plaetze). */
                ring.senden(Route.MANOEVER, Rahmen.manoever(1, 1, "Hauptstraße"));
            }
            ring.herz++;
            ring.senden(Route.STATUS, Rahmen.status(1, 1, 300, 12345, 754));
            Thread.sleep(100);
        }
        assertEquals(1, rg());
        assertTrue(k.laeuft());
        k.stop("Test");
        assertFalse(k.laeuft());
        for (int i = 0; i < 600 && rg() == 1; i++) {
            Thread.sleep(100);
        }
        /* Bis der Arbeitsthread wirklich zu Ende ist, sonst landet sein Abschlussauftrag im naechsten Test. */
        Field lebendig = Kern.class.getDeclaredField("lebendig");
        lebendig.setAccessible(true);
        for (int i = 0; i < 600 && lebendig.getBoolean(k); i++) {
            Thread.sleep(100);
        }
        assertFalse("Arbeitsthread beendet", lebendig.getBoolean(k));
        assertEquals(werk, alles());
        serieHatAlles();
    }
}
