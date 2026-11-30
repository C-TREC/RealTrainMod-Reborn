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

package jp.ngt.mcte.block;

import jp.ngt.mcte.MCTE;
import jp.ngt.ngtlib.block.BlockUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 1.12 TileEntityMinesweeper (a plain TileEntity); readFromNBT / writeToNBT keep the 1.12 keys */
public class TileEntityMinesweeper extends BlockEntity {
    private int xSize;
    private int zSize;
    private int centerX;
    private int centerZ;

    public TileEntityMinesweeper(BlockPos pos, BlockState state) {
        super(MCTE.TE_MINESWEEPER, pos, state);
    }

    public void readFromNBT(CompoundTag nbt) {
        this.xSize = nbt.getInt("xSize");
        this.zSize = nbt.getInt("zSize");
        this.centerX = nbt.getInt("centerX");
        this.centerZ = nbt.getInt("centerZ");
    }

    public CompoundTag writeToNBT(CompoundTag nbt) {
        nbt.putInt("xSize", this.xSize);
        nbt.putInt("zSize", this.zSize);
        nbt.putInt("centerX", this.centerX);
        nbt.putInt("centerZ", this.centerZ);
        return nbt;
    }

    @Override
    public void load(CompoundTag nbt) {
        super.load(nbt);
        this.readFromNBT(nbt);
    }

    @Override
    protected void saveAdditional(CompoundTag nbt) {
        super.saveAdditional(nbt);
        this.writeToNBT(nbt);
    }

    public void setSize(int x, int z) {
        this.xSize = x;
        this.zSize = z;
    }

    public void setCenter(int x, int z) {
        this.centerX = x;
        this.centerZ = z;
    }

    public void check() {
        Level world = this.getLevel();
        int posY = this.getBlockPos().getY();
        boolean flag = true;
        for (int i = 0; i < this.xSize; ++i) {
            for (int j = 0; j < this.zSize; ++j) {
                if (BlockUtil.getBlock(world, this.centerX + i, posY, this.centerZ + j) == MCTE.minesweeper) {
                    int meta = BlockUtil.getMetadata(world, this.centerX + i, posY, this.centerZ + j);
                    if (meta == 10 || meta == 11 || meta == 12) {
                        flag = false;
                    }
                } else {
                    flag = false;
                }
            }
        }

        if (flag) {
            for (int i = 0; i < this.xSize; ++i) {
                for (int j = 0; j < this.zSize; ++j) {
                    int meta = BlockUtil.getMetadata(world, this.centerX + i, posY, this.centerZ + j);
                    ;
                    if (meta < 9) {
                        BlockUtil.setBlock(world, this.centerX + i, posY, this.centerZ + j, Blocks.GOLD_BLOCK, 0, 3);
                    } else if (meta == 13) {
                        BlockUtil.setBlock(world, this.centerX + i, posY, this.centerZ + j, Blocks.DIAMOND_BLOCK, 0, 3);
                    }
                }
            }
        }
    }
}
