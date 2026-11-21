package tw.com.c_trec.rtmr.mixin.client;

import com.mojang.blaze3d.platform.GlStateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Records the vertex array object bound through GlStateManager (every vanilla VertexBuffer bind / unbind) and
 * counts texture binding changes, so the
 * legacy mesh arena (tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyMeshArena) only re-binds its shared vertex array when
 * something else was bound in between, and LegacyGL only rebinds its sampler units after texture binding changes.
 */
@Mixin(value = GlStateManager.class, remap = false)
public abstract class GlStateManagerVaoMixin {
    @Inject(method = "_glBindVertexArray", at = @At("HEAD"))
    private static void rtm$trackVao(int vao, CallbackInfo ci) {
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL.onVaoBound(vao);
    }

    // texture binding changes (LegacyGL only rebinds its sampler units when something changed since its last draw)
    @Inject(method = "_bindTexture", at = @At("HEAD"))
    private static void rtm$bindTexture(int tex, CallbackInfo ci) {
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL.onTextureBindingChange();
    }

    @Inject(method = "_deleteTexture", at = @At("HEAD"))
    private static void rtm$deleteTexture(int tex, CallbackInfo ci) {
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL.onTextureBindingChange();
    }

    @Inject(method = "_deleteTextures", at = @At("HEAD"))
    private static void rtm$deleteTextures(int[] tex, CallbackInfo ci) {
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL.onTextureBindingChange();
    }
}
