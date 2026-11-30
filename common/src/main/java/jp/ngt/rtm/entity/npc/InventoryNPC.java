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

package jp.ngt.rtm.entity.npc;

import jp.ngt.ngtlib.item.ItemUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.Set;

/**
 * 1.12 InventoryNPC (IInventory) on a 1.20 {@link Container}: getSizeInventory = getContainerSize, getStackInSlot =
 * getItem, decrStackSize = removeItem, removeStackFromSlot = removeItemNoUpdate, setInventorySlotContents = setItem,
 * markDirty = setChanged, isUsableByPlayer = stillValid, open/closeInventory = start/stopOpen.
 */
public final class InventoryNPC implements Container {
    private final EntityNPC npc;
    /**
     * Size=9x3
     */
    public ItemStack[] mainInventory = ItemUtil.getEmptyArray(9 * 3);
    /**
     * Size=4
     */
    public ItemStack[] armorInventory = ItemUtil.getEmptyArray(4);
    public boolean isOpening;

    public InventoryNPC(EntityNPC par1) {
        this.npc = par1;
    }

    public ListTag writeToNBT(ListTag nbtList) {
        for (int i = 0; i < this.mainInventory.length; ++i) {
            if (!this.mainInventory[i].isEmpty()) {
                CompoundTag nbt = new CompoundTag();
                nbt.putByte("Slot", (byte) i);
                this.mainInventory[i].save(nbt);
                nbtList.add(nbt);
            }
        }

        for (int i = 0; i < this.armorInventory.length; ++i) {
            if (!this.armorInventory[i].isEmpty()) {
                CompoundTag nbt = new CompoundTag();
                nbt.putByte("Slot", (byte) (i + 100));
                this.armorInventory[i].save(nbt);
                nbtList.add(nbt);
            }
        }

        return nbtList;
    }

    public void readFromNBT(ListTag nbtList) {
        for (int i = 0; i < nbtList.size(); ++i) {
            CompoundTag nbt = nbtList.getCompound(i);
            int j = nbt.getByte("Slot") & 255;
            ItemStack itemstack = ItemStack.of(nbt);

            if (!itemstack.isEmpty()) {
                if (j >= 0 && j < this.mainInventory.length) {
                    this.mainInventory[j] = itemstack;
                }

                if (j >= 100 && j < this.armorInventory.length + 100) {
                    this.armorInventory[j - 100] = itemstack;
                }
            }
        }
    }

    @Override
    public int getContainerSize() {
        return this.mainInventory.length + this.armorInventory.length;
    }

