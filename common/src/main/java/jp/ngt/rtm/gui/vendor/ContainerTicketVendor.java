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

package jp.ngt.rtm.gui.vendor;

import jp.ngt.rtm.RTMBlock;
import jp.ngt.rtm.electric.TileEntityTicketVendor;
import jp.ngt.rtm.gui.InventoryVendor;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.Inventory;
import tw.com.c_trec.rtmr.compat.gui.LegacyContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public class ContainerTicketVendor extends LegacyContainer {
    private final TileEntityTicketVendor vendor;
    private InventoryVendor invVendor = new InventoryVendor(this);

    public ContainerTicketVendor(Inventory inventory, TileEntityTicketVendor par2) {
        this.vendor = par2;

        int x0 = 66;
        int y0 = 146;
        for (int i = 0; i < 3; ++i) {
            for (int j = 0; j < 9; ++j) {
                this.addSlotToContainer(new Slot(inventory, j + i * 9 + 9, x0 + j * 18, y0 + i * 18));
            }
        }

        for (int i = 0; i < 9; ++i) {
            this.addSlotToContainer(new Slot(inventory, i, x0 + i * 18, y0 + 58));//1Slot:18
        }

        for (int i = 0; i < InventoryVendor.SLOT_SIZE; ++i) {
            if (i == 0) {
                x0 = 232;
                y0 = 146;
            } else if (i == 1) {
                x0 = 232;
                y0 = 204;
            } else if (i >= 2 && i < 11) {
                int i1 = i - 2;
                x0 = 8 + (i1 % 3) * 18;
                y0 = 146 + (i1 / 3) * 18;
            } else {
                x0 = 26;
                y0 = 204;
            }
            this.addSlotToContainer(new Slot(this.invVendor, i, x0, y0));
        }
    }

    @Override
    public boolean canInteractWith(Player player) {
        return player.level().getBlockState(this.vendor.getBlockPos()).getBlock() != RTMBlock.ticketVendor ? false
                : this.vendor.getBlockPos().distToLowCornerSqr(player.getX(), player.getY(), player.getZ()) <= 64.0D;
    }

    @Override
    public void onContainerClosed(Player player) {
        super.onContainerClosed(player);

        if (!player.level().isClientSide) {
            for (int i = 0; i < this.invVendor.getContainerSize(); ++i) {
                ItemStack itemstack = this.invVendor.removeItemNoUpdate(i);

                if (itemstack != null) {
                    player.drop(itemstack, false);
                }
            }
        }
    }
}