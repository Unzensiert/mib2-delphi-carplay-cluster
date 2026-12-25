package kombimod.titel;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

import de.vw.mib.bap.mqbab2.ServiceManager;
import de.vw.mib.bap.mqbab2.audiosd.api.stages.CurrentStationInfoStage;
import de.vw.mib.bap.mqbab2.audiosd.functions.CurrentStationInfo;
import de.vw.mib.bap.mqbab2.common.api.stages.BAPStage;
import de.vw.mib.bap.mqbab2.common.api.stages.BAPStageContext;
import de.vw.mib.bap.mqbab2.common.api.stages.BAPStageObserver;
import de.vw.mib.collections.copyonwrite.CowArray;
import de.vw.mib.collections.ints.IntObjectMap;

/**
 * Findet die Serienfunktionen CurrentStationInfo ohne eine Serienklasse zu ersetzen:
 * Jede BAP-Stage meldet sich beim HMI-Datenpool als Beobachter ihrer Properties an
 * (AbstractBAPDataPool.observeAslPropertiesAndLists -> BAPStageObserver.registerProperties ->
 * ASLDatapoolImpl.registerObserver). CurrentStationInfoStage beobachtet u. a. 2910004
 * (Verbindungstyp Smartphone). Die Felder sind verschleiert, deshalb wird nach dem TYP gesucht,
 * nicht nach dem Namen; jede Mehrdeutigkeit bricht ab (dann bleibt alles wie ab Werk).
 * Nur auf dem BAP-Thread aufrufen.
 */
public final class Finder {
    /** Verbindungstyp Smartphone (CurrentStationInfoStage.acY()). */
    static final int PROPERTY_VERBINDUNG = 2910004;

    private static Field kontextFeld;

    private Finder() {
    }

    /** Alle Beobachter einer Datenpool-Property (BAP-Thread). */
    public static List beobachter(int property) throws Exception {
        List ergebnis = new ArrayList();
        ServiceManager sm = ServiceManager.serviceManager;
        if (sm == null || sm.dataPool == null) {
            return ergebnis;
        }
        Object pool = sm.dataPool;
        Field[] felder = alleFelder(pool.getClass());
        for (int i = 0; i < felder.length; i++) {
            Field f = felder[i];
            if (Modifier.isStatic(f.getModifiers()) || !IntObjectMap.class.isAssignableFrom(f.getType())) {
                continue;
            }
            f.setAccessible(true);
            Object karte = f.get(pool);
            if (!(karte instanceof IntObjectMap)) {
                continue;
            }
            Object liste = ((IntObjectMap) karte).get(property);
            if (!(liste instanceof CowArray)) {
                continue;
            }
            Object[] b = ((CowArray) liste).getArray();
            for (int k = 0; b != null && k < b.length; k++) {
                if (b[k] != null && !ergebnis.contains(b[k])) {
                    ergebnis.add(b[k]);
                }
            }
        }
        return ergebnis;
    }

    /** Wert des einzigen nicht-statischen Feldes, dessen Wert eine Instanz von typ ist (oder null). */
    public static Object feldMitWert(Object obj, Class typ) throws Exception {
        Object gefunden = null;
        for (Class k = obj.getClass(); k != null && k != Object.class; k = k.getSuperclass()) {
            Field[] f = k.getDeclaredFields();
            for (int i = 0; i < f.length; i++) {
                if (Modifier.isStatic(f[i].getModifiers()) || f[i].getType().isPrimitive()) {
                    continue;
                }
                f[i].setAccessible(true);
                Object w = f[i].get(obj);
                if (typ.isInstance(w)) {
                    if (gefunden != null && gefunden != w) {
                        throw new IllegalStateException("mehrdeutig: " + typ.getName());
                    }
                    gefunden = w;
                }
            }
        }
        return gefunden;
    }

    /** Alle CurrentStationInfo-Funktionen (MQB, mqbab2), die den Datenpool beobachten. */
    static List funktionen() throws Exception {
        List ergebnis = new ArrayList();
        ServiceManager sm = ServiceManager.serviceManager;
        if (sm == null || sm.dataPool == null) {
            return ergebnis;
        }
        Object pool = sm.dataPool;
        Field[] felder = alleFelder(pool.getClass());
        for (int i = 0; i < felder.length; i++) {
            Field f = felder[i];
            if (Modifier.isStatic(f.getModifiers()) || !IntObjectMap.class.isAssignableFrom(f.getType())) {
                continue;
            }
            f.setAccessible(true);
            Object karte = f.get(pool);
            if (!(karte instanceof IntObjectMap)) {
                continue;
            }
            Object liste = ((IntObjectMap) karte).get(PROPERTY_VERBINDUNG);
            if (!(liste instanceof CowArray)) {
                continue;
            }
            Object[] beobachter = ((CowArray) liste).getArray();
            for (int k = 0; beobachter != null && k < beobachter.length; k++) {
                if (beobachter[k] instanceof BAPStageObserver) {
                    Object stage = einzigesFeld(beobachter[k], BAPStageObserver.class, BAPStage.class);
                    if (stage instanceof CurrentStationInfo && !ergebnis.contains(stage)) {
                        ergebnis.add(stage);
                    }
                }
            }
        }
        return ergebnis;
    }

    /** Das Kontextfeld (Typ BAPStageContext) in CurrentStationInfoStage, genau eines. */
    static Field kontextFeld() throws Exception {
        if (kontextFeld == null) {
            Field gefunden = null;
            Field[] felder = CurrentStationInfoStage.class.getDeclaredFields();
            for (int i = 0; i < felder.length; i++) {
                if (!Modifier.isStatic(felder[i].getModifiers()) && felder[i].getType() == BAPStageContext.class) {
                    if (gefunden != null) {
                        throw new IllegalStateException("mehrere Kontextfelder");
                    }
                    gefunden = felder[i];
                }
            }
            if (gefunden == null) {
                throw new IllegalStateException("kein Kontextfeld");
            }
            gefunden.setAccessible(true);
            kontextFeld = gefunden;
        }
        return kontextFeld;
    }

    private static Object einzigesFeld(Object obj, Class klasse, Class typ) throws Exception {
        Field gefunden = null;
        Field[] felder = klasse.getDeclaredFields();
        for (int i = 0; i < felder.length; i++) {
            if (!Modifier.isStatic(felder[i].getModifiers()) && felder[i].getType() == typ) {
                if (gefunden != null) {
                    throw new IllegalStateException("mehrere Felder vom Typ " + typ.getName());
                }
                gefunden = felder[i];
            }
        }
        if (gefunden == null) {
            return null;
        }
        gefunden.setAccessible(true);
        return gefunden.get(obj);
    }

    private static Field[] alleFelder(Class c) {
        List l = new ArrayList();
        for (Class k = c; k != null && k != Object.class; k = k.getSuperclass()) {
            Field[] f = k.getDeclaredFields();
            for (int i = 0; i < f.length; i++) {
                l.add(f[i]);
            }
        }
        return (Field[]) l.toArray(new Field[l.size()]);
    }
}
