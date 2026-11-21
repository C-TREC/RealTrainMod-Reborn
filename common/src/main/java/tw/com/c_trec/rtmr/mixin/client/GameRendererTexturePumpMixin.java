package tw.com.c_trec.rtmr.mixin.client;

import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** port (async pack textures): the per-frame upload step of PackTextures, before the frame is drawn */
@Mixin(GameRenderer.class)
public abstract class GameRendererTexturePumpMixin {
    @Inject(method = "render(FJZ)V", at = @At("HEAD"))
    private void rtm$pumpTextures(float partialTicks, long nanoTime, boolean renderLevel, CallbackInfo ci) {
        tw.com.c_trec.rtmr.compat.pack.PackTextures.pump();
    }
}
