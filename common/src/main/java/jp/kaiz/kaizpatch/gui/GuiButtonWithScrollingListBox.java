/*
 *
 *  * KaizPatchX
 *  *
 *  * Original code (c) 2021 Kaiz_JP and other contributors.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): rewritten in Java and ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is derived from KaizPatchX (RTM 1.7.10), which is licensed under the GNU Lesser General
 *  * Public License version 3 (with the Original RTM Author Exception).
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.kaiz.kaizpatch.gui;

import jp.ngt.ngtlib.gui.GuiButtonCustom;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import tw.com.c_trec.rtmr.compat.gui.FontRenderer;
import tw.com.c_trec.rtmr.compat.gui.LegacyGui;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * KaizPatchX behavior (user decision 2026-11-11): K {@code jp.kaiz.kaizpatch.gui.GuiButtonWithScrollingListBox} (Kotlin)
 * in Java. The label is drawn from the live index ({@code displayFormat} with the current entry, "null" when out of
 * range); pressing the button opens a {@link GuiScrollingListBox} below it and disables the button (the parent screen
 * rebuilds its buttons when it is shown again). Like K, the tips of {@link GuiButtonCustom} are not drawn (K overrides
 * drawButton without calling super).
 */
@Environment(EnvType.CLIENT)
public class GuiButtonWithScrollingListBox extends GuiButtonCustom {
    private final IntSupplier index;
    private final List<String> displayStringList;
    private final String displayFormat;
    private final IntConsumer onSelect;

    private GuiScrollingListBox listScreen;

    public GuiButtonWithScrollingListBox(int id, int xPosition, int yPosition, int width, int height,
                                         IntSupplier index, List<String> displayStringList, String displayFormat,
                                         IntConsumer onSelect) {
        super(id, xPosition, yPosition, width, height, "", null);
        this.index = index;
        this.displayStringList = displayStringList;
        this.displayFormat = displayFormat;
        this.onSelect = onSelect;
    }

    @Override
    public void drawButton(Minecraft mc, int mouseX, int mouseY, float partialTicks) {
        if (this.visible) {
            LegacyGui.bindTexture(BUTTON_TEXTURES);
            LegacyGL.color(1.0F, 1.0F, 1.0F, 1.0F);
            this.hovered = mouseX >= this.x && mouseY >= this.y && mouseX < this.x + this.width && mouseY < this.y + this.height;
            int k = this.getHoverState(this.hovered);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
            this.drawTexturedModalRect(this.x, this.y, 0, 46 + k * 20, this.width / 2, this.height);
            this.drawTexturedModalRect(this.x + this.width / 2, this.y, 200 - this.width / 2, 46 + k * 20, this.width / 2, this.height);
            this.mouseDragged(mc, mouseX, mouseY);
            int l = 14737632;
            if (this.packedFGColour != 0) {
                l = this.packedFGColour;
            } else if (!this.enabled) {
                l = 10526880;
            } else if (this.hovered) {
                l = 16777120;
            }
            int currentIndex = this.index.getAsInt();
            String entry = currentIndex >= 0 && currentIndex < this.displayStringList.size() ? this.displayStringList.get(currentIndex) : null;
            this.drawCenteredString(FontRenderer.get(), String.format(this.displayFormat, entry != null ? entry : "null"),
                    this.x + this.width / 2, this.y + (this.height - 8) / 2, l);
        }
    }

    @Override
    public boolean mousePressed(Minecraft mc, int x, int y) {
        boolean inRange = this.enabled && this.visible && x >= this.x && y >= this.y && x < this.x + this.width && y < this.y + this.height;
        if (inRange) {
            Screen current = mc.screen;
            this.listScreen = new GuiScrollingListBox(current, this.x, this.y + this.height, this.width,
                    Math.min(this.displayStringList.size() * 10 + 10, current.height - this.y - this.height - 5),
                    this.index, this.displayStringList, this.onSelect);
            this.enabled = false;
            mc.setScreen(this.listScreen);
        }
        return inRange;
    }
}
