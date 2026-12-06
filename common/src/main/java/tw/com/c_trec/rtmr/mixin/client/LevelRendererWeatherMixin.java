package tw.com.c_trec.rtmr.mixin.client;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tw.com.c_trec.rtmr.compat.script.shim.LegacyWeatherRender;

/**
 * Forge's weather renderer (1.12 EntityRenderer#renderRainSnow asked the world's provider first): a pack script's
 * IRenderHandler draws rain and snow instead of vanilla ({@link LegacyWeatherRender}).
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererWeatherMixin {
    @Inject(method = "renderSnowAndRain", at = @At("HEAD"), cancellable = true)
    private void rtm$legacyWeatherRenderer(LightTexture lightTexture, float partialTick, double camX, double camY, double camZ, CallbackInfo ci) {
        if (LegacyWeatherRender.render(partialTick)) ci.cancel();
    }
}
