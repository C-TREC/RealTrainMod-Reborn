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

import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

/**
 * 1.12 ItemColored(block, hasSubtypes = true): places the item damage as metadata; the tint comes from the
 * client item color handler (RTMItem.initClient2).
 */
public class ItemColoredBlock extends BlockItem implements IItemBlockMeta {
    public ItemColoredBlock(Block block) {
        super(block, new Item.Properties());
    }

    @Override
    public int getMetadata(int damage) {
        return damage;
    }
}
