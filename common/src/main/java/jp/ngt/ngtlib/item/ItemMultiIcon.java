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

import net.minecraft.core.NonNullList;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

public class ItemMultiIcon extends ItemCustom {
    private SerializableItemType[] types;

    public ItemMultiIcon(SerializableItemType[] par1) {
        super();
        // 1.12 setHasSubtypes(true): subtypes are the item damage (ItemUtil.getMetadata)
        this.types = par1;
    }

    @Override
    public String getUnlocalizedName(ItemStack par1) {
        return super.getUnlocalizedName() + "." + ItemUtil.getMetadata(par1);
    }

    @Override
    public void getSubItems(CreativeModeTab tab, NonNullList<ItemStack> list) {
        if (!this.isInCreativeTab(tab)) {
            return;
        }
        for (SerializableItemType type : types) {
            list.add(ItemUtil.create(this, 1, type.getId()));
        }
    }
}
