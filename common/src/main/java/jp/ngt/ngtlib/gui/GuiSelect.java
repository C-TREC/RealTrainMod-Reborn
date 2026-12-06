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

import jp.ngt.ngtlib.gui.GuiSlotCustom.SlotElement;
import jp.ngt.ngtlib.renderer.NGTRenderHelper;
import jp.ngt.ngtlib.renderer.NGTTessellator;
import jp.ngt.ngtlib.util.NGTUtilClient;
import net.minecraft.client.Minecraft;
import tw.com.c_trec.rtmr.compat.gui.Gui;
import tw.com.c_trec.rtmr.compat.gui.RenderItem;
import tw.com.c_trec.rtmr.compat.gui.LegacyGui;
import tw.com.c_trec.rtmr.compat.gui.FontRenderer;
import tw.com.c_trec.rtmr.compat.gui.GuiButton;
import tw.com.c_trec.rtmr.compat.gui.GuiScreen;
import tw.com.c_trec.rtmr.compat.gui.ScaledResolution;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.RenderHelper;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.item.ItemStack;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL12;

@Environment(EnvType.CLIENT)
public class GuiSelect extends GuiScreenCustom {
    protected GuiScreen prevScreen;
    protected GuiSlotCustom slotCustom;

    public GuiSelect(GuiScreen par1, SlotElement[] par2) {
        this.prevScreen = par1;
        this.mc = NGTUtilClient.getMinecraft();
        int w = 0;
        int h = 0;
        if (par1 == null) {
            ScaledResolution scaledresolution = new ScaledResolution(this.mc);
            w = scaledresolution.getScaledWidth();
            h = scaledresolution.getScaledHeight();
        } else {
            w = par1.width;
            h = par1.height;
        }
        this.slotCustom = new GuiSlotCustom(this, 10, h - 30, 40, w - 40, w - 80, 24, par2);
        this.slotCustom.registerScrollButtons(4, 5);
        this.slotList.add(this.slotCustom);
    }

    @Override
    public void initGui() {
        super.initGui();

        this.buttonList.clear();
        this.buttonList.add(new GuiButton(1, this.width / 2 - 75, this.height - 28, 150, 20, I18n.get("gui.cancel", new Object[0])));
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 1) {
            this.closeScreen();
        }

        super.actionPerformed(button);
    }

    @Override
    protected void onElementClicked(int par1, boolean par2) {
        if (par2) {
            this.closeScreen();
        }
    }

    @Override
    public void drawScreen(int par1, int par2, float par3) {
        this.drawDefaultBackground();
        super.drawScreen(par1, par2, par3);
    }

    protected void closeScreen() {
        this.mc.setScreen(this.prevScreen);
    }

    @Environment(EnvType.CLIENT)
    public static class SlotElementItem<T> extends SlotElement {
        public ISelector selector;
        public T item;
        public String name;
        public ItemStack iconItem;

        /**
         * @param par1
         * @param par2 選択アイテム
         * @param par3 表示される名前
         * @param par4 アイコン用アイテム
         */
        public SlotElementItem(ISelector par1, T par2, String par3, ItemStack par4) {
            this.selector = par1;
            this.item = par2;
            this.name = par3;
            this.iconItem = par4;
        }

        @Override
        public void draw(Minecraft par1, int par2, int par3, float par4) {
            this.func_148171_c(par1, par2 + 1, par3 + 1, 0, 0, par4);
            GL11.glEnable(GL12.GL_RESCALE_NORMAL);
            RenderHelper.enableGUIStandardItemLighting();
            RenderItem.get().renderItemIntoGUI(this.iconItem, par2 + 2, par3 + 2);
            RenderHelper.disableStandardItemLighting();
            GL11.glDisable(GL12.GL_RESCALE_NORMAL);
            FontRenderer.get().drawString(this.name, par2 + 23, par3 + 6, 0xffffff);
        }

        public static void func_148171_c(Minecraft par1, int par2, int par3, int par4, int par5, float par6) {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            LegacyGui.bindTexture(Gui.STAT_ICONS);
            float f0 = 1.0F / 128.0F;
            int iconSize = 18;
            NGTTessellator tessellator = NGTTessellator.instance;
            tessellator.startDrawingQuads();
            NGTRenderHelper.addQuadGuiFaceWithUV(par2, par3, par2 + iconSize, par3 + iconSize, par6,
                    (float) par4 * f0, (float) par5 * f0, (float) (par4 + iconSize) * f0, (float) (par5 + iconSize) * f0);
            tessellator.draw();
        }

        @Override
        public void onClicked(int par1, boolean par2) {
            if (par2) {
                this.selector.select(this.item);
            }
        }
    }

    @Environment(EnvType.CLIENT)
    public interface ISelector {
        void select(Object par1);
    }
}