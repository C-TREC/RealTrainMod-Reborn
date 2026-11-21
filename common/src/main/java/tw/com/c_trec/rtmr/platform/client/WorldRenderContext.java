package tw.com.c_trec.rtmr.platform.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import org.joml.Matrix4f;

/** the state of a level render pass (Fabric: WorldRenderContext; same names) */
@Environment(EnvType.CLIENT)
public interface WorldRenderContext {
    LevelRenderer worldRenderer();

    PoseStack matrixStack();

    float tickDelta();

    Camera camera();

    GameRenderer gameRenderer();

    Matrix4f projectionMatrix();

    ClientLevel world();

    /** null before the frustum is set up (START) */
    Frustum frustum();

    /** null when the loader has none at this point */
    MultiBufferSource consumers();
}
