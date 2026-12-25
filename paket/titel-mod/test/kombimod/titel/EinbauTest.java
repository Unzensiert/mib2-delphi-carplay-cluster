package kombimod.titel;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import junit.framework.TestCase;

import de.vw.mib.asl.api.bap.timer.Timer;
import de.vw.mib.bap.datatypes.BAPEntity;
import de.vw.mib.bap.functions.Property;
import de.vw.mib.bap.functions.PropertyListener;
import de.vw.mib.bap.mqbab2.ServiceManager;
import de.vw.mib.bap.mqbab2.audiosd.functions.CurrentStationInfo;
import de.vw.mib.bap.mqbab2.common.api.stages.BAPStageContext;
import de.vw.mib.bap.mqbab2.common.api.stages.BAPStageInitializer;
import de.vw.mib.bap.mqbab2.common.api.stages.BAPStageObserver;
import de.vw.mib.bap.mqbab2.generated.audiosd.serializer.CurrentStationInfo_Status;
import de.vw.mib.datapool.internal.ASLDatapoolImpl;
import de.vw.mib.genericevents.ThreadSwitchingTarget;

/**
 * Laesst den ECHTEN Delphi-Bytecode (aus MIBHMI.jxe gewandelt) von CurrentStationInfo,
 * CurrentStationInfo_Status, BAPString, BAPStageObserver und ASLDatapoolImpl auf dem PC laufen.
 * Nur die Umgebung (Datenpoolwerte, Timer, Thread-Umschalter, BAP-Listener) ist nachgebildet.
 */
public class EinbauTest extends TestCase {
    /** Datenpoolwerte, die CurrentStationInfoStage liest. */
    final Map werte = new HashMap();
    final List gesendet = new ArrayList();
    BAPStageContext serie;
    CurrentStationInfo funktion;
    Kern kern;

    void titel(String t, String a, String al, boolean ok) {
        new CarPlayHoerer(kern, kern.aboGeneration).updateNowPlayingData(
            ok ? new org.dsi.ifc.carplay.TrackData(t, 1, al, a, "", "") : null, ok ? 1 : 2);
        kern.taktFuerTest();
    }

    static Object standard(Class t) {
        if (t == Boolean.TYPE) {
            return Boolean.FALSE;
        }
        if (t == Integer.TYPE) {
            return new Integer(0);
        }
        if (t == Long.TYPE) {
            return new Long(0);
        }
        return null;
    }

