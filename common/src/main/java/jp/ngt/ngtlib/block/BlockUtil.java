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

import tw.com.c_trec.rtmr.ngtlib.block.ILegacyMetaBlock;

import jp.ngt.ngtlib.math.NGTMath;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public final class BlockUtil {
    //util.Facing
    public static final int[][] facing = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
    public static final int[][] field_01 = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    public static boolean[] isConnectedBlock(BlockGetter world, Object[][] blocks, int x, int y, int z) {
        boolean[] b0 = new boolean[6];
        for (int i0 = 0; i0 < 6; ++i0) {
            int i2 = 0;
            for (int i1 = 0; i1 < blocks.length; ++i1) {
                BlockState state = world.getBlockState(new BlockPos(x + field_01[i0][0], y + field_01[i0][1], z + field_01[i0][2]));
                boolean flag1 = blocks[i1][0].equals(state.getBlock());
                boolean flag2 = blocks[i1][1].equals(-1) || blocks[i1][1].equals(getMetadata(state));
                if (flag1 && flag2) {
                    b0[i0] = true;
                    break;
                }
            }
        }
        return b0;
    }

    /** 1.12 World#isSideSolid(pos, side, true) -> 1.20 BlockState#isFaceSturdy */
    public static boolean[] isConnectedSolid(BlockGetter world, int x, int y, int z) {
        return new boolean[]{
                isSideSolid(world, new BlockPos(x + 1, y, z), Direction.WEST),
                isSideSolid(world, new BlockPos(x - 1, y, z), Direction.EAST),
                isSideSolid(world, new BlockPos(x, y + 1, z), Direction.DOWN),
                isSideSolid(world, new BlockPos(x, y - 1, z), Direction.UP),
                isSideSolid(world, new BlockPos(x, y, z + 1), Direction.NORTH),
                isSideSolid(world, new BlockPos(x, y, z - 1), Direction.SOUTH)};
    }

    private static boolean isSideSolid(BlockGetter world, BlockPos pos, Direction side) {
        return world.getBlockState(pos).isFaceSturdy(world, pos, side);
    }

    public static List<int[]> getBlockList(BlockGetter world, int x, int y, int z, Block block, int range) {
        List<int[]> array = new ArrayList<int[]>();
        int r2 = range * 2;
        for (int i0 = 0; i0 < r2; ++i0) {
            for (int i1 = 0; i1 < r2; ++i1) {
                for (int i2 = 0; i2 < r2; ++i2) {
                    Block block2 = world.getBlockState(new BlockPos(x - range + i0, y - range + i1, z - range + i2)).getBlock();
                    if (block2 == block && !(i0 == range && i1 == range && i2 == range)) {
                        array.add(new int[]{x - range + i0, y - range + i1, z - range + i2});
                    }
                }
            }
        }
        return array;
    }

    public static int[] rotateBlockPos(byte rotation, int x, int y, int z) {
        if (rotation == 1) {
            return new int[]{-z, y, x};
        } else if (rotation == 2) {
            return new int[]{-x, y, -z};
        } else if (rotation == 3) {
            return new int[]{z, y, -x};
        }
        return new int[]{x, y, z};
    }

    /**
     * @param player
     * @param distance 視線の距離(default:5.0)
     * @param liquid   液体を含める
     * @return 視線の先にあるブロック(null有り) (1.12 RayTraceResult; a miss returns null as in 1.12)
     */
    public static BlockHitResult getMOPFromPlayer(Player player, double distance, boolean liquid) {
        float f = 1.0F;
        float f1 = player.xRotO + (player.getXRot() - player.xRotO) * f;
        float f2 = player.yRotO + (player.getYRot() - player.yRotO) * f;
        double d0 = player.xo + (player.getX() - player.xo) * (double) f;
        // 1.12: posY + 1.62 - getYOffset() (getYOffset() of a player is 0 in 1.12.2)
        double d1 = player.yo + (player.getY() - player.yo) * (double) f + 1.62D;
        double d2 = player.zo + (player.getZ() - player.zo) * (double) f;
        Vec3 vec3 = new Vec3(d0, d1, d2);
        float f3 = Mth.cos(-f2 * 0.017453292F - NGTMath.PI);
        float f4 = Mth.sin(-f2 * 0.017453292F - NGTMath.PI);
        float f5 = -Mth.cos(-f1 * 0.017453292F);
        float f6 = Mth.sin(-f1 * 0.017453292F);
        float f7 = f4 * f5;
        float f8 = f3 * f5;
        Vec3 vec31 = vec3.add((double) f7 * distance, (double) f6 * distance, (double) f8 * distance);
        BlockHitResult result = player.level().clip(new ClipContext(vec3, vec31, ClipContext.Block.OUTLINE,
                liquid ? ClipContext.Fluid.ANY : ClipContext.Fluid.NONE, player));
        return result.getType() == HitResult.Type.MISS ? null : result;
    }

    public static boolean isAir(BlockGetter world, int x, int y, int z) {
        return getBlock(world, new BlockPos(x, y, z)) == Blocks.AIR;
    }

    public static BlockState getBlockState(BlockGetter world, int x, int y, int z) {
        return world.getBlockState(new BlockPos(x, y, z));
    }

    public static Block getBlock(BlockGetter world, int x, int y, int z) {
        return getBlock(world, new BlockPos(x, y, z));
    }

    public static Block getBlock(BlockGetter world, BlockPos pos) {
        return world.getBlockState(pos).getBlock();
    }

    public static int getMetadata(BlockGetter world, int x, int y, int z) {
        return getMetadata(world, new BlockPos(x, y, z));
    }

    public static int getMetadata(BlockGetter world, BlockPos pos) {
        return getMetadata(world.getBlockState(pos));
    }

    /**
     * 1.12 {@code block.getMetaFromState(state)}. NGT/RTM blocks: {@link ILegacyMetaBlock};
     * vanilla liquids: LEVEL (as 1.12 BlockLiquid); other vanilla blocks: LegacyBlocks.metaOf.
     */
    public static int getMetadata(BlockState state) {
        Block block = state.getBlock();
        if (block instanceof ILegacyMetaBlock) {
            return ((ILegacyMetaBlock) block).getMetaFromState(state);
        }
        if (block instanceof LiquidBlock) {
            return state.getValue(LiquidBlock.LEVEL);
        }
        // other vanilla blocks: the pre-flattening metadata of the state (legacy block table; chest facing, standing
        // sign / banner rotation, ...). States without a legacy block (and other mods' blocks) give 0 as before.
        if ("minecraft".equals(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block).getNamespace())) {
            return tw.com.c_trec.rtmr.compat.legacy.LegacyBlocks.metaOf(state);
        }
        return 0;
    }

    /**
     * 1.12 {@code block.getStateFromMeta(meta)}. port: a vanilla block takes the flattened state of the 1.12 metadata
     * (the inverse of {@link #getMetadata(BlockState)}: stairs facing, log axis, door half ...) when that state is the
     * same block, else its default state (1.20 split the 1.12 block: white_wool + meta 5 stays white_wool).
     * Before, vanilla blocks always gave the default state, so a script's setBlock(world, x, y, z, block, meta)
     * lost the metadata (NGTO Builder placed rotated stairs / logs / doors in their default orientation).
     */
    public static BlockState getStateFromMeta(Block block, int meta) {
        if (block instanceof ILegacyMetaBlock) {
            return ((ILegacyMetaBlock) block).getStateFromMeta(meta);
        }
        if (block instanceof LiquidBlock) {
            return block.defaultBlockState().setValue(LiquidBlock.LEVEL, meta & 15);
        }
        if ("minecraft".equals(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block).getNamespace())) {
            tw.com.c_trec.rtmr.compat.legacy.LegacyBlocks.LegacyBlock legacy = tw.com.c_trec.rtmr.compat.legacy.LegacyBlocks.blockOf(block.defaultBlockState());
            if (legacy != null) {
                BlockState s = legacy.getState(meta);
                if (s.getBlock() == block) {
                    return s;
                }
            }
        }
        return block.defaultBlockState();
    }

    public static BlockEntity getTileEntity(BlockGetter world, int x, int y, int z) {
        return getTileEntity(world, new BlockPos(x, y, z));
    }

    public static BlockEntity getTileEntity(BlockGetter world, BlockPos pos) {
        //高速化のため
        BlockState state = world.getBlockState(pos);
        if (!state.hasBlockEntity()) {
            return null;
        }
        // 1.12 additionally searched World.loadedTileEntityList when getTileEntity returned null (a TE added
        // during the tile entity tick loop); 1.20 Level#getBlockEntity already returns pending block entities.
        return world.getBlockEntity(pos);
    }

    public static boolean setAir(Level world, int x, int y, int z) {
        return setBlock(world, x, y, z, Blocks.AIR, 0, 3);
    }

    public static boolean setBlock(Level world, int x, int y, int z, Block block, int meta, int flag) {
        return setBlock(world, new BlockPos(x, y, z), block, meta, flag);
    }

    public static boolean setBlock(Level world, BlockPos pos, Block block, int meta, int flag) {
        BlockState newState = getStateFromMeta(block, meta);
        return world.setBlock(pos, newState, flag);
    }

    /**
     * port: a 1.12 block from a pack script (Blocks.xxx, Block.getBlockById, World / IBlockState / BlockUtil.getBlock
     * give a LegacyBlock for vanilla blocks): its state of that metadata, as 1.12 (SuperRailBuilder3's block under the
     * rail, 600VsBlockSetter's getBlockById(id), NGTO Builder)
     */
    public static boolean setBlock(Level world, int x, int y, int z, tw.com.c_trec.rtmr.compat.legacy.LegacyBlocks.LegacyBlock block, int meta, int flag) {
        return setBlock(world, new BlockPos(x, y, z), block, meta, flag);
    }

    public static boolean setBlock(Level world, BlockPos pos, tw.com.c_trec.rtmr.compat.legacy.LegacyBlocks.LegacyBlock block, int meta, int flag) {
        return world.setBlock(pos, block.getState(meta), flag);
    }

    /**
     * Client側ブロックの更新
     */
    public static void markBlockForUpdate(Level world, int x, int y, int z) {
        markBlockForUpdate(world, new BlockPos(x, y, z));
    }

    /**
     * Client側ブロックの更新
     */
    public static void markBlockForUpdate(Level world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        world.sendBlockUpdated(pos, state, state, 2);
    }

    public static int[] toArray(BlockPos pos) {
        return new int[]{pos.getX(), pos.getY(), pos.getZ()};
    }

    public static void playBlockBreakSound(Level world, BlockPos pos, Block block, int meta) {
        // 1.12: Block.getIdFromBlock(block) + (meta << 12) == the state id
        world.levelEvent(2001, pos, Block.getId(getStateFromMeta(block, meta)));
    }

    /**
     * 1.12 {@code Block#dropBlockAsItemWithChance}: each stack is dropped with probability {@code chance};
     * explosions passed {@code 1 / size} (1.20: the EXPLOSION_RADIUS loot parameter).
     */
    public static List<ItemStack> applyExplosionChance(List<ItemStack> drops, LootParams.Builder builder) {
        Float radius = builder.getOptionalParameter(LootContextParams.EXPLOSION_RADIUS);
        if (radius == null || drops.isEmpty()) {
            return drops;
        }
        float chance = 1.0F / radius;
        List<ItemStack> list = new ArrayList<>(drops.size());
        for (ItemStack stack : drops) {
            if (builder.getLevel().random.nextFloat() <= chance) {
                list.add(stack);
            }
        }
        return list;
    }
}
