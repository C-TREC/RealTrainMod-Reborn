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

package jp.ngt.rtm.gui;

import com.anatawa12.fixRtm.ngtlib.gui.GUINumberFieldCustom;
import jp.ngt.ngtlib.gui.GuiScreenCustom;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.Keyboard;
import jp.ngt.rtm.RTMCore;
import tw.com.c_trec.rtmr.compat.gui.GuiButton;
import jp.ngt.rtm.item.ItemBlockMarker;
import jp.ngt.rtm.network.PacketMarkerItemSettings;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.entity.player.Inventory;

import java.io.IOException;

/**
 * KaizPatchX behavior (user decision 2026-11-11): K {@code GuiMarkerItemSettings} (Kotlin): the marker item's height
 * (0..15) in a number field at the top right, Apply / Cancel at the bottom; Enter applies.
 */
@Environment(EnvType.CLIENT)
public class GuiMarkerItemSettings extends GuiScreenCustom {
    private final int hotbarSlot;
    private final int currentHeight;
    private GUINumberFieldCustom heightField;

    public GuiMarkerItemSettings(Inventory inventory) {
        this.hotbarSlot = inventory.selected;
        this.currentHeight = ItemBlockMarker.getMarkerHeight(inventory.getItem(this.hotbarSlot));
    }

    @Override
    public void initGui() {
        super.initGui();

        int centerX = this.width / 2;
        this.buttonList.clear();
        this.buttonList.add(new GuiButton(0, centerX - 105, this.height - 28, 100, 20, I18n.get("gui.apply")));
        this.buttonList.add(new GuiButton(1, centerX + 5, this.height - 28, 100, 20, I18n.get("gui.cancel")));

        this.heightField = this.setIntegerField(this.width - 70, 20, 60, 20, String.valueOf(this.currentHeight));
        this.heightField.setFocused(true);
        this.heightField.setCursorPositionEnd();
        this.heightField.setSelectionPos(0);
        this.currentTextField = this.heightField;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        this.drawDefaultBackground();
        super.drawScreen(mouseX, mouseY, partialTicks);

        this.drawCenteredString(this.fontRenderer, I18n.get("Rail Height"), this.width - 70, 10, 0xFFFFFF);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        switch (button.id) {
            case 0:
                this.applyAndClose();
                break;
            case 1:
                this.mc.setScreen(null);
                break;
        }
        super.actionPerformed(button);
    }

    @Override
    protected void keyTyped(char keyChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
            this.applyAndClose();
        } else {
            super.keyTyped(keyChar, keyCode);
        }
    }

    private void applyAndClose() {
        RTMCore.NETWORK_WRAPPER.sendToServer(new PacketMarkerItemSettings(this.hotbarSlot, this.getHeightValue()));
        this.mc.setScreen(null);
    }

    private int getHeightValue() {
        try {
            return ItemBlockMarker.clampMarkerHeight(Integer.parseInt(this.heightField.getText()));
        } catch (NumberFormatException e) {
            return this.currentHeight;
        }
    }
}
