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

import jp.ngt.ngtlib.block.BlockContainerCustom;
import jp.ngt.ngtlib.block.BlockSet;
import jp.ngt.ngtlib.block.BlockUtil;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps;
import jp.ngt.rtm.RTMBlock;
import jp.ngt.rtm.RTMMaterial;
import jp.ngt.rtm.block.tileentity.TileEntitySlot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.DirectionProperty;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.12: PropertyEnum FACING, meta = EnumFacing index (see getStateFromMeta for the 1.12 read mapping).
 */
public class BlockSlot extends BlockContainerCustom implements IPipeConnectable {
    public static final DirectionProperty FACING = DirectionProperty.create("facing", Direction.values());

    public BlockSlot() {
        super(LegacyBlockProps.of(RTMMaterial.fireproof).tickRandomly(true).hardness(2.0F).resistance(10.0F));
        this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.UP));
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity createNewTileEntity(BlockPos pos, BlockState state) {
        return new TileEntitySlot(pos, state);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(FACING, context.getClickedFace().getOpposite());
    }

    public void inhaleLiquid(Level world, int x, int y, int z) {
        int m0 = BlockUtil.getMetadata(world, x, y, z);
        int x0 = x + BlockUtil.facing[m0][0];
        int y0 = y + BlockUtil.facing[m0][1];
        int z0 = z + BlockUtil.facing[m0][2];
        Block target = BlockUtil.getBlock(world, x0, y0, z0);
        int meta = BlockUtil.getMetadata(world, x0, y0, z0);
        // 1.12 BlockLiquid (vanilla water / lava) -> LiquidBlock, meta = LEVEL
        if (target instanceof LiquidBlock) {
            if (this.addLiquid(world, x, y, z, target, meta)) {
                world.removeBlock(new BlockPos(x0, y0, z0), false);
            }
        }
    }

    public boolean addLiquid(Level world, int x, int y, int z, Block block, int metadata) {
        int m0 = BlockUtil.getMetadata(world, x, y, z);
        int x1 = x - BlockUtil.facing[m0][0];
        int y1 = y - BlockUtil.facing[m0][1];
        int z1 = z - BlockUtil.facing[m0][2];
        Block b0 = BlockUtil.getBlock(world, x1, y1, z1);
        if (b0 == RTMBlock.pipe) {
            List<BlockSet> list = ((BlockPipe) RTMBlock.pipe).setLiquid(world, x1, y1, z1, x, y, z, new ArrayList<BlockSet>(), 0);
            while (!list.isEmpty()) {
                BlockSet bs = list.get(world.random.nextInt(list.size()));
                if (this.setLiquid(world, bs.x, bs.y, bs.z, block, metadata)) {
                    return true;
                }
                list.remove(bs);
            }
            return false;
        } else {
            return this.setLiquid(world, x1, y1, z1, block, metadata);
        }
    }

    protected boolean setLiquid(Level world, int x, int y, int z, Block block, int metadata) {
        int m0 = BlockUtil.getMetadata(world, x, y, z);
        int x0 = x - BlockUtil.facing[m0][0];
        int y0 = y - BlockUtil.facing[m0][1];
        int z0 = z - BlockUtil.facing[m0][2];
        if (BlockUtil.isAir(world, x0, y0, z0)) {
            BlockUtil.setBlock(world, x0, y0, z0, block, metadata, 3);
            return true;
        } else if (block instanceof jp.ngt.ngtlib.block.BlockLiquidBase) {
            for (int y1 = 1; y1 < 16; ++y1) {
                if (BlockUtil.getBlock(world, x0, y0 + y1 - 1, z0) == block && BlockUtil.isAir(world, x0, y0 + y1, z0)) {
                    BlockUtil.setBlock(world, x0, y0 + y1, z0, block, metadata, 3);
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 1.12 getStateFromMeta: 1 EAST, 2 WEST, 3 SOUTH, 4 NORTH, 5 DOWN, other UP. Note that getMetaFromState
     * returns the EnumFacing index (DOWN 0, UP 1, NORTH 2, SOUTH 3, WEST 4, EAST 5), as in 1.12.
     */
    @Override
    public BlockState getStateFromMeta(int meta) {
        BlockState iblockstate = this.defaultBlockState();
        switch (meta) {
            case 1:
                return iblockstate.setValue(FACING, Direction.EAST);
            case 2:
                return iblockstate.setValue(FACING, Direction.WEST);
            case 3:
                return iblockstate.setValue(FACING, Direction.SOUTH);
            case 4:
                return iblockstate.setValue(FACING, Direction.NORTH);
            case 5:
                return iblockstate.setValue(FACING, Direction.DOWN);
            default:
                return iblockstate.setValue(FACING, Direction.UP);
        }
    }

    @Override
    public int getMetaFromState(BlockState state) {
        return state.getValue(FACING).get3DDataValue();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    /** 1.12 BlockContainerCustom default: no drop */
    @Override
    protected ItemStack getItem(int damage) {
        return ItemStack.EMPTY;
    }

    // 1.12 rotateBlock (Forge wrench API: cycles "facing") has no 1.20 counterpart.
}
