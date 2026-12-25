package kombimod.navi;

import de.vw.mib.bap.datatypes.BAPEntity;
import de.vw.mib.bap.functions.ArrayListener;
import de.vw.mib.bap.functions.BAPFunction;
import de.vw.mib.bap.functions.BAPFunctionController;
import de.vw.mib.bap.functions.MethodListener;
import de.vw.mib.bap.functions.Property;
import de.vw.mib.bap.functions.PropertyListener;
import de.vw.mib.bap.mqbab2.common.api.adapter.properties.BooleanIterator;
import de.vw.mib.bap.mqbab2.common.api.adapter.properties.IntegerIterator;
import de.vw.mib.bap.mqbab2.common.api.adapter.properties.LongIterator;
import de.vw.mib.bap.mqbab2.common.api.adapter.properties.StringIterator;
import de.vw.mib.bap.mqbab2.common.api.stages.BAPStage;
import de.vw.mib.bap.mqbab2.common.api.stages.BAPStageContext;

/**
 * Steht zwischen einer NavSD-Stage der Serie (BAP LSG 50) und ihrem Serienkontext. Alles wird
 * unveraendert durchgereicht. Nur solange eine CarPlay-Route angezeigt wird UND die Werksnavigation
 * nicht gefuehrt wird (Property 732 = 0), werden die Werte einer Statusmeldung ersetzt. Damit
 * ueberschreibt die Serie die Pfeile nicht (z. B. InfoStates 6), und die Werksnavigation gewinnt
 * sofort, ohne auf den Arbeitsthread zu warten. Laeuft nur auf dem BAP-Thread der Serie.
 */
final class Kontext implements BAPStageContext, PropertyListener {
    final BAPStageContext serie;
    private PropertyListener weiter;

    Kontext(BAPStageContext serie) {
        this.serie = serie;
    }

    /* PropertyListener: der Serienlistener bekommt immer den Aufruf, auch wenn hier etwas schiefgeht. */

    public boolean statusProperty(BAPEntity entity, Property property) {
        try {
            Ausgabe.ersetzen(entity, serie, property);
        } catch (Throwable t) {
            Kern.fehlerAktuell("ersetzen", t);
        }
        return weiter.statusProperty(entity, property);
    }

    public boolean statusAckProperty(BAPEntity entity, Property property) {
        return weiter.statusAckProperty(entity, property);
    }

    public void requestError(int error, BAPFunction function) {
        weiter.requestError(error, function);
    }

    /* BAPFunctionControllerDelegate: die Stage holt ihren Listener direkt vor jedem Senden. */

    public PropertyListener getPropertyListener(BAPFunctionController controller) {
        PropertyListener l = serie.getPropertyListener(controller);
        if (l == null) {
            return null;
        }
        weiter = l;
        return this;
    }

    public ArrayListener getArrayListener(BAPFunctionController controller) {
        return serie.getArrayListener(controller);
    }

    public MethodListener getMethodListener(BAPFunctionController controller) {
        return serie.getMethodListener(controller);
    }

    /* BAPStageContext: unveraendert durchreichen. */

    public void updateStages(BAPStage stage, int[] ids, Object value) {
        serie.updateStages(stage, ids, value);
    }

    public BAPEntity dequeueBAPEntity(BAPStage stage, Class type) {
        return serie.dequeueBAPEntity(stage, type);
    }

    public boolean getBoolean(int id, boolean def) {
        return serie.getBoolean(id, def);
    }

    public int getInteger(int id, int def) {
        return serie.getInteger(id, def);
    }

    public String getString(int id, String def) {
        return serie.getString(id, def);
    }

    public LongIterator getLongListIterator(int a, int b) {
        return serie.getLongListIterator(a, b);
    }

    public IntegerIterator getIntegerListIterator(int a, int b) {
        return serie.getIntegerListIterator(a, b);
    }

    public BooleanIterator getBooleanListIterator(int a, int b) {
        return serie.getBooleanListIterator(a, b);
    }

    public StringIterator getStringListIterator(int a, int b) {
        return serie.getStringListIterator(a, b);
    }

    public long getLongListValue(int a, int b) {
        return serie.getLongListValue(a, b);
    }

    public int getIntegerListValue(int a, int b) {
        return serie.getIntegerListValue(a, b);
    }

    public boolean getBooleanListValue(int a, int b) {
        return serie.getBooleanListValue(a, b);
    }

    public String getStringListValue(int a, int b) {
        return serie.getStringListValue(a, b);
    }

    public int getLogicalControlUnitID() {
        return serie.getLogicalControlUnitID();
    }
}
