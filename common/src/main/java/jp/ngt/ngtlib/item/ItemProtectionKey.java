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

import jp.ngt.ngtlib.NGTCore;
import jp.ngt.ngtlib.item.ItemArgHolderBase.ItemArgHolder;
import jp.ngt.ngtlib.protection.ProtectionManager;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

public class ItemProtectionKey extends ItemCustom {
    public ItemProtectionKey() {
        super(new Item.Properties().stacksTo(1)); // 1.12 setMaxStackSize(1)
    }

    public static ItemStack getKey(String code) {
        ItemStack stack = new ItemStack(NGTCore.protection_key, 1);
        CompoundTag nbt = new CompoundTag();
        nbt.putString(ProtectionManager.KEY_ID, code);
        stack.setTag(nbt);
        return stack;
    }

    @Override
    protected void addInformation(ItemArgHolder holder, List<String> list, TooltipFlag flag) {
        CompoundTag nbt = holder.getItemStack().getTag();
        // port: 1.12 threw a NullPointerException (client crash) for a key without NBT (e.g. /give); shows "ID:" here
        list.add(ChatFormatting.GRAY + "ID:" + (nbt == null ? "" : nbt.getString(ProtectionManager.KEY_ID)));
    }
}
