package tw.com.c_trec.rtmr.forge.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import it.unimi.dsi.fastutil.objects.Object2DoubleMap;
import tw.com.c_trec.rtmr.forge.ForgeFluids;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.fluids.FluidType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Forge's Entity#isInLava only counts ForgeMod.LAVA_TYPE; on Fabric (vanilla) it is the {@code minecraft:lava} fluid tag,
 * which holds RTM's 1.12 Material.LAVA liquids. Their FluidTypes (ForgeFluids lava-like) count as lava here too.
 */
@Mixin(Entity.class)
public abstract class EntityLavaMixin {
    @Shadow
    protected boolean firstTick;
    @Shadow(remap = false)
    private Object2DoubleMap<FluidType> forgeFluidTypeHeight;

    @ModifyReturnValue(method = "isInLava", at = @At("RETURN"))
    private boolean rtm$legacyLava(boolean inLava) {
        if (inLava || this.firstTick) return inLava;
        for (Object2DoubleMap.Entry<FluidType> e : this.forgeFluidTypeHeight.object2DoubleEntrySet()) {
            if (e.getDoubleValue() > 0.0D && ForgeFluids.isLavaLike(e.getKey())) return true;
        }
        return false;
    }
}
