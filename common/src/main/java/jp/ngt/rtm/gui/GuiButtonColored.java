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

package jp.ngt.rtm.gui;
import tw.com.c_trec.rtmr.compat.gui.LegacyGui;

import jp.ngt.ngtlib.renderer.NGTTessellator;
import net.minecraft.client.Minecraft;
import tw.com.c_trec.rtmr.compat.gui.FontRenderer;
import tw.com.c_trec.rtmr.compat.gui.GuiButton;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;

@Environment(EnvType.CLIENT)
public class GuiButtonColored extends GuiButton {
    private int color;
    private int textColor;

    public GuiButtonColored(int id, int xPos, int yPos, int w, int h, String text, int c1, int c2) {
        super(id, xPos, yPos, w, h, text);
        this.color = c1;
        this.textColor = c2;
    }

    @Override
    public void drawButton(Minecraft mc, int x, int y, float ptick) {
        if (this.visible) {
            FontRenderer fontrenderer = FontRenderer.get();
            LegacyGui.bindTexture(BUTTON_TEXTURES);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            this.hovered = x >= this.x && y >= this.y && x < this.x + this.width && y < this.y + this.height;
            int k = this.getHoverState(this.hovered);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(770, 771);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            this.renderBackground();
            this.mouseDragged(mc, x, y);

            this.drawCenteredString(fontrenderer, this.displayString, this.x + this.width / 2, this.y + (this.height - 8) / 2, this.textColor);
        }
    }

    private void renderBackground() {
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        NGTTessellator tessellator = NGTTessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.setColorOpaque_I(this.color);
        tessellator.addVertex(this.x, this.y + this.height, this.zLevel);
        tessellator.addVertex(this.x + this.width, this.y + this.height, this.zLevel);
        tessellator.addVertex(this.x + this.width, this.y, this.zLevel);
        tessellator.addVertex(this.x, this.y, this.zLevel);
        tessellator.draw();
        GL11.glEnable(GL11.GL_TEXTURE_2D);
    }
}