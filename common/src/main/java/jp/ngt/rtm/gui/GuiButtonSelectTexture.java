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
import tw.com.c_trec.rtmr.compat.gui.FontRenderer;
import tw.com.c_trec.rtmr.compat.gui.LegacyGui;

import jp.ngt.ngtlib.renderer.NGTTessellator;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.modelset.TextureSetBase;
import jp.ngt.rtm.modelpack.modelset.TextureSetSignboard;
import net.minecraft.client.Minecraft;
import tw.com.c_trec.rtmr.compat.gui.GuiButton;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;

@Environment(EnvType.CLIENT)
public class GuiButtonSelectTexture extends GuiButton {
    public final ResourceType type;
    public final TextureSetBase property;
    private int movement;

    public GuiButtonSelectTexture(int id, int xPos, int yPos, int w, int h, ResourceType par4, TextureSetBase par5) {
        super(id, xPos, yPos, w, h, "");
        this.type = par4;
        this.property = par5;
    }

    @Override
    public void drawButton(Minecraft mc, int par2, int par3, float ptick) {
        if (this.movement > 0) {
            if (this.movement < 4) {
                this.y += this.movement;
                this.movement = 0;
            } else {
                this.y += 4;
                this.movement -= 4;
            }
        } else if (this.movement < 0) {
            if (this.movement > -4) {
                this.y += this.movement;
                this.movement = 0;
            } else {
                this.y -= 4;
                this.movement += 4;
            }
        }

        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        LegacyGui.bindTexture(this.property.texture);
        this.draw();

        // KaizPatchX behavior (user decision 2026-11-11): K draws the texture name under the button (K
        // TextureProperty#displayName: the path without "textures/signboard/" and ".png"), broken into lines by the
        // width of 'A' per character
        FontRenderer fontRenderer = FontRenderer.get();
        int textureYPosition = this.y + this.height + 16;
        String texture = this.property.getConfig().texture;
        String textureName = texture == null ? "" : texture.replace("textures/signboard/", "").replace(".png", "");
        int stringWidth = fontRenderer.getStringWidth(textureName);
        int charWidth = fontRenderer.getCharWidth('A');

        if (stringWidth > this.width) {
            StringBuilder newTextureNameBuilder = new StringBuilder();
            int currentWidth = 0;

            for (int i = 0; i < textureName.length(); i++) {
                char c = textureName.charAt(i);

                currentWidth += charWidth;

                if (currentWidth > this.width) {
                    newTextureNameBuilder.append("\n");
                    currentWidth = charWidth;
                }

                newTextureNameBuilder.append(c);
            }

            textureName = newTextureNameBuilder.toString();
        }

        String[] splittedText = textureName.split("\n");

        for (int i = 0; i < splittedText.length; i++) {
            fontRenderer.drawString(splittedText[i], this.x, textureYPosition + (fontRenderer.FONT_HEIGHT * i), 16777215);
        }
    }

    private void draw() {
        float maxV = 1.0F;
        if (this.type.equals(RTMResource.SIGNBOARD)) {
            int frame = ((TextureSetSignboard) this.property).getConfig().frame;
            if (frame > 1) {
                maxV = 1.0F / (float) ((TextureSetSignboard) this.property).getConfig().frame;
            }
        }
        NGTTessellator tessellator = NGTTessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.addVertexWithUV(this.x + this.width, this.y + this.height, this.zLevel, 1.0F, maxV);
        tessellator.addVertexWithUV(this.x + this.width, this.y, this.zLevel, 1.0F, 0.0F);
        tessellator.addVertexWithUV(this.x, this.y, this.zLevel, 0.0F, 0.0F);
        tessellator.addVertexWithUV(this.x, this.y + this.height, this.zLevel, 0.0F, maxV);
        tessellator.draw();
    }

    public void moveButton(int moveY) {
        this.y -= moveY;
    }
}