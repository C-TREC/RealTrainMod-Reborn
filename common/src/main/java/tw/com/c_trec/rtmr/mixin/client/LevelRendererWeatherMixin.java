package tw.com.c_trec.rtmr.mixin.client;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.WrapWithCondition;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.BufferBuilder;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.particles.ParticleOptions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tw.com.c_trec.rtmr.compat.script.shim.LegacyWeatherRender;
import tw.com.c_trec.rtmr.train.weather.ShelteredQuads;
import tw.com.c_trec.rtmr.train.weather.TrainShelter;

/**
 * Forge's weather renderer (1.12 EntityRenderer#renderRainSnow asked the world's provider first): a pack script's
 * IRenderHandler draws rain and snow instead of vanilla ({@link LegacyWeatherRender}). What vanilla draws ends at the roofs
 * of cars ({@link TrainShelter}).
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererWeatherMixin {
    @Inject(method = "renderSnowAndRain", at = @At("HEAD"), cancellable = true)
    private void rtm$legacyWeatherRenderer(LightTexture lightTexture, float partialTick, double camX, double camY, double camZ, CallbackInfo ci) {
        if (LegacyWeatherRender.render(partialTick)) ci.cancel();
    }

    @ModifyExpressionValue(method = "renderSnowAndRain", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/Tesselator;getBuilder()Lcom/mojang/blaze3d/vertex/BufferBuilder;"))
    private BufferBuilder rtm$outsideOfCars(BufferBuilder builder, @Local(argsOnly = true) float partialTick, @Local(argsOnly = true, ordinal = 0) double camX,
                                            @Local(argsOnly = true, ordinal = 1) double camY, @Local(argsOnly = true, ordinal = 2) double camZ) {
        return ShelteredQuads.weather(builder, camX, camY, camZ, partialTick);
    }

    @WrapWithCondition(method = "tickRain", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
    private boolean rtm$noSplashUnderCars(ClientLevel level, ParticleOptions particle, double x, double y, double z, double dx, double dy, double dz) {
        return !TrainShelter.isDry(x, y, z);
    }
}
