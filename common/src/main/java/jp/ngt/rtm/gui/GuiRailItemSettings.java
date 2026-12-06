/*
 *
 *  * RealTrainMod 1.7.10 / KaizPatchX
 *  *
 *  * Original code (c) NGT-5479 (RealTrainMod), distributed with permission; see LICENSE.txt.
 *  * Modifications (c) 2021 Kaiz_JP and other contributors (KaizPatchX).
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * The KaizPatchX and RealTrainMod:Reborn changes are licensed under the GNU Lesser General Public
 *  * License version 3 (with the Original RTM Author Exception).
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.rtm.gui;

import com.anatawa12.fixRtm.ngtlib.gui.GUINumberFieldCustom;
import jp.ngt.ngtlib.gui.GuiContainerCustom;
import jp.ngt.ngtlib.item.ItemUtil;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.Keyboard;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.RenderHelper;
import jp.ngt.rtm.RTMCore;
import tw.com.c_trec.rtmr.compat.gui.GuiButton;
import tw.com.c_trec.rtmr.compat.gui.GuiCheckBox;
import tw.com.c_trec.rtmr.compat.gui.RenderItem;
import jp.ngt.rtm.modelpack.state.ResourceStateRail;
import jp.ngt.rtm.network.PacketRailItemSettings;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL12;

import java.io.IOException;

/**
 * KaizPatchX behavior (user decision 2026-11-11): K {@code GuiRailItemSettings}: the ballast block (a copy of a clicked
 * inventory block; the current one is shown left of the arrow and as a ghost in the slot), "No Ballast", the ballast
 * height; Apply / Enter send {@link PacketRailItemSettings}.
 */
@Environment(EnvType.CLIENT)
public class GuiRailItemSettings extends GuiContainerCustom {
    private final ContainerRailItemSettings container;
    private static final int EXISTING_SLOT_X = 56;
    private static final int EXISTING_SLOT_Y = 35;
    private static final int BALLAST_SLOT_X = 104;
    private static final int BALLAST_SLOT_Y = 35;

    private GUINumberFieldCustom heightField;
    private GuiCheckBox noBallastButton;
    private boolean noBallast;

    public GuiRailItemSettings(Inventory inventory) {
        super(new ContainerRailItemSettings(inventory));
        this.drawTextBox = false;
        this.container = (ContainerRailItemSettings) this.inventorySlots;
        this.xSize = 176;
        this.ySize = 202;
    }

