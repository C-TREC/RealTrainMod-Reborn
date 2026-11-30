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

import net.minecraft.world.entity.player.Player;
import tw.com.c_trec.rtmr.compat.gui.LegacyContainer;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public class ContainerFreightCar extends LegacyContainer {
    private final Container inventory;

    public ContainerFreightCar(Player player, Container par2Inv) {
        this.inventory = par2Inv;
        par2Inv.startOpen(player);
        byte b0 = 51;

        for (int i = 0; i < par2Inv.getContainerSize(); ++i) {
            this.addSlotToContainer(new Slot(par2Inv, i, 44 + i * 18, 20));
        }

        for (int i = 0; i < 3; ++i) {
            for (int j = 0; j < 9; ++j) {
                this.addSlotToContainer(new Slot(player.getInventory(), j + i * 9 + 9, 8 + j * 18, i * 18 + b0));
            }
        }

        for (int i = 0; i < 9; ++i) {
            this.addSlotToContainer(new Slot(player.getInventory(), i, 8 + i * 18, 58 + b0));
        }
    }

    @Override
    public boolean canInteractWith(Player var1) {
        return this.inventory.stillValid(var1);
    }

    @Override
    public ItemStack transferStackInSlot(Player player, int par2) {
        ItemStack itemstack = ItemStack.EMPTY;
        Slot slot = this.inventorySlots.get(par2);
        if (slot != null && slot.hasItem()) {
            ItemStack itemstack1 = slot.getItem();
            itemstack = itemstack1.copy();

            if (par2 < this.inventory.getContainerSize()) {
                if (!this.mergeItemStack(itemstack1, this.inventory.getContainerSize(), this.inventorySlots.size(), true)) {
                    return null;
                }
            } else if (!this.mergeItemStack(itemstack1, 0, this.inventory.getContainerSize(), false)) {
                return null;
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
        this.inventory.stopOpen(player);
    }
}