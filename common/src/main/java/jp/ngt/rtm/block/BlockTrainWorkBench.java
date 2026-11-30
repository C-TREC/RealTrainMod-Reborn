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
import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyMaterial;
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.rtm.RTMBlock;
import jp.ngt.rtm.block.tileentity.TileEntityTrainWorkBench;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Meta: 0 RTM workbench, 1 rail workbench. */
public class BlockTrainWorkBench extends BlockContainerCustomWithMeta {
    public BlockTrainWorkBench() {
        super(LegacyBlockProps.of(LegacyMaterial.ROCK).opaqueCube());
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity createNewTileEntity(BlockPos pos, BlockState state) {
        return new TileEntityTrainWorkBench(pos, state);
    }

    @Override
    public boolean onBlockActivated(BlockArgHolder holder, float hitX, float hitY, float hitZ) {
        if (!holder.getWorld().isClientSide) {
            int x = holder.getBlockPos().getX();
            int y = holder.getBlockPos().getY();
            int z = holder.getBlockPos().getZ();
            tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.openGui(holder.getPlayer(), jp.ngt.rtm.RTMCore.MODID, jp.ngt.rtm.RTMCore.guiIdTrainWorkBench, holder.getWorld(), x, y, z);
        }
        return true;
    }

    @Override
    public void getSubBlocks(CreativeModeTab tabs, NonNullList<ItemStack> list) {
        list.add(ItemUtil.create(this, 1, 0));
        list.add(ItemUtil.create(this, 1, 1));
    }

    @Override
    protected ItemStack getItem(int damage) {
        return ItemUtil.create(RTMBlock.trainWorkBench, 1, damage);
    }
}
