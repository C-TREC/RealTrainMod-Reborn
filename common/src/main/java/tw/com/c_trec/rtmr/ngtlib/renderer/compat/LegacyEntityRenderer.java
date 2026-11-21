package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import jp.ngt.ngtlib.renderer.GLHelper;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.joml.Matrix4f;

/**
 * 1.12 {@code Render<T>} on a 1.20 {@link EntityRenderer}, drawing through {@link LegacyGL}.
 * <p>
 * Reproduces what 1.12's RenderManager handed to {@code doRender}: the GL modelview is the camera transform,
 * {@code x, y, z} = interpolated entity position - camera position, yaw interpolated. 1.12 rendered entities in pass 0
 * and, when {@code Entity#shouldRenderInPass(1)} ({@link #shouldRenderInPass}), again in pass 1 after the translucent
 * terrain (blend on, SRC_ALPHA / ONE_MINUS_SRC_ALPHA, no depth writes); pass 0 runs in the 1.20 render call, pass 1
 * in the 1.12 pass-1 slot of the frame ({@link LegacyTranslucentPass}), with {@link MinecraftForgeClient#getRenderPass()}
 * set.
 */
@Environment(EnvType.CLIENT)
public abstract class LegacyEntityRenderer<T extends Entity> extends EntityRenderer<T> {
    protected LegacyEntityRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public final void render(T entity, float entityYaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffers, int packedLight) {
        net.minecraft.world.phys.Vec3 cam = this.entityRenderDispatcher.camera.getPosition();
        double x = Mth.lerp(partialTicks, entity.xOld, entity.getX()) - cam.x;
        double y = Mth.lerp(partialTicks, entity.yOld, entity.getY()) - cam.y;
        double z = Mth.lerp(partialTicks, entity.zOld, entity.getZ()) - cam.z;
        // the dispatcher translated the pose to the entity; 1.12 renderers got the camera transform + x, y, z
        Matrix4f base = new Matrix4f(poseStack.last().pose()).translate((float) -x, (float) -y, (float) -z);

        if (this.shouldRenderInPass(entity, 0)) {
            LegacyGL.begin(base);
            try {
                MinecraftForgeClient.setRenderPass(0);
                LegacyGL.setLightmapEnabled(true); // 1.12 EntityRenderer#enableLightmap before entity rendering
                GL11.glEnable(GL11.GL_TEXTURE_2D);
                GL11.glEnable(GL11.GL_DEPTH_TEST);
                GL11.glEnable(GL11.GL_CULL_FACE);
                GL11.glEnable(GL11.GL_ALPHA_TEST);
                GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
                GL11.glDisable(GL11.GL_BLEND);
                GL11.glDepthMask(true);
                GLHelper.enableLighting();
                GLHelper.setBrightness(packedLight);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                this.doRender(entity, x, y, z, entityYaw, partialTicks);
            } finally {
                MinecraftForgeClient.setRenderPass(-1);
                LegacyGL.end();
                LegacyGL.restoreVanillaState();
            }
        }
        if (this.shouldRenderInPass(entity, 1)) {
            LegacyTranslucentPass.renderOrDefer(LegacyTranslucentPass.Group.ENTITY, base, packedLight,
                    () -> this.doRender(entity, x, y, z, entityYaw, partialTicks));
        }
    }

    /** 1.12 Entity#shouldRenderInPass (default: pass 0) */
    protected boolean shouldRenderInPass(T entity, int pass) {
        return pass == 0;
    }

    /** 1.12 Render#doRender */
    public abstract void doRender(T entity, double x, double y, double z, float yaw, float partialTicks);

    @Override
    public ResourceLocation getTextureLocation(T entity) {
        return null;
    }
}
