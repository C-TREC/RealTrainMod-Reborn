package tw.com.c_trec.rtmr.mixin.client;

import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Measurement only (-Drtm.bench.noflicker=true): the random block light flicker of the lightmap (Math.random every
 * tick) made screenshots of the same view differ by +-1 in lit areas; pixel comparisons of render-path switches pin it
 * at 0. Inert otherwise.
 */
@Mixin(LightTexture.class)
public abstract class LightTextureBenchMixin {
    private static final boolean RTM$NO_FLICKER = Boolean.getBoolean("rtm.bench.noflicker");

    @Shadow
    private float blockLightRedFlicker;

    @Inject(method = "tick", at = @At("TAIL"))
    private void rtm$noFlicker(CallbackInfo ci) {
        if (RTM$NO_FLICKER) this.blockLightRedFlicker = 0.0F;
    }
}
