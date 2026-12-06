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

import jp.ngt.ngtlib.renderer.GLHelper;
import jp.ngt.ngtlib.renderer.NGTRenderer;
import jp.ngt.ngtlib.renderer.NGTTessellator;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.TileEntitySpecialRenderer;
import jp.ngt.ngtlib.util.NGTUtilClient;
import jp.ngt.rtm.RTMBlock;
import tw.com.c_trec.rtmr.compat.gui.FontRenderer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL12;

/**
 * KaizPatchX behavior (user decision 2026-11-11): K {@code RenderStation}: only while the station block is held, the
 * station frame (width x height x depth, green lines from the station block), the mark billboard and the station name.
 * AppleExtended's renderer (mark above the terrain height, no frame) was not ported before.
 */
@Environment(EnvType.CLIENT)
public class RenderStation extends TileEntitySpecialRenderer<TileEntityStation> {
    public static final RenderStation INSTANCE = new RenderStation();
    private static final ResourceLocation texture = new ResourceLocation("rtm", "textures/mark.png");

    public void renderStation(TileEntityStation tileEntity, double par2, double par4, double par6, float par8) {
        //ブロックを手に持ってる時以外は不可視
        Minecraft mc = NGTUtilClient.getMinecraft();
        ItemStack stack = mc.player == null ? ItemStack.EMPTY : mc.player.getMainHandItem();
        if (stack.isEmpty() || stack.getItem() != RTMBlock.stationCore.asItem()) {
            return;
        }

        GL11.glPushMatrix();
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        GL11.glTranslatef((float) par2, (float) par4, (float) par6);
        GLHelper.disableLighting();
        GLHelper.setLightmapMaxBrightness();
        GL11.glEnable(GL11.GL_CULL_FACE);

        GL11.glDisable(GL11.GL_TEXTURE_2D);
        NGTRenderer.renderFrame(0.0F, 0.0F, 0.0F, tileEntity.width, tileEntity.height, tileEntity.depth, 0x00FF00, 0xFF);
        GL11.glEnable(GL11.GL_TEXTURE_2D);

        GL11.glTranslatef(0.5F, 1.0F, 0.5F);
        GL11.glRotatef(-mc.getEntityRenderDispatcher().camera.getYRot() + 180.0F, 0.0F, 1.0F, 0.0F);
        NGTUtilClient.bindTexture(texture);
        NGTTessellator tessellator = NGTTessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.addVertexWithUV(8.0F, 0.0F, 0.0F, 1.0F, 1.0F);
        tessellator.addVertexWithUV(8.0F, 16.0F, 0.0F, 1.0F, 0.0F);
        tessellator.addVertexWithUV(-8.0F, 16.0F, 0.0F, 0.0F, 0.0F);
        tessellator.addVertexWithUV(-8.0F, 0.0F, 0.0F, 0.0F, 1.0F);
        tessellator.draw();

        GL11.glTranslatef(0.0F, 11.0F, 0.0625F);
        FontRenderer fontRenderer = FontRenderer.get();
        String s = tileEntity.getName();
        int w = fontRenderer.getStringWidth(s);
        if (w > 0) {
            float f = 4.0F / (float) w;
            GL11.glScalef(f, -f, -f);
            fontRenderer.drawString(s, -w >> 1, -4, 0x00FF00);
        }

        GLHelper.enableLighting();
        GL11.glPopMatrix();
    }

    @Override
    public void render(TileEntityStation tileEntity, double x, double y, double z, float partialTicks, int destroyStage, float alpha) {
        this.renderStation(tileEntity, x, y, z, partialTicks);
    }

    @Override
    public boolean isGlobalRenderer(TileEntityStation te) {
        return true;
    }
}
