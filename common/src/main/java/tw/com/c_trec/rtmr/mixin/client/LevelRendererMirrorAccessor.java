package tw.com.c_trec.rtmr.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Mirror reflections (KaizPatchX 1.7.10 SubRenderGlobal / DummyRenderer, user decision 2026-11-13): the chunk layers
 * the main view compiled and found visible, drawn again from the mirror camera ({@code MirrorWorldRenderer}).
 */
@Mixin(LevelRenderer.class)
public interface LevelRendererMirrorAccessor {
    @Invoker("renderChunkLayer") // port (1.20.1): renamed renderSectionLayer in 1.20.2
    void rtm$renderSectionLayer(RenderType renderType, PoseStack poseStack, double camX, double camY, double camZ, Matrix4f projection);

    @Invoker("renderSnowAndRain")
    void rtm$renderSnowAndRain(LightTexture lightTexture, float partialTick, double camX, double camY, double camZ);

    @Accessor("xTransparentOld")
    double rtm$getXTransparentOld();

    @Accessor("xTransparentOld")
    void rtm$setXTransparentOld(double v);

    @Accessor("yTransparentOld")
    double rtm$getYTransparentOld();

    @Accessor("yTransparentOld")
    void rtm$setYTransparentOld(double v);

    @Accessor("zTransparentOld")
    double rtm$getZTransparentOld();

    @Accessor("zTransparentOld")
    void rtm$setZTransparentOld(double v);
}
