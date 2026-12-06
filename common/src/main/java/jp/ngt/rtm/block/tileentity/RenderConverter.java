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

import jp.ngt.ngtlib.renderer.model.ModelLoader;
import jp.ngt.ngtlib.renderer.model.PolygonModel;
import jp.ngt.ngtlib.renderer.model.VecAccuracy;
import jp.ngt.ngtlib.util.NGTUtilClient;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.TileEntitySpecialRenderer;
import net.minecraft.resources.ResourceLocation;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL12;

/**
 * 1.12 RenderConverter. 1.12 bound it to TileEntityConverterCore, but its draw method is the pre-1.11
 * {@code renderTileEntityAt(te, x, y, z, partialTicks, destroyStage)}, which overrides nothing in 1.12
 * TileEntitySpecialRenderer: the converter was never drawn in 1.12 AppleExtended. Kept as is (bound, draws nothing;
 * {@link #renderTileEntityAt} is never called).
 */
@Environment(EnvType.CLIENT)
public class RenderConverter extends TileEntitySpecialRenderer<TileEntityConverterCore> {
    private final PolygonModel model;
    private static final ResourceLocation[] textures = {new ResourceLocation("rtm", "textures/tileentity/converter_empty.png"),
            new ResourceLocation("rtm", "textures/tileentity/converter.png"),
            new ResourceLocation("rtm", "textures/tileentity/converter_burning.png"),
            new ResourceLocation("rtm", "textures/tileentity/converter_finish.png")};

    public RenderConverter() {
        this.model = ModelLoader.loadModel(new ResourceLocation("rtm", "models/converter.obj"), VecAccuracy.MEDIUM);
    }

    private void renderConverterAt(TileEntityConverterCore tileEntity, double par2, double par4, double par6, float par8) {
        GL11.glPushMatrix();
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        GL11.glTranslatef((float) par2 + 0.5F, (float) par4, (float) par6 + 0.5F);
        NGTUtilClient.bindTexture(textures[tileEntity.getMode()]);
        GL11.glRotatef((float) -tileEntity.getDirection() * 90.0F, 0.0F, 1.0F, 0.0F);
        this.model.renderPart(jp.ngt.rtm.RTMConfig.smoothing, "dai");
        GL11.glRotatef(tileEntity.getPitch(), 1.0F, 0.0F, 0.0F);
        this.model.renderPart(jp.ngt.rtm.RTMConfig.smoothing, "jiku");
        this.model.renderPart(jp.ngt.rtm.RTMConfig.smoothing, "body1");
        this.model.renderPart(jp.ngt.rtm.RTMConfig.smoothing, "body2");
        GL11.glPopMatrix();
    }

    @Override
    public void render(TileEntityConverterCore te, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
        // 1.12 TileEntitySpecialRenderer#render default: draws nothing (see class comment)
    }

    public void renderTileEntityAt(TileEntityConverterCore par1, double par2, double par4, double par6, float par8, int par9) {
        this.renderConverterAt(par1, par2, par4, par6, par8);
    }
}