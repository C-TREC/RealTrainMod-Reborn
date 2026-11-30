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

package jp.ngt.mcte.gui;

import jp.ngt.mcte.item.PainterSetting;
import jp.ngt.ngtlib.gui.GuiScreenCustom;
import jp.ngt.ngtlib.gui.GuiSelect;
import jp.ngt.ngtlib.gui.GuiSelect.ISelector;
import jp.ngt.ngtlib.gui.GuiSelect.SlotElementItem;
import jp.ngt.ngtlib.network.PacketNBT;
import net.minecraft.world.level.block.Block;
import tw.com.c_trec.rtmr.compat.gui.GuiButton;
import tw.com.c_trec.rtmr.compat.gui.GuiTextField;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.NonNullList;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.util.Iterator;

@Environment(EnvType.CLIENT)
public class GuiPainter extends GuiScreenCustom {
    private final Player player;
    private final ItemStack painterItem;
    private PainterSetting setting;

    private GuiButtonItem buttonFillBlock;
    private GuiButtonItem buttonRewriteBlock;
    private GuiButton buttonFill;
    private GuiButton buttonRewrite;
    private GuiButton buttonDrawMode;
    private GuiTextField fieldSize;

    public GuiPainter(Player par1) {
        this.player = par1;
        this.painterItem = par1.getInventory().getSelected();
        this.setting = PainterSetting.getPainterSettingFromItem(this.painterItem);
    }

    @Override
    public void initGui() {
        super.initGui();

        this.buttonList.clear();
        this.buttonList.add(new GuiButton(0, this.width / 2 - 155, this.height - 28, 150, 20, I18n.get("gui.done", new Object[0])));
        this.buttonList.add(new GuiButton(1, this.width / 2 + 5, this.height - 28, 150, 20, I18n.get("gui.cancel", new Object[0])));

        if (this.buttonFillBlock == null)//ブロック選択画面での内容の保持のため
        {
            this.buttonFillBlock = new GuiButtonItem(10, 30, 10, 60, "fill", this.setting.fillBlock);
        }
        this.buttonList.add(this.buttonFillBlock);

        if (this.buttonRewriteBlock == null) {
            this.buttonRewriteBlock = new GuiButtonItem(11, 30, 30, 60, "rewrite", this.setting.rewriteBlock);
        }
        this.buttonList.add(this.buttonRewriteBlock);

        this.buttonFill = new GuiButton(20, 30, 50, 60, 20, "Fill:" + this.setting.fill);
        this.buttonList.add(this.buttonFill);
        this.buttonRewrite = new GuiButton(21, 30, 70, 60, 20, "Rewrite:" + this.setting.rewrite);
        this.buttonList.add(this.buttonRewrite);
        this.buttonDrawMode = new GuiButton(22, 30, 90, 60, 20, "DrawMode:" + this.setting.drawMode);
        this.buttonList.add(this.buttonDrawMode);

        this.textFields.clear();
        this.fieldSize = this.setTextField(30, 110, 60, 20, String.valueOf(this.setting.size));
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == 0) {
            this.sendPacket();
            this.mc.setScreen(null);
        } else if (button.id == 1) {
            this.mc.setScreen(null);
        } else if (button.id == 10) {
            this.selectBlock(this.buttonFillBlock);
        } else if (button.id == 11) {
            this.selectBlock(this.buttonRewriteBlock);
        } else if (button.id == 20) {
            this.setting.fill = !this.setting.fill;
            this.buttonFill.displayString = "Fill:" + this.setting.fill;
        } else if (button.id == 21) {
            this.setting.rewrite = !this.setting.rewrite;
            this.buttonRewrite.displayString = "Rewrite:" + this.setting.rewrite;
        } else if (button.id == 22) {
            this.setting.drawMode = (byte) ((this.setting.drawMode + 1) % 2);
            this.buttonDrawMode.displayString = "DrawMode:" + this.setting.drawMode;
        }
    }

    private void sendPacket() {
        this.setting.fillBlock = this.buttonFillBlock.getBlockSet();
        this.setting.rewriteBlock = this.buttonRewriteBlock.getBlockSet();

        try {
            this.setting.size = Integer.parseInt(this.fieldSize.getText());
        } catch (NumberFormatException e) {
            this.fieldSize.setText(String.valueOf(this.setting.size));
        }

        this.writeNBT();
        PacketNBT.sendToServer(this.player, this.painterItem);
    }

    private void writeNBT() {
        this.setting.writePainterSettingToItem(this.painterItem);
    }

    @Override
    public void drawScreen(int par1, int par2, float par3) {
        this.drawDefaultBackground();
        super.drawScreen(par1, par2, par3);
    }

    private void selectBlock(final GuiButtonItem button) {
        NonNullList<ItemStack> list0 = GuiButtonItem.getBlockItems();

        ISelector selector = new ISelector() {
            @Override
            public void select(Object par1) {
                button.setItem((ItemStack) par1);
            }

        };

        SlotElementItem[] slots = new SlotElementItem[list0.size()];
        for (int i = 0; i < slots.length; ++i) {
            ItemStack stack = list0.get(i);
            String s = stack.getHoverName().getString();
            slots[i] = new SlotElementItem<ItemStack>(selector, stack, s, stack);
        }

        this.mc.setScreen(new GuiSelect(this, slots));
    }
}