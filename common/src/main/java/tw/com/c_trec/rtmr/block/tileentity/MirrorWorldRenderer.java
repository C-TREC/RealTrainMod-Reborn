package tw.com.c_trec.rtmr.block.tileentity;

import jp.ngt.rtm.block.tileentity.MirrorObject;
import jp.ngt.rtm.block.tileentity.TileEntityMirror;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.math.Axis;
import jp.ngt.ngtlib.block.TileEntityCustom;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyTranslucentPass;
import jp.ngt.rtm.RTMCore;
import tw.com.c_trec.rtmr.mixin.client.LevelRendererMirrorAccessor;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Camera;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

/**
 * The world as seen from a mirror's view point, drawn into the mirror's texture.
 * <p>
 * port (user decision 2026-11-13: mirror reflections drawn): KaizPatchX 1.7.10 DummyRenderer#renderWorld /
 * SubRenderGlobal. As there: projection glFrustum(left, right, bottom, top, depth, 2 x render distance) with the near
 * plane on the mirror, camera rotation yaw + 180 (Y) then pitch (X); sky, the terrain the MAIN view found visible
 * (1.7.10 SubRenderGlobal called only the display lists of renderers inside the main frustum; 1.20: the main view's
 * visible sections), entities and block entities in the mirror frustum (1.7.10 RenderGlobal#renderEntities with the
 * mirror camera; the player is drawn), translucent terrain, pass 1, weather, clouds. Not drawn (1.7.10 neither):
 * particles, the block outline, the hand. Other mirrors are not drawn inside a mirror (port: 1.7.10 would read the
 * texture it was writing to).
 */
@Environment(EnvType.CLIENT)
public final class MirrorWorldRenderer {
    private static boolean loggedError;
    /** true while a mirror view is drawn (renderers that must not recurse can check it) */
    public static boolean rendering;

    private MirrorWorldRenderer() {
    }

