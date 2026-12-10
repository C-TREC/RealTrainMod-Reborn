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

import jp.ngt.rtm.modelpack.modelset.ModelSetBase;
import net.minecraft.client.Minecraft;
import tw.com.c_trec.rtmr.compat.gui.GuiButton;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.RenderHelper;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL12;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.Project;

@Environment(EnvType.CLIENT)
public class GuiButtonSelectModel extends GuiButton {
    private static final int TEX_W = 160;
    private static final int TEX_H = 32;
    /** port (lazy construct option, 0.3.6): button of a set still being built in the background */
    private static final net.minecraft.resources.ResourceLocation BUTTON_CONSTRUCTING = new net.minecraft.resources.ResourceLocation("rtm", "textures/gui/button_constructing.png");

    private final ModelSetBase modelSet;
    private final GuiSelectModel parentGui;
    public boolean notCheckPos;
    /**
     * 画面開く前に、このモデルが選択されていたか
     */
    public boolean isSelected = false;

    public GuiButtonSelectModel(int par1, int par2, int par3, ModelSetBase par4, String name, GuiSelectModel par5) {
        super(par1, par2, par3, TEX_W, TEX_H, name);
        this.modelSet = par4;
        this.parentGui = par5;
    }

    public GuiButtonSelectModel(int par1, int par2, int par3, ModelSetBase par4, String name) {
        this(par1, par2, par3, par4, name, null);
        this.notCheckPos = true;
    }

    /**
     * KaizPatchX behavior (user decision 2026-11-11): K ModelSet*Client#renderSelectButton: hover = blue overlay (v 0) and
     * the preview in K's fixed pose ({@link GuiSelectModel#renderModel}); the button selected before opening = overlay
     * at v 32. AppleExtended rotated a size-fitted preview (12 s per turn).
     */
    @Override
    public void drawButton(Minecraft mc, int posX, int posY, float ptick) {
        if (this.visible && (this.notCheckPos || (this.y >= -20 && this.y < this.parentGui.height + 20))) {
            // port (memory, lazy construct option): the set is asked for when its button is first drawn (built in the
            // background, 0.3.6); until then the button shows the "being built" placeholder; a set that fails then is
            // skipped (as a set failing at load is not listed)
            if (!tw.com.c_trec.rtmr.modelpack.LazyConstruct.readyOrRequest(this.modelSet)) {
                this.drawConstructing(posX, posY, "rtm.gui.model_constructing");
                return;
            }
            // binding registers the button texture (decoded in the background, PackTextures): the placeholder until it is complete
            LegacyGui.bindTexture(this.modelSet.buttonTexture);
            if (!this.buttonTextureReady()) {
                this.drawConstructing(posX, posY, "rtm.gui.model_loading_texture");
                return;
            }
            GL11.glPushMatrix();

            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            boolean inRange = posX >= this.x && posY >= this.y && posX < this.x + this.width && posY < this.y + this.height;
            int hoverState = this.getHoverState(inRange);
            this.drawTexturedModalRect(this.x, this.y, 0, 0, TEX_W, TEX_H);

            if (hoverState == 2) {
                LegacyGui.bindTexture(GuiSelectModel.ButtonBlue);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 0.5F);
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                this.drawTexturedModalRect(this.x, this.y, 0, 0, TEX_W, TEX_H);
                GL11.glDisable(GL11.GL_BLEND);

                // K: + 320 for vehicles, + 240 otherwise (reset by renderModel's glLoadIdentity, as in K); the rail
                // button does not draw the preview when notCheckPos
                GL11.glTranslatef(this.x + (this.modelSet instanceof jp.ngt.rtm.modelpack.modelset.ModelSetVehicleBase ? 320 : 240), this.y + 16, 0.0F);
                if (!(this.modelSet instanceof jp.ngt.rtm.modelpack.modelset.ModelSetRail) || !this.notCheckPos) {
                    GuiSelectModel.renderModel(this.modelSet, mc);
                }
            } else if (this.isSelected) {
                LegacyGui.bindTexture(GuiSelectModel.ButtonBlue);
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 0.5F);
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                this.drawTexturedModalRect(this.x, this.y, 0, 32, TEX_W, TEX_H);
                GL11.glDisable(GL11.GL_BLEND);
            }

