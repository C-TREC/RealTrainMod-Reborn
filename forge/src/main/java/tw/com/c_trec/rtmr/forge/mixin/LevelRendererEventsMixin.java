package tw.com.c_trec.rtmr.forge.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import tw.com.c_trec.rtmr.platform.PlatformEvent;
import tw.com.c_trec.rtmr.platform.client.forge.ForgeWorldRenderContext;
import tw.com.c_trec.rtmr.platform.client.WorldRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.culling.Frustum;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * tw.com.c_trec.rtmr.platform.client.WorldRenderEvents on Forge, at the points of Fabric API's WorldRendererMixin (so the RTM
 * render passes run where they run on Fabric; Forge's RenderLevelStageEvent stages are elsewhere): START = renderLevel
 * HEAD, AFTER_SETUP = setupRender RETURN, AFTER_ENTITIES = the "blockentities" profiler swap, AFTER_TRANSLUCENT = the first
 * PoseStack#pushPose after the particles, LAST = before renderDebug, END = renderLevel RETURN.
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererEventsMixin {
    @Shadow
    @Final
    private RenderBuffers renderBuffers;
    @Shadow
    private ClientLevel level;

    @Unique
    private final ForgeWorldRenderContext rtm$context = new ForgeWorldRenderContext();
    @Unique
    private boolean rtm$didRenderParticles;

    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void rtm$start(PoseStack poseStack, float partialTick, long finishNanoTime, boolean renderBlockOutline, Camera camera,
                           GameRenderer gameRenderer, LightTexture lightTexture, Matrix4f projectionMatrix, CallbackInfo ci) {
        ForgeWorldRenderContext c = this.rtm$context;
        c.worldRenderer = (LevelRenderer) (Object) this;
        c.matrixStack = poseStack;
        c.tickDelta = partialTick;
        c.camera = camera;
        c.gameRenderer = gameRenderer;
        c.projectionMatrix = projectionMatrix;
        c.world = this.level;
        c.consumers = this.renderBuffers.bufferSource();
        rtm$fire(WorldRenderEvents.START);
        this.rtm$didRenderParticles = false;
    }

    @Inject(method = "setupRender", at = @At("RETURN"))
    private void rtm$afterSetup(Camera camera, Frustum frustum, boolean hasCapturedFrustum, boolean spectator, CallbackInfo ci) {
        this.rtm$context.frustum = frustum;
        rtm$fire(WorldRenderEvents.AFTER_SETUP);
    }

    @Inject(method = "renderLevel", at = @At(value = "CONSTANT", args = "stringValue=blockentities", ordinal = 0))
    private void rtm$afterEntities(CallbackInfo ci) {
        rtm$fire(WorldRenderEvents.AFTER_ENTITIES);
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/particle/ParticleEngine;render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;Lnet/minecraft/client/renderer/LightTexture;Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/culling/Frustum;)V",
            remap = false))
    private void rtm$particles(CallbackInfo ci) {
        this.rtm$didRenderParticles = true;
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V"))
    private void rtm$afterTranslucent(CallbackInfo ci) {
        if (this.rtm$didRenderParticles) {
            this.rtm$didRenderParticles = false;
            rtm$fire(WorldRenderEvents.AFTER_TRANSLUCENT);
        }
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderDebug(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/Camera;)V"))
    private void rtm$last(CallbackInfo ci) {
        rtm$fire(WorldRenderEvents.LAST);
    }

    @Inject(method = "renderLevel", at = @At("RETURN"))
    private void rtm$end(CallbackInfo ci) {
        rtm$fire(WorldRenderEvents.END);
    }

    @Unique
    private void rtm$fire(PlatformEvent<WorldRenderEvents.Listener> event) {
        for (WorldRenderEvents.Listener l : event.listeners()) {
            l.onRender(this.rtm$context);
        }
    }
}
