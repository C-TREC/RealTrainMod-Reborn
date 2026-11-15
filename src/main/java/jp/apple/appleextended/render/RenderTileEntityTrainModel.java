/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.apple.appleextended.render;

import jp.apple.appleextended.tileentity.TileEntityTrainModel;
import jp.ngt.ngtlib.block.TileEntityCustom;
import jp.ngt.ngtlib.renderer.compat.BlockEntityCulling;
import jp.ngt.ngtlib.renderer.compat.GL11;
import jp.ngt.ngtlib.renderer.compat.LegacyGL;
import jp.ngt.ngtlib.renderer.compat.TileEntitySpecialRenderer;
import jp.ngt.rtm.modelpack.cfg.TrainConfig;
import jp.ngt.rtm.modelpack.modelset.ModelSetTrain;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

/**
 * 1.12: body (passes 0 and 1, both inside the TESR's pass 0), then the lightmap of the block, then both bogies.
 * The model is drawn with entity = null (scripts get no entity), as in 1.12.
 */
@Environment(EnvType.CLIENT)
public class RenderTileEntityTrainModel extends TileEntitySpecialRenderer<TileEntityTrainModel> {

    @Override
    public void render(TileEntityTrainModel te, double x, double y, double z,
                       float partialTicks, int destroyStage, float alpha) {
        ModelSetTrain modelSet = te.getResourceState().getResourceSet();

        if (modelSet == null || modelSet.isDummy() || modelSet.modelObj == null) {
            return;
        }

        GL11.glPushMatrix();


        GL11.glTranslated(x + 0.5D, y, z + 0.5D);
        GL11.glTranslatef(te.getOffsetX(), te.getOffsetY(), te.getOffsetZ());


        GL11.glRotatef(-te.getRotation(), 0.0F, 1.0F, 0.0F);


        if (te.getRotationX() != 0.0F) GL11.glRotatef(te.getRotationX(), 1.0F, 0.0F, 0.0F);
        if (te.getRotationZ() != 0.0F) GL11.glRotatef(te.getRotationZ(), 0.0F, 0.0F, 1.0F);


        float s = te.getScale();
        if (s != 1.0F) GL11.glScalef(s, s, s);

        TrainConfig cfg = modelSet.getConfig();

        modelSet.modelObj.render(null, cfg, 0, partialTicks);
        modelSet.modelObj.render(null, cfg, 1, partialTicks);
        // 1.12 World#getCombinedLight(pos, 0) + OpenGlHelper.setLightmapTextureCoords
        int brightness = LevelRenderer.getLightColor(te.getWorld(), te.getPos());
        int lightX = brightness % 65536;
        int lightY = brightness / 65536;
        LegacyGL.lightmap((float) lightX, (float) lightY);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

        if (modelSet.bogieModels != null) {
            for (int i = 0; i < 2; ++i) {
                GL11.glPushMatrix();
                float[] fa = cfg.getBogiePos()[i];
                GL11.glTranslatef(fa[0], fa[1], fa[2]);
                GL11.glRotatef(180.0F * (float) i, 0.0F, 1.0F, 0.0F);
                modelSet.bogieModels[i].render(null, cfg, 0, partialTicks);
                GL11.glPopMatrix();
            }
        }
        GL11.glPopMatrix();
    }

    /**
     * port (see BlockEntityCulling): the 1.12 render box of this tile entity was INFINITE (TileEntityCustom), i.e.
     * never frustum culled but drawn only while its chunk section was visible. Like TileEntityLight's, it is replaced
     * by the box of the body and bogie geometry through the transform above, so a long train model is still drawn
     * when its own block's section is off screen.
     */
    @Override
    public AABB getCullingBox(TileEntityTrainModel te) {
        ModelSetTrain modelSet = te.getResourceState().getResourceSet();
        if (modelSet == null || modelSet.isDummy() || modelSet.modelObj == null) {
            return TileEntityCustom.INFINITE_EXTENT_AABB;
        }
        TrainConfig cfg = modelSet.getConfig();
        float[] local = BlockEntityCulling.union(null, BlockEntityCulling.getModelBounds(modelSet.modelObj.model), 0.0F, 0.0F, 0.0F);
        if (modelSet.bogieModels != null) {
            for (int i = 0; i < 2; ++i) {
                if (modelSet.bogieModels[i] == null || modelSet.bogieModels[i].model == null) continue;
                float[] fa = cfg.getBogiePos()[i];
                float[] b = BlockEntityCulling.getModelBounds(modelSet.bogieModels[i].model);
                if (b != null && i == 1) {
                    b = new float[]{-b[3], b[1], -b[5], -b[0], b[4], -b[2]}; // rotated 180 degrees about Y
                }
                local = BlockEntityCulling.union(local, b, fa[0], fa[1], fa[2]);
            }
        }
        if (local == null) {
            return TileEntityCustom.INFINITE_EXTENT_AABB;
        }
        Matrix4f m = new Matrix4f()
                .translate(te.getOffsetX(), te.getOffsetY(), te.getOffsetZ())
                .rotateY((float) Math.toRadians(-te.getRotation()));
        if (te.getRotationX() != 0.0F) m.rotateX((float) Math.toRadians(te.getRotationX()));
        if (te.getRotationZ() != 0.0F) m.rotateZ((float) Math.toRadians(te.getRotationZ()));
        float s = te.getScale();
        if (s != 1.0F) m.scale(s);
        BlockPos pos = te.getBlockPos();
        // scripted parts (doors, pantographs) can move outside the static geometry: one block of margin
        return BlockEntityCulling.transform(m, local, pos.getX() + 0.5D, pos.getY(), pos.getZ() + 0.5D).inflate(1.0D);
    }
}