    @Override
    public ItemStack getItem(int index) {
        if (index < this.mainInventory.length) {
            return this.mainInventory[index];
        }

        index -= this.mainInventory.length;

        if (index < this.armorInventory.length) {
            return this.armorInventory[index];
        }

        return ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItem(int index, int size) {
        ItemStack[] targetInv = this.mainInventory;
        if (index >= this.mainInventory.length) {
            targetInv = this.armorInventory;
            index -= this.mainInventory.length;
            if (index >= this.armorInventory.length) {
                return ItemStack.EMPTY;
            }
        }

        if (!targetInv[index].isEmpty()) {
            ItemStack itemstack = ItemStack.EMPTY;

            if (targetInv[index].getCount() <= size) {
                itemstack = targetInv[index];
                targetInv[index] = ItemStack.EMPTY;
                return itemstack;
            } else {
                itemstack = targetInv[index].split(size);
                if (targetInv[index].getCount() == 0) {
                    targetInv[index] = ItemStack.EMPTY;
                }
                return itemstack;
            }
        } else {
            return ItemStack.EMPTY;
        }
    }

    @Override
    public ItemStack removeItemNoUpdate(int index) {
        ItemStack[] targetInv = this.mainInventory;
        if (index >= this.mainInventory.length) {
            targetInv = this.armorInventory;
            index -= this.mainInventory.length;
            if (index >= this.armorInventory.length) {
                return ItemStack.EMPTY;
            }
        }

        if (!targetInv[index].isEmpty()) {
            ItemStack itemstack = targetInv[index];
            targetInv[index] = ItemStack.EMPTY;
            return itemstack;
        } else {
            return ItemStack.EMPTY;
        }
    }

    @Override
    public void setItem(int index, ItemStack item) {
        if (item == null) {
            // 1.12: a null stack (ItemTicket.consumeTicket of a used ticket) made the next isEmpty() throw (NPE)
            jp.ngt.rtm.RTMCore.LOGGER.error("[npc] null stack put into NPC inventory slot {} (1.12 NullPointerException), set empty", index);
            item = ItemStack.EMPTY;
        }
        ItemStack[] targetInv = this.mainInventory;
        if (index >= this.mainInventory.length) {
            targetInv = this.armorInventory;
            index -= this.mainInventory.length;
            if (index >= this.armorInventory.length) {
                return;
            }
        }
        targetInv[index] = item;
    }

    public String getName() {
        return "inventoryNPC";
    }

    public boolean hasCustomName() {
        return false;
    }

    @Override
    public int getMaxStackSize() {
        return 64;
    }

    @Override
    public void setChanged() {
        this.npc.onInventoryChanged();
    }

    @Override
    public boolean stillValid(Player player) {
        return false;
    }

    @Override
    public void startOpen(Player player) {
        this.isOpening = true;
    }

    @Override
    public void stopOpen(Player player) {
        this.isOpening = false;
    }

    @Override
    public boolean canPlaceItem(int index, ItemStack item) {
        return index < this.getContainerSize();
    }

    public void dropAllItems() {
        for (int i = 0; i < this.mainInventory.length; ++i) {
            if (!this.mainInventory[i].isEmpty()) {
                this.npc.spawnAtLocation(this.mainInventory[i], 0.5F);
                this.mainInventory[i] = ItemStack.EMPTY;
            }
        }

        for (int i = 0; i < this.armorInventory.length; ++i) {
            if (!this.armorInventory[i].isEmpty()) {
                this.npc.spawnAtLocation(this.armorInventory[i], 0.5F);
                this.armorInventory[i] = ItemStack.EMPTY;
            }
        }
    }

    public int getTotalArmorValue() {
        int damageReduce = 0;
        for (int j = 0; j < this.armorInventory.length; ++j) {
            if (this.armorInventory[j].getItem() instanceof ArmorItem) {
                damageReduce += ((ArmorItem) this.armorInventory[j].getItem()).getDefense();
            }
        }
        return damageReduce;
    }

    public void damageArmor(LivingEntity entity, float damage) {
        damage /= 4.0F;
        if (damage < 1.0F) {
            damage = 1.0F;
        }

        for (int i = 0; i < this.armorInventory.length; ++i) {
            if (this.armorInventory[i].getItem() instanceof ArmorItem) {
                final int slot = i;
                this.armorInventory[i].hurtAndBreak((int) damage, entity, e -> e.broadcastBreakEvent(EquipmentSlot.byTypeAndIndex(EquipmentSlot.Type.ARMOR, slot)));
                if (this.armorInventory[i].getCount() == 0) {
                    this.armorInventory[i] = ItemStack.EMPTY;
                }
            }
        }
    }

    /**
     * 1.12 hasItem(Class): the first slot whose item class is exactly {@code clazz}
     */
    public int hasItem(Class<? extends Item> clazz) {
        for (int i = 0; i < this.getContainerSize(); ++i) {
            ItemStack stack = this.getItem(i);
            if (!stack.isEmpty() && stack.getItem().getClass() == clazz) {
                return i;
            }
        }
        return -1;
    }

    /**
     * 1.20 foods that were not exactly ItemFood in 1.12 (golden apple: ItemAppleGold, fish: ItemFishFood); the others
     * (bowl foods, seeds, chorus fruit, ...) have their own 1.20 classes as in 1.12.
     */
    private static final Set<Item> NOT_LEGACY_ITEM_FOOD = Set.of(Items.GOLDEN_APPLE, Items.COD, Items.SALMON,
            Items.TROPICAL_FISH, Items.PUFFERFISH, Items.COOKED_COD, Items.COOKED_SALMON);

    /**
     * 1.12 {@code hasItem(ItemFood.class)} (exact class ItemFood). port: 1.20 has no food item class; plain items with
     * food properties are the 1.12 ItemFood ones.
     */
    public int hasFood() {
        for (int i = 0; i < this.getContainerSize(); ++i) {
            ItemStack stack = this.getItem(i);
            if (!stack.isEmpty() && stack.getItem().getClass() == Item.class && stack.getItem().isEdible()
                    && !NOT_LEGACY_ITEM_FOOD.contains(stack.getItem())) {
                return i;
            }
        }
        return -1;
    }

    public Component getDisplayName() {
        // TODO 自動生成されたメソッド・スタブ
        return null;
    }

    public int getField(int id) {
        // TODO 自動生成されたメソッド・スタブ
        return 0;
    }

    public void setField(int id, int value) {
        // TODO 自動生成されたメソッド・スタブ
    }

    public int getFieldCount() {
        // TODO 自動生成されたメソッド・スタブ
        return 0;
    }

    @Override
    public void clearContent() {
        // TODO 自動生成されたメソッド・スタブ
    }

    @Override
    public boolean isEmpty() {
        // TODO 自動生成されたメソッド・スタブ
        return false;
    }
}
