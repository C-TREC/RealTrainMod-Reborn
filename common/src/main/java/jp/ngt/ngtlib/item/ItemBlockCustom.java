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

import jp.ngt.ngtlib.util.NGTRegHandler;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/**
 * ブロックをダメージ別名付けする
 */
public class ItemBlockCustom extends BlockItem implements IItemBlockMeta {
    private final boolean extraKind;

    public ItemBlockCustom(Block block) {
        this(block, false);
    }

    /**
     * @param extraKind port (item flattening, docs/ItemFlattening.md): another meta of the block's 1.12 item, registered
     *                  as an item of its own that is not the block's item (no Item.BY_BLOCK entry)
     */
    public ItemBlockCustom(Block block, boolean extraKind) {
        super(block, new Item.Properties());
        // 1.12 setHasSubtypes(true): the item damage is the placed metadata (ItemUtil.getPlacementMetadata);
        // port: the meta of a flattened kind is its ItemFlattening meta (ItemUtil.getMetadata)
        this.extraKind = extraKind;
    }

    @Override
    public void registerBlocks(java.util.Map<Block, Item> map, Item item) {
        if (!this.extraKind) {
            super.registerBlocks(map, item);
        }
    }

    /** port (item flattening): a stack of the old id whose meta got past the load hook becomes its kind */
    @Override
    public void inventoryTick(ItemStack stack, net.minecraft.world.level.Level level, net.minecraft.world.entity.Entity entity, int slot, boolean selected) {
        if (!this.extraKind && !level.isClientSide && stack.getDamageValue() != 0 && entity instanceof net.minecraft.world.entity.player.Player p) {
            tw.com.c_trec.rtmr.item.flattening.ItemFlattening.convertInInventory(stack, p);
        }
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
