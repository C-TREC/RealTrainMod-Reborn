package tw.com.c_trec.rtmr.platform.event;

import tw.com.c_trec.rtmr.platform.PlatformEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.CloseableResourceManager;

/** the server finished reloading its data packs (Fabric: ServerLifecycleEvents.END_DATA_PACK_RELOAD) */
public final class DataPackReloadEvents {
    public static final PlatformEvent<End> END = new PlatformEvent<>();

    private DataPackReloadEvents() {
    }

    @FunctionalInterface
    public interface End {
        void endDataPackReload(MinecraftServer server, CloseableResourceManager resourceManager, boolean success);
    }
}
