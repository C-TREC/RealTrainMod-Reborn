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

package jp.ngt.ngtlib.gui;
import tw.com.c_trec.rtmr.compat.gui.FontRenderer;

import net.minecraft.client.Minecraft;
import tw.com.c_trec.rtmr.compat.gui.GuiScreen;
import tw.com.c_trec.rtmr.compat.gui.ScaledResolution;
import net.minecraft.client.resources.language.I18n;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;

@Environment(EnvType.CLIENT)
public class GuiWarning extends GuiScreen {
    //private static final ResourceLocation texture = new ResourceLocation("rtm", "textures/gui/cab.png");
    private int counter;
    private boolean field_01;

    public GuiWarning(Minecraft par1) {
        super();
        this.mc = par1;
    }

    /**
     * 1.12: a RenderGameOverlayEvent (EXPERIENCE) handler that NGTLib never registers (its registration in ClientProxy is
     * commented out, together with NGTCertificate). Kept for the API.
     */
    public void onRender(ScaledResolution resolution, boolean canUse) {
        if (!canUse) {
            if (this.counter < 10) {
                ++this.counter;
            } else {
                this.counter = 0;
                this.field_01 = !this.field_01;
            }

            this.setScale(resolution);
            GL11.glPushMatrix();
            GL11.glScalef(2.5F, 2.5F, 2.5F);
            int i0 = this.field_01 ? 0xFF0000 : 0xFFFF00;
            FontRenderer.get().drawStringWithShadow(I18n.get("gui.warning", new Object[]{}), 2, 5, i0);
            GL11.glPopMatrix();
        }
    }

    private void setScale(ScaledResolution par1) {
        this.width = par1.getScaledWidth();
        this.height = par1.getScaledHeight();
    }

    @Override
    public void drawTexturedModalRect(int x, int y, int textureX, int textureY, int width, int height) {
        float f = 1.0F / 512.0F;
        float f1 = 1.0F / 512.0F;
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL.Mesh m = tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL.begin(GL11.GL_QUADS);
        m.tex((float) (textureX + 0) * f, (float) (textureY + height) * f1);
        m.vertex(x + 0, y + height, this.zLevel);
        m.tex((float) (textureX + width) * f, (float) (textureY + height) * f1);
        m.vertex(x + width, y + height, this.zLevel);
        m.tex((float) (textureX + width) * f, (float) (textureY + 0) * f1);
        m.vertex(x + width, y + 0, this.zLevel);
        m.tex((float) (textureX + 0) * f, (float) (textureY + 0) * f1);
        m.vertex(x + 0, y + 0, this.zLevel);
        m.end();
    }
}