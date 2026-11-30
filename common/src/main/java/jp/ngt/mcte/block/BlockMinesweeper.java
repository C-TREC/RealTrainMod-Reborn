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

import jp.ngt.ngtlib.block.BlockArgHolder;
import jp.ngt.ngtlib.block.BlockContainerCustom;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyMaterial;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.storage.loot.LootParams;

import java.util.Collections;
import java.util.List;

public class BlockMinesweeper extends BlockContainerCustom {
    public static final EnumProperty<MinesweeperType> TYPE = EnumProperty.create("type", MinesweeperType.class, MinesweeperType.values());

    /** port: 1.20 calls wasExploded after the block is gone; onRemove records a mine removed by the explosion */
    private static final ThreadLocal<BlockPos> REMOVED_MINE = new ThreadLocal<>();

    public BlockMinesweeper() {
        // 1.12 super(Material.ROCK); setHardness(0.0F); isOpaqueCube true. The real hardness is getBlockHardness.
        super(LegacyBlockProps.of(LegacyMaterial.ROCK).hardness(0.0F).opaqueCube());
        this.registerDefaultState(this.stateDefinition.any().setValue(TYPE, MinesweeperType.NUM0));
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockState getStateFromMeta(int meta) {
        return this.defaultBlockState().setValue(TYPE, MinesweeperType.getType(meta));
    }

    @Override
    public int getMetaFromState(BlockState state) {
        return state.getValue(TYPE).id;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(TYPE);
    }

    /** 1.12 getBlockHardness(state, world, pos) */
    public float getBlockHardness(BlockState blockState, BlockGetter world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        return state.getValue(TYPE).isBreakable ? 0.1F : 10.0F;
    }

    @Override
    public float getDestroyProgress(BlockState state, Player player, BlockGetter world, BlockPos pos) {
        return BlockMiniature.destroyProgress(this.getBlockHardness(state, world, pos), state, player);
    }

    @Override
    public BlockEntity createNewTileEntity(BlockPos pos, BlockState state) {
        return new TileEntityMinesweeper(pos, state);
    }

    @Override
    protected boolean onBlockActivated(BlockArgHolder holder, float hitX, float hitY, float hitZ) {
        Level world = holder.getWorld();
        BlockPos pos = holder.getBlockPos();
        MinesweeperType type = holder.getBlockState().getValue(TYPE);
        if (!world.isClientSide) {
            if (type == MinesweeperType.NONE) {
                this.setMinesweeper(world, pos, MinesweeperType.NONE_FLAG);
            } else if (type == MinesweeperType.MINE) {
                this.setMinesweeper(world, pos, MinesweeperType.MINE_FLAG);
            } else if (type == MinesweeperType.NONE_FLAG) {
                this.setMinesweeper(world, pos, MinesweeperType.NONE);
            } else if (type == MinesweeperType.MINE_FLAG) {
                this.setMinesweeper(world, pos, MinesweeperType.MINE);
            }

            TileEntityMinesweeper tile2 = (TileEntityMinesweeper) world.getBlockEntity(pos);
            tile2.check();
        }
        return true;
    }

    @Override
    protected boolean removedByPlayer(BlockArgHolder holder, boolean willHarvest) {
        Level world = holder.getWorld();
        BlockPos pos = holder.getBlockPos();
        if (!world.isClientSide) {
            MinesweeperType type = world.getBlockState(pos).getValue(TYPE);
            if (type == MinesweeperType.NONE) {
                this.open(world, pos, true);
            } else if (type == MinesweeperType.MINE) {
                explode(world, pos);
            } else {
                this.setMinesweeper(world, pos, type);
            }
        }
        return true;
    }

    /** 1.12 world.newExplosion(null, x + 0.5, y + 0.5, z + 0.5, 4.0F, true, mobGriefing) */
    private static void explode(Level world, BlockPos pos) {
        // MOB: terrain damage follows the mobGriefing rule, as the 1.12 damagesTerrain argument
        world.explode(null, (double) pos.getX() + 0.5D, (double) pos.getY() + 0.5D, (double) pos.getZ() + 0.5D,
                4.0F, true, Level.ExplosionInteraction.MOB);
    }

    private void open(Level world, BlockPos pos, boolean byPlayer) {
        int bombCount = 0;
        for (int i = -1; i < 2; ++i) {
            for (int j = -1; j < 2; ++j) {
                BlockState s = world.getBlockState(pos.offset(i, 0, j));
                // port: 1.12 read TYPE before checking the block; a neighbour of another block threw
                //  IllegalArgumentException (1.12 crash) -> such neighbours are skipped (logged once)
                if (s.getBlock() != this) {
                    logForeignNeighbour();
                    continue;
                }
                MinesweeperType type = s.getValue(TYPE);
                if (type == MinesweeperType.MINE || type == MinesweeperType.MINE_FLAG) {
                    ++bombCount;
                }
            }
        }

        if (bombCount > 0) {
            this.setMinesweeper(world, pos, MinesweeperType.getType(bombCount));
        } else {
            this.setMinesweeper(world, pos, MinesweeperType.NUM0);
            for (int i = -1; i < 2; ++i) {
                for (int j = -1; j < 2; ++j) {
                    BlockState s = world.getBlockState(pos.offset(i, 0, j));
                    if (s.getBlock() != this) {
                        logForeignNeighbour();
                        continue;
                    }
                    MinesweeperType type = s.getValue(TYPE);
                    if (type == MinesweeperType.NONE) {
                        this.open(world, pos.offset(i, 0, j), false);
                    }
                }
            }
        }
    }

    private static boolean loggedForeign;

    private static void logForeignNeighbour() {
        if (!loggedForeign) {
            loggedForeign = true;
            jp.ngt.mcte.MCTE.LOGGER.warn("[MCTE] minesweeper next to another block: 1.12 crashed here (IllegalArgumentException), skipped");
        }
    }

    private void setMinesweeper(Level world, BlockPos pos, MinesweeperType type) {
        TileEntityMinesweeper tile = (TileEntityMinesweeper) world.getBlockEntity(pos);
        CompoundTag nbt = new CompoundTag();
        tile.writeToNBT(nbt);
        world.setBlock(pos, this.getStateFromMeta(type.id), 3);
        TileEntityMinesweeper tile2 = (TileEntityMinesweeper) world.getBlockEntity(pos);
        tile2.readFromNBT(nbt);
    }

    @Override
    public void onRemove(BlockState state, Level world, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!world.isClientSide && newState.isAir()) {
            MinesweeperType type = state.getValue(TYPE);
            REMOVED_MINE.set(type == MinesweeperType.MINE || type == MinesweeperType.MINE_FLAG ? pos.immutable() : null);
        }
        super.onRemove(state, world, pos, newState, isMoving);
    }

