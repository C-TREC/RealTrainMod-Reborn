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
import tw.com.c_trec.rtmr.ngtlib.block.LegacyLight;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.item.ItemInstalledObject;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

/**
 * 1.12 getLightValue read MachineConfig.brightness[isGettingPower ? 1 : 0] from the tile entity: here the state
 * property {@link LegacyLight#LIGHT}, kept in sync by TileEntityMachineBase (see LegacyLight).
 */
public abstract class BlockMachineBase extends BlockContainerCustomWithMeta {
    protected BlockMachineBase(LegacyBlockProps props) {
        super(props);
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(tw.com.c_trec.rtmr.ngtlib.block.LegacyLight.LIGHT);
    }

    @Override
    public boolean onBlockActivated(BlockArgHolder holder, float hitX, float hitY, float hitZ) {
        this.clickMachine(holder.getWorld(), holder.getBlockPos().getX(), holder.getBlockPos().getY(), holder.getBlockPos().getZ(), holder.getPlayer());
        return true;
    }

    protected boolean clickMachine(Level world, int x, int y, int z, Player player) {
        if (world.isClientSide) {
            if (NGTUtil.isEquippedItem(player, RTMItem.crowbar)) {
                net.minecraft.world.level.block.entity.BlockEntity te = world.getBlockEntity(new net.minecraft.core.BlockPos(x, y, z));
                jp.apple.appleextended.gui.AppleGuiHelper.openOffsetGui(te);
                return true;
            }
            if (player.isShiftKeyDown()) {
                tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.openGui(player, jp.ngt.rtm.RTMCore.MODID, jp.ngt.rtm.RTMCore.guiIdSelectTileEntityModel, player.level(), x, y, z);
                return true;
            }
            // KaizPatchX behavior (user decision 2026-11-11): K BlockMachineBase#clickMachine - a plain right click opens
            // the DataForm GUI when the tile entity has a valid customForm (otherwise the 1.12 behaviour below: nothing)
            net.minecraft.world.level.block.entity.BlockEntity tile = world.getBlockEntity(new net.minecraft.core.BlockPos(x, y, z));
            if (tile instanceof jp.ngt.rtm.modelpack.DataFormProvider provider
                    && provider.getDataFormConfig() != null && provider.getDataFormConfig().isValid()) {
                tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.openGui(player, jp.ngt.rtm.RTMCore.MODID, tw.com.c_trec.rtmr.KaizGuiIds.guiIdDataForm, player.level(), x, y, z);
                return true;
            }
        }

        if (player.isShiftKeyDown()) {
            if (world.isClientSide) {
                tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.openGui(player, jp.ngt.rtm.RTMCore.MODID, jp.ngt.rtm.RTMCore.guiIdSelectTileEntityModel, player.level(), x, y, z);
            }

            return true;
        } else {
            return false;
        }
    }

    @Override
    public ItemStack getPickBlock(BlockState state, @Nullable HitResult target, Level world, BlockPos pos, @Nullable Player player) {
        return BlockOrnamentMain.getPickBlock(world, pos, ItemInstalledObject.IstlObjType.FLUORESCENT);
    }
}
