package tw.com.c_trec.rtmr.mcte.mixin;

import jp.ngt.mcte.world.WorldProviderMegaCity;
import tw.com.c_trec.rtmr.compat.world.convert.LegacyWorldGenerators;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.nio.file.Path;

/**
 * Old worlds: 1.12 saved dimension 100 (MEGA_CITY) in {@code <world>/DIM100}; 1.20 would use
 * {@code dimensions/mcte/mega_city}. The old folder keeps being used ({@link LegacyWorldGenerators#legacyMegaCityFolder}).
 */
@Mixin(DimensionType.class)
public abstract class DimensionTypeStorageMixin {
    @Inject(method = "getStorageFolder", at = @At("HEAD"), cancellable = true)
    private static void mcte$legacyMegaCityFolder(ResourceKey<Level> key, Path root, CallbackInfoReturnable<Path> cir) {
        if (key == WorldProviderMegaCity.LEVEL) {
            Path legacy = LegacyWorldGenerators.legacyMegaCityFolder(root);
            if (legacy != null) {
                cir.setReturnValue(legacy);
            }
        }
    }
}
