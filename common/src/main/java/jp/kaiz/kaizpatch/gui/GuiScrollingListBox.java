/*
 *
 *  * KaizPatchX
 *  *
 *  * Original code (c) 2021 Kaiz_JP and other contributors.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): rewritten in Java and ported to Minecraft 1.20.1 (Fabric / Forge).
 *  * Parts adapted from AppleExtended's GuiAppleListSelector, (c) 2026 Applepie and other contributors.
 *  *
 *  * This file is derived from KaizPatchX (RTM 1.7.10), which is licensed under the GNU Lesser General
 *  * Public License version 3 (with the Original RTM Author Exception).
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.kaiz.kaizpatch.gui;

import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.Mouse;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.Tessellator;
import tw.com.c_trec.rtmr.compat.gui.FontRenderer;
import tw.com.c_trec.rtmr.compat.gui.GuiScreen;
import tw.com.c_trec.rtmr.compat.gui.GuiScrollingList;
import tw.com.c_trec.rtmr.compat.gui.LegacyScreen;
import tw.com.c_trec.rtmr.compat.gui.ScaledResolution;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import java.io.IOException;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * KaizPatchX behavior (user decision 2026-11-11): K {@code jp.kaiz.kaizpatch.gui.GuiScrollingListBox} (Kotlin) in Java.
 * Differences from the AppleExtended GuiAppleListSelector it replaced in the control panel (removed 2026-11-28; all K):
 * selecting an entry does not close the list (only a click outside does), a click inside the list area is not passed
 * to the screen, and a resize returns to the parent only when both width and height changed.
 */
@Environment(EnvType.CLIENT)
public class GuiScrollingListBox extends GuiScreen {
    private final Screen parentScreen;
    private final int xPosition;
    private final int yPosition;
    private final int screenWidth;
    private final int screenHeight;
    private final IntSupplier index;
    private final List<String> displayStringList;
    private final IntConsumer onSelect;
    private GuiScrollingList guiScroll;

    public GuiScrollingListBox(Screen parentScreen, int xPosition, int yPosition, int screenWidth, int screenHeight,
                               IntSupplier index, List<String> displayStringList, IntConsumer onSelect) {
        this.parentScreen = parentScreen;
        this.xPosition = xPosition;
        this.yPosition = yPosition;
        this.screenWidth = screenWidth;
        this.screenHeight = screenHeight;
        this.index = index;
        this.displayStringList = displayStringList;
        this.onSelect = onSelect;
    }

    @Override
    public void initGui() {
        // K creates the list in the constructor from parentScreen.mc; the compat screens get mc on init
        if (this.guiScroll == null) {
            this.guiScroll = new GuiScrollingList(this.mc, this.screenWidth, this.screenHeight, this.yPosition,
                    this.yPosition + this.screenHeight, this.xPosition, 10, this.width, this.height) {
                @Override
                protected int getSize() {
                    return GuiScrollingListBox.this.displayStringList.size();
                }

                @Override
                protected void elementClicked(int index, boolean doubleClick) {
                    if (index != GuiScrollingListBox.this.index.getAsInt()) {
                        GuiScrollingListBox.this.onSelect.accept(index);
                    }
                }

                @Override
                protected boolean isSelected(int index) {
                    return index == GuiScrollingListBox.this.index.getAsInt();
                }

                @Override
                protected void drawBackground() {
                }

                @Override
                protected void drawSlot(int index, int right, int top, int height, Tessellator tessellator) {
                    GuiScrollingListBox.this.drawCenteredString(FontRenderer.get(),
                            GuiScrollingListBox.this.displayStringList.get(index),
                            this.left + (this.listWidth - 6) / 2, top - 1, 0xFFFFFF);
                }
            };
        }
    }

    /**
     * K setWorldAndResolution: 1.7.10 called it on open (mc still null there) and on every window resize; the 1.20
     * resize path is {@link Screen#resize}. A resize that changes both width and height returns to the parent.
     */
    @Override
    public void resize(Minecraft mc, int scaledWidth, int scaledHeight) {
        if (this.width != scaledWidth && this.height != scaledHeight) {
            super.resize(mc, scaledWidth, scaledHeight);
            this.parentScreen.resize(mc, scaledWidth, scaledHeight);
            mc.setScreen(this.parentScreen);
        } else {
            super.resize(mc, scaledWidth, scaledHeight);
        }
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        // 1.7.10 GuiScrollingList read the wheel inside drawScreen; the 1.12-style compat list takes it here
        int mouseX = Mouse.getEventX() * this.width / this.mc.getWindow().getWidth();
        int mouseY = this.height - Mouse.getEventY() * this.height / this.mc.getWindow().getHeight() - 1;
        if (this.guiScroll != null) {
            this.guiScroll.handleMouseInput(mouseX, mouseY);
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        if (this.inRange(mouseX, mouseY)) {
            ((LegacyScreen) this.parentScreen).drawScreen(-1, -1, partialTicks);
        } else {
            ((LegacyScreen) this.parentScreen).drawScreen(mouseX, mouseY, partialTicks);
        }
        super.drawScreen(mouseX, mouseY, partialTicks);
        int scale = new ScaledResolution(this.mc).getScaleFactor();

        GL11.glPushMatrix();
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(this.xPosition * scale, this.mc.getWindow().getHeight() - (this.yPosition + this.screenHeight) * scale,
                this.screenWidth * scale, this.screenHeight * scale);
        GL11.glClear(GL11.GL_DEPTH_BUFFER_BIT);
        this.guiScroll.drawScreen(mouseX, mouseY, partialTicks);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glPopMatrix();
    }

    @Override
    protected void mouseClicked(int x, int y, int mouseEvent) throws IOException {
        if (!this.inRange(x, y)) {
            this.mc.setScreen(this.parentScreen);
        }
    }

    private boolean inRange(int x, int y) {
        return x >= this.xPosition && y >= this.yPosition && x < this.xPosition + this.screenWidth && y < this.yPosition + this.screenHeight;
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
