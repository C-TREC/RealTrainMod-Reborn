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

import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.CompoundTag;

public class MenuEntry {
    public final ItemStack item;
    public final int price;
    public final int maxCount;

    public MenuEntry(ItemStack par1, int par2) {
        this.item = par1;
        this.price = par2;
        this.maxCount = 64 / par1.getCount();
    }

    @Override
    public int hashCode() {
        return this.item.getItem().hashCode();
    }

    @Override
    public boolean equals(Object object) {
        if (object instanceof ItemStack) {
            return ItemStack.matches(this.item, (ItemStack) object);
        }
        return false;
    }

    public CompoundTag writeToNBT() {
        CompoundTag nbt = new CompoundTag();
        CompoundTag itemNBT = new CompoundTag();
        this.item.save(itemNBT);
        nbt.put("item", itemNBT);
        nbt.putInt("price", this.price);
        return nbt;
    }

    public static MenuEntry readFromNBT(CompoundTag nbt) {
        CompoundTag itemNBT = nbt.getCompound("item");
        ItemStack item = ItemStack.of(itemNBT);
        if (!item.isEmpty()) {
            int price = nbt.getInt("price");
            return new MenuEntry(item, price);
        }
        return null;
    }
}
