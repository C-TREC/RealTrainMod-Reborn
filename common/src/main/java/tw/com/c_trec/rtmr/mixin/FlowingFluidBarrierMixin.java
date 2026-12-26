package tw.com.c_trec.rtmr.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import tw.com.c_trec.rtmr.ngtlib.block.IFluidBarrier;

/**
 * 1.12 BlockDynamicLiquid#isBlocked: a fluid does not flow into a block whose material blocks movement (see
 * {@link IFluidBarrier}). The vanilla interface for this, LiquidBlockContainer, is not used: it cannot be left out for the
 * blocks of the same base classes that water does wash away, and it changes what a water bucket aims at.
 */
@Mixin(FlowingFluid.class)
public abstract class FlowingFluidBarrierMixin {
    @Inject(method = "canHoldFluid", at = @At("HEAD"), cancellable = true)
    private void rtm$stopAtBarrier(BlockGetter level, BlockPos pos, BlockState state, Fluid fluid, CallbackInfoReturnable<Boolean> cir) {
        if (IFluidBarrier.stopsFluids(state)) {
            cir.setReturnValue(false);
        }
    }
}
