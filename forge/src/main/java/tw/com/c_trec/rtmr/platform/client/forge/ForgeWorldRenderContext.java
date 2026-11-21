package tw.com.c_trec.rtmr.platform.client.forge;

import com.mojang.blaze3d.vertex.PoseStack;
import tw.com.c_trec.rtmr.platform.client.WorldRenderContext;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import org.joml.Matrix4f;

/** the state of a level render pass, filled by tw.com.c_trec.rtmr.forge.mixin.LevelRendererEventsMixin (one per level renderer, as Fabric's) */
@OnlyIn(Dist.CLIENT)
public final class ForgeWorldRenderContext implements WorldRenderContext {
    public LevelRenderer worldRenderer;
    public PoseStack matrixStack;
    public float tickDelta;
    public Camera camera;
    public GameRenderer gameRenderer;
    public Matrix4f projectionMatrix;
    public ClientLevel world;
    public Frustum frustum;
    public MultiBufferSource consumers;

    @Override
    public LevelRenderer worldRenderer() {
        return this.worldRenderer;
    }

    @Override
    public PoseStack matrixStack() {
        return this.matrixStack;
    }

    @Override
    public float tickDelta() {
        return this.tickDelta;
    }

    @Override
    public Camera camera() {
        return this.camera;
    }

    @Override
    public GameRenderer gameRenderer() {
        return this.gameRenderer;
    }

    @Override
    public Matrix4f projectionMatrix() {
        return this.projectionMatrix;
    }

    @Override
    public ClientLevel world() {
        return this.world;
    }

    @Override
    public Frustum frustum() {
        return this.frustum;
    }

    @Override
    public MultiBufferSource consumers() {
        return this.consumers;
    }
}
