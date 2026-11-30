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

import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.rtm.RTMItem;
import tw.com.c_trec.rtmr.compat.gui.LegacyContainer;
import jp.ngt.rtm.item.ItemRail;
import jp.ngt.rtm.modelpack.state.ResourceStateRail;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * KaizPatchX behavior (user decision 2026-11-11): K {@code ContainerRailItemSettings}, the container of the rail item
 * settings screen (sneak + right click with a rail item in creative). The ballast slot only shows a copy of the clicked
 * block item (the stack stays in the inventory); the rail item's hotbar slot is locked. The applied values are written
 * to the rail item's ResourceStateRail (the 1.12 item format: "State" compound) instead of K's 1.7.10 "Property".
 */
public class ContainerRailItemSettings extends LegacyContainer {
    private static final int BALLAST_SLOT_INDEX = 0;

    private final SimpleContainer ballastInventory = new SimpleContainer(1);
    private final Player player;
    private final int lockedHotbarSlot;
    private int lockedContainerSlot = -1;

    public ContainerRailItemSettings(Inventory inventory) {
        this.player = inventory.player;
        this.lockedHotbarSlot = inventory.selected;

        this.addSlotToContainer(new SlotBallast(this.ballastInventory, 0, 104, 35));

        for (int row = 0; row < 3; ++row) {
            for (int col = 0; col < 9; ++col) {
                this.addPlayerSlot(inventory, col + row * 9 + 9, 8 + col * 18, 120 + row * 18);
            }
        }

        for (int col = 0; col < 9; ++col) {
            this.addPlayerSlot(inventory, col, 8 + col * 18, 178);
        }
    }

    private void addPlayerSlot(Inventory inventory, int slotIndex, int x, int y) {
        Slot slot = new Slot(inventory, slotIndex, x, y);
        this.addSlotToContainer(slot);
        if (slotIndex == this.lockedHotbarSlot) {
            this.lockedContainerSlot = this.inventorySlots.size() - 1;
        }
    }

    @Override
    public boolean canInteractWith(Player player) {
        ItemStack stack = player.getInventory().getItem(this.lockedHotbarSlot);
        return !stack.isEmpty() && stack.getItem() == RTMItem.itemLargeRail;
    }

    @Override
    public ItemStack slotClick(int slotId, int dragType, ClickType clickType, Player player) {
        if (slotId == this.lockedContainerSlot || (clickType == ClickType.SWAP && dragType == this.lockedHotbarSlot)) {
            return ItemStack.EMPTY;
        }

        if (slotId == BALLAST_SLOT_INDEX) {
            ItemStack cursor = this.getCarried();
            if (this.isValidBallast(cursor)) {
                this.setBallastDisplay(cursor);
            }
            return cursor;
        }

        return super.slotClick(slotId, dragType, clickType, player);
    }

    @Override
    public boolean canDragIntoSlot(Slot slot) {
        return slot != null && slot.index != this.lockedContainerSlot && super.canDragIntoSlot(slot);
    }

    /**
     * K returns a copy of the clicked stack for a valid ballast, which made 1.7.10 retry the shift click without end
     * (Container#retrySlotClick recursion); here the ballast is shown once and nothing is returned, as for
     * LegacyContainer's default.
     */
    @Override
    public ItemStack transferStackInSlot(Player player, int slotIndex) {
        Slot slot = this.inventorySlots.get(slotIndex);
        if (slot == null || !slot.hasItem() || slotIndex == this.lockedContainerSlot) {
            return ItemStack.EMPTY;
        }

        ItemStack stack = slot.getItem();
        if (slotIndex != BALLAST_SLOT_INDEX && this.isValidBallast(stack)) {
            this.setBallastDisplay(stack);
        }
        return ItemStack.EMPTY;
    }

    public void clearBallastStack() {
        this.ballastInventory.setItem(0, ItemStack.EMPTY);
        this.detectAndSendChanges();
    }

    public ItemStack getRailItem() {
        return this.player.getInventory().getItem(this.lockedHotbarSlot);
    }

    public ItemStack getBallastStack() {
        return this.ballastInventory.getItem(0);
    }

    public void clearBallastStackClient() {
        this.clearBallastStack();
    }

    private void setBallastDisplay(ItemStack stack) {
        ItemStack display = stack.copy();
        display.setCount(1);
        this.ballastInventory.setItem(0, display);
        this.detectAndSendChanges();
    }

    /** K getCurrentProperty: the rail item's state, or the default rail */
    public ResourceStateRail getCurrentProperty() {
        ItemStack rail = this.getRailItem();
        ResourceStateRail prop = (rail.isEmpty() || !(rail.getItem() instanceof ItemRail) || !rail.hasTag()) ? null
                : ((ItemRail) RTMItem.itemLargeRail).getModelState(rail);
        return prop == null ? ItemRail.getDefaultProperty() : prop;
    }

    /**
     * K createAppliedProperty: the current model with the ballast block (air for "No Ballast", unchanged without a
     * ballast) and the height. K builds a new RailProperty with the 4-argument constructor, so AutoSplit is reset (K:
     * true; port, user decision 2026-11-28: back to no choice, i.e. the Rail/disableAutoSplitByDefault setting, true by
     * default).
     */
    public ResourceStateRail createAppliedProperty(float height, boolean noBallast) {
        ResourceStateRail current = this.getCurrentProperty();
        ResourceStateRail applied = new ResourceStateRail(current.type, null);
        CompoundTag nbt = current.writeToNBT();
        applied.readFromNBT(nbt);

        if (noBallast) {
            applied.setBlock(Blocks.AIR, 0);
        } else {
            ItemStack ballast = this.getBallastStack();
            if (!ballast.isEmpty() && this.isValidBallast(ballast)) {
                applied.setBlock(Block.byItem(ballast.getItem()), ItemUtil.getMetadata(ballast));
            }
        }

        applied.setHeight(height);
        applied.resetAutoSplit();
        return applied;
    }

    private boolean isValidBallast(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }

        Block block = Block.byItem(stack.getItem());
        return block != null && block != Blocks.AIR;
    }

    private class SlotBallast extends Slot {
        public SlotBallast(Container inventory, int index, int x, int y) {
            super(inventory, index, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return ContainerRailItemSettings.this.isValidBallast(stack);
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }
    }
}
