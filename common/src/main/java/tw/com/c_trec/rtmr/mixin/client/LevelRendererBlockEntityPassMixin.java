package tw.com.c_trec.rtmr.mixin.client;

import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * port (perf, LegacyGL cross-section batching, RenderPerf.crossbatch): marks the block entity loop of
 * LevelRenderer#renderLevel (from the end of the entity loop - Sodium draws block entities there - and the
 * "blockentities" profiler section to "destroyProgress"); only inside it may the
 * batched draws of one block entity stay pending past its section. Its end (and the end of renderLevel, in case the
 * "destroyProgress" point is not found) draws whatever is still pending.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererBlockEntityPassMixin {
    /** port (perf): a new frame for the distant rail script schedule (tw.com.c_trec.rtmr.render.RailScriptThrottle) */
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void rtm$beginLevel(CallbackInfo ci) {
        tw.com.c_trec.rtmr.render.RailScriptThrottle.beginFrame();
    }

    /** port (perf, C1): the entity loop starts (vehicle sections may carry, LegacyGL#beginEntityPass) */
    @Inject(method = "renderLevel", at = @At(value = "CONSTANT", args = "stringValue=entities", ordinal = 0), require = 0)
    private void rtm$beginEntities(CallbackInfo ci) {
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL.beginEntityPass();
    }

    /**
     * right after the entity loop (before its endLastBatch): Sodium draws the block entities at the checkPoseStack call
     * that follows, before the "blockentities" section
     */
    @Inject(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;endLastBatch()V", ordinal = 0), require = 0)
    private void rtm$afterEntityLoop(CallbackInfo ci) {
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL.endEntityPass();
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL.beginBlockEntityPass();
    }

    @Inject(method = "renderLevel", at = @At(value = "CONSTANT", args = "stringValue=blockentities", ordinal = 0))
    private void rtm$beginBlockEntities(CallbackInfo ci) {
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL.endEntityPass();
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL.beginBlockEntityPass();
    }

    @Inject(method = "renderLevel", at = @At(value = "CONSTANT", args = "stringValue=destroyProgress", ordinal = 0), require = 0)
    private void rtm$endBlockEntities(CallbackInfo ci) {
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL.endBlockEntityPass();
    }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void rtm$endLevel(CallbackInfo ci) {
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL.endEntityPass();
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL.endBlockEntityPass();
    }
}