    public static void render(MirrorObject mirror, TextureTarget target, float partialTicks) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || mirror.depth <= 0.0F || mirror.right <= mirror.left || mirror.top <= mirror.bottom) {
            return;
        }
        LevelRenderer lr = mc.levelRenderer;
        LevelRendererMirrorAccessor acc = (LevelRendererMirrorAccessor) lr;
        Camera camera = mc.gameRenderer.getMainCamera();
        float far = mc.gameRenderer.getRenderDistance();
        double ex = mirror.viewX;
        double ey = mirror.viewY;
        double ez = mirror.viewZ;

        Matrix4f projection = new Matrix4f().frustum(mirror.left, mirror.right, mirror.bottom, mirror.top, mirror.depth, far * 2.0F);
        Matrix4f savedProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting savedSorting = RenderSystem.getVertexSorting();
        PoseStack modelView = RenderSystem.getModelViewStack();
        modelView.pushPose();
        modelView.setIdentity();
        RenderSystem.applyModelViewMatrix();
        float[] fog = RenderSystem.getShaderFogColor().clone();

        rendering = true;
        boolean nested = false;
        try {
            // 1.7.10 updateFogColor + glClear: the fog colour of the main view
            target.setClearColor(fog[0], fog[1], fog[2], 1.0F);
            target.clear(Minecraft.ON_OSX);
            target.bindWrite(true);
            RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();

            PoseStack poseStack = new PoseStack();
            poseStack.mulPose(Axis.YP.rotationDegrees(mirror.viewYaw + 180.0F));
            poseStack.mulPose(Axis.XP.rotationDegrees(mirror.viewPitch));

            lr.renderSky(poseStack, projection, partialTicks, camera, false,
                    () -> FogRenderer.setupFog(camera, FogRenderer.FogMode.FOG_SKY, far, false, partialTicks));
            FogRenderer.setupFog(camera, FogRenderer.FogMode.FOG_TERRAIN, Math.max(far, 32.0F), false, partialTicks);

            acc.rtm$renderSectionLayer(RenderType.solid(), poseStack, ex, ey, ez, projection);
            acc.rtm$renderSectionLayer(RenderType.cutoutMipped(), poseStack, ex, ey, ez, projection);
            acc.rtm$renderSectionLayer(RenderType.cutout(), poseStack, ex, ey, ez, projection);

            if (level.effects().constantAmbientLight()) {
                Lighting.setupNetherLevel(poseStack.last().pose());
            } else {
                Lighting.setupLevel(poseStack.last().pose());
            }

            Frustum frustum = new Frustum(poseStack.last().pose(), projection);
            frustum.prepare(ex, ey, ez);
            MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
            LegacyTranslucentPass.beginNested();
            nested = true;
            renderEntities(mc, level, poseStack, buffers, frustum, ex, ey, ez, partialTicks);
            renderBlockEntities(mc, level, poseStack, buffers, frustum, ex, ey, ez, partialTicks);
            buffers.endBatch();

            // translucent terrain: keep the main view's sort position (no resort for the mirror camera)
            double tx = acc.rtm$getXTransparentOld(), ty = acc.rtm$getYTransparentOld(), tz = acc.rtm$getZTransparentOld();
            acc.rtm$setXTransparentOld(ex);
            acc.rtm$setYTransparentOld(ey);
            acc.rtm$setZTransparentOld(ez);
            try {
                acc.rtm$renderSectionLayer(RenderType.translucent(), poseStack, ex, ey, ez, projection);
            } finally {
                acc.rtm$setXTransparentOld(tx);
                acc.rtm$setYTransparentOld(ty);
                acc.rtm$setZTransparentOld(tz);
            }
            nested = false;
            LegacyTranslucentPass.endNested(); // 1.7.10 renderEntities pass 1
            acc.rtm$renderSectionLayer(RenderType.tripwire(), poseStack, ex, ey, ez, projection);

            acc.rtm$renderSnowAndRain(mc.gameRenderer.lightTexture(), partialTicks, ex, ey, ez);
            if (mc.options.getCloudsType() != CloudStatus.OFF) {
                lr.renderClouds(poseStack, projection, partialTicks, ex, ey, ez);
            }
        } catch (Throwable e) {
            if (!loggedError) {
                loggedError = true;
                RTMCore.LOGGER.error("Mirror rendering failed (logged once)", e);
            }
        } finally {
            if (nested) {
                LegacyTranslucentPass.endNested();
            }
            rendering = false;
            RenderSystem.setProjectionMatrix(savedProjection, savedSorting);
            modelView.popPose();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setShaderFogColor(fog[0], fog[1], fog[2], fog[3]);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
            RenderSystem.depthMask(true);
            mc.getMainRenderTarget().bindWrite(true);
        }
    }

    /** 1.7.10 RenderGlobal#renderEntities, entity part: loaded entities in the mirror frustum (the player included) */
    private static void renderEntities(Minecraft mc, ClientLevel level, PoseStack poseStack, MultiBufferSource.BufferSource buffers,
                                       Frustum frustum, double ex, double ey, double ez, float pt) {
        EntityRenderDispatcher erd = mc.getEntityRenderDispatcher();
        for (Entity e : level.entitiesForRendering()) {
            if (!erd.shouldRender(e, frustum, ex, ey, ez)) {
                continue;
            }
            double x = Mth.lerp(pt, e.xOld, e.getX());
            double y = Mth.lerp(pt, e.yOld, e.getY());
            double z = Mth.lerp(pt, e.zOld, e.getZ());
            float yaw = Mth.lerp(pt, e.yRotO, e.getYRot());
            erd.render(e, x - ex, y - ey, z - ez, yaw, pt, poseStack, buffers, erd.getPackedLightCoords(e, pt));
        }
    }

    /**
     * 1.7.10 RenderGlobal#renderEntities, tile entity part: block entities of the loaded chunks around the mirror view
     * point within their render distance (TileEntity#getMaxRenderDistanceSquared from the viewer) and in the mirror
     * frustum (render bounding box); mirrors excluded
     */
    private static void renderBlockEntities(Minecraft mc, ClientLevel level, PoseStack poseStack, MultiBufferSource.BufferSource buffers,
                                            Frustum frustum, double ex, double ey, double ez, float pt) {
        BlockEntityRenderDispatcher bed = mc.getBlockEntityRenderDispatcher();
        int radius = Math.min(mc.options.getEffectiveRenderDistance(), 8);
        int cx0 = Mth.floor(ex) >> 4;
        int cz0 = Mth.floor(ez) >> 4;
        for (int cx = cx0 - radius; cx <= cx0 + radius; ++cx) {
            for (int cz = cz0 - radius; cz <= cz0 + radius; ++cz) {
                LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, false);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be instanceof TileEntityMirror || be.isRemoved()) {
                        continue;
                    }
                    BlockEntityRenderer<BlockEntity> renderer = bed.getRenderer(be);
                    if (renderer == null) {
                        continue;
                    }
                    BlockPos pos = be.getBlockPos();
                    double dx = pos.getX() + 0.5D - ex;
                    double dy = pos.getY() + 0.5D - ey;
                    double dz = pos.getZ() + 0.5D - ez;
                    double maxSq = be instanceof TileEntityCustom tc ? tc.getMaxRenderDistanceSquared() : (double) renderer.getViewDistance() * renderer.getViewDistance();
                    if (dx * dx + dy * dy + dz * dz >= maxSq) {
                        continue;
                    }
                    AABB box = be instanceof TileEntityCustom tc ? tc.getRenderBoundingBox() : new AABB(pos);
                    if (box != TileEntityCustom.INFINITE_EXTENT_AABB && !frustum.isVisible(box)) {
                        continue;
                    }
                    poseStack.pushPose();
                    poseStack.translate(pos.getX() - ex, pos.getY() - ey, pos.getZ() - ez);
                    renderer.render(be, pt, poseStack, buffers, LevelRenderer.getLightColor(level, pos), OverlayTexture.NO_OVERLAY);
                    poseStack.popPose();
                }
            }
        }
    }
}
