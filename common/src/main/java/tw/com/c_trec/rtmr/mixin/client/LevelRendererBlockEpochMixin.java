package tw.com.c_trec.rtmr.mixin.client;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** port (perf, retained renderer P1): block changes of the client level for the block entity records (BlockEpochs) */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererBlockEpochMixin {
    @Inject(method = "blockChanged", at = @At("HEAD"))
    private void rtm$blockEpoch(BlockGetter level, BlockPos pos, BlockState oldState, BlockState newState, int flags, CallbackInfo ci) {
        // a block entity's own data (sendBlockUpdated with the same state: markBlockForUpdate) is not a block change:
        // that data is in its own signature (renderVersion), so a signal switching back finds its kept record again
        if (oldState != newState) tw.com.c_trec.rtmr.render.retained.BlockEpochs.changed(pos);
    }
}
