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

import jp.ngt.mcte.editor.EntityEditor;
import net.minecraft.world.entity.player.Player;
import tw.com.c_trec.rtmr.compat.gui.LegacyContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public class ContainerEditor extends LegacyContainer {
    private final EntityEditor editor;

    public ContainerEditor(EntityEditor par1) {
        this.editor = par1;
        this.editor.startOpen(null);

        this.addSlotToContainer(new Slot(this.editor, 0, 72, 152));
        this.addSlotToContainer(new Slot(this.editor, 1, 72, 172));

        for (int i = 0; i < 9; ++i) {
            this.addSlotToContainer(new Slot(this.editor.getPlayer().getInventory(), i, 8 + i * 20, 142));
        }
    }

    @Override
    public boolean canInteractWith(Player player) {
        return player.distanceToSqr(this.editor) <= 64.0D;
    }

    @Override
    public ItemStack transferStackInSlot(Player player, int par2) {
        ItemStack itemstack = ItemStack.EMPTY;
        Slot slot = (Slot) this.inventorySlots.get(par2);
        if (slot != null && slot.hasItem()) {
            ItemStack itemstack1 = slot.getItem();
            itemstack = itemstack1.copy();

            if (par2 < this.editor.getContainerSize()) {
                if (!this.mergeItemStack(itemstack1, this.editor.getContainerSize(), this.inventorySlots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else if (!this.mergeItemStack(itemstack1, 0, this.editor.getContainerSize(), false)) {
                return ItemStack.EMPTY;
            }

            if (itemstack1.getCount() == 0) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
        }
        return itemstack;
    }

    @Override
    public void onContainerClosed(Player player) {
        super.onContainerClosed(player);

        if (!player.level().isClientSide) {
            for (int i = 0; i < this.editor.getContainerSize(); ++i) {
                ItemStack itemstack = this.editor.removeStackFromSlot(i);
                if (!itemstack.isEmpty()) {
                    player.drop(itemstack, false);
                }
            }
            this.editor.setCloneBox(0, 0, 0, 0);//GUI閉じる際クローンboxの設定は保持しない
        }
    }
}