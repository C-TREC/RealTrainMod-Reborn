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

package jp.ngt.ngtlib.item;

import tw.com.c_trec.rtmr.ngtlib.item.IItemBlockMeta;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.WritableBookItem;
import net.minecraft.world.level.ItemLike;

import java.util.Arrays;

public final class ItemUtil {
    /*1.12 item metadata******************************************************/
    // 1.20 has no item metadata. RTM items keep the 1.12 damage value in the stack's "Damage" tag, which is
    // exactly what ItemStack#getDamageValue / setDamageValue read and write for any item (only damageable
    // items get a durability bar). Stacks with meta 0 carry no tag, like a fresh 1.12 stack.

    /**
     * 1.12 {@code new ItemStack(item, count, meta)}. port (item flattening, docs/ItemFlattening.md): for an item of a
     * flattened family (the RTMItem / RTMBlock field or any kind of it) the item of that meta, without Damage.
     */
    public static ItemStack create(ItemLike item, int count, int meta) {
        ItemStack kind = tw.com.c_trec.rtmr.item.flattening.ItemFlattening.create(item.asItem(), count, meta);
        if (kind != null) {
            return kind;
        }
        ItemStack stack = new ItemStack(item, count);
        if (meta != 0) {
            stack.setDamageValue(meta);
        }
        return stack;
    }

    /**
     * 1.12 {@code ItemStack#getItemDamage} / {@code getMetadata}. port (item flattening): a flattened kind reports its
     * 1.12 meta (the 1.12 code that switches on the meta works unchanged)
     */
    public static int getMetadata(ItemStack stack) {
        tw.com.c_trec.rtmr.item.flattening.ItemFlattening.Kind kind = tw.com.c_trec.rtmr.item.flattening.ItemFlattening.kind(stack.getItem());
        if (kind != null) {
            return kind.meta();
        }
        return stack.getDamageValue();
    }

    /** 1.12 {@code ItemStack#setItemDamage} */
    public static void setMetadata(ItemStack stack, int meta) {
        // port (item flattening): the meta of a kind is its item; it is never written into the tag
        tw.com.c_trec.rtmr.item.flattening.ItemFlattening.Kind kind = tw.com.c_trec.rtmr.item.flattening.ItemFlattening.kind(stack.getItem());
        if (kind != null) {
            if (kind.meta() != meta) {
                jp.ngt.ngtlib.io.NGTLog.debug("setMetadata(" + meta + ") on " + stack + " ignored (flattened item)");
            }
            return;
        }
        if (meta == 0 && stack.hasTag() && stack.getTag().size() == 1 && stack.getTag().contains("Damage")) {
            stack.setTag(null);
            return;
        }
        stack.setDamageValue(meta);
    }

    /**
     * 1.12 {@code ItemBlock#getMetadata(stack.getMetadata())}: the meta a block item places.
     * Plain ItemBlock: 0; NGT block items with subtypes ({@link IItemBlockMeta}): the item damage.
     */
    public static int getPlacementMetadata(ItemStack stack) {
        if (stack.getItem() instanceof IItemBlockMeta) {
            return ((IItemBlockMeta) stack.getItem()).getMetadata(getMetadata(stack));
        }
        return 0;
    }

    /*1.12 ItemUtil******************************************************/

    public static boolean isItemEqual(ItemStack par1, ItemStack par2) {
        if (par1.getItem() == par2.getItem()) {
            int damage1 = getMetadata(par1);
            int damage2 = getMetadata(par2);
            if (damage1 == damage2 || damage1 == 32767 || damage2 == 32767) {
                return true;
            }
        }
        return false;
    }

    /**
     * アイテムをNBTへ書き込む（スタックサイズをIntegerで保存）
     * <p>1.12 wrote the numeric item id (short "id"); 1.20 has no stable numeric ids, so "id" is the registry
     * name string (ItemStack#save format). Numeric ids of old data are mapped by the world converter
     * (tw.com.c_trec.rtmr.compat.world.convert.LegacyNbt#modernStack, through the world's Forge id table).
     */
    public static CompoundTag writeToNBT(CompoundTag par1, ItemStack par2) {
        par1.putString("id", BuiltInRegistries.ITEM.getKey(par2.getItem()).toString());
        par1.putInt("Count", par2.getCount());
        // the stack's Damage (a flattened kind has none; its meta is its id)
        par1.putShort("Damage", (short) par2.getDamageValue());
        if (par2.getTag() != null) {
            par1.put("tag", par2.getTag());
        }
        return par1;
    }

    /**
     * アイテムをNBTから読み出す（スタックサイズをIntegerで保存）
     */
    public static ItemStack readFromNBT(CompoundTag par1) {
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.tryParse(par1.getString("id")));
        int size = par1.getInt("Count");
        int damage = par1.getShort("Damage");
        if (damage < 0) {
            damage = 0;
        }
        ItemStack itemstack = new ItemStack(item, size);
        if (par1.contains("tag", 10)) {
            CompoundTag nbt = par1.getCompound("tag");
            itemstack.setTag(nbt);
        }
        if (damage != 0 && tw.com.c_trec.rtmr.item.flattening.ItemFlattening.kind(item) == null) {
            itemstack.setDamageValue(damage);
        }
        // port (item flattening): RTM's own stack format does not go through ItemStack.of; old id + Damage -> new item
        return item == Items.AIR ? ItemStack.EMPTY : tw.com.c_trec.rtmr.item.flattening.ItemFlattening.convertStack(itemstack);
    }

    /**
     * @param stack ItemWritableBook
     * @return ItemWritableBookに書かれている内容
     */
    public static String[] bookToStrings(ItemStack stack) {
        if (stack.getItem() instanceof WritableBookItem) {
            if (stack.hasTag()) {
                CompoundTag nbt = stack.getTag();
                ListTag bookPages = nbt.getList("pages", 8);
                if (bookPages != null) {
                    String s1 = bookPages.getString(0);
                    return s1.split("\n");
                }
            }
        }
        return new String[0];
    }

    public static BlockPos getPlacePos(BlockPos pos, Direction side) {
        return pos.relative(side);
    }

    public static ItemStack[] getEmptyArray(int cap) {
        ItemStack[] array = new ItemStack[cap];
        Arrays.fill(array, ItemStack.EMPTY);
        return array;
    }
}
