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

package jp.ngt.rtm.electric;

import com.anatawa12.fixRtm.rtm.block.BlockOrnamentMain;
import jp.ngt.ngtlib.block.BlockArgHolder;
import jp.ngt.ngtlib.block.BlockContainerCustomWithMeta;
import jp.ngt.ngtlib.block.BlockUtil;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.item.ItemInstalledObject;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

public abstract class BlockElectricalWiring extends BlockContainerCustomWithMeta implements IBlockConnective {
    protected BlockElectricalWiring(LegacyBlockProps props) {
        super(props);
    }

    @Override
    public boolean onBlockActivated(BlockArgHolder holder, float hitX, float hitY, float hitZ) {
        if (holder.getPlayer().getMainHandItem().getItem() == RTMItem.crowbar) {
            if (holder.getWorld().isClientSide) {
                net.minecraft.world.level.block.entity.BlockEntity te = holder.getWorld().getBlockEntity(holder.getBlockPos());
                if (te instanceof jp.ngt.ngtlib.block.TileEntityPlaceable) {
                    jp.apple.appleextended.gui.AppleGuiHelper.openOffsetGui(te);
                }
            }
            return true;
        }

        if (holder.getWorld().isClientSide) {
            return true;
        } else {
            TileEntityElectricalWiring tile = (TileEntityElectricalWiring) holder.getWorld().getBlockEntity(holder.getBlockPos());
            tile.onRightClick(holder.getPlayer());
            return true;
        }
    }

    @Override
    public ItemStack getPickBlock(BlockState state, @Nullable HitResult target, Level world, BlockPos pos, @Nullable Player player) {
        return BlockOrnamentMain.getPickBlock(world, pos, istlObjType(BlockUtil.getMetadata(world, pos)));
    }

    protected abstract ItemInstalledObject.IstlObjType istlObjType(int damage);

    /** 1.12 breakBlock */
    @Override
    public void onRemove(BlockState state, Level world, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock())) {
            BlockEntity tile = world.getBlockEntity(pos);
            if (tile instanceof TileEntityElectricalWiring) {
                ((TileEntityElectricalWiring) tile).onBlockBreaked();
            }
        }
        super.onRemove(state, world, pos, newState, isMoving);
    }
}
