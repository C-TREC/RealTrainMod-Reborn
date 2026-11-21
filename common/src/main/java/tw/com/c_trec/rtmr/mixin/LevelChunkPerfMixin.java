package tw.com.c_trec.rtmr.mixin;

import tw.com.c_trec.rtmr.util.EntityPerfIndex;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** port (perf): a scaffold state written into a loaded chunk flags its section and registers the chunk in its level */
@Mixin(LevelChunk.class)
public abstract class LevelChunkPerfMixin {
    @Inject(method = "setBlockState", at = @At("HEAD"))
    private void rtm$markScaffold(BlockPos pos, BlockState state, boolean moved, CallbackInfoReturnable<BlockState> cir) {
        if (EntityPerfIndex.isScaffold(state)) {
            EntityPerfIndex.markChunk((LevelChunk) (Object) this, pos.getY());
        }
    }
}
