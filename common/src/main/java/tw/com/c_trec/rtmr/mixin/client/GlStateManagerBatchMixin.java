package tw.com.c_trec.rtmr.mixin.client;

import com.mojang.blaze3d.platform.GlStateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * port (perf, LegacyGL draw batching): every GlStateManager call that changes, uses or reads back GL state (all its void
 * methods) first draws the legacy draws recorded but not drawn yet (LegacyGL#onExternalGl), so they still come before
 * it; LegacyGL's own calls (its draw path and the batch flush) do not. No effect while nothing is pending.
 */
@Mixin(value = GlStateManager.class, remap = false)
public abstract class GlStateManagerBatchMixin {
    @Inject(method = {
            "_activeTexture", "_bindTexture", "_blendEquation", "_blendFunc", "_blendFuncSeparate", "_clear", "_clearColor",
            "_clearDepth", "_clearStencil", "_colorMask", "_deleteTexture", "_deleteTextures", "_depthFunc", "_depthMask",
            "_disableBlend", "_disableColorLogicOp", "_disableCull", "_disableDepthTest", "_disablePolygonOffset",
            "_disableScissorTest", "_disableVertexAttribArray", "_drawElements", "_enableBlend", "_enableColorLogicOp",
            "_enableCull", "_enableDepthTest", "_enablePolygonOffset", "_enableScissorTest", "_enableVertexAttribArray",
            "_genTextures", "_getTexImage", "_glBindAttribLocation", "_glBindBuffer", "_glBindFramebuffer",
            "_glBindRenderbuffer", "_glBindVertexArray", "_glBlitFrameBuffer", "_glBufferData", "_glCopyTexSubImage2D",
            "_glDeleteBuffers", "_glDeleteFramebuffers", "_glDeleteRenderbuffers", "_glDeleteVertexArrays", "_glDrawPixels",
            "_glFramebufferRenderbuffer", "_glFramebufferTexture2D", "_glRenderbufferStorage", "_glUniform1", "_glUniform1i",
            "_glUniform2", "_glUniform3", "_glUniform4", "_glUniformMatrix2", "_glUniformMatrix3", "_glUniformMatrix4",
            "_glUnmapBuffer", "_glUseProgram", "_logicOp", "_pixelStore", "_polygonMode", "_polygonOffset", "_readPixels",
            "_scissorBox", "_stencilFunc", "_stencilMask", "_stencilOp", "_texImage2D", "_texParameter", "_texSubImage2D",
            "_vertexAttribIPointer", "_vertexAttribPointer", "_viewport", "glActiveTexture", "glAttachShader",
            "glBlendFuncSeparate", "glCompileShader", "glDeleteProgram", "glDeleteShader", "glLinkProgram", "glShaderSource",
            "setupGui3DDiffuseLighting", "setupGuiFlatDiffuseLighting", "setupLevelDiffuseLighting", "upload"
    }, at = @At("HEAD"))
    private static void rtm$flushLegacyBatch(CallbackInfo ci) {
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL.onExternalGl();
    }

    /** port (perf): the texture parameters LegacyGL knows (TexParams) may no longer be GL's */
    @Inject(method = {"_texParameter", "_deleteTexture", "_deleteTextures"}, at = @At("HEAD"))
    private static void rtm$forgetTexParams(CallbackInfo ci) {
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.TexParams.forget();
    }
}
