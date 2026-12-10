package tw.com.c_trec.rtmr.forge.mixin;

import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** the holder of a chunk the server keeps (any status), readable off the server thread (see LevelExistingBlockEntityMixin) */
@Mixin(ChunkMap.class)
public interface ChunkMapVisibleInvoker {
    @Invoker("getVisibleChunkIfPresent")
    ChunkHolder rtmr$getVisibleChunkIfPresent(long pos);
}
