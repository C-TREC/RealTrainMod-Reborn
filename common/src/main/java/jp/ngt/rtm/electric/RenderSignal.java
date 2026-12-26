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

import jp.ngt.ngtlib.block.TileEntityCustom;
import jp.ngt.ngtlib.renderer.GLHelper;
import jp.ngt.ngtlib.renderer.NGTObjectRenderer;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyBlockRenderer;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.MinecraftForgeClient;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.TileEntitySpecialRenderer;
import jp.ngt.ngtlib.util.NGTUtilClient;
import jp.ngt.rtm.modelpack.modelset.ModelSetSignal;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.CrashReport;
import net.minecraft.CrashReportCategory;
import net.minecraft.ReportedException;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL12;
import tw.com.c_trec.rtmr.util.RepeatLog;

@Environment(EnvType.CLIENT)
public class RenderSignal extends TileEntitySpecialRenderer<TileEntitySignal> {
    public void renderTileEntitySignalAt(TileEntitySignal tileEntity, double par2, double par4, double par6, float partialTicks) {
        GL11.glPushMatrix();
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glTranslatef((float) par2, (float) par4, (float) par6);//Block&TileEntity描画のため、座標移動に+0.5しない

        int pass = MinecraftForgeClient.getRenderPass();
        float dir = tileEntity.getBlockDirection();
        GL11.glPushMatrix();
        GL11.glTranslatef(0.5F, 0.0F, 0.5F);
        GL11.glTranslatef(tileEntity.getOffsetX(), tileEntity.getOffsetY(), tileEntity.getOffsetZ());
        GL11.glRotatef(dir, 0.0F, 1.0F, 0.0F);
        if (tileEntity.getRotationX() != 0.0F) GL11.glRotatef(tileEntity.getRotationX(), 1.0F, 0.0F, 0.0F);
        if (tileEntity.getRotationZ() != 0.0F) GL11.glRotatef(tileEntity.getRotationZ(), 0.0F, 0.0F, 1.0F);

        ModelSetSignal modelSet = tileEntity.getResourceState().getResourceSet();
        if (modelSet != null && !modelSet.isDummy()) {
            float s = tileEntity.getScale();
            if (s != 1.0F) {
                GL11.glScalef(s, s, s);
            }
            modelSet.modelObj.render(tileEntity, modelSet.getConfig(), pass, partialTicks);
        }
        GL11.glPopMatrix();

        this.renderBaseBlock(tileEntity, pass);
        this.renderBaseTileEntity(tileEntity, par2, par4, par6, pass, dir);
        GL11.glPopMatrix();
    }

    /**
     * the block the signal stands in, lit like the blocks around it: each face by the light in front of it, with the
     * shade of its direction and smooth lighting. The light at the signal itself would make a block in a wall darker
     */
    private void renderBaseBlock(TileEntitySignal signal, int pass) {
        BlockState state = signal.getResourceState().getBlockState();
        boolean translucent = NGTObjectRenderer.isTranslucent(state);
        if (pass == (translucent ? 0 : 1)) return;
        if (LegacyGL.isFarViewCapture()) {
            GL11.glPushMatrix();
            GL11.glRotatef(-90.0F, 0.0F, 1.0F, 0.0F); // renderBlockBrightness turns the block by 90 degrees
            LegacyBlockRenderer.renderBlockBrightness(state, 1.0F);
            GL11.glPopMatrix();
        } else {
            NGTUtilClient.bindTexture(TextureAtlas.LOCATION_BLOCKS);
            GLHelper.disableLighting();
            if (translucent) {
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            }
            NGTObjectRenderer.renderBlockInWorld(signal.getWorld(), state, signal.getPos());
            if (translucent) GL11.glDisable(GL11.GL_BLEND);
            GLHelper.enableLighting();
        }
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void renderBaseTileEntity(TileEntitySignal signal, double x, double y, double z, int pass, float partialTicks) {
        BlockEntity tile = signal.getOrigTileEntity();
        if (tile == null) {
            return;
        }

        tile.setLevel(signal.getWorld());
        BlockEntityRenderer renderer = Minecraft.getInstance().getBlockEntityRenderDispatcher().getRenderer(tile);
        boolean inPass = tile instanceof TileEntityCustom ? ((TileEntityCustom) tile).shouldRenderInPass(pass) : pass == 0;

        // RTM renderers on the legacy GL layer are called as in 1.12; vanilla block entity renderers (chest, banner,
        //  sign, skull...) draw with a PoseStack of the current legacy modelview (pass 0, 1.12 TileEntity#shouldRenderInPass)
        if (inPass && renderer != null) {
            try {
                if (renderer instanceof TileEntitySpecialRenderer) {
                    ((TileEntitySpecialRenderer) renderer).render(tile, 0, 0, 0, partialTicks, 0, 1.0F);
                } else {
                    tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyVanillaBridge.renderBlockEntity(renderer, tile, partialTicks);
                }
            } catch (Exception e) {
                RepeatLog.error("signal base " + renderer.getClass().getName() + " " + e, "[RTM] cannot draw the block under a signal with " + renderer.getClass().getName(), e);
            } catch (Throwable throwable) {
                CrashReport report = CrashReport.forThrowable(throwable, "Rendering TileEntity in Miniature");
                CrashReportCategory category = report.addCategory("TileEntity Details");
                tile.fillCrashReportCategory(category);
                throw new ReportedException(report);
            }
        }
    }

    @Override
    public void render(TileEntitySignal tileEntity, double par2, double par4, double par6, float par8, int par9, float alpha) {
        this.renderTileEntitySignalAt(tileEntity, par2, par4, par6, par8);
    }
}
