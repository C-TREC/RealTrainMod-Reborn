/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.ngtlib.item;

import tw.com.c_trec.rtmr.ngtlib.item.IItemBlockMeta;

import jp.ngt.ngtlib.util.NGTRegHandler;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/**
 * ブロックをダメージ別名付けする
 */
public class ItemBlockCustom extends BlockItem implements IItemBlockMeta {
    public ItemBlockCustom(Block block) {
        super(block, new Item.Properties());
        // 1.12 setHasSubtypes(true): the item damage is the placed metadata (ItemUtil.getPlacementMetadata)
    }

    @Override
    public int getMetadata(int damage) {
        return damage;
    }

    /** 1.12 getUnlocalizedName(stack) = super.getUnlocalizedName() + "." + damage */
    public String getUnlocalizedName(ItemStack par1) {
        return NGTRegHandler.getUnlocalizedName(this) + "." + ItemUtil.getMetadata(par1);
    }

    @Override
    public String getDescriptionId(ItemStack stack) {
        return this.getUnlocalizedName(stack) + ".name";
    }
}
