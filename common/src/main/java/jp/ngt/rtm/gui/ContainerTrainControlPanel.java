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

import tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import tw.com.c_trec.rtmr.mixin.AbstractContainerMenuAccessor;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.12 extends ContainerPlayer (= 1.20 InventoryMenu). port: InventoryMenu has the fixed window id 0; the window id of
 * the openGui call is set after construction, as Forge did. The tab switch replaces the slot list in place (1.12
 * assigned a new inventorySlots list; the 1.20 slot list is final).
 */
public class ContainerTrainControlPanel extends InventoryMenu {
    public final EntityVehicleBase vehicle;
    public final Player player;
    private List<Slot> slotsList;

    public ContainerTrainControlPanel(EntityVehicleBase par1, Player par2) {
        super(par2.getInventory(), !par2.level().isClientSide, par2);
        ((AbstractContainerMenuAccessor) this).rtm$setContainerId(LegacyGuiHandler.currentWindowId());
        this.vehicle = par1;
        this.player = par2;
        this.slotsList = new ArrayList<>(this.slots);
    }

    /** 1.12 canInteractWith */
    @Override
    public boolean stillValid(Player player) {
        return player.equals(this.player);
    }

    public boolean canInteractWith(Player player) {
        return this.stillValid(player);
    }

    /** 1.12 ContainerPlayer#onContainerClosed -> Container#onContainerClosed: the cursor item is dropped (1.20 keeps it) */
    @Override
    public void removed(Player player) {
        net.minecraft.world.item.ItemStack carried = this.getCarried();
        if (!carried.isEmpty()) {
            if (!player.level().isClientSide) {
                player.drop(carried, false);
            }
            this.setCarried(net.minecraft.world.item.ItemStack.EMPTY);
        }
        super.removed(player);
    }

    /** the full 1.12 ContainerPlayer slot list (the GUI keeps it while a tab shows only the hotbar) */
    public List<Slot> getAllSlots() {
        return this.slotsList;
    }

    public void setCurrentTab(int tabIndex)//Gui->PacketNotice
    {
        if (tabIndex == TabTrainControlPanel.TAB_Inventory.getTabIndex()) {
            this.slots.clear();
            this.slots.addAll(this.slotsList);
        } else {
            List<Slot> list = new ArrayList<>();
            for (int i = 0; i < 9; ++i) {
                Slot slot = new Slot(this.player.getInventory(), i, 8 + i * 18, 142);
                slot.index = list.size();
                list.add(slot);
            }
            this.slots.clear();
            this.slots.addAll(list);
        }
    }

    /** see LegacyContainer#setItem: 1.12 threw IndexOutOfBoundsException for a slot the swapped list does not have */
    @Override
    public void setItem(int slotId, int stateId, net.minecraft.world.item.ItemStack stack) {
        if (slotId >= 0 && slotId < this.slots.size()) {
            super.setItem(slotId, stateId, stack);
        }
    }

    @Override
    public void initializeContents(int stateId, List<net.minecraft.world.item.ItemStack> items, net.minecraft.world.item.ItemStack carried) {
        if (items.size() > this.slots.size()) {
            items = items.subList(0, this.slots.size());
        }
        super.initializeContents(stateId, items, carried);
    }
}
