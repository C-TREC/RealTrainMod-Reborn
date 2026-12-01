package tw.com.c_trec.rtmr.mixin.client;

import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** port: the per-frame upload step of PackTextures (async pack textures), the frame counter of VehicleRenderCache and the partial tick of AnimSmoothing */
@Mixin(GameRenderer.class)
public abstract class GameRendererTexturePumpMixin {
    @Inject(method = "render(FJZ)V", at = @At("HEAD"))
    private void rtm$pumpTextures(float partialTicks, long nanoTime, boolean renderLevel, CallbackInfo ci) {
        tw.com.c_trec.rtmr.compat.pack.PackTextures.pump();
        tw.com.c_trec.rtmr.render.VehicleRenderCache.frame++; // port (perf): one frame (shadow and main pass of a frame share vehicle records)
        // port (animation smoothing): vehicle animation values read between ticks while this frame is drawn (the shadow
        // pass of a shader pack included); client ticks run outside render(), with the tick values
        tw.com.c_trec.rtmr.render.AnimSmoothing.beginLevel(partialTicks);
    }

    @Inject(method = "render(FJZ)V", at = @At("RETURN"))
    private void rtm$endFrame(float partialTicks, long nanoTime, boolean renderLevel, CallbackInfo ci) {
        tw.com.c_trec.rtmr.render.AnimSmoothing.endLevel();
    }
}
