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

package jp.ngt.rtm.item;

import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.ngtlib.item.ItemArgHolderBase.ItemArgHolder;
import jp.ngt.ngtlib.item.ItemMultiIcon;
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.ngtlib.item.SerializableItemType;
import jp.ngt.rtm.RTMBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/**
 * Damage: RTMItem.MirrorType id (0 pane, 21..35 cube alpha).
 */
public class ItemMirror extends ItemMultiIcon {
    public ItemMirror(SerializableItemType[] par1) {
        super(par1);
    }

    @Override
    public String getUnlocalizedName(ItemStack par1) {
        int meta = ItemUtil.getMetadata(par1);
        switch (meta) {
            case 0:
                return super.getUnlocalizedName() + ".plate";
            default:
                return super.getUnlocalizedName() + ".block." + (meta - 20);
        }
    }

    @Override
    protected InteractionResultHolder<ItemStack> onItemUse(ItemArgHolder holder, float hitX, float hitY, float hitZ) {
        ItemStack itemStack = holder.getItemStack();
        Level world = holder.getWorld();
        Player player = holder.getPlayer();
        BlockPos pos = holder.getBlockPos();
        Direction side = holder.getFacing();

        if (!world.isClientSide) {
            int meta = ItemUtil.getMetadata(itemStack);
            BlockPos newPos = ItemUtil.getPlacePos(pos, side);
            int x = newPos.getX();
            int y = newPos.getY();
            int z = newPos.getZ();
            Block block = null;

            // 1.12 player.canPlayerEdit(pos, side, stack)
            if (!world.isEmptyBlock(newPos) || !player.mayUseItemAt(newPos, side, itemStack)) {
                return holder.success();
            }

            if (meta == 0) {
                BlockUtil.setBlock(world, x, y, z, RTMBlock.mirror, side.get3DDataValue(), 3);
                block = RTMBlock.mirror;
            } else {
                BlockUtil.setBlock(world, x, y, z, RTMBlock.mirrorCube, meta - 20, 3);
                block = RTMBlock.mirror;
            }

            if (block != null) {
                // 1.12 also called World#playSound(x, y, z, BLOCK_GLASS_PLACE, ..., true): the client-only overload,
                // a no-op on the server world, so 1.12 played no sound; none here either
                itemStack.shrink(1);
            }
        }

        return holder.success();
    }
}
