package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import jp.ngt.ngtlib.block.TileEntityCustom;
import jp.ngt.ngtlib.renderer.GLHelper;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * 1.12 {@code TileEntitySpecialRenderer} on a 1.20 {@link BlockEntityRenderer}, drawing through {@link LegacyGL}.
 * <p>
 * Reproduces what 1.12's TileEntityRendererDispatcher handed to a TESR: the GL modelview is the camera transform
 * (not translated to the block), {@code x, y, z} = block position - camera position, the lightmap coordinates are
 * the combined light of the block (1.20 packedLight has the same packing as 1.12 getCombinedLight), colour white,
 * standard item lighting (GL_LIGHTING) on.
 */
@Environment(EnvType.CLIENT)
public abstract class TileEntitySpecialRenderer<T extends BlockEntity> implements BlockEntityRenderer<T> {
    @Override
    public final void render(T te, float partialTicks, PoseStack poseStack, MultiBufferSource buffers, int packedLight, int packedOverlay) {
        // 1.12 rendered block entities in pass 0 (opaque) and, when TileEntity#shouldRenderInPass(1), in pass 1
        // (after the translucent terrain: blend on, SRC_ALPHA / ONE_MINUS_SRC_ALPHA, no depth writes); pass 1 is drawn
        // in that slot of the frame by LegacyTranslucentPass
        // port (perf, retained renderer P2): a call whose region is already drawn in this pass sets up no GL state at all
        // port (perf, T4): and, with nothing to queue for pass 1 either, returns before it works out its position / matrix
        // (a dispatcher mixin skipping the call itself, light lookup included, measured no faster: not done)
        long profS = RenderProfiler.ON ? System.nanoTime() : 0L;
        boolean skip0 = shouldRenderInPass(te, 0) && tw.com.c_trec.rtmr.render.retained.BlockEntityKinds.skipSection(te, partialTicks);
        if (skip0 && (!shouldRenderInPass(te, 1) || tw.com.c_trec.rtmr.render.retained.BlockEntityKinds.skipEmptyPass1(te, partialTicks))) {
            if (RenderProfiler.ON) RenderProfiler.byClass(te.getClass(), System.nanoTime() - profS, 0L, distSq(te));
            return;
        }
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        BlockPos pos = te.getBlockPos();
        double x = (double) pos.getX() - cam.x;
        double y = (double) pos.getY() - cam.y;
        double z = (double) pos.getZ() - cam.z;
        Matrix4f base = new Matrix4f(poseStack.last().pose()).translate((float) -x, (float) -y, (float) -z);
        if (skip0 && RenderProfiler.ON) RenderProfiler.byClass(te.getClass(), System.nanoTime() - profS, 0L, x * x + y * y + z * z);
        if (shouldRenderInPass(te, 0) && !skip0) {
            RenderProfiler.sectionBegin(); // measurement only (-Drtm.renderprofile=true)
            long profT0 = RenderProfiler.ON ? System.nanoTime() : 0L, profIn = 0L;
            LegacyGL.begin(base, true); // crossbatch: a block entity section (RenderPerf.crossbatch)
            try {
                MinecraftForgeClient.setRenderPass(0);
                GL11.glEnable(GL11.GL_TEXTURE_2D);
                GL11.glEnable(GL11.GL_DEPTH_TEST);
                GL11.glEnable(GL11.GL_CULL_FACE);
                GL11.glEnable(GL11.GL_ALPHA_TEST);
                GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
                GL11.glDisable(GL11.GL_BLEND);
                GL11.glDepthMask(true);
                GLHelper.enableLighting();
                LegacyGL.setLightmapEnabled(true); // 1.12 EntityRenderer#enableLightmap before block entity rendering
                GLHelper.setBrightness(packedLight);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                long profT1 = RenderProfiler.ON ? System.nanoTime() : 0L;
                // port (perf, retained renderer P1): kinds drawn from records (BlockEntityKinds), others as before
                tw.com.c_trec.rtmr.render.retained.RetainedCache<T> retained = tw.com.c_trec.rtmr.render.retained.BlockEntityKinds.cacheFor(te);
                if (retained != null) retained.render(te, 0, x, y, z, partialTicks, () -> this.render(te, x, y, z, partialTicks, -1, 1.0F));
                else this.render(te, x, y, z, partialTicks, -1, 1.0F);
                if (RenderProfiler.ON) profIn = System.nanoTime() - profT1;
            } finally {
                MinecraftForgeClient.setRenderPass(-1);
                LegacyGL.end();
                LegacyGL.restoreVanillaState();
                RenderProfiler.sectionEnd();
                if (RenderProfiler.ON) RenderProfiler.byClass(te.getClass(), System.nanoTime() - profT0, profIn, x * x + y * y + z * z);
            }
        }
        // port (perf, P2): a pass 1 call whose stable record draws nothing is not queued (replaying it draws nothing)
        if (shouldRenderInPass(te, 1) && !tw.com.c_trec.rtmr.render.retained.BlockEntityKinds.skipEmptyPass1(te, partialTicks)) {
            LegacyTranslucentPass.renderOrDefer(LegacyTranslucentPass.Group.BLOCK_ENTITY, base, packedLight, () -> {
                tw.com.c_trec.rtmr.render.retained.RetainedCache<T> retained = tw.com.c_trec.rtmr.render.retained.BlockEntityKinds.cacheFor(te);
                if (retained != null) retained.render(te, 1, x, y, z, partialTicks, () -> this.render(te, x, y, z, partialTicks, -1, 1.0F));
                else this.render(te, x, y, z, partialTicks, -1, 1.0F);
            });
        }
    }

