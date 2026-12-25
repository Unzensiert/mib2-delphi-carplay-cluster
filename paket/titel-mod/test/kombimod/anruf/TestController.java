package kombimod.anruf;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

import de.vw.mib.bap.mqbab2.common.api.BAPFunctionControlUnitExt;
import de.vw.mib.bap.mqbab2.common.api.adapter.AbstractBAPDataPool;

final class TestController {
    static Object neu(final AbstractBAPDataPool pool) {
        return Proxy.newProxyInstance(TestController.class.getClassLoader(), new Class[] {BAPFunctionControlUnitExt.class},
            new InvocationHandler() {
                public Object invoke(Object p, Method m, Object[] a) {
                    if (m.getName().equals("getContextDataPool")) {
                        return pool;
                    }
                    return null;
                }
            });
    }

    static sun.misc.Unsafe unsafe() throws Exception {
        Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        return (sun.misc.Unsafe) f.get(null);
    }

    static Object ohneKonstruktor(Class c) throws Exception {
        return unsafe().allocateInstance(c);
    }

    /** Nur im Test: Feld vom Typ controller.c mit dem Proxy belegen (umgeht die Typpruefung). */
    static void setzeUnsicher(Object o, Field f, Object wert) throws Exception {
        sun.misc.Unsafe u = unsafe();
        u.putObject(o, u.objectFieldOffset(f), wert);
    }
}
