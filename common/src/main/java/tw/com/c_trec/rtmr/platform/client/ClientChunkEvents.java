package tw.com.c_trec.rtmr.platform.client;

import tw.com.c_trec.rtmr.platform.PlatformEvent;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.chunk.LevelChunk;

/** a chunk of a client level was loaded / unloaded (Fabric: ClientChunkEvents) */
@Environment(EnvType.CLIENT)
public final class ClientChunkEvents {
    public static final PlatformEvent<Load> CHUNK_LOAD = new PlatformEvent<>();
    public static final PlatformEvent<Unload> CHUNK_UNLOAD = new PlatformEvent<>();

    private ClientChunkEvents() {
    }

    @FunctionalInterface
    public interface Load {
        void onChunkLoad(ClientLevel world, LevelChunk chunk);
    }

    @FunctionalInterface
    public interface Unload {
        void onChunkUnload(ClientLevel world, LevelChunk chunk);
    }
}
