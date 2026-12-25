package kombimod.anruf;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import junit.framework.TestCase;

import org.dsi.ifc.carplay.CallState;

import de.vw.mib.bap.datatypes.BAPEntity;
import de.vw.mib.bap.functions.BAPFunction;
import de.vw.mib.bap.functions.Property;
import de.vw.mib.bap.functions.PropertyListener;
import de.vw.mib.bap.mqbab2.ServiceManager;
import de.vw.mib.bap.mqbab2.common.api.adapter.AbstractBAPDataPool;
import de.vw.mib.bap.mqbab2.common.api.stages.BAPStage;
import de.vw.mib.bap.mqbab2.common.api.stages.BAPStageContext;
import de.vw.mib.bap.mqbab2.generated.telephone.serializer.CallInfo_Status;
import de.vw.mib.bap.mqbab2.generated.telephone.serializer.CallState_Status;
import de.vw.mib.bap.mqbab2.telephone.functions.CallInfoCarPlay;
import de.vw.mib.bap.mqbab2.telephone.functions.CallStateCarPlay;
import de.vw.mib.datapool.internal.ASLDatapoolImpl;
import de.vw.mib.genericevents.ThreadSwitchingTarget;

/**
 * Anruf-Modul gegen echten Delphi-Bytecode: CallStateCarPlay, CallInfoCarPlay, CallState_Status,
 * CallInfo_Status, BAPString, ASLDatapoolImpl. Der Telefon-Controller wird durch ein Objekt der
 * echten Klasse telephone.controller.a nachgebildet, das auf einen nachgebauten Controller zeigt.
 */
public class AnrufTest extends TestCase {
    final List gesendet = new ArrayList();
    CallStateCarPlay zustand;
    CallInfoCarPlay info;
    Kern kern;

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

    BAPStageContext kontext(final Class statusTyp) {
        final PropertyListener l = new PropertyListener() {
            public boolean statusProperty(BAPEntity e, Property p) {
                gesendet.add(e);
                return true;
            }

            public boolean statusAckProperty(BAPEntity e, Property p) {
                return true;
            }

            public void requestError(int a, BAPFunction f) {
            }
        };
        return (BAPStageContext) Proxy.newProxyInstance(getClass().getClassLoader(), new Class[] {BAPStageContext.class},
            new InvocationHandler() {
                public Object invoke(Object p, Method m, Object[] a) throws Exception {
                    if (m.getName().equals("dequeueBAPEntity")) {
                        return statusTyp.newInstance();
                    }
                    if (m.getName().equals("getPropertyListener")) {
                        return l;
                    }
                    if (m.getName().equals("hashCode")) {
                        return new Integer(System.identityHashCode(p));
                    }
                    if (m.getName().equals("equals")) {
                        return Boolean.valueOf(p == a[0]);
                    }
                    return standard(m.getReturnType());
                }
            });
    }



    protected void setUp() throws Exception {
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
        zustand = new CallStateCarPlay();
        info = new CallInfoCarPlay();
        zustand.setDelegate(kontext(CallState_Status.class));
        info.setDelegate(kontext(CallInfo_Status.class));
        final AbstractBAPDataPool pool = TestPool.neu(new BAPStage[] {zustand, info});
        Object controller = TestController.neu(pool);
        /* Echtes Objekt der Klasse telephone.controller.a, Feld zeigt auf den (nachgebauten) Controller. */
        Class a = Class.forName("de.vw.mib.bap.mqbab2.telephone.controller.a");
        Object beob = TestController.ohneKonstruktor(a);
        java.lang.reflect.Field[] f = a.getDeclaredFields();
        for (int i = 0; i < f.length; i++) {
            if (!java.lang.reflect.Modifier.isStatic(f[i].getModifiers())) {
                f[i].setAccessible(true);
                TestController.setzeUnsicher(beob, f[i], controller);
            }
        }
        ServiceManager.serviceManager.dataPool.registerObserver(2910004, (de.vw.mib.datapool.ASLDatapoolObserver) beob);
        kern = Kern.fuerTest();
    }

    void anrufe(CallState[] c, int gueltig) {
        new Kern.Hoerer(kern, kern.aboGeneration).updateCallState(c, gueltig);
        kern.takt();
    }

    CallState anruf(String name, String nummer, int status, int richtung) {
        return new CallState(nummer, name, status, richtung, "id");
    }

    CallState_Status letzterZustand() {
        for (int i = gesendet.size() - 1; i >= 0; i--) {
            if (gesendet.get(i) instanceof CallState_Status) {
                return (CallState_Status) gesendet.get(i);
            }
        }
        fail("kein CallState gesendet");
        return null;
    }

    CallInfo_Status letzteInfo() {
        for (int i = gesendet.size() - 1; i >= 0; i--) {
            if (gesendet.get(i) instanceof CallInfo_Status) {
                return (CallInfo_Status) gesendet.get(i);
            }
        }
        fail("keine CallInfo gesendet");
        return null;
    }

    public void testEingehendAktivEnde() {
        anrufe(new CallState[] {anruf("Mama", "+49 170 1234567", 3, 0)}, 1);
        assertEquals(1, letzterZustand().callState0);
        assertEquals(1, letzterZustand().callType0);
        assertEquals("Mama", letzteInfo().pbName0.toString());
        assertEquals("+49 170 1234567", letzteInfo().telNumber0.toString());
        anrufe(new CallState[] {anruf("Mama", "+49 170 1234567", 1, 0)}, 1);
        assertEquals(2, letzterZustand().callState0);
        anrufe(new CallState[] {anruf("Mama", "+49 170 1234567", 0, 0)}, 1);
        assertEquals(0, letzterZustand().callState0);
        assertEquals(0, letzterZustand().callType0);
        assertEquals("", letzteInfo().pbName0.toString());
    }

