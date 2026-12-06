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

package jp.ngt.rtm.block.tileentity;

import jp.ngt.rtm.modelpack.cfg.MachineConfig;
import jp.ngt.rtm.modelpack.modelset.ModelSetMachine;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.TileEntitySpecialRenderer;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.MinecraftForgeClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL12;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.BlockEntityCulling;
import jp.ngt.ngtlib.block.TileEntityCustom;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

@Environment(EnvType.CLIENT)
public final class RenderMachine extends TileEntitySpecialRenderer<TileEntityMachineBase> {
    public static final RenderMachine INSTANCE = new RenderMachine();

    private RenderMachine() {
    }

    private void renderMachine(TileEntityMachineBase par1, double par2, double par4, double par6, float par8) {
        GL11.glPushMatrix();
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        GL11.glTranslatef((float) par2 + 0.5F, (float) par4, (float) par6 + 0.5F);

        ModelSetMachine modelSet = par1.getResourceState().getResourceSet();
        MachineConfig cfg = modelSet.getConfig();
        applyPlacement(par1, cfg);
        modelSet.modelObj.render(par1, cfg, MinecraftForgeClient.getRenderPass(), par8);

        GL11.glPopMatrix();
    }

    /**
     * The placement transform from the block centre (x + 0.5, y, z + 0.5) to model space.
     * <p>
     * KaizPatchX behavior (user decision 2026-11-11): placeable transform order = KaizPatchX (K RenderMachine
     * renderMachine): the rotateByMetadata facing rotation first, then the offset (in the rotated frame), then scale
     * and roll (Z) -> pitch (X) -> yaw (Y). AppleExtended translated the offset before the facing rotation and
     * rotated yaw -> X -> Z, then scaled.
     */
    public static void applyPlacement(TileEntityMachineBase par1, MachineConfig cfg) {
        GL11.glTranslatef(0.0F, 0.5F, 0.0F);
        if (cfg.rotateByMetadata) {
            switch (par1.getBlockMetadata()) {
                case 0:
                    GL11.glRotatef(180.0F, 0.0F, 0.0F, 1.0F);
                    break;//-y
                case 1:
                    break;
                case 2:
                    GL11.glRotatef(-90.0F, 1.0F, 0.0F, 0.0F);
                    break;//-z
                case 3:
                    GL11.glRotatef(90.0F, 1.0F, 0.0F, 0.0F);
                    break;//+z
                case 4:
                    GL11.glRotatef(90.0F, 0.0F, 0.0F, 1.0F);
                    break;//+x
                case 5:
                    GL11.glRotatef(-90.0F, 0.0F, 0.0F, 1.0F);
                    break;//-x
            }
        }
        GL11.glTranslatef(0.0F, -0.5F, 0.0F);
        // KaizPatchX behavior (user decision 2026-11-11): offset after the facing rotation, scale, then Rz * Rx * Ry
        GL11.glTranslatef(par1.getOffsetX(), par1.getOffsetY(), par1.getOffsetZ());

        float scale = par1.getScale();
        GL11.glScalef(scale, scale, scale);

        float roll = par1.getRotationZ();
        GL11.glRotatef(roll, 0.0F, 0.0F, 1.0F);
        float pitch = par1.getRotationX();
        GL11.glRotatef(pitch, 1.0F, 0.0F, 0.0F);
        float yaw = par1.getRotation();
        if (cfg.rotateByMetadata && par1.getBlockMetadata() == 0) {
            yaw = -yaw;
        }
        GL11.glRotatef(yaw, 0.0F, 1.0F, 0.0F);
    }

    /** {@link #applyPlacement} as a matrix (block centre (x + 0.5, y, z + 0.5) -> model space) */
    public static Matrix4f placementMatrix(TileEntityMachineBase par1, MachineConfig cfg) {
        Matrix4f m = new Matrix4f().translate(0.0F, 0.5F, 0.0F);
        if (cfg.rotateByMetadata) {
            switch (par1.getBlockMetadata()) {
                case 0 -> m.rotateZ((float) Math.toRadians(180.0D));
                case 2 -> m.rotateX((float) Math.toRadians(-90.0D));
                case 3 -> m.rotateX((float) Math.toRadians(90.0D));
                case 4 -> m.rotateZ((float) Math.toRadians(90.0D));
                case 5 -> m.rotateZ((float) Math.toRadians(-90.0D));
                default -> {
                }
            }
        }
        m.translate(0.0F, -0.5F, 0.0F);
        m.translate(par1.getOffsetX(), par1.getOffsetY(), par1.getOffsetZ());
        float scale = par1.getScale();
        m.scale(scale, scale, scale);
        m.rotateZ((float) Math.toRadians(par1.getRotationZ()));
        m.rotateX((float) Math.toRadians(par1.getRotationX()));
        float yaw = par1.getRotation();
        if (cfg.rotateByMetadata && par1.getBlockMetadata() == 0) {
            yaw = -yaw;
        }
        m.rotateY((float) Math.toRadians(yaw));
        return m;
    }

    /**
     * port (deviation from 1.12, see BlockEntityCulling): 1.12 TileEntityMachineBase#getRenderBoundingBox was the block
     * moved by the offset, whatever the model's size, rotation or JSON renderAABB (KaizPatchX: renderAABB turned by
     * yaw / pitch / roll in XZ only). Here: the 1.12 box ∪ (JSON renderAABB ∪ the model's geometry moved by the JSON
     * offset) through the same placement transform the model is drawn with.
     */
    @Override
    public AABB getCullingBox(TileEntityMachineBase te) {
        AABB legacy = this.getLegacyRenderBoundingBox(te);
        ModelSetMachine modelSet = te.getResourceState().getResourceSet();
        if (modelSet == null || modelSet.isDummy() || modelSet.modelObj == null) {
            return legacy;
        }
        MachineConfig cfg = modelSet.getConfig();
        float[] r = cfg.renderAABB; // block coordinates (0..1 = this block); model origin = (0.5, 0, 0.5)
        float[] local = r == null || r.length != 6 ? null : new float[]{r[0] - 0.5F, r[1], r[2] - 0.5F, r[3] - 0.5F, r[4], r[5] - 0.5F};
        float[] o = cfg.offset;
        local = BlockEntityCulling.union(local, BlockEntityCulling.getModelBounds(modelSet.modelObj.model), o[0], o[1], o[2]);
        if (local == null) {
            return legacy;
        }
        BlockPos pos = te.getBlockPos();
        AABB model = BlockEntityCulling.transform(placementMatrix(te, cfg), local, pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D);
        // TileEntityLight's 1.12 box was INFINITE (never frustum culled, but drawn only while its section was visible):
        // the model box replaces it so that the model can be drawn from outside its section
        return legacy == TileEntityCustom.INFINITE_EXTENT_AABB ? model : legacy.minmax(model);
    }

    @Override
    public void render(TileEntityMachineBase tileEntity, double par2, double par4, double par6, float par8, int par9, float alpha) {
        this.renderMachine(tileEntity, par2, par4, par6, par8);
    }
}