package tw.com.c_trec.rtmr.platform.event;

import tw.com.c_trec.rtmr.platform.PlatformEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;

/** a chunk of a server level was loaded / unloaded (Fabric: ServerChunkEvents) */
public final class ServerChunkEvents {
    public static final PlatformEvent<Load> CHUNK_LOAD = new PlatformEvent<>();
    public static final PlatformEvent<Unload> CHUNK_UNLOAD = new PlatformEvent<>();

    private ServerChunkEvents() {
    }

    @FunctionalInterface
    public interface Load {
        void onChunkLoad(ServerLevel world, LevelChunk chunk);
    }

    @FunctionalInterface
    public interface Unload {
        void onChunkUnload(ServerLevel world, LevelChunk chunk);
    }
}