    @Override
    public void initGui() {
        super.initGui();
        this.buttonList.clear();
        this.textFields.clear();

        ResourceStateRail prop = this.container.getCurrentProperty();
        this.heightField = this.setFloatField(this.guiLeft + 128, this.guiTop + 58, 38, 20, String.valueOf(prop.blockHeight));
        this.buttonList.add(new GuiButton(0, this.guiLeft + 8, this.guiTop + 84, 78, 20, "Apply"));
        this.buttonList.add(new GuiButton(1, this.guiLeft + 90, this.guiTop + 84, 78, 20, "Cancel"));
        this.noBallastButton = new GuiCheckBox(2, this.guiLeft + 8, this.guiTop + 62, "No Ballast", this.noBallast);
        this.buttonList.add(this.noBallastButton);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 0) {
            RTMCore.NETWORK_WRAPPER.sendToServer(new PacketRailItemSettings(this.getHeightValue(), this.noBallast));
            this.mc.setScreen(null);
        } else if (button.id == 1) {
            this.mc.setScreen(null);
        } else if (button.id == 2) {
            this.noBallast = this.noBallastButton.isChecked();
            if (this.noBallast && !this.container.getBallastStack().isEmpty()) {
                this.container.clearBallastStackClient();
            }
        }
    }

    private float getHeightValue() {
        try {
            return Float.parseFloat(this.heightField.getText());
        } catch (NumberFormatException e) {
            return this.container.getCurrentProperty().blockHeight;
        }
    }

    @Override
    protected void keyTyped(char keyChar, int keyCode) throws IOException {
        if (keyCode == Keyboard.KEY_RETURN) {
            RTMCore.NETWORK_WRAPPER.sendToServer(new PacketRailItemSettings(this.getHeightValue(), this.noBallast));
            this.mc.setScreen(null);
        } else {
            super.keyTyped(keyChar, keyCode);
        }
    }

    @Override
    protected void handleMouseClick(Slot slot, int slotId, int mouseButton, ClickType clickType) {
        super.handleMouseClick(slot, slotId, mouseButton, clickType);
        if (this.noBallast && !this.container.getBallastStack().isEmpty()) {
            this.setNoBallast(false);
        }
    }

    private void setNoBallast(boolean value) {
        this.noBallast = value;
        if (this.noBallastButton != null) {
            this.noBallastButton.setIsChecked(value);
        }
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partialTicks, int mouseX, int mouseY) {
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        this.drawPanel();
        this.drawSlotFrame(this.guiLeft + EXISTING_SLOT_X - 1, this.guiTop + EXISTING_SLOT_Y - 1);
        for (Slot slot : this.inventorySlots.slots) {
            this.drawSlotFrame(this.guiLeft + slot.x - 1, this.guiTop + slot.y - 1);
        }
        if (this.heightField != null) {
            this.heightField.drawTextBox();
        }
    }

    private void drawPanel() {
        drawRect(this.guiLeft, this.guiTop, this.guiLeft + this.xSize, this.guiTop + this.ySize, 0xFFC6C6C6);
        drawRect(this.guiLeft, this.guiTop, this.guiLeft + this.xSize, this.guiTop + 1, 0xFFFFFFFF);
        drawRect(this.guiLeft, this.guiTop, this.guiLeft + 1, this.guiTop + this.ySize, 0xFFFFFFFF);
        drawRect(this.guiLeft + this.xSize - 1, this.guiTop, this.guiLeft + this.xSize, this.guiTop + this.ySize, 0xFF555555);
        drawRect(this.guiLeft, this.guiTop + this.ySize - 1, this.guiLeft + this.xSize, this.guiTop + this.ySize, 0xFF555555);
        drawRect(this.guiLeft + 3, this.guiTop + 3, this.guiLeft + this.xSize - 3, this.guiTop + this.ySize - 3, 0xFFB8B8B8);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mouseX, int mouseY) {
        ResourceStateRail prop = this.container.getCurrentProperty();
        this.fontRenderer.drawString("Rail Settings", 8, 6, 4210752);
        this.fontRenderer.drawString("Model: " + prop.getResourceName(), 8, 18, 4210752);
        this.fontRenderer.drawString("->", 82, 40, 4210752);
        this.fontRenderer.drawString("Height", 94, 64, 4210752);
        this.fontRenderer.drawString("Inventory", 8, this.ySize - 96 + 2, 4210752);

        ItemStack preview = this.getPreviewStack(prop);
        if (preview != null) {
            this.drawItem(preview, EXISTING_SLOT_X, EXISTING_SLOT_Y);
            if (!this.noBallast && this.container.getBallastStack().isEmpty()) {
                this.drawGhostItem(preview, BALLAST_SLOT_X, BALLAST_SLOT_Y);
            }
        }
    }

    private void drawSlotFrame(int x, int y) {
        drawRect(x, y, x + 18, y + 18, 0xFF373737);
        drawRect(x + 1, y + 1, x + 18, y + 18, 0xFFFFFFFF);
        drawRect(x + 1, y + 1, x + 17, y + 17, 0xFF8B8B8B);
    }

    private ItemStack getPreviewStack(ResourceStateRail current) {
        if (current.block == Blocks.AIR) {
            return null;
        }

        return current.block.asItem() == Items.AIR ? null : ItemUtil.create(current.block, 1, current.meta);
    }

    private void drawItem(ItemStack stack, int x, int y) {
        RenderItem renderer = RenderItem.get();
        float zLevel = renderer.zLevel;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_LIGHTING_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            GL11.glEnable(GL12.GL_RESCALE_NORMAL);
            RenderHelper.enableGUIStandardItemLighting();
            renderer.renderItemIntoGUI(stack, x, y);
        } finally {
            renderer.zLevel = zLevel;
            RenderHelper.disableStandardItemLighting();
            GL11.glPopMatrix();
            GL11.glPopAttrib();
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private void drawGhostItem(ItemStack stack, int x, int y) {
        this.drawItem(stack, x, y);
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT | GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        drawRect(x, y, x + 16, y + 16, 0xCCB8B8B8);
        GL11.glPopAttrib();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }
}
