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

import com.anatawa12.fixRtm.rtm.block.BlockOrnamentMain;
import jp.ngt.ngtlib.block.BlockArgHolder;
import jp.ngt.ngtlib.block.BlockContainerCustomWithMeta;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyMaterial;
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.block.tileentity.TileEntitySignBoard;
import jp.ngt.rtm.item.ItemInstalledObject;
import jp.ngt.rtm.item.ItemInstalledObject.IstlObjType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Meta: attached side 0..5 (ItemInstalledObject places sideIndex).
 * 1.12 getLightValue read SignboardConfig.lightValue (fixed / random / powered) from the tile entity: here the state
 * property {@link tw.com.c_trec.rtmr.ngtlib.block.LegacyLight#LIGHT}, kept in sync by TileEntitySignBoard.
 */
public class BlockSignBoard extends BlockContainerCustomWithMeta {
    public BlockSignBoard() {
        super(LegacyBlockProps.of(LegacyMaterial.CIRCUITS).lightOpacity(0));
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(tw.com.c_trec.rtmr.ngtlib.block.LegacyLight.LIGHT);
    }

    @Override
    public BlockEntity createNewTileEntity(BlockPos pos, BlockState state) {
        return new TileEntitySignBoard(pos, state);
    }

    @Override
    protected ItemStack getItem(int damage) {
        return ItemUtil.create(RTMItem.installedObject, 1, IstlObjType.SIGNBOARD.id);
    }

    @Override
    public boolean removedByPlayer(BlockArgHolder holder, boolean willHarvest) {
        if (holder.getWorld().isClientSide) {
            return super.removedByPlayer(holder, willHarvest);
        } else {
            if (jp.ngt.ngtlib.util.PermissionManager.INSTANCE.hasPermission(holder.getPlayer(), jp.ngt.rtm.RTMCore.EDIT_ORNAMENT)) {
                return super.removedByPlayer(holder, willHarvest);
            }
            return false;
        }
    }

    @Override
    public boolean onBlockActivated(BlockArgHolder holder, float hitX, float hitY, float hitZ) {
        if (holder.getWorld().isClientSide) {
            int x = holder.getBlockPos().getX();
            int y = holder.getBlockPos().getY();
            int z = holder.getBlockPos().getZ();
            if (holder.getPlayer().getInventory().getSelected().getItem() == jp.ngt.rtm.RTMItem.crowbar) {
                com.anatawa12.fixRtm.UtilsKt.openGui(holder.getPlayer(), com.anatawa12.fixRtm.gui.GuiId.ChangeOffset, holder.getWorld(), x, y, z);
                return true;
            }
            tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.openGui(holder.getPlayer(), jp.ngt.rtm.RTMCore.MODID, jp.ngt.rtm.RTMCore.guiIdSignboard, holder.getWorld(), x, y, z);
        }
        return true;
    }

    @Override
    public ItemStack getPickBlock(BlockState state, @Nullable HitResult target, Level world, BlockPos pos, @Nullable Player player) {
        return BlockOrnamentMain.getPickBlock(world, pos, ItemInstalledObject.IstlObjType.SIGNBOARD);
    }
}
