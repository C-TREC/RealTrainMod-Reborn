package tw.com.c_trec.rtmr.compat.script.shim;

import dev.architectury.platform.Platform;

/**
 * Script stand-in for Forge's {@code net.minecraftforge.fml.common.Loader} (1.12) and
 * {@code cpw.mods.fml.common.Loader} (1.7.10); registered as an alias of both names in LegacyMappings.
 * <p>
 * KaizPatchX behavior (user decision 2026-11-11): {@code isModLoaded("fix-rtm")} is true (this port contains
 * fixRTM, and 14 scripts take their fixRTM / KaizPatchX path only when it reports as loaded); other ids are
 * answered from the Fabric mod list.
 */
public final class LegacyForgeLoader {
    private LegacyForgeLoader() {
    }

    public static boolean isModLoaded(String modid) {
        // the port is built from AppleExtended (which bundles fixRTM): SRBX selects its AppleExtended code path
        // (jp.apple.appleextended.rail.util.RailChunkSectioner, ported) through this check
        // SRBX 0.4 asks for AppleExtended's 1.12 mod id "applelib" (without it, it takes the plain 1.12 path)
        if ("fix-rtm".equals(modid) || "appleextended".equals(modid) || "applelib".equals(modid)) {
            return true;
        }
        return modid != null && Platform.isModLoaded(modid);
    }
}
