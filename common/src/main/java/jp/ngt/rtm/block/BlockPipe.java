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
import jp.ngt.ngtlib.block.BlockSet;
import jp.ngt.ngtlib.block.BlockUtil;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps;
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.RTMMaterial;
import jp.ngt.rtm.RTMSound;
import jp.ngt.rtm.block.tileentity.TileEntityPipe;
import jp.ngt.rtm.item.ItemInstalledObject;
import jp.ngt.rtm.item.ItemInstalledObject.IstlObjType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Harvest tool pickaxe level 0 (mineable/pickaxe tag). */
public class BlockPipe extends BlockContainerCustomWithMeta {
    public BlockPipe() {
        super(LegacyBlockProps.of(RTMMaterial.fireproof).lightOpacity(0).hardness(2.0F).resistance(10.0F).sound(RTMSound.SOUND_METAL2));
    }

    @Override
    public BlockEntity createNewTileEntity(BlockPos pos, BlockState state) {
        return new TileEntityPipe(pos, state);
    }

    @Override
    protected void neighborChanged(BlockArgHolder holder) {
        super.neighborChanged(holder);
        TileEntityPipe tile = (TileEntityPipe) BlockUtil.getTileEntity(holder.getWorld(), holder.getBlockPos());
        tile.refresh();
    }

    public List<BlockSet> setLiquid(Level world, int x, int y, int z, int fromX, int fromY, int fromZ, List<BlockSet> list, int count) {
        if (count > 255) {
            return list;
        }

        int x0;
        int y0;
        int z0;
        TileEntityPipe tile = (TileEntityPipe) BlockUtil.getTileEntity(world, x, y, z);
        for (int i = 0; i < 6; ++i) {
            x0 = x + BlockUtil.facing[i][0];
            y0 = y + BlockUtil.facing[i][1];
            z0 = z + BlockUtil.facing[i][2];
            if (!(x0 == fromX && y0 == fromY && z0 == fromZ)) {
                if (tile.connection[i] == 3) {
                    Block block = BlockUtil.getBlock(world, x0, y0, z0);
                    int m0 = BlockUtil.getMetadata(world, x0, y0, z0);
                    BlockSet bs = new BlockSet(x0, y0, z0, block, m0);
                    if (!list.contains(bs)) {
                        list.add(bs);
                    }
                } else if (tile.connection[i] == 2) {
                    this.setLiquid(world, x0, y0, z0, x, y, z, list, ++count);
                }
            }
        }
        return list;
    }

    @Override
    protected ItemStack getItem(int damage) {
        return ItemUtil.create(RTMItem.installedObject, 1, IstlObjType.PIPE.id);
    }

    @Override
    protected boolean onBlockActivated(BlockArgHolder holder, float hitX, float hitY, float hitZ) {
        return BlockOrnamentMain.onBlockActivated(holder);
    }

    @Override
    public ItemStack getPickBlock(BlockState state, @Nullable HitResult target, Level world, BlockPos pos, @Nullable Player player) {
        return BlockOrnamentMain.getPickBlock(world, pos, ItemInstalledObject.IstlObjType.PIPE);
    }
}
