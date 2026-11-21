package tw.com.c_trec.rtmr;

import jp.ngt.rtm.RTMCore;

/**
 * KaizPatchX behavior (user decision 2026-11-11): the GUI ids that only KaizPatchX has (K RTMCore
 * guiIdRailItemSettings, guiIdMarkerItemSettings, guiIdDataForm). They continue after the 1.12 ids of {@link RTMCore}
 * (whose order is unchanged), so every 1.12 id keeps its value; the ids only travel inside this port's open_gui message.
 */
public final class KaizGuiIds {
    public static final short guiIdRailItemSettings = (short) (RTMCore.guiIdSpeaker + 1);
    public static final short guiIdMarkerItemSettings = (short) (RTMCore.guiIdSpeaker + 2);
    public static final short guiIdDataForm = (short) (RTMCore.guiIdSpeaker + 3);

    private KaizGuiIds() {
    }
}