    protected void setUp() throws Exception {
        kern = Kern.fuerTest();
        werte.put(new Integer(1470), new Integer(6)); /* Audioquelle: Smartphone-Integration */
        werte.put(new Integer(2910004), new Integer(2)); /* Verbindungstyp: CarPlay */
        final PropertyListener empfaenger = new PropertyListener() {
            public boolean statusProperty(BAPEntity e, Property p) {
                CurrentStationInfo_Status s = (CurrentStationInfo_Status) e;
                gesendet.add(new String[] {s.primaryInformation.toString(), String.valueOf(s.pi_Type),
                    s.secondaryInformation.toString(), String.valueOf(s.si_Type),
                    s.tertiaryInformation.toString(), String.valueOf(s.ti_Type)});
                return true;
            }

            public boolean statusAckProperty(BAPEntity e, Property p) {
                return true;
            }

            public void requestError(int a, de.vw.mib.bap.functions.BAPFunction f) {
            }
        };
        serie = (BAPStageContext) Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class[] {BAPStageContext.class}, new InvocationHandler() {
                public Object invoke(Object p, Method m, Object[] a) {
                    String n = m.getName();
                    if (n.equals("dequeueBAPEntity")) {
                        return new CurrentStationInfo_Status();
                    }
                    if (n.equals("getPropertyListener")) {
                        return empfaenger;
                    }
                    if (n.equals("getInteger")) {
                        Object v = werte.get(a[0]);
                        return v != null ? v : a[1];
                    }
                    if (n.equals("getBoolean") || n.equals("getString")) {
                        return a[1];
                    }
                    if (n.equals("getStringListValue")) {
                        return "";
                    }
                    if (n.equals("hashCode")) {
                        return new Integer(System.identityHashCode(p));
                    }
                    if (n.equals("equals")) {
                        return Boolean.valueOf(p == a[0]);
                    }
                    return standard(m.getReturnType());
                }
            });
        final Timer timer = (Timer) Proxy.newProxyInstance(getClass().getClassLoader(), new Class[] {Timer.class},
            new InvocationHandler() {
                public Object invoke(Object p, Method m, Object[] a) {
                    return standard(m.getReturnType());
                }
            });
        BAPStageInitializer init = (BAPStageInitializer) Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class[] {BAPStageInitializer.class}, new InvocationHandler() {
                public Object invoke(Object p, Method m, Object[] a) {
                    if (m.getName().equals("createTimer")) {
                        return timer;
                    }
                    return standard(m.getReturnType());
                }
            });
        ServiceManager.createNewInstance();
        ServiceManager.serviceManager.dataPool = new ASLDatapoolImpl(null, null);
        ServiceManager.serviceManager.threadSwitchingTarget = (ThreadSwitchingTarget) Proxy.newProxyInstance(
            getClass().getClassLoader(), new Class[] {ThreadSwitchingTarget.class}, new InvocationHandler() {
                public Object invoke(Object p, Method m, Object[] a) {
                    if (m.getName().equals("enqueue")) {
                        ((Runnable) a[0]).run();
                    }
                    return standard(m.getReturnType());
                }
            });
        funktion = new CurrentStationInfo();
        funktion.setDelegate(serie);
        funktion.init(init);
        /* Wie AbstractBAPDataPool.observeAslPropertiesAndLists: Beobachter beim Datenpool anmelden. */
        new BAPStageObserver(funktion, 1, -1).registerProperties(new int[] {1470, 2910004});
        funktion.process(-1); /* Quellwechsel 1 -> 6 */
        gesendet.clear();
    }

    private String[] letzte() {
        assertFalse("nichts gesendet", gesendet.isEmpty());
        return (String[]) gesendet.get(gesendet.size() - 1);
    }

    public void testSerieSendetAppleCarPlay() {
        funktion.process(-1);
        assertEquals("Apple CarPlay", letzte()[0]);
        assertEquals("72", letzte()[1]);
    }

    public void testFinderFindetFunktion() throws Exception {
        List l = Finder.funktionen();
        assertEquals(1, l.size());
        assertSame(funktion, l.get(0));
        assertSame(serie, Finder.kontextFeld().get(funktion));
    }

    public void testTitelErsetztUndRueckbau() throws Exception {
        titel("Bohemian Rhapsody", "Queen", "A Night at the Opera", true);
        String[] s = letzte();
        assertEquals("Bohemian Rhapsody", s[0]);
        assertEquals("72", s[1]);
        assertEquals("Queen", s[2]);
        assertEquals("73", s[3]);
        assertEquals("A Night at the Opera", s[4]);
        assertEquals("74", s[5]);
        assertTrue(Finder.kontextFeld().get(funktion) instanceof Kontext);

        /* Zweiter Titel ohne Album. */
        titel("Lied", "Band", "", true);
        s = letzte();
        assertEquals("Lied", s[0]);
        assertEquals("0", s[5]);

        /* Titel ungueltig: zurueck zum Serientext. */
        titel(null, null, null, false);
        assertEquals("Apple CarPlay", letzte()[0]);

        /* Abschalten: Serienkontext zurueck. */
        titel("X", "", "", true);
        assertEquals("X", letzte()[0]);
        kern.beendenFuerTest();
        assertSame(serie, Finder.kontextFeld().get(funktion));
        assertEquals("Apple CarPlay", letzte()[0]);
        /* Nach dem Abschalten bleibt alles Serie. */
        titel("Y", "", "", true);
        assertNull(Kern.spurFuerKombi());
        funktion.process(-1);
        assertEquals("Apple CarPlay", letzte()[0]);
    }

    public void testTitelNurAusEmojisZeigtSerientext() {
        titel("\uD83C\uDFB5\u2764\uFE0F", "Queen", "Album", true);
        funktion.process(-1);
        assertEquals("Apple CarPlay", letzte()[0]);
        titel("Song \uD83C\uDFB5", "Queen", "", true);
        assertEquals("Song", letzte()[0]);
        titel("\uD83C\uDFB5", "Queen", "", true);
        assertEquals("Apple CarPlay", letzte()[0]);
    }

    public void testUhrsprungSchaltetNichtAb() {
        kern.letzterTakt = System.currentTimeMillis() - 3600000;
        assertTrue(kern.laeuft());
        assertTrue(kern.laeuft());
        assertFalse("steht wirklich", kern.laeuft());
        kern.letzterTakt = System.currentTimeMillis();
        assertTrue(kern.laeuft());
        kern.stop("Test");
        assertFalse(kern.laeuft());
    }

    public void testAndereQuelleUnberuehrt() {
        titel("T", "A", "B", true);
        werte.put(new Integer(2910004), new Integer(3)); /* Android Auto */
        funktion.process(-1);
        assertEquals("Android Auto", letzte()[0]);
        assertEquals("", letzte()[2]);
    }

    public void testLangerTitelPasstInBap() {
        StringBuffer b = new StringBuffer();
        for (int i = 0; i < 200; i++) {
            b.append("Ü");
        }
        titel(b.toString(), b.toString(), b.toString(), true);
        String[] s = letzte();
        assertEquals(36, s[0].length());
        CurrentStationInfo_Status st = new CurrentStationInfo_Status();
        st.primaryInformation.setContent(s[0]);
        /* BAPString hat nicht nachgekuerzt (kein Kuerzungszeichen E009). */
        assertEquals(s[0], st.primaryInformation.toString());
    }

    public void testErsetzeNurBeiCarPlay() {
        Spur sp = Spur.von("T", "", "");
        CurrentStationInfo_Status st = new CurrentStationInfo_Status();
        st.primaryInformation.setContent("Apple CarPlay");
        st.pi_Type = 0;
        assertFalse(Kontext.ersetze(st, sp));
        st.pi_Type = 72;
        assertFalse(Kontext.ersetze(st, null));
        assertFalse(Kontext.ersetze("kein Status", sp));
        assertFalse(Kontext.ersetze(null, sp));
        assertTrue(Kontext.ersetze(st, sp));
        assertEquals("T", st.primaryInformation.toString());
    }

    public void testStopFrist() throws Exception {
        titel("T", "", "", true);
        kern.status(0);
        assertTrue(kern.stopSeitFuerTest() != 0);
        kern.taktFuerTest();
        assertEquals("T", letzte()[0]);
        kern.status(1);
        assertEquals(0, kern.stopSeitFuerTest());
        kern.status(0);
        kern.stopSeitSetzenFuerTest(System.currentTimeMillis() - Kern.STOP_FRIST_MS - 10);
        kern.taktFuerTest();
        assertEquals("nach der Stopp-Frist Serientext", "Apple CarPlay", letzte()[0]);
    }

    public void testZweiterStartWirdAbgewiesen() throws Exception {
        try {
            new Kern().start(null);
            fail("zweiter Start");
        } catch (IllegalStateException e) {
            /* erwartet */
        }
    }

    public void testFehlerImListenerZaehltNur() {
        CarPlayHoerer h = new CarPlayHoerer(kern, kern.aboGeneration);
        h.updateNowPlayingData(null, 1);
        h.updateNowPlayingData(new org.dsi.ifc.carplay.TrackData("A", 1, "B", "C", "", ""), 1);
        kern.taktFuerTest();
        assertEquals("A", letzte()[0]);
        assertEquals("C", letzte()[2]);
        h.updatePlaybackState(null, 1);
        h.updateNowPlayingData(new org.dsi.ifc.carplay.TrackData("A", 1, "B", "C", "", ""), 2);
        kern.taktFuerTest();
        assertEquals("ungueltig -> Serie", "Apple CarPlay", letzte()[0]);
        /* Hoerer einer alten Generation wird ignoriert. */
        CarPlayHoerer alt = new CarPlayHoerer(kern, kern.aboGeneration - 1);
        alt.updateNowPlayingData(new org.dsi.ifc.carplay.TrackData("ALT", 1, "", "", "", ""), 1);
        kern.taktFuerTest();
        assertEquals("Apple CarPlay", letzte()[0]);
    }
}
