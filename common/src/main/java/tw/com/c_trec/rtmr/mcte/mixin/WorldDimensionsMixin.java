package tw.com.c_trec.rtmr.mcte.mixin;

import com.mojang.serialization.Lifecycle;
import jp.ngt.mcte.world.WorldProviderMegaCity;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldDimensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * The MEGA_CITY dimension is in every world (1.12 registered dimension 100 for every world too). 1.20 marks any
 * world with a fourth dimension as "experimental" and warns on create / load; MEGA_CITY is not counted.
 */
@Mixin(WorldDimensions.class)
public abstract class WorldDimensionsMixin {
    @Inject(method = "checkStability", at = @At("HEAD"), cancellable = true)
    private static void mcte$stableMegaCity(ResourceKey<LevelStem> key, LevelStem stem, CallbackInfoReturnable<Lifecycle> cir) {
        if (key == WorldProviderMegaCity.STEM) {
            cir.setReturnValue(Lifecycle.stable());
        }
    }

    @Redirect(method = "bake", at = @At(value = "INVOKE", target = "Ljava/util/List;size()I"))
    private int mcte$countWithoutMegaCity(List<?> list) {
        int n = list.size();
        for (Object e : list) {
            if (e instanceof WorldDimensionsEntryAccessor a && a.mcte$key() == WorldProviderMegaCity.STEM) n--;
        }
        return n;
    }
}
