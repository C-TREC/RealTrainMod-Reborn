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

import jp.ngt.rtm.RTMCore;
import tw.com.c_trec.rtmr.compat.gui.LegacyContainer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Container (cargo) inventory: 42 slots of up to 1024 items. The 1.12 slotClick / mergeItemStack of this class are
 * reproduced (the vanilla ones cap the stacks at the item's max stack size). 1.12 item comparisons: item damage is the
 * 1.20 "Damage" tag (ItemUtil), compared separately as in 1.12 (see {@link #areItemStackTagsEqual}).
 * <p>
 * 1.12 bugs kept: a shift click that moved part of a stack then "swaps" the slot with hotbar slot 0 / 1
 * (slotClick(SWAP) with the mouse button); the second loop of mergeItemStack tests {@code == null}, so a shift click
 * never fills an empty slot; the drag merge check uses slot numbers up to 53 as container slots.
 * 1.12 crash kept as a logged error: a number key swap of an empty container slot with a hotbar item
 * (NonNullList#set(null) threw a NullPointerException, nothing moved).
 */
public class ContainerItemContainer extends LegacyContainer {
    private final Container inventory;
    private int numRows;
    private int field_94535_f = -1;
    private int dragEvent;
    private final Set<Slot> slots = new HashSet<>();
    private final int maxContainerSlotNumber;

    public ContainerItemContainer(Player player, Container invMain) {
        this.inventory = invMain;
        invMain.startOpen(player);
        this.numRows = this.inventory.getContainerSize() / 9;
        int i = (this.numRows - 4) * 18;

        for (int j = 0; j < this.numRows; ++j) {
            for (int k = 0; k < 9; ++k) {
                this.addSlotToContainer(new Slot(invMain, k + j * 9, 8 + k * 18, 18 + j * 18));
            }
        }

        for (int j = 0; j < 3; ++j) {
            for (int k = 0; k < 9; ++k) {
                this.addSlotToContainer(new Slot(player.getInventory(), k + j * 9 + 9, 8 + k * 18, 103 + j * 18 + i));
            }
        }

        for (int j = 0; j < 9; ++j) {
            this.addSlotToContainer(new Slot(player.getInventory(), j, 8 + j * 18, 161 + i));
        }

        this.maxContainerSlotNumber = this.inventory.getContainerSize() - 1;
    }

    @Override
    public boolean canInteractWith(Player var1) {
        return this.inventory.stillValid(var1);
    }

    @Override
    public ItemStack transferStackInSlot(Player player, int par2) {
        ItemStack itemstack = ItemStack.EMPTY;
        Slot slot = this.inventorySlots.get(par2);
        if (slot != null) {
            if (slot.hasItem()) {
                ItemStack itemstack1 = slot.getItem();
                itemstack = itemstack1.copy();
                if (par2 < this.inventory.getContainerSize()) {
                    if (!this.mergeItemStack(itemstack1, this.inventory.getContainerSize(), this.inventorySlots.size(), true)) {
                        return ItemStack.EMPTY;
                    }
                } else if (!this.mergeItemStack(itemstack1, 0, this.inventory.getContainerSize(), false)) {
                    return ItemStack.EMPTY;
                }

                if (itemstack1.getCount() == 0) {
                    slot.set(ItemStack.EMPTY);
                } else {
                    slot.setChanged();
                }
            } else {
                ;
            }
        }
        return itemstack;
    }

    @Override
    public void onContainerClosed(Player player) {
        super.onContainerClosed(player);
        this.inventory.stopOpen(player);
    }

    private void resetDrag() {
        this.dragEvent = 0;
        this.slots.clear();
    }

    @Override
    public ItemStack slotClick(int slotId, int dragType, ClickType clickTypeIn, Player player) {
        ItemStack itemstack = ItemStack.EMPTY;
        Inventory invPlayer = player.getInventory();
        ItemStack itemstack3;

        if (clickTypeIn == ClickType.QUICK_CRAFT) {
            int l = this.dragEvent;
            this.dragEvent = AbstractContainerMenu.getQuickcraftHeader(dragType);

            if ((l != 1 || this.dragEvent != 2) && l != this.dragEvent) {
                this.resetDrag();
            } else if (this.getCarried() == ItemStack.EMPTY) {
                this.resetDrag();
            } else if (this.dragEvent == 0) {
                this.field_94535_f = AbstractContainerMenu.getQuickcraftType(dragType);

                if (AbstractContainerMenu.isValidQuickcraftType(this.field_94535_f, player)) {
                    this.dragEvent = 1;
                    this.slots.clear();
                } else {
                    this.resetDrag();
                }
            } else if (this.dragEvent == 1) {
                Slot slot = this.inventorySlots.get(slotId);

                if (slot != null && func_94527_a(slot, this.getCarried(), true) && slot.mayPlace(this.getCarried()) && this.getCarried().getCount() > this.slots.size() && this.canDragIntoSlot(slot)) {
                    this.slots.add(slot);
                }
            } else if (this.dragEvent == 2) {
                if (!this.slots.isEmpty()) {
                    itemstack3 = this.getCarried().copy();
                    int i1 = this.getCarried().getCount();
                    for (Slot slot1 : this.slots) {
                        if (slot1 != null && func_94527_a(slot1, this.getCarried(), true) && slot1.mayPlace(this.getCarried()) && this.getCarried().getCount() >= this.slots.size() && this.canDragIntoSlot(slot1)) {
                            ItemStack itemstack1 = itemstack3.copy();
                            int j1 = slot1.hasItem() ? slot1.getItem().getCount() : 0;
                            computeStackSize(this.slots, this.field_94535_f, itemstack1, j1);

                            if (itemstack1.getCount() > itemstack1.getMaxStackSize()) {
                                itemstack1.setCount(itemstack1.getMaxStackSize());
                            }

                            if (itemstack1.getCount() > slot1.getMaxStackSize()) {
                                itemstack1.setCount(slot1.getMaxStackSize());
                            }

                            i1 -= itemstack1.getCount() - j1;
                            slot1.set(itemstack1);
                        }
                    }

                    itemstack3.setCount(i1);

                    if (itemstack3.getCount() <= 0) {
                        itemstack3 = ItemStack.EMPTY;
                    }

                    this.setCarried(itemstack3);
                }

                this.resetDrag();
            } else {
                this.resetDrag();
            }
        } else if (this.dragEvent != 0) {
            this.resetDrag();
        } else {
            Slot slot2;
            int l1;
            ItemStack itemstack5;

            if ((clickTypeIn == ClickType.PICKUP || clickTypeIn == ClickType.QUICK_MOVE) && (dragType == 0 || dragType == 1)) {
                if (slotId == -999) {
                    if (this.getCarried() != ItemStack.EMPTY && slotId == -999) {
                        if (dragType == 0) {
                            player.drop(this.getCarried(), true);
                            this.setCarried(ItemStack.EMPTY);
                        }

                        if (dragType == 1) {
                            player.drop(this.getCarried().split(1), true);

                            if (this.getCarried().getCount() == 0) {
                                this.setCarried(ItemStack.EMPTY);
                            }
                        }
                    }
                } else if (clickTypeIn == ClickType.QUICK_MOVE) {
                    if (slotId < 0) {
                        return ItemStack.EMPTY;
                    }

                    slot2 = this.inventorySlots.get(slotId);

                    if (slot2 != null && slot2.mayPickup(player)) {
                        itemstack3 = this.transferStackInSlot(player, slotId);

                        if (itemstack3 != ItemStack.EMPTY) {
                            Item item = itemstack3.getItem();
                            itemstack = itemstack3.copy();

                            if (slot2.getItem() != ItemStack.EMPTY && slot2.getItem().getItem() == item) {
                                this.slotClick(slotId, dragType, ClickType.SWAP, player);//Type合ってる？
                                //this.retrySlotClick(slotId, dragType, true, player);
                            }
                        }
                    }
                } else {
                    if (slotId < 0) {
                        return ItemStack.EMPTY;
                    }

                    slot2 = this.inventorySlots.get(slotId);

                    if (slot2 != null) {
                        itemstack3 = slot2.getItem();
                        ItemStack itemstack4 = this.getCarried();

                        if (itemstack3 != ItemStack.EMPTY) {
                            itemstack = itemstack3.copy();
                        }

                        if (itemstack3 == ItemStack.EMPTY) {
                            if (itemstack4 != ItemStack.EMPTY && slot2.mayPlace(itemstack4)) {
                                l1 = dragType == 0 ? itemstack4.getCount() : 1;

                                if (l1 > slot2.getMaxStackSize()) {
                                    l1 = slot2.getMaxStackSize();
                                }

                                if (itemstack4.getCount() >= l1) {
                                    slot2.set(itemstack4.split(l1));
                                }

                                if (itemstack4.getCount() == 0) {
                                    this.setCarried(ItemStack.EMPTY);
                                }
                            }
                        } else if (slot2.mayPickup(player)) {
                            if (itemstack4 == ItemStack.EMPTY) {
                                l1 = dragType == 0 ? itemstack3.getCount() : (itemstack3.getCount() + 1) / 2;
                                itemstack5 = slot2.remove(l1);
                                this.setCarried(itemstack5);

                                if (itemstack3.getCount() == 0) {
                                    slot2.set(ItemStack.EMPTY);
                                }

                                slot2.onTake(player, this.getCarried());
                            } else if (slot2.mayPlace(itemstack4)) {
                                //スロット内と保持してるアイテムを合体
                                if (itemstack3.getItem() == itemstack4.getItem() && itemstack3.getDamageValue() == itemstack4.getDamageValue() && areItemStackTagsEqual(itemstack3, itemstack4)) {
                                    l1 = dragType == 0 ? itemstack4.getCount() : 1;

                                    if (l1 > slot2.getMaxStackSize() - itemstack3.getCount()) {
                                        l1 = slot2.getMaxStackSize() - itemstack3.getCount();
                                    }

                                    if (slot2.index > this.maxContainerSlotNumber) {
                                        if (l1 > itemstack4.getMaxStackSize() - itemstack3.getCount()) {
                                            l1 = itemstack4.getMaxStackSize() - itemstack3.getCount();
                                        }
                                    }

                                    itemstack4.split(l1);

                                    if (itemstack4.getCount() == 0) {
                                        this.setCarried(ItemStack.EMPTY);
                                    }

                                    itemstack3.grow(l1);
                                } else if (itemstack4.getCount() <= slot2.getMaxStackSize()) {
                                    slot2.set(itemstack4);
                                    this.setCarried(itemstack3);
                                }
                            } else if (itemstack3.getItem() == itemstack4.getItem() && itemstack4.getMaxStackSize() > 1 && (!getHasSubtypes(itemstack3) || itemstack3.getDamageValue() == itemstack4.getDamageValue()) && areItemStackTagsEqual(itemstack3, itemstack4)) {
                                l1 = itemstack3.getCount();

                                if (l1 > 0 && l1 + itemstack4.getCount() <= itemstack4.getMaxStackSize()) {
                                    itemstack4.grow(l1);
                                    itemstack3 = slot2.remove(l1);

                                    if (itemstack3.getCount() == 0) {
                                        slot2.set(ItemStack.EMPTY);
                                    }

                                    slot2.onTake(player, this.getCarried());
                                }
                            }
                        }

                        slot2.setChanged();
                    }
                }
            } else if (clickTypeIn == ClickType.SWAP && dragType >= 0 && dragType < 9) {
                slot2 = this.inventorySlots.get(slotId);

                if (slot2.mayPickup(player)) {
                    itemstack3 = invPlayer.getItem(dragType);
                    boolean flag = itemstack3 == ItemStack.EMPTY || slot2.container == invPlayer && slot2.mayPlace(itemstack3);
                    l1 = -1;

                    if (!flag) {
                        l1 = invPlayer.getFreeSlot();
                        flag |= l1 > -1;
                    }

                    if (slot2.hasItem() && flag) {
                        itemstack5 = slot2.getItem();
                        invPlayer.setItem(dragType, itemstack5.copy());

                        if ((slot2.container != invPlayer || !slot2.mayPlace(itemstack3)) && itemstack3 != ItemStack.EMPTY) {
                            if (l1 > -1) {
                                invPlayer.add(itemstack3);
                                slot2.remove(itemstack5.getCount());
                                slot2.set(ItemStack.EMPTY);
                                slot2.onTake(player, itemstack5);
                            }
                        } else {
                            slot2.remove(itemstack5.getCount());
                            slot2.set(itemstack3);
                            slot2.onTake(player, itemstack5);
                        }
                    } else if (!slot2.hasItem() && itemstack3 != ItemStack.EMPTY && slot2.mayPlace(itemstack3)) {
                        // 1.12: invPlayer.setInventorySlotContents(dragType, null) -> NonNullList#set(null) threw
                        RTMCore.LOGGER.error("[gui] ContainerItemContainer: hotbar swap into an empty slot (1.12 NullPointerException), ignored");
                    }
                }
            } else if (clickTypeIn == ClickType.CLONE && player.getAbilities().instabuild && this.getCarried() == ItemStack.EMPTY && slotId >= 0) {
                slot2 = this.inventorySlots.get(slotId);

                if (slot2 != null && slot2.hasItem()) {
                    itemstack3 = slot2.getItem().copy();
                    itemstack3.setCount(itemstack3.getMaxStackSize());
                    this.setCarried(itemstack3);
                }
            } else if (clickTypeIn == ClickType.THROW && this.getCarried().isEmpty() && slotId >= 0) {
                slot2 = this.inventorySlots.get(slotId);

                if (slot2 != null && slot2.hasItem() && slot2.mayPickup(player)) {
                    itemstack3 = slot2.remove(dragType == 0 ? 1 : slot2.getItem().getCount());
                    slot2.onTake(player, itemstack3);
                    player.drop(itemstack3, true);
                }
            } else if (clickTypeIn == ClickType.PICKUP_ALL && slotId >= 0) {
                slot2 = this.inventorySlots.get(slotId);
                itemstack3 = this.getCarried();

                if (!itemstack3.isEmpty() && (slot2 == null || !slot2.hasItem() || !slot2.mayPickup(player))) {
                    int i1 = dragType == 0 ? 0 : this.inventorySlots.size() - 1;
                    l1 = dragType == 0 ? 1 : -1;

                    for (int i2 = 0; i2 < 2; ++i2) {
                        for (int j2 = i1; j2 >= 0 && j2 < this.inventorySlots.size() && itemstack3.getCount() < itemstack3.getMaxStackSize(); j2 += l1) {
                            Slot slot3 = this.inventorySlots.get(j2);

                            if (slot3.hasItem() && func_94527_a(slot3, itemstack3, true) && slot3.mayPickup(player) && this.canMergeSlot(itemstack3, slot3) && (i2 != 0 || slot3.getItem().getCount() != slot3.getItem().getMaxStackSize())) {
                                int k1 = Math.min(itemstack3.getMaxStackSize() - itemstack3.getCount(), slot3.getItem().getCount());
                                ItemStack itemstack2 = slot3.remove(k1);
                                itemstack3.grow(k1);

                                if (itemstack2.getCount() <= 0) {
                                    slot3.set(ItemStack.EMPTY);
                                }

                                slot3.onTake(player, itemstack2);
                            }
                        }
                    }
                }

                this.detectAndSendChanges();
            }
        }

        return itemstack;
    }

    /** 1.12 Container#computeStackSize: the drag split (0 even, 1 one each, 2 full stacks) + the slot's items */
    private static void computeStackSize(Set<Slot> dragSlots, int dragMode, ItemStack stack, int slotStackSize) {
        switch (dragMode) {
            case 0:
                stack.setCount(net.minecraft.util.Mth.floor((float) stack.getCount() / (float) dragSlots.size()));
                break;
            case 1:
                stack.setCount(1);
                break;
            case 2:
                stack.setCount(stack.getItem().getMaxStackSize());
                break;
        }
        stack.grow(slotStackSize);
    }

    /** 1.12 Item#getHasSubtypes: items whose damage is a subtype (1.20: not a durability) */
    private static boolean getHasSubtypes(ItemStack stack) {
        return !stack.isDamageableItem();
    }

    /** 1.12 ItemStack#isItemEqual: same item and damage */
    private static boolean isItemEqual(ItemStack a, ItemStack b) {
        return !b.isEmpty() && a.getItem() == b.getItem() && a.getDamageValue() == b.getDamageValue();
    }

    /** 1.12 ItemStack#areItemStackTagsEqual: the stack tags without the 1.20 "Damage" entry (1.12 item damage) */
    private static boolean areItemStackTagsEqual(ItemStack a, ItemStack b) {
        if (a.isEmpty() && b.isEmpty()) {
            return true;
        } else if (!a.isEmpty() && !b.isEmpty()) {
            return Objects.equals(legacyTag(a), legacyTag(b));
        }
        return false;
    }

    private static CompoundTag legacyTag(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains("Damage")) {
            return tag;
        }
        CompoundTag copy = tag.copy();
        copy.remove("Damage");
        return copy.isEmpty() ? null : copy;
    }

    public static boolean func_94527_a(Slot slot, ItemStack itemStack, boolean par2) {
        boolean flag1 = slot == null || !slot.hasItem();

        if (slot != null && slot.hasItem() && itemStack != null && isItemEqual(itemStack, slot.getItem()) && areItemStackTagsEqual(slot.getItem(), itemStack)) {
            int i = par2 ? 0 : itemStack.getCount();
            if (slot.index <= 53) {
                flag1 |= slot.getItem().getCount() + i <= slot.getMaxStackSize();
            } else {
                flag1 |= slot.getItem().getCount() + i <= itemStack.getMaxStackSize();
            }
        }

        return flag1;
    }

    @Override
    protected boolean mergeItemStack(ItemStack itemStack, int par2, int par3, boolean par4) {
        boolean flag1 = false;
        int k = par2;

        if (par4) {
            k = par3 - 1;
        }

        Slot slot;
        ItemStack itemstack1;

        if (itemStack.isStackable()) {
            while (itemStack.getCount() > 0 && (!par4 && k < par3 || par4 && k >= par2)) {
                slot = this.inventorySlots.get(k);
                itemstack1 = slot.getItem();

                if (!itemstack1.isEmpty() && itemstack1.getItem() == itemStack.getItem() && (!getHasSubtypes(itemStack) || itemStack.getDamageValue() == itemstack1.getDamageValue()) && areItemStackTagsEqual(itemStack, itemstack1)) {
                    int l = itemstack1.getCount() + itemStack.getCount();
                    //コンテナのスロットか他のスロットか
                    int maxSize = slot.index <= this.maxContainerSlotNumber ? slot.getMaxStackSize() : itemStack.getMaxStackSize();

                    if (l <= maxSize) {
                        itemStack.setCount(0);
                        itemstack1.setCount(l);
                        slot.setChanged();
                        flag1 = true;
                    } else if (itemstack1.getCount() < maxSize) {
                        itemStack.shrink(maxSize - itemstack1.getCount());
                        itemstack1.setCount(maxSize);
                        slot.setChanged();
                        flag1 = true;
                    }
                }

                if (par4) {
                    --k;
                } else {
                    ++k;
                }
            }
        }

        if (itemStack.getCount() > 0) {
            if (par4) {
                k = par3 - 1;
            } else {
                k = par2;
            }

            while (!par4 && k < par3 || par4 && k >= par2) {
                slot = this.inventorySlots.get(k);
                itemstack1 = slot.getItem();

                if (itemstack1 == null) { // 1.12 bug kept: slots are never null (ItemStack.EMPTY)
                    slot.set(itemStack.copy());
                    slot.setChanged();
                    itemStack.setCount(0);
                    flag1 = true;
                    break;
                }

                if (par4) {
                    --k;
                } else {
                    ++k;
                }
            }
        }

        return flag1;
    }
}
