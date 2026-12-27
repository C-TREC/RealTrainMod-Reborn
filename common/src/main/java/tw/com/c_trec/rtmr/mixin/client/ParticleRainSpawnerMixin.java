package tw.com.c_trec.rtmr.mixin.client;

import com.llamalad7.mixinextras.injector.WrapWithCondition;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import tw.com.c_trec.rtmr.train.weather.TrainShelter;

/**
 * Particle Rain starts no splashes on the ground under cars, most of which are particles of the game ({@link ParticleRainQuadMixin}).
 * It chooses a block first and then a place in it, which the side of a car may cut: the place decides.
 */
@Pseudo
@Mixin(targets = "pigcart.particlerain.ParticleSpawner", remap = false)
public abstract class ParticleRainSpawnerMixin {
    @WrapWithCondition(method = {"tickBlockFX", "tickSkyFX", "tickSurfaceFX"}, at = @At(value = "INVOKE",
            target = "Lpigcart/particlerain/config/ParticleData$ParticleStyle;spawn"), require = 0)
    private static boolean rtm$noneUnderCars(@Coerce Object style, ClientLevel level, double x, double y, double z, @Coerce Object particle) {
        return !TrainShelter.isDry(x, y, z);
    }
}
