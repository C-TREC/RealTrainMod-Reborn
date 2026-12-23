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

package jp.ngt.ngtlib.block;

import jp.ngt.ngtlib.io.NGTLog;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import jp.ngt.ngtlib.world.NGTWorld;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

public final class NGTOUtil {
    public static NGTObject copyBlocks(Level world, int x, int y, int z, int width, int height, int depth) {
        NGTLog.startTimer();
        List<BlockSet> list = new ArrayList<BlockSet>();
        for (int i = 0; i < width; ++i) {
            for (int j = 0; j < height; ++j) {
                for (int k = 0; k < depth; ++k) {
                    int x0 = x + i;
                    int y0 = y + j;
                    int z0 = z + k;
                    // 1.12: new BlockSet(getBlock, getMetadata, tile NBT); here: the exact state, see
                    // BlockSet#getBlockSet
                    list.add(BlockSet.getBlockSet(world, x0, y0, z0, false));
                }
            }
        }
        NGTLog.stopTimer("copy block");
        NGTObject object = NGTObject.createNGTO(list, width, height, depth, x, y, z);
        return object;
    }

    public static void deleteBlocks(Level world, int x, int y, int z, int width, int height, int depth, int flag) {
        for (int i = 0; i < width; ++i) {
            for (int j = 0; j < height; ++j) {
                for (int k = 0; k < depth; ++k) {
                    int x0 = x + i;
                    int y0 = y + j;
                    int z0 = z + k;
                    BlockUtil.setBlock(world, x0, y0, z0, Blocks.AIR, 0, flag);
                }
            }
        }
    }

    public static void setBlocks(Level world, int x, int y, int z, NGTObject ngto, int flag) {
        int index = 0;
        for (int i = 0; i < ngto.xSize; ++i) {
            for (int j = 0; j < ngto.ySize; ++j) {
                for (int k = 0; k < ngto.zSize; ++k) {
                    int x0 = x + i;
                    int y0 = y + j;
                    int z0 = z + k;
                    BlockSet set = ngto.blockList.get(index);
                    BlockState state = setBlock(world, x0, y0, z0, set.toBlockState(), flag);

                    if (state.hasBlockEntity()) {
                        BlockEntity tile = BlockUtil.getTileEntity(world, x0, y0, z0);
                        if (tile != null) {
                            setTileEntityData(tile, set.nbt, x0, y0, z0);
                        }
                    }

                    ++index;
                }
            }
        }
    }

    private static BlockState setBlock(Level world, int x, int y, int z, BlockState state, int flag) {
        if (state.getBlock() instanceof LeavesBlock) {
            // 1.12: metadata (meta & 3) + 4 = decayable off (4~7:手置き, 8~11:コピペ(消える)); 1.20: persistent
            state = state.setValue(LeavesBlock.PERSISTENT, true);
        }

        world.setBlock(new BlockPos(x, y, z), state, flag);
        // 1.12 world.checkLight(pos) //明るさ更新: 1.20 updates light with the block change
        return state;
    }

    private static void setTileEntityData(BlockEntity tile, CompoundTag nbt, int x, int y, int z) {
        int prevX = 0;
        int prevY = 0;
        int prevZ = 0;

        if (nbt != null) {
            CompoundTag nbt0 = (CompoundTag) nbt.copy();
            prevX = nbt0.getInt("x");
            prevY = nbt0.getInt("y");
            prevZ = nbt0.getInt("z");
            nbt0.putInt("x", x);
            nbt0.putInt("y", y);
            nbt0.putInt("z", z);
            tile.load(tile instanceof TileEntityCustom ? nbt0 : NGTWorld.fixTileEntityNBT(nbt0));
            tile.setChanged();
        }

        if (tile instanceof TileEntityCustom) {
            ((TileEntityCustom) tile).setPos(x, y, z, prevX, prevY, prevZ);
        }
        // 1.20 block entities are created at their position (1.12 tile.setPos)
    }
}