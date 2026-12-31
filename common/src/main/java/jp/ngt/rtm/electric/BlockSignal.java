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
import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyMaterial;
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.item.ItemInstalledObject;
import jp.ngt.rtm.item.ItemInstalledObject.IstlObjType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Signal attached to a block: the signal replaces the clicked block and keeps it (block + meta) in its
 * resource state; breaking restores it. Meta: the meta of the replaced block.
 */
public class BlockSignal extends BlockContainerCustomWithMeta implements IBlockConnective {
    public BlockSignal() {
        // 1.12 RTMBlock.init chained .setHardness(1.0F).setResistance(5.0F)
        // a signal takes the place of the block it is set in: in a roof it must not leave a hole
        super(LegacyBlockProps.of(LegacyMaterial.ROCK).hardness(1.0F).resistance(5.0F).stopsRainAndSnow());
    }

    @Override
    public BlockEntity createNewTileEntity(BlockPos pos, BlockState state) {
        return new TileEntitySignal(pos, state);
    }

    @Override
    public boolean onBlockActivated(BlockArgHolder holder, float hitX, float hitY, float hitZ) {
        if (holder.getWorld().isClientSide) {
            if (holder.getPlayer().getMainHandItem().getItem() == RTMItem.crowbar) {
                net.minecraft.world.level.block.entity.BlockEntity te = holder.getWorld().getBlockEntity(holder.getBlockPos());
                if (te instanceof jp.ngt.ngtlib.block.TileEntityPlaceable) {
                    jp.apple.appleextended.gui.AppleGuiHelper.openOffsetGui(te);
                }
                return true;
            }

            if (holder.getPlayer().isShiftKeyDown()) {
                int x = holder.getBlockPos().getX();
                int y = holder.getBlockPos().getY();
                int z = holder.getBlockPos().getZ();
                tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.openGui(holder.getPlayer(), jp.ngt.rtm.RTMCore.MODID, jp.ngt.rtm.RTMCore.guiIdSelectTileEntityModel, holder.getWorld(), x, y, z);
                return true;
            }
        }
        // KaizPatchX BlockSignal#onBlockActivated - a plain right click opens the DataForm GUI (client) when the signal
        // has a valid customForm and is handled on both sides (KaizPatchX returns true on the server). Without a valid
        // form the 1.12 behaviour is kept (false).
        if (!holder.getPlayer().isShiftKeyDown() && holder.getPlayer().getMainHandItem().getItem() != RTMItem.crowbar
                && holder.getWorld().getBlockEntity(holder.getBlockPos()) instanceof jp.ngt.rtm.modelpack.DataFormProvider provider
                && provider.getDataFormConfig() != null && provider.getDataFormConfig().isValid()) {
            if (holder.getWorld().isClientSide) {
                BlockPos pos = holder.getBlockPos();
                tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.openGui(holder.getPlayer(), jp.ngt.rtm.RTMCore.MODID, tw.com.c_trec.rtmr.KaizGuiIds.guiIdDataForm, holder.getWorld(), pos.getX(), pos.getY(), pos.getZ());
            }
            return true;
        }
        return false;
    }

    /** 1.12: restores the original block instead of removing; drops the signal item when not creative */
    @Override
    public boolean removedByPlayer(BlockArgHolder holder, boolean willHarvest) {
        Level world = holder.getWorld();
        BlockPos pos = holder.getBlockPos();
        if (!world.isClientSide) {
            TileEntitySignal tile = (TileEntitySignal) world.getBlockEntity(pos);
            tile.setOrigBlock();
            if (!holder.getPlayer().getAbilities().instabuild) {
                // 1.12 dropBlockAsItemWithChance(world, pos, null, 0, 0) -> BlockContainerCustomWithMeta: getItem(meta)
                Block.popResource(world, pos, this.getItem(0));
            }
        }
        return true;
    }

    @Override
    protected ItemStack getItem(int damage) {
        return ItemUtil.create(RTMItem.installedObject, 1, IstlObjType.SIGNAL.id);
    }

    @Override
    public boolean canConnect(Level world, int x, int y, int z) {
        return true;
    }

    @Override
    public ItemStack getPickBlock(BlockState state, @Nullable HitResult target, Level world, BlockPos pos, @Nullable Player player) {
        ItemStack stack = BlockOrnamentMain.getPickBlock(world, pos, ItemInstalledObject.IstlObjType.SIGNAL);
        CompoundTag model = stack.getTagElement("State");
        if (model != null) {
            // the block this signal stands in: with it the item is not the same as a signal item of this model
            model.remove("BlockName");
            model.remove("BlockMetadata");
        }
        return stack;
    }

    /** smooth lighting darkens the corners beside the block that stands here, not beside the signal */
    @Override
    public float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof TileEntitySignal signal
                ? signal.getResourceState().getBlockState().getShadeBrightness(level, pos) : super.getShadeBrightness(state, level, pos);
    }
}
