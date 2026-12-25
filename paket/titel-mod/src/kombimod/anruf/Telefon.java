package kombimod.anruf;

import java.util.List;

import de.vw.mib.bap.functions.Property;
import de.vw.mib.bap.functions.PropertyListener;
import de.vw.mib.bap.mqbab2.common.api.BAPFunctionControlUnitExt;
import de.vw.mib.bap.mqbab2.common.api.adapter.AbstractBAPDataPool;
import de.vw.mib.bap.mqbab2.common.api.stages.BAPStage;
import de.vw.mib.bap.mqbab2.common.api.stages.BAPStageContext;
import de.vw.mib.bap.mqbab2.generated.telephone.serializer.CallInfo_Status;
import de.vw.mib.bap.mqbab2.generated.telephone.serializer.CallState_Status;
import de.vw.mib.bap.mqbab2.telephone.functions.CallInfoCarPlay;
import de.vw.mib.bap.mqbab2.telephone.functions.CallStateCarPlay;

import kombimod.titel.Finder;

/**
 * Sendet CallInfo (BAP Telephone Fkt 23) und CallState (Fkt 22) ueber die CarPlay-Platzhalter der
 * Serie (CallInfoCarPlay/CallStateCarPlay, deren process() bei H25 leer ist). Gefunden ueber den
 * Telefon-Controller, der wie die Audio-Stages die Property 2910004 beobachtet
 * (de.vw.mib.bap.mqbab2.telephone.controller.a -> c.getContextDataPool().getStage(22/23)).
 * Die Platzhalter werden bei jedem Senden neu geholt (die Serie tauscht sie beim Verbinden aus).
 * Sind gerade die Bluetooth-Stages aktiv (keine *CarPlay-Instanz), wird nichts gesendet.
 * Nur auf dem BAP-Thread aufrufen.
 */
final class Telefon {
    static final int PROPERTY_VERBINDUNG = 2910004;
    static final int FKT_CALLSTATE = 22;
    static final int FKT_CALLINFO = 23;
    static final String CONTROLLER = "de.vw.mib.bap.mqbab2.telephone.controller.a";

    private Telefon() {
    }

    /** Telefon-Datenbasis oder null. */
    static AbstractBAPDataPool datenbasis() throws Exception {
        List l = Finder.beobachter(PROPERTY_VERBINDUNG);
        for (int i = 0; i < l.size(); i++) {
            Object o = l.get(i);
            if (o.getClass().getName().equals(CONTROLLER)) {
                Object c = Finder.feldMitWert(o, BAPFunctionControlUnitExt.class);
                if (c != null) {
                    return ((BAPFunctionControlUnitExt) c).getContextDataPool();
                }
            }
        }
        return null;
    }

    /** true, wenn gesendet wurde (CarPlay-Platzhalter vorhanden). */
    static boolean senden(Anrufe a) throws Exception {
        AbstractBAPDataPool pool = datenbasis();
        if (pool == null) {
            return false;
        }
        BAPStage info = pool.getStage(FKT_CALLINFO);
        BAPStage zustand = pool.getStage(FKT_CALLSTATE);
        if (!(info instanceof CallInfoCarPlay) || !(zustand instanceof CallStateCarPlay)) {
            return false;
        }
        BAPStageContext ctxInfo = kontext(info);
        BAPStageContext ctxZustand = kontext(zustand);
        if (ctxInfo == null || ctxZustand == null) {
            return false;
        }
        /* Erst alles vorbereiten und pruefen, dann beide Meldungen direkt nacheinander senden. */
        PropertyListener li = ctxInfo.getPropertyListener((CallInfoCarPlay) info);
        PropertyListener lz = ctxZustand.getPropertyListener((CallStateCarPlay) zustand);
        CallInfo_Status ci = (CallInfo_Status) ctxInfo.dequeueBAPEntity(info, CallInfo_Status.class);
        CallState_Status cs = (CallState_Status) ctxZustand.dequeueBAPEntity(zustand, CallState_Status.class);
        if (li == null || lz == null || ci == null || cs == null) {
            return false;
        }
        fuelle(ci, a);
        fuelle(cs, a);
        li.statusProperty(ci, (Property) info);
        lz.statusProperty(cs, (Property) zustand);
        return true;
    }

    static BAPStageContext kontext(BAPStage s) throws Exception {
        return (BAPStageContext) Finder.feldMitWert(s, BAPStageContext.class);
    }

    static void fuelle(CallInfo_Status s, Anrufe a) {
        s.pbName0.setContent(a.name[0]);
        s.telNumber0.setContent(a.nummer[0]);
        s.pbName1.setContent(a.name[1]);
        s.telNumber1.setContent(a.nummer[1]);
        s.pbName2.setContent(a.name[2]);
        s.telNumber2.setContent(a.nummer[2]);
        s.pbName3.setContent(a.name[3]);
        s.telNumber3.setContent(a.nummer[3]);
        s.pbName4.setContent(a.name[4]);
        s.telNumber4.setContent(a.nummer[4]);
        s.pbName5.setContent(a.name[5]);
        s.telNumber5.setContent(a.nummer[5]);
        s.pbName6.setContent(a.name[6]);
        s.telNumber6.setContent(a.nummer[6]);
        s.category0 = 0;
        s.category1 = 0;
        s.category2 = 0;
        s.category3 = 0;
        s.category4 = 0;
        s.category5 = 0;
        s.category6 = 0;
    }

    static int typ(int zustand) {
        return zustand == Anrufe.BAP_IDLE ? 0 : Anrufe.TYP_SPRACHE;
    }

    static void fuelle(CallState_Status s, Anrufe a) {
        int[] z = a.zustand;
        s.callState0 = z[0];
        s.callType0 = typ(z[0]);
        s.callState1 = z[1];
        s.callType1 = typ(z[1]);
        s.callState2 = z[2];
        s.callType2 = typ(z[2]);
        s.callState3 = z[3];
        s.callType3 = typ(z[3]);
        s.callState4 = z[4];
        s.callType4 = typ(z[4]);
        s.callState5 = z[5];
        s.callType5 = typ(z[5]);
        s.callState6 = z[6];
        s.callType6 = typ(z[6]);
    }
}