    /** squared distance block - camera (measurement only) */
    private static double distSq(BlockEntity te) {
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        BlockPos p = te.getBlockPos();
        return cam.distanceToSqr(p.getX(), p.getY(), p.getZ());
    }

    /** 1.12 TileEntity#shouldRenderInPass (TileEntityCustom keeps the 1.12 overrides; others: pass 0) */
    public static boolean shouldRenderInPass(BlockEntity te, int pass) {
        return te instanceof TileEntityCustom ? ((TileEntityCustom) te).shouldRenderInPass(pass) : pass == 0;
    }

    /** 1.12 TileEntitySpecialRenderer#render */
    public abstract void render(T te, double x, double y, double z, float partialTicks, int destroyStage, float alpha);

    /** 1.12 isGlobalRenderer: rendered regardless of the chunk the block entity is in */
    public boolean isGlobalRenderer(T te) {
        return false;
    }

    /**
     * 1.12 isGlobalRenderer, or (port, {@link BlockEntityCulling.Mode#EXTENDED}) a culling box reaching outside the
     * block entity's own section: drawn even when that section is off screen, culled by the box (see
     * {@link BlockEntityCulling})
     */
    @Override
    public boolean shouldRenderOffScreen(T te) {
        return BlockEntityCulling.shouldRenderOffScreen(this, te);
    }

    /**
     * 1.12 TileEntity#getMaxRenderDistanceSquared (TileEntityCustom keeps the 1.12 value, from the block centre) and
     * the 1.12 RenderGlobal frustum test of the render bounding box
     */
    @Override
    public boolean shouldRender(T te, Vec3 cameraPos) {
        BlockPos pos = te.getBlockPos();
        double dx = pos.getX() + 0.5D - cameraPos.x;
        double dy = pos.getY() + 0.5D - cameraPos.y;
        double dz = pos.getZ() + 0.5D - cameraPos.z;
        double maxSq = te instanceof TileEntityCustom ? ((TileEntityCustom) te).getMaxRenderDistanceSquared() : 4096.0D;
        return dx * dx + dy * dy + dz * dz < maxSq && BlockEntityCulling.isVisible(this, te);
    }

    /** 1.12 TileEntity#getRenderBoundingBox (TileEntityCustom keeps the 1.12 overrides; others: INFINITE) */
    public AABB getLegacyRenderBoundingBox(T te) {
        return te instanceof TileEntityCustom ? ((TileEntityCustom) te).getRenderBoundingBox() : TileEntityCustom.INFINITE_EXTENT_AABB;
    }

    /**
     * port: the box {@link BlockEntityCulling} tests in {@link BlockEntityCulling.Mode#EXTENDED} (world coordinates;
     * INFINITE = never culled). Default: the 1.12 render bounding box. Renderers whose 1.12 box did not cover the
     * model (machines, ornaments) override it. Called about once a second per block entity (cached), may allocate.
     */
    public AABB getCullingBox(T te) {
        return this.getLegacyRenderBoundingBox(te);
    }

    @Override
    public int getViewDistance() {
        return 1024; // the real limit is shouldRender (per block entity, as 1.12)
    }
}