            GL11.glPopMatrix();
        }
    }

    private final float getScale(float[] box) {
        float x = box[3] - box[0];
        float y = box[4] - box[1];
        float z = box[5] - box[2];
        float maxSize = x > y ? (x > z ? x : z) : (y > z ? y : z);
        return 1.0F / maxSize;
    }

    /**
     * port (lazy construct option, 0.3.6): a set still waiting for its background construction (no button texture yet)
     * is shown as the "being built" button: the model name and an animated "building" line, hover / selected overlays
     * as usual, no preview. Also while the button texture of a built set is still decoded in the background (statusKey
     * rtm.gui.model_loading_texture), with or without the option. Nothing for a set that failed to construct (it is
     * dropped from the list).
     */
    private void drawConstructing(int posX, int posY, String statusKey) {
        if (this.modelSet.lazyState == tw.com.c_trec.rtmr.modelpack.LazyConstruct.FAILED) return;
        GL11.glPushMatrix();
        LegacyGui.bindTexture(BUTTON_CONSTRUCTING);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        this.drawTexturedModalRect(this.x, this.y, 0, 0, TEX_W, TEX_H);
        FontRenderer font = FontRenderer.get();
        String name = this.modelSet.getConfig().getName();
        if (font.getStringWidth(name) > TEX_W - 12) name = font.trimStringToWidth(name, TEX_W - 12 - font.getStringWidth("...")) + "...";
        font.drawString(name, this.x + 6, this.y + 6, 0x404040);
        String dots = "...".substring(0, (int) (System.currentTimeMillis() / 400L % 4L));
        font.drawString(net.minecraft.client.resources.language.I18n.get(statusKey) + dots, this.x + 6, this.y + 18, 0x6F6F6F);
        boolean inRange = posX >= this.x && posY >= this.y && posX < this.x + this.width && posY < this.y + this.height;
        if (this.getHoverState(inRange) == 2 || this.isSelected) {
            LegacyGui.bindTexture(GuiSelectModel.ButtonBlue);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 0.5F);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            this.drawTexturedModalRect(this.x, this.y, 0, this.getHoverState(inRange) == 2 ? 0 : 32, TEX_W, TEX_H);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
        GL11.glPopMatrix();
    }

    /** false while the (bound) button texture is an async pack texture whose image is not uploaded yet */
    private boolean buttonTextureReady() {
        net.minecraft.client.renderer.texture.AbstractTexture t = Minecraft.getInstance().getTextureManager().getTexture(this.modelSet.buttonTexture, null);
        return !(t instanceof tw.com.c_trec.rtmr.compat.pack.AsyncPackTexture a) || a.isReady();
    }

    public void renderButtonNormal(Minecraft mc) {
        if (!tw.com.c_trec.rtmr.modelpack.LazyConstruct.readyOrRequest(this.modelSet)) {
            this.drawConstructing(Integer.MIN_VALUE, Integer.MIN_VALUE, "rtm.gui.model_constructing"); // port (memory, lazy construct option)
            return;
        }
        LegacyGui.bindTexture(this.modelSet.buttonTexture);
        if (!this.buttonTextureReady()) {
            this.drawConstructing(Integer.MIN_VALUE, Integer.MIN_VALUE, "rtm.gui.model_loading_texture");
            return;
        }
        this.drawTexturedModalRect(this.x, this.y, 0, 0, TEX_W, TEX_H);
    }

    protected void renderButtonOverlay(Minecraft mc) {
        LegacyGui.bindTexture(GuiSelectModel.ButtonBlue);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 0.5F);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        this.drawTexturedModalRect(this.x, this.y, 0, 32, TEX_W, TEX_H);
        GL11.glDisable(GL11.GL_BLEND);
    }

    private final void preRenderModelInGui(Minecraft mc) {
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glPushMatrix();
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glPushMatrix();
        GL11.glLoadIdentity();
        //ScaledResolution sr = new ScaledResolution(par2, par2.displayWidth, par2.displayHeight);
        //GL11.glViewport(0, 0, sr.getScaledWidth(), sr.getScaledHeight());//いらない
        Project.gluPerspective(80.0F, 1.0F, 5.0F, 500.0F);//視野角,アスペクト比,奥行きのmin, max
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glLoadIdentity();
        //GLHelper.enableLighting();
        RenderHelper.enableStandardItemLighting();//GLHelperの方は暗くなる
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
    }

    private final void postRenderModelInGui(Minecraft mc) {
        GL11.glDisable(GL12.GL_RESCALE_NORMAL);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        //GLHelper.disableLighting();
        RenderHelper.disableStandardItemLighting();
        GL11.glMatrixMode(GL11.GL_PROJECTION);
        GL11.glViewport(0, 0, mc.getWindow().getWidth(), mc.getWindow().getHeight());
        GL11.glPopMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
        GL11.glPopMatrix();
        //GLHelper.disableLighting();
        RenderHelper.disableStandardItemLighting();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }
}