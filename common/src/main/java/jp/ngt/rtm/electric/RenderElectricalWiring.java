/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.rtm.electric;

import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.math.PooledVec3;
import jp.ngt.ngtlib.math.Vec3;
import jp.ngt.ngtlib.renderer.GLHelper;
import jp.ngt.ngtlib.util.NGTUtilClient;
import jp.ngt.rtm.electric.Connection.ConnectionType;
import jp.ngt.rtm.modelpack.cfg.ConnectorConfig;
import jp.ngt.rtm.modelpack.modelset.ModelSetConnector;
import jp.ngt.rtm.modelpack.modelset.ModelSetWire;
import jp.ngt.rtm.render.RenderPass;
import jp.ngt.rtm.render.WirePartsRenderer;
import net.minecraft.client.Minecraft;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.TileEntitySpecialRenderer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.MinecraftForgeClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL12;

@Environment(EnvType.CLIENT)
public class RenderElectricalWiring extends TileEntitySpecialRenderer<TileEntityConnectorBase> {
    public static final RenderElectricalWiring INSTANCE = new RenderElectricalWiring();
    /** dev tests (culltest wire views): times {@link #debugWatch} was drawn */
    public static int debugRenderCount;
    public static Object debugWatch;

    private RenderElectricalWiring() {
    }

    protected void renderElectricalWiring(TileEntityConnectorBase tileEntity, double par2, double par4, double par6, float par8) {
        GL11.glPushMatrix();
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);

        int pass = MinecraftForgeClient.getRenderPass();
        this.renderConnector(tileEntity, par2, par4, par6, par8, pass);
        this.renderAllWire(tileEntity, par2, par4, par6, par8, pass);