    /** 1.12 onBlockExploded: a (flagged) mine destroyed by an explosion explodes */
    @Override
    public void wasExploded(Level world, BlockPos pos, Explosion explosion) {
        BlockPos mine = REMOVED_MINE.get();
        REMOVED_MINE.set(null);
        super.wasExploded(world, pos, explosion);
        if (!world.isClientSide && pos.equals(mine)) {
            explode(world, pos);
        }
    }

    /** 1.12 dropBlockAsItemWithChance: nothing */
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        return Collections.emptyList();
    }

    public enum MinesweeperType implements StringRepresentable {
        NUM0(0, false),
        NUM1(1, false),
        NUM2(2, false),
        NUM3(3, false),
        NUM4(4, false),
        NUM5(5, false),
        NUM6(6, false),
        NUM7(7, false),
        NUM8(8, false),
        N(9, false),
        NONE(10, true),//なし(未開封)
        MINE(11, true),//地雷
        NONE_FLAG(12, false),//なし(旗)
        MINE_FLAG(13, false),//地雷(旗)
        ;

        public final byte id;
        public final boolean isBreakable;

        private MinesweeperType(int p1, boolean p2) {
            this.id = (byte) p1;
            this.isBreakable = p2;
        }

        public static MinesweeperType getType(int meta) {
            return values()[meta];
        }

        public String getName() {
            return this.toString().toLowerCase();//State名大文字不可のため
        }

        @Override
        public String getSerializedName() {
            return this.getName();
        }
    }
}
