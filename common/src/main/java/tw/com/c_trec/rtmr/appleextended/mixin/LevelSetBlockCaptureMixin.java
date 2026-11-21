package tw.com.c_trec.rtmr.appleextended.mixin;

import jp.apple.appleextended.log.BlockLogHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** AppleExtended BlockLogHandler: records the block changes made during a captured item use (see BlockLogHandler) */
@Mixin(Level.class)
public abstract class LevelSetBlockCaptureMixin {
    @Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z", at = @At("RETURN"))
    private void rtm$aeCaptureChange(BlockPos pos, BlockState state, int flags, int recursionLeft, CallbackInfoReturnable<Boolean> cir) {
        if (BlockLogHandler.isCapturing() && cir.getReturnValueZ()) {
            BlockLogHandler.onSetBlock((Level) (Object) this, pos);
        }
    }
}
