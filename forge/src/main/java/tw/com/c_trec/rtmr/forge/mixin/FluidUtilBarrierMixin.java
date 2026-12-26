package tw.com.c_trec.rtmr.forge.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.IFluidHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import tw.com.c_trec.rtmr.ngtlib.block.IFluidBarrier;

/** Other mods' fluid containers pour through FluidUtil, which asks {@code BlockState#isSolid} instead of canBeReplaced (see IFluidBarrier) */
@Mixin(value = FluidUtil.class, remap = false)
public abstract class FluidUtilBarrierMixin {
    @Inject(method = "tryPlaceFluid(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/Level;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/core/BlockPos;Lnet/minecraftforge/fluids/capability/IFluidHandler;Lnet/minecraftforge/fluids/FluidStack;)Z",
            at = @At("HEAD"), cancellable = true)
    private static void rtm$refuseAtBarrier(Player player, Level level, InteractionHand hand, BlockPos pos, IFluidHandler source, FluidStack resource,
                                            CallbackInfoReturnable<Boolean> cir) {
        if (level != null && pos != null && IFluidBarrier.stopsFluids(level.getBlockState(pos))) {
            cir.setReturnValue(false);
        }
    }
}
