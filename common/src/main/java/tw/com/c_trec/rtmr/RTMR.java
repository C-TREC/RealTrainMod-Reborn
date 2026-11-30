package tw.com.c_trec.rtmr;

import dev.architectury.platform.Platform;

/**
 * Identification of RealTrainMod:Reborn for pack scripts (user decision 2026-11-30).
 * <p>
 * {@code jp.ngt.rtm.RTMCore.VERSION} stays "2.4.24" (the 1.12.2 RTM version): many pack scripts branch on it ("1.7.10" /
 * "2.4" / "KaizPatch") and the port takes the 1.12.2 branch on purpose. A script that wants to know it runs on RTMR
 * (for example to use 1.20 names) reads this class instead, or {@code RTMCore.RTMR_VERSION}:
 * <pre>
 * var rtmr = null;
 * try { rtmr = Packages.tw.com.c_trec.rtmr.RTMR.VERSION; } catch (e) {}   // null / undefined on 1.7.10 / 1.12.2
 * </pre>
 * Nothing in RTM itself reads these values.
 */
public final class RTMR {
    /** the RTMR mod version, e.g. "0.2.3-beta" ("unknown" if the mod list cannot tell) */
    public static final String VERSION = modVersion();
    /** the Minecraft version RTMR runs on */
    public static final String MC_VERSION = "1.20.1";
    /** "fabric" or "forge" (NeoForge 1.20.1 loads the Forge build and reports "forge") */
    public static final String LOADER = Platform.isFabric() ? "fabric" : "forge";

    private RTMR() {
    }

    /** always true: lets a script test {@code Packages.tw.com.c_trec.rtmr.RTMR.isRTMR()} in a try block */
    public static boolean isRTMR() {
        return true;
    }

    private static String modVersion() {
        try {
            return Platform.getMod(jp.ngt.rtm.RTMCore.MODID).getVersion();
        } catch (Throwable t) {
            return "unknown";
        }
    }
}
