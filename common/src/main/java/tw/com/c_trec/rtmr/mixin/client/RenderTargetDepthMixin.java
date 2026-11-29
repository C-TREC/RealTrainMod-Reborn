package tw.com.c_trec.rtmr.mixin.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * 1.12 Framebuffer asked for a 24-bit depth buffer (GL_DEPTH_COMPONENT24); 1.20 RenderTarget#createBuffers allocates
 * its depth texture unsized (GL_DEPTH_COMPONENT + GL_FLOAT), so the driver picks the bits and some give fewer: train
 * interiors (seats a few cm behind the body) then show through the body at a distance. The unsized depth format of
 * every render target (they copy depth between each other, so they stay alike) is asked for as GL_DEPTH_COMPONENT24,
 * as in 1.12. Other formats (the colour texture, Forge's GL_DEPTH32F_STENCIL8 with stencil) are left as they are.
 */
@Mixin(RenderTarget.class)
public abstract class RenderTargetDepthMixin {
    private static final int GL_DEPTH_COMPONENT = 0x1902;
    private static final int GL_DEPTH_COMPONENT24 = 0x81A6;

    @ModifyArg(method = "createBuffers", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/platform/GlStateManager;_texImage2D(IIIIIIIILjava/nio/IntBuffer;)V"), index = 2)
    private int rtm$depth24(int internalFormat) {
        return internalFormat == GL_DEPTH_COMPONENT ? GL_DEPTH_COMPONENT24 : internalFormat;
    }
}
