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

import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.ngtlib.item.ItemArgHolderBase.ItemArgHolder;
import jp.ngt.ngtlib.item.ItemCustom;
import jp.ngt.rtm.RTMBlock;
import jp.ngt.rtm.RTMItem;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1.12 setMaxDamage(ToolMaterial.IRON.getMaxUses()) = 250. Use on a full-height (meta 0) steel slab: drops one steel
 * ingot, removes the slab, 1 damage. Cutting fluids is handled in EntityFluid.
 * 1.12 isFull3D (handheld render) is not reproduced; the item model is item/generated.
 */
public class ItemHacksaw extends ItemCustom {
    public ItemHacksaw() {
        super(new Item.Properties().durability(250));
    }

    @Override
    protected InteractionResultHolder<ItemStack> onItemUse(ItemArgHolder holder, float hitX, float hitY, float hitZ) {
        ItemStack itemStack = holder.getItemStack();
        Level world = holder.getWorld();
        Player player = holder.getPlayer();
        BlockPos pos = holder.getBlockPos();

        if (player == null || !player.mayUseItemAt(pos, holder.getFacing(), itemStack)) {
            return holder.fail();
        } else {
            BlockState state = world.getBlockState(pos);
            if (state.getBlock() == RTMBlock.steelSlab && BlockUtil.getMetadata(state) == 0) {
                if (world.isClientSide) {
                    return holder.success();
                } else {
                    player.spawnAtLocation(new ItemStack(RTMItem.steel_ingot, 1), 0.5F);
                    world.removeBlock(pos, false);
                    itemStack.hurtAndBreak(1, player, p -> p.broadcastBreakEvent(holder.getHand()));
                    return holder.success();
                }
            } else {
                return holder.fail();
            }
        }
    }

    /** 1.12 canDestroyBlockInCreative: false (1.20 canAttackBlock is also asked in survival, so only creative is blocked) */
    @Override
    public boolean canAttackBlock(BlockState state, Level world, BlockPos pos, Player player) {
        return !player.isCreative();
    }

    /** 1.12 canHarvestBlock */
    @Override
    public boolean isCorrectToolForDrops(BlockState block) {
        return block.getBlock() == RTMBlock.steelSlab;
    }
}
