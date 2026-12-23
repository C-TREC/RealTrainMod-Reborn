package tw.com.c_trec.rtmr.compat.dh;

import dev.architectury.platform.Platform;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;

/**
 * Optional Distant Horizons compatibility: RTM rails in DH's far view. Nothing here touches
 * DH classes unless DH is installed ({@link DhFarView} is only loaded then); RTMR builds against DH's API jar only.
 */
public final class DistantHorizonsCompat {
    public static final String MODID = "distanthorizons";
    private static boolean active;

    private DistantHorizonsCompat() {
    }

    /** common init: hooks into DH when it is installed */
    public static void init() {
        FarTrainSync.init(); // the channel on both sides, a server needs no DH to send far trains
        if (!Platform.isModLoaded(MODID)) return;
        try {
            DhFarView.register();
            active = true;
        } catch (LinkageError | RuntimeException e) {
            RTMCore.LOGGER.warn("[RTM] Distant Horizons is installed, but RTM rails cannot be shown in its far view", e);
        }
    }

    public static boolean active() {
        return active;
    }

    /** the far view's range in blocks (DH's render distance), 0 without DH */
    public static int farRange() {
        return active ? DhFarView.rangeBlocks() : 0;
    }

    /** a rail core joined a level (TileEntityLargeRailCore#clearRemoved) */
    public static void railJoined(TileEntityLargeRailCore core) {
        if (active) RailFarViewBlocks.joined(core);
    }

    /** a rail core left a level (TileEntityLargeRailCore#setRemoved) */
    public static void railLeft(TileEntityLargeRailCore core) {
        if (active) RailFarViewBlocks.left(core);
    }

    /** end of a client tick */
    public static void tick(boolean client) {
        if (active) RailFarViewBlocks.tick(client);
    }

    private static int serverTicks;

    /** end of a server tick (far trains are sent with or without DH on the server) */
    public static void serverTick(net.minecraft.server.MinecraftServer server) {
        FarTrainSync.serverTick(server);
        if (!active) return;
        RailFarViewBlocks.tick(false);
        if (serverTicks++ % 100 == 0) RailFarViewIndex.loadAll(server);
    }
}
