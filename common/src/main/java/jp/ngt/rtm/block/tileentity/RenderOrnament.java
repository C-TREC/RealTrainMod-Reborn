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

import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.MinecraftForgeClient;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.TileEntitySpecialRenderer;
import jp.ngt.rtm.modelpack.cfg.OrnamentConfig;
import jp.ngt.rtm.modelpack.modelset.ModelSetOrnament;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL12;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.BlockEntityCulling;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

/**
 * 1.12 RenderOrnament: fluorescent lamps, pipes, scaffolds / stairs, poles (linepole, framework), plant ornaments.
 */
@Environment(EnvType.CLIENT)
public class RenderOrnament<T extends TileEntityOrnament> extends TileEntitySpecialRenderer<T> {
    private void renderOrnament(T par1, double par2, double par4, double par6, float par8) {
        GL11.glPushMatrix();
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        GL11.glTranslatef((float) par2 + 0.5F, (float) par4 + 0.5F, (float) par6 + 0.5F);

        ModelSetOrnament modelSet = par1.getResourceState().getResourceSet();
        OrnamentConfig cfg = modelSet.getConfig();
        int pass = MinecraftForgeClient.getRenderPass();

        // KaizPatchX behavior (user decision 2026-11-11, placeable transform order = K; K RenderOrnament#renderOrnament):
        // offset, then roll (Z) -> pitch (X) -> yaw (Y). AppleExtended rotated yaw -> X (if != 0) -> Z (if != 0).
        GL11.glTranslatef(par1.getOffsetX(), par1.getOffsetY(), par1.getOffsetZ());
        float roll = par1.getRotationZ();
        GL11.glRotatef(roll, 0.0F, 0.0F, 1.0F);
        float pitch = par1.getRotationX();
        GL11.glRotatef(pitch, 1.0F, 0.0F, 0.0F);
        float yaw = par1.getRotation();
        GL11.glRotatef(yaw, 0.0F, 1.0F, 0.0F);

        // AppleExtended: the random scale (OrnamentConfig#minRandomScale) of models without a render script
        // (K stored RandomScale but never applied it). Uniform scales commute with the rotations above.
        if (modelSet.modelObj.renderer.getScript() == null) {
            float scale = par1.getRandomScale();
            GL11.glScalef(scale, scale, scale);
        }
        float s = par1.getScale();
        if (s != 1.0F) {
            GL11.glScalef(s, s, s);
        }
        modelSet.modelObj.render(par1, cfg, pass, par8);

        GL11.glPopMatrix();
    }

    /**
     * port (deviation from 1.12, see BlockEntityCulling): 1.12 TileEntityOrnament#getRenderBoundingBox was the JSON
     * renderAABB (default: the block) without the rotation, offset or scale, and ignoring the model's size
     * (KaizPatchX: turned by yaw / pitch / roll in XZ only, plus the offset). Here: the 1.12 box ∪ (renderAABB ∪ the
     * model's geometry moved by the JSON offset) through the transform of {@link #renderOrnament}.
     */
    @Override
    public AABB getCullingBox(T te) {
        AABB legacy = this.getLegacyRenderBoundingBox(te);
        ModelSetOrnament modelSet = te.getResourceState().getResourceSet();
        if (modelSet == null || modelSet.isDummy() || modelSet.modelObj == null) {
            return legacy;
        }
        OrnamentConfig cfg = modelSet.getConfig();
        float[] r = cfg.renderAABB; // block coordinates; the model origin is the block centre
        float[] local = r == null || r.length != 6 ? null : new float[]{r[0] - 0.5F, r[1] - 0.5F, r[2] - 0.5F, r[3] - 0.5F, r[4] - 0.5F, r[5] - 0.5F};
        float[] o = cfg.offset;
        local = BlockEntityCulling.union(local, BlockEntityCulling.getModelBounds(modelSet.modelObj.model), o[0], o[1], o[2]);
        if (local == null) {
            return legacy;
        }
        Matrix4f m = new Matrix4f().translate(te.getOffsetX(), te.getOffsetY(), te.getOffsetZ())
                .rotateZ((float) Math.toRadians(te.getRotationZ()))
                .rotateX((float) Math.toRadians(te.getRotationX()))
                .rotateY((float) Math.toRadians(te.getRotation()));
        if (modelSet.modelObj.renderer.getScript() == null) {
            float scale = te.getRandomScale();
            m.scale(scale, scale, scale);
        }
        float s = te.getScale();
        m.scale(s, s, s);
        BlockPos pos = te.getBlockPos();
        return BlockEntityCulling.union(legacy,
                BlockEntityCulling.transform(m, local, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D));
    }

    @Override
    public void render(T tileEntity, double par2, double par4, double par6, float par8, int par9, float alpha) {
        this.renderOrnament(tileEntity, par2, par4, par6, par8);
    }
}