    public void testAbgehendUndHalten() {
        anrufe(new CallState[] {anruf("", "112", 3, 1), anruf("B", "2", 2, 0)}, 1);
        assertEquals(3, letzterZustand().callState0);
        assertEquals(5, letzterZustand().callState1);
        assertEquals("", letzteInfo().pbName0.toString());
        assertEquals("B", letzteInfo().pbName1.toString());
    }

    public void testEmojisImNamen() {
        anrufe(new CallState[] {anruf("\u2764\uFE0F Mama \uD83D\uDC69", "1", 3, 0),
            anruf("\uD83D\uDC69\u200D\uD83D\uDCBB", "\u202A+49 170\u202C", 1, 0)}, 1);
        assertEquals("Mama", letzteInfo().pbName0.toString());
        assertEquals("nur Emojis: wie ein unbekannter Name", "", letzteInfo().pbName1.toString());
        assertEquals("+49 170", letzteInfo().telNumber1.toString());
        assertEquals(2, letzterZustand().callState1);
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

    /** Arbeitsthread steht: stop() allein meldet das Anrufende, genau einmal. */
    public void testStopMeldetEndeSelbst() {
        anrufe(new CallState[] {anruf("A", "1", 1, 0)}, 1);
        kern.stop("steht");
        assertEquals(0, letzterZustand().callState0);
        int n = gesendet.size();
        kern.stop("nochmal");
        kern.beendenFuerTest();
        assertEquals(n, gesendet.size());
    }

    public void testUngueltigUndUnsinn() {
        anrufe(new CallState[] {anruf("A", "1", 1, 0)}, 1);
        int n = gesendet.size();
        anrufe(new CallState[] {anruf("A", "1", 1, 0)}, 1);
        assertEquals("gleicher Stand: nichts neu senden", n, gesendet.size());
        anrufe(null, 1);
        assertEquals(0, letzterZustand().callState0);
        anrufe(new CallState[] {null, anruf(null, null, 99, 77)}, 1);
        anrufe(new CallState[] {anruf("A", "1", 1, 0)}, 2);
        assertEquals("ungueltig -> idle", 0, letzterZustand().callState0);
    }

    public void testNieAngerufenSendetNichts() {
        anrufe(new CallState[0], 1);
        anrufe(null, 2);
        assertEquals(0, gesendet.size());
        kern.beendenFuerTest();
        assertEquals("Ende ohne vorherigen Anruf: nichts", 0, gesendet.size());
    }

    public void testEndeSendetIdle() {
        anrufe(new CallState[] {anruf("A", "1", 1, 0)}, 1);
        kern.beendenFuerTest();
        assertEquals(0, letzterZustand().callState0);
        anrufe(new CallState[] {anruf("A", "1", 1, 0)}, 1);
        assertEquals("nach dem Ende keine Meldungen", 0, letzterZustand().callState0);
    }

    public void testMehrAlsSiebenUndLang() {
        CallState[] c = new CallState[12];
        StringBuffer lang = new StringBuffer();
        for (int i = 0; i < 300; i++) {
            lang.append('ß');
        }
        for (int i = 0; i < c.length; i++) {
            c[i] = anruf(lang.toString(), lang.toString(), 1, 0);
        }
        anrufe(c, 1);
        assertEquals(2, letzterZustand().callState6);
        CallInfo_Status ci = letzteInfo();
        assertTrue(kombimod.titel.Text.utf8Laenge(ci.pbName6.toString()) <= 99);
        assertTrue(kombimod.titel.Text.utf8Laenge(ci.telNumber0.toString()) <= 40);
    }

    public void testBluetoothStagesWerdenNichtBedient() throws Exception {
        TestPool.ersetzeStage(22, null);
        anrufe(new CallState[] {anruf("A", "1", 1, 0)}, 1);
        assertEquals(0, gesendet.size());
    }

    public void testWiederholungWennPlatzhalterFehlen() throws Exception {
        TestPool.ersetzeStage(22, null);
        anrufe(new CallState[] {anruf("A", "1", 1, 0)}, 1);
        assertEquals(0, gesendet.size());
        TestPool.ersetzeStage(22, zustand);
        kern.takt(); /* Abstand 1 s noch nicht vorbei */
        assertEquals(0, gesendet.size());
        Thread.sleep(1100);
        kern.takt();
        assertEquals(2, letzterZustand().callState0);
    }

    public void testAlteGenerationIgnoriert() {
        new Kern.Hoerer(kern, kern.aboGeneration - 1).updateCallState(new CallState[] {anruf("A", "1", 1, 0)}, 1);
        kern.takt();
        assertEquals(0, gesendet.size());
    }

    public void testZuordnung() {
        assertEquals(1, Anrufe.bapZustand(3, 0));
        assertEquals(3, Anrufe.bapZustand(3, 1));
        assertEquals(3, Anrufe.bapZustand(3, 2));
        assertEquals(2, Anrufe.bapZustand(1, 0));
        assertEquals(5, Anrufe.bapZustand(2, 1));
        assertEquals(0, Anrufe.bapZustand(0, 0));
        assertEquals(0, Anrufe.bapZustand(-5, 0));
    }
}