        GL11.glPopMatrix();
    }

    protected void renderConnector(TileEntityConnectorBase tileEntity, double par2, double par4, double par6, float par8, int pass) {
        GL11.glPushMatrix();
        GL11.glTranslatef((float) par2 + 0.5F, (float) par4 + 0.5F, (float) par6 + 0.5F);
        applyPlacement(tileEntity);
        ModelSetConnector modelSet = tileEntity.getResourceState().getResourceSet();
        ConnectorConfig cfg = modelSet.getConfig();
        modelSet.modelObj.render(tileEntity, cfg, pass, par8);
        GL11.glPopMatrix();
    }

    /**
     * The placement transform from the block centre to model space.
     * <p>
     * KaizPatchX behavior (user decision 2026-11-11): placeable transform order = KaizPatchX (K RenderElectricalWiring
     * renderConnector): offset, scale, roll (Z) -> pitch (X) -> yaw (Y), then the attachment side rotation.
     * AppleExtended rotated yaw -> X -> Z and scaled after the attachment side rotation.
     */
    public static void applyPlacement(TileEntityConnectorBase tileEntity) {
        GL11.glTranslatef(tileEntity.getOffsetX(), tileEntity.getOffsetY(), tileEntity.getOffsetZ());
        float scale = tileEntity.getScale();
        GL11.glScalef(scale, scale, scale);
        float roll = tileEntity.getRotationZ();
        GL11.glRotatef(roll, 0.0F, 0.0F, 1.0F);
        float pitch = tileEntity.getRotationX();
        GL11.glRotatef(pitch, 1.0F, 0.0F, 0.0F);
        float yaw = tileEntity.getRotation();
        GL11.glRotatef(yaw, 0.0F, 1.0F, 0.0F);

        int meta = tileEntity.getBlockMetadata() % 6;
        switch (meta) {
            case 0:
                GL11.glRotatef(180.0F, 0.0F, 0.0F, 1.0F);
                break;
            case 1:
                break;
            case 2:
                GL11.glRotatef(180.0F, 0.0F, 1.0F, 0.0F);
                GL11.glRotatef(90.0F, 1.0F, 0.0F, 0.0F);
                break;
            case 3:
                GL11.glRotatef(90.0F, 1.0F, 0.0F, 0.0F);
                break;
            case 4:
                GL11.glRotatef(-90.0F, 0.0F, 1.0F, 0.0F);
                GL11.glRotatef(90.0F, 1.0F, 0.0F, 0.0F);
                break;
            case 5:
                GL11.glRotatef(90.0F, 0.0F, 1.0F, 0.0F);
                GL11.glRotatef(90.0F, 1.0F, 0.0F, 0.0F);
                break;
        }
    }

    protected void renderAllWire(TileEntityConnectorBase tileEntity, double par2, double par4, double par6, float par8, int pass) {
        renderAllWire((TileEntityElectricalWiring) tileEntity, par2, par4, par6, par8, pass);
    }

    public void renderAllWire(TileEntityElectricalWiring tileEntity, double par2, double par4, double par6, float par8, int pass) {
        Vec3 vec = tileEntity.getWirePos();
        if (vec == null) {
            return;
        }

        GL11.glPushMatrix();
        GL11.glTranslatef((float) (par2 + 0.5D + vec.getX()), (float) (par4 + 0.5D + vec.getY()), (float) (par6 + 0.5D + vec.getZ()));

        for (Connection connection : tileEntity.getConnnectionList()) {
            if (connection.type.isVisible && connection.isRoot) {
                this.renderWire(tileEntity, connection, par8, pass);
            }
        }
        GL11.glPopMatrix();
    }

    private void renderWire(TileEntityElectricalWiring tileEntity, Connection connection, float par8, int pass) {
        ModelSetWire modelSet = connection.getResourceState().getResourceSet();
        if (modelSet.isDummy()) {
            return;
        }

        if (modelSet.getConfig().doCulling) {
            GL11.glEnable(GL11.GL_CULL_FACE);
        } else {
            GL11.glDisable(GL11.GL_CULL_FACE);
        }

        if (modelSet.getConfig().smoothing) {
            GL11.glShadeModel(GL11.GL_SMOOTH);
        }

        Vec3 vec = this.getConnectedTarget(tileEntity, connection, par8);
        WirePartsRenderer renderer = (WirePartsRenderer) modelSet.modelObj.renderer;

        if (pass == 0) {
            renderer.renderWire(tileEntity, connection, vec, par8, RenderPass.NORMAL);
        } else if (pass == 1) {
            if (modelSet.modelObj.light) {
                GLHelper.disableLighting();
                GLHelper.setLightmapMaxBrightness();
                renderer.renderWire(tileEntity, connection, vec, par8, RenderPass.LIGHT);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                GLHelper.enableLighting();
            }

            if (modelSet.modelObj.alphaBlend) {
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                renderer.renderWire(tileEntity, connection, vec, par8, RenderPass.TRANSPARENT);
                GL11.glDisable(GL11.GL_BLEND);
            }
        }

        if (modelSet.getConfig().smoothing) {
            GL11.glShadeModel(GL11.GL_FLAT);
        }

        GL11.glEnable(GL11.GL_CULL_FACE);
    }

    public Vec3 getConnectedTarget(TileEntityConnectorBase tileEntity, Connection connection, float par8) {
        return getConnectedTarget((TileEntityElectricalWiring) tileEntity, connection, par8);
    }

    public Vec3 getConnectedTarget(TileEntityElectricalWiring tileEntity, Connection connection, float par8) {
        Vec3 posMain = tileEntity.getWirePos();
        float x = 0.0F;
        float y = 0.0F;
        float z = 0.0F;
        float thisX = (float) tileEntity.getPos().getX() + 0.5F + (float) posMain.getX();
        float thisY = (float) tileEntity.getPos().getY() + 0.5F + (float) posMain.getY();
        float thisZ = (float) tileEntity.getPos().getZ() + 0.5F + (float) posMain.getZ();
        if (connection.type == ConnectionType.TO_ENTITY) {
            x = (float) connection.x + 0.5F - thisX;
            y = (float) connection.y - thisY;
            z = (float) connection.z + 0.5F - thisZ;
        } else if (connection.type == ConnectionType.TO_PLAYER) {
            Player entity = connection.getPlayer(tileEntity.getWorld());
            if (entity != null) {
                float f9 = entity.getAttackAnim(par8);
                float f10 = NGTMath.getSin((float) (Math.sqrt(f9) * Math.PI));
                Vec3 vec3 = PooledVec3.create(-0.46D, -0.2D, 0.65D);
                vec3 = vec3.rotateAroundX(-(entity.xRotO + (entity.getXRot() - entity.xRotO) * par8));
                vec3 = vec3.rotateAroundY(-(entity.yRotO + (entity.getYRot() - entity.yRotO) * par8));
                vec3 = vec3.rotateAroundY(f10 * 0.5F);
                vec3 = vec3.rotateAroundX(-f10 * 0.7F);
                double x0 = entity.xo + (entity.getX() - entity.xo) * (double) par8 + vec3.getX();
                double y0 = entity.yo + (entity.getY() - entity.yo) * (double) par8 + vec3.getY();
                double z0 = entity.zo + (entity.getZ() - entity.zo) * (double) par8 + vec3.getZ();
                double d6 = entity == Minecraft.getInstance().player ? 0.0D : (double) entity.getEyeHeight();

                if (!Minecraft.getInstance().options.getCameraType().isFirstPerson() || entity != Minecraft.getInstance().player) {
                    float f11 = (entity.yBodyRotO + (entity.yBodyRot - entity.yBodyRotO) * par8) * (float) Math.PI / 180.0F;
                    double d7 = (double) NGTMath.getSin(f11);
                    double d9 = (double) NGTMath.getCos(f11);
                    x0 = entity.xo + (entity.getX() - entity.xo) * (double) par8 - d9 * 0.35D - d7 * 0.85D;
                    y0 = entity.yo + d6 + (entity.getY() - entity.yo) * (double) par8 - 0.45D;
                    z0 = entity.zo + (entity.getZ() - entity.zo) * (double) par8 - d7 * 0.35D + d9 * 0.85D;
                }

                x = (float) (x0 - thisX);
                y = (float) (y0 - thisY);
                z = (float) (z0 - thisZ);
            }
        } else {
            BlockEntity tile = BlockUtil.getTileEntity(Minecraft.getInstance().level, connection.x, connection.y, connection.z);
            if (tile instanceof TileEntityElectricalWiring) {
                Vec3 posTarget = ((TileEntityElectricalWiring) tile).getWirePos();
                if (posTarget != null) {
                    x = (float) connection.x + 0.5F + (float) posTarget.getX() - thisX;
                    y = (float) connection.y + 0.5F + (float) posTarget.getY() - thisY;
                    z = (float) connection.z + 0.5F + (float) posTarget.getZ() - thisZ;
                }
            }
        }

        return PooledVec3.create(x, y, z);
    }

    @Override
    public void render(TileEntityConnectorBase tileentity, double d0, double d1, double d2, float f, int par9, float alpha) {
        if (tileentity == debugWatch) ++debugRenderCount;
        long t0 = System.nanoTime();
        // port (perf, user decision 2026-12-05): drawn from a record of what it drew while nothing changed
        tw.com.c_trec.rtmr.render.WiringRenderCache.render(tileentity, MinecraftForgeClient.getRenderPass(), d0, d1, d2, f,
                () -> this.renderElectricalWiring(tileentity, d0, d1, d2, f));
        RENDER_NANOS += System.nanoTime() - t0;
        RENDER_CALLS++;
    }

    /** statistics (diagnostic log, dev tests): time in {@link #render} and its calls */
    public static long RENDER_NANOS, RENDER_CALLS;

    @Override
    public boolean isGlobalRenderer(TileEntityConnectorBase tileentity) {
        return true;
    }

    /**
     * port (user rule 2026-11-15: wires are limited only by the render distance, never by the view angle): a global
     * block entity reaches the 1.20 global list (and Sodium's) only when its 16^3 section is compiled, and sections are
     * compiled only after they were in view once since they were loaded or changed. A wire whose owning connector sits
     * in such a section (behind the camera when the world loaded, or placed while looking elsewhere) was not drawn even
     * with its span in front of the camera. After the vanilla block entity pass every loaded connector that was not
     * tested this frame goes through the dispatcher (distance check of shouldRender, drawn once per frame through the
     * BlockEntityCulling frame mark).
     */
    public static void init() {
        tw.com.c_trec.rtmr.platform.client.WorldRenderEvents.AFTER_ENTITIES.register(ctx -> renderUncompiled(ctx.matrixStack(), ctx.tickDelta()));
    }

    private static void renderUncompiled(com.mojang.blaze3d.vertex.PoseStack poseStack, float partialTicks) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.level == null || poseStack == null) return;
        int frame = tw.com.c_trec.rtmr.ngtlib.renderer.compat.BlockEntityCulling.frame();
        net.minecraft.world.phys.Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        net.minecraft.client.renderer.MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        for (TileEntityElectricalWiring te : TileEntityElectricalWiring.loadedSnapshot(mc.level)) {
            if (!(te instanceof TileEntityConnectorBase) || te.isRemoved() || te.getLevel() != mc.level || te.legacyCullFrame == frame) {
                continue;
            }
            net.minecraft.core.BlockPos pos = te.getBlockPos();
            poseStack.pushPose();
            poseStack.translate(pos.getX() - cam.x, pos.getY() - cam.y, pos.getZ() - cam.z);
            mc.getBlockEntityRenderDispatcher().render(te, partialTicks, poseStack, buffers);
            poseStack.popPose();
        }
    }
}