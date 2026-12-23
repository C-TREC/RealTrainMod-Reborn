package tw.com.c_trec.rtmr.item.flag;

import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.CreativeTabRTM;
import jp.ngt.rtm.RTMCore;

/** the red and green hand signal flags (rtm:signal_flag_red / rtm:signal_flag_green), in the RTM tools tab */
public final class SignalFlags {
    public static ItemSignalFlag red;
    public static ItemSignalFlag green;

    private SignalFlags() {
    }

    public static void init() {
        red = NGTRegHandler.register(new ItemSignalFlag(ItemSignalFlag.Color.RED), "signal_flag_red", "rtm:signal_flag_red", CreativeTabRTM.TOOLS, RTMCore.MODID);
        green = NGTRegHandler.register(new ItemSignalFlag(ItemSignalFlag.Color.GREEN), "signal_flag_green", "rtm:signal_flag_green", CreativeTabRTM.TOOLS, RTMCore.MODID);
    }
}
