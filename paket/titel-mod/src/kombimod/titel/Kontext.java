package kombimod.titel;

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
import de.vw.mib.bap.mqbab2.generated.audiosd.serializer.CurrentStationInfo_Status;

/**
 * Steht zwischen der Serienfunktion CurrentStationInfo (BAP AudioSD, Funktion 21) und ihrem
 * Serienkontext. Alles wird unveraendert durchgereicht. Einzige Ausnahme: Ein Status, dessen
 * Primaertext genau "Apple CarPlay" mit Typ 72 ist (CurrentStationInfo.f(), Quelle 6, Verbindung 2),
 * bekommt Titel (72), Interpret (73) und Album (74), solange ein CarPlay-Titel vorliegt.
 * Laeuft ausschliesslich auf dem BAP-Thread der Serie (ServiceManager.threadSwitchingTarget).
 */
final class Kontext implements BAPStageContext, PropertyListener {
    static final String CARPLAY = "Apple CarPlay";
    static final int TYP_TITEL = 72;
    static final int TYP_INTERPRET = 73;
    static final int TYP_ALBUM = 74;

    final BAPStageContext serie;
    private PropertyListener weiter;

    Kontext(BAPStageContext serie) {
        this.serie = serie;
    }

    /**
     * Ersetzt im Status, falls passend. Getrennt und statisch, damit die Unit-Tests es mit der
     * echten Serienklasse CurrentStationInfo_Status pruefen koennen. Wirft nie.
     */
    static boolean ersetze(Object entity, Spur spur) {
        try {
            if (spur == null || !(entity instanceof CurrentStationInfo_Status)) {
                return false;
            }
            CurrentStationInfo_Status s = (CurrentStationInfo_Status) entity;
            if (s.pi_Type != TYP_TITEL || !CARPLAY.equals(String.valueOf(s.primaryInformation))) {
                return false;
            }
            s.primaryInformation.setContent(spur.titel);
            s.secondaryInformation.setContent(spur.interpret);
            s.si_Type = spur.interpret.length() != 0 ? TYP_INTERPRET : 0;
            s.tertiaryInformation.setContent(spur.album);
            s.ti_Type = spur.album.length() != 0 ? TYP_ALBUM : 0;
            return true;
        } catch (Throwable t) {
            Kern.fehlerAktuell("ersetzen", t);
            return false;
        }
    }

    /* PropertyListener: der Serienlistener bekommt immer den Aufruf, auch wenn hier etwas schiefgeht. */

    public boolean statusProperty(BAPEntity entity, Property property) {
        ersetze(entity, Kern.spurFuerKombi());
        return weiter.statusProperty(entity, property);
    }

    public boolean statusAckProperty(BAPEntity entity, Property property) {
        return weiter.statusAckProperty(entity, property);
    }

    public void requestError(int error, BAPFunction function) {
        weiter.requestError(error, function);
    }

    /* BAPFunctionControllerDelegate: die Funktion holt ihren Listener direkt vor jedem Senden. */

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
