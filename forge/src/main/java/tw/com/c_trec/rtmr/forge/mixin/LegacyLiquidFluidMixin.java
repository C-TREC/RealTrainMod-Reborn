package tw.com.c_trec.rtmr.forge.mixin;

import tw.com.c_trec.rtmr.ngtlib.block.LegacyLiquidFluid;
import tw.com.c_trec.rtmr.forge.ForgeFluids;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.fluids.FluidType;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Forge FluidType of the RTM legacy liquids (tw.com.c_trec.rtmr.forge.ForgeFluids); Forge throws for a mod fluid without one */
@Mixin(value = LegacyLiquidFluid.class, remap = false)
public abstract class LegacyLiquidFluidMixin extends Fluid {
    @Shadow
    @Final
    private boolean lavaMaterial;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void rtm$createType(String name, boolean lavaMaterial, CallbackInfo ci) {
        ForgeFluids.create((LegacyLiquidFluid) (Object) this, name, lavaMaterial);
    }

    @Override
    public FluidType getFluidType() {
        return ForgeFluids.typeOf(this);
    }
}
