package tw.com.c_trec.rtmr.chunk;

import net.minecraft.server.level.ChunkHolder;

/** the {@link ChunkBookkeeping.State} of a ChunkMap (implemented by a mixin) */
public interface ChunkMapBookkeeping {
    ChunkBookkeeping.State rtmr$bookkeeping();

    /** {@link ChunkBookkeeping#tickingHolders} of this map */
    Iterable<ChunkHolder> rtmr$tickingHolders();
}
