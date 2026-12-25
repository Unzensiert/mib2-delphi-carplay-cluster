package kombimod.anruf;

import java.lang.reflect.Field;

import de.vw.mib.bap.mqbab2.common.api.adapter.AbstractBAPDataPool;
import de.vw.mib.bap.mqbab2.common.api.stages.BAPStage;
import de.vw.mib.bap.mqbab2.generated.telephone.BAPTelephoneDataPool;
import de.vw.mib.collections.ints.IntObjectMap;

/** Echte BAPTelephoneDataPool; Stages direkt in die Stage-Karte (dbZ) gelegt, ohne setDelegate. */
final class TestPool {
    static AbstractBAPDataPool pool;

    static AbstractBAPDataPool neu(BAPStage[] stages) throws Exception {
        pool = new BAPTelephoneDataPool(null);
        for (int i = 0; i < stages.length; i++) {
            ersetzeStage(22 + i, stages[i]);
        }
        return pool;
    }

    static void ersetzeStage(int fkt, BAPStage s) throws Exception {
        Field[] f = AbstractBAPDataPool.class.getDeclaredFields();
        int n = 0;
        for (int i = 0; i < f.length; i++) {
            if (IntObjectMap.class.isAssignableFrom(f[i].getType())) {
                f[i].setAccessible(true);
                IntObjectMap m = (IntObjectMap) f[i].get(pool);
                if (n++ == 1) {
                    if (s == null) {
                        m.remove(fkt);
                    } else {
                        m.put(fkt, s);
                    }
                }
            }
        }
        if (pool.getStage(fkt) != s) {
            throw new IllegalStateException("Stage-Karte nicht gefunden");
        }
    }
}
