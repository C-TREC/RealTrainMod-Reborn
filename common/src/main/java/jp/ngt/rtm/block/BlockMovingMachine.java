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

package jp.ngt.rtm.block;

import jp.ngt.ngtlib.block.BlockArgHolder;
import jp.ngt.ngtlib.block.BlockContainerCustomWithMeta;
import jp.ngt.ngtlib.block.BlockUtil;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyMaterial;
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.rtm.RTMBlock;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.block.tileentity.TileEntityMovingMachine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Meta: 0 moving machine, 1 vehicle generator. */
public class BlockMovingMachine extends BlockContainerCustomWithMeta {
    public BlockMovingMachine() {
        super(LegacyBlockProps.of(LegacyMaterial.IRON).opaqueCube());
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity createNewTileEntity(BlockPos pos, BlockState state) {
        return new TileEntityMovingMachine(pos, state);
    }

    @Override
    public boolean onBlockActivated(BlockArgHolder holder, float hitX, float hitY, float hitZ) {
        Level world = holder.getWorld();
        BlockPos pos = holder.getBlockPos();
        Player player = holder.getPlayer();
        BlockEntity tile0 = BlockUtil.getTileEntity(world, pos);
        int meta = BlockUtil.getMetadata(world, pos);
        TileEntityMovingMachine tile = (TileEntityMovingMachine) tile0;
        if (NGTUtil.isEquippedItem(player, RTMItem.crowbar)) {
            if (!world.isClientSide) {
                if (meta == 0) {
                    if (!tile.hasPair()) {
                        tile.searchMM(pos.getX(), pos.getY(), pos.getZ());
                    }
                } else if (meta == 1) {
                    tile.generateVehicle(player);
                }
            }
        } else {
            if (world.isClientSide) {
                TileEntityMovingMachine core = tile.getCore();
                tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.openGui(player, jp.ngt.rtm.RTMCore.MODID, jp.ngt.rtm.RTMCore.guiIdMovingMachine, world, core.getPos().getX(), core.getPos().getY(), core.getPos().getZ());
            }
        }
        return true;
    }

    @Override
    protected void neighborChanged(BlockArgHolder holder) {
        Level world = holder.getWorld();
        BlockPos pos = holder.getBlockPos();
        if (!world.isClientSide) {
            BlockEntity tile = BlockUtil.getTileEntity(world, pos);
            int meta = BlockUtil.getMetadata(world, pos);
            if (meta == 0) {
                ((TileEntityMovingMachine) tile).onBlockChanged();
            }
        }
    }

    @Override
    public boolean removedByPlayer(BlockArgHolder holder, boolean willHarvest) {
        Level world = holder.getWorld();
        BlockPos pos = holder.getBlockPos();
        if (!world.isClientSide) {
            BlockEntity tile = BlockUtil.getTileEntity(world, pos);
            int meta = BlockUtil.getMetadata(world, pos);
            if (meta == 0) {
                ((TileEntityMovingMachine) tile).reset(true);
            }
        }
        return super.removedByPlayer(holder, willHarvest);
    }

    @Override
    public void getSubBlocks(CreativeModeTab tabs, NonNullList<ItemStack> list) {
        list.add(ItemUtil.create(this, 1, 0));
        list.add(ItemUtil.create(this, 1, 1));
    }

    @Override
    protected ItemStack getItem(int damage) {
        return ItemUtil.create(RTMBlock.movingMachine, 1, damage);
    }
}
