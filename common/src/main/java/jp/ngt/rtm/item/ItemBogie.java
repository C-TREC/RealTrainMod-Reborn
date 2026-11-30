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

package jp.ngt.rtm.item;

import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.ngtlib.util.NGTRegHandler;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** 1.12: plain Item with subtypes, max stack 16 (placing code was commented out in 1.12). */
public class ItemBogie extends Item {
    public ItemBogie() {
        super(new Item.Properties().stacksTo(16));
    }

    /** 1.12 getUnlocalizedName(stack) = "item.rtm:bogie." + damage */
    @Override
    public String getDescriptionId(ItemStack itemStack) {
        return NGTRegHandler.getUnlocalizedName(this) + "." + ItemUtil.getMetadata(itemStack) + ".name";
    }
}
