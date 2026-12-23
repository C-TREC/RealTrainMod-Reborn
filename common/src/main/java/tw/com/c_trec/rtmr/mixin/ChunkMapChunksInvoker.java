package tw.com.c_trec.rtmr.mixin;

import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** the loaded chunks of a server level (1.12 World#loadedTileEntityList is built from them) */
@Mixin(ChunkMap.class)
public interface ChunkMapChunksInvoker {
    @Invoker("getChunks")
    Iterable<ChunkHolder> rtmr$getChunks();

    /** the holder {@link #rtmr$getChunks()} lists for this chunk, or null */
    @Invoker("getVisibleChunkIfPresent")
    ChunkHolder rtmr$getVisibleChunk(long chunkPos);
}
