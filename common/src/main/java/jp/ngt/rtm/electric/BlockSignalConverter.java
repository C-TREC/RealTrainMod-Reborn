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

import jp.ngt.ngtlib.block.BlockArgHolder;
import jp.ngt.ngtlib.block.BlockContainerCustomWithMeta;
import jp.ngt.ngtlib.block.BlockUtil;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyMaterial;
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.rtm.RTMBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Meta: SignalConverterType id 0..4 (RSIn, RSOut, Increment, Decrement, Wireless); selects the tile entity class. */
public class BlockSignalConverter extends BlockContainerCustomWithMeta implements IBlockConnective {
    public BlockSignalConverter() {
        super(LegacyBlockProps.of(LegacyMaterial.ROCK).opaqueCube());
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity createNewTileEntity(BlockPos pos, BlockState state) {
        return TileEntitySignalConverter.createTileEntity(this.getMetaFromState(state), pos, state);
    }

    @Override
    public void setPlacedBy(Level world, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        int meta = ItemUtil.getMetadata(stack);
        BlockUtil.setBlock(world, pos, this, meta, 3);
    }

    @Override
    public boolean onBlockActivated(BlockArgHolder holder, float hitX, float hitY, float hitZ) {
        Level world = holder.getWorld();
        int meta = BlockUtil.getMetadata(world, holder.getBlockPos());
        if (meta == SignalConverterType.Increment.id || meta == SignalConverterType.Decrement.id) {
            return true;
        } else {
            if (world.isClientSide) {
                BlockPos pos = holder.getBlockPos();
                tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.openGui(holder.getPlayer(), jp.ngt.rtm.RTMCore.MODID, jp.ngt.rtm.RTMCore.guiIdSignalConverter, world, pos.getX(), pos.getY(), pos.getZ());
            }
            return true;
        }
    }

    @Override
    public boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    protected int getWeakPower(BlockArgHolder holder) {
        return this.getStrongPower(holder);
    }

    @Override
    protected int getStrongPower(BlockArgHolder holder) {
        TileEntitySignalConverter tile = (TileEntitySignalConverter) BlockUtil.getTileEntity(holder.getBlockAccess(), holder.getBlockPos());
        return tile.getRSOutput();
    }

    @Override
    public void getSubBlocks(CreativeModeTab tab, NonNullList<ItemStack> list) {
        list.add(ItemUtil.create(this, 1, SignalConverterType.RSIn.id));
        list.add(ItemUtil.create(this, 1, SignalConverterType.RSOut.id));
        list.add(ItemUtil.create(this, 1, SignalConverterType.Increment.id));
        list.add(ItemUtil.create(this, 1, SignalConverterType.Decrement.id));
        list.add(ItemUtil.create(this, 1, SignalConverterType.Wireless.id));
    }

    @Override
    public boolean canConnect(Level world, int x, int y, int z) {
        return true;
    }

    @Override
    protected ItemStack getItem(int damage) {
        return ItemUtil.create(RTMBlock.signalConverter, 1, damage);
    }
}
