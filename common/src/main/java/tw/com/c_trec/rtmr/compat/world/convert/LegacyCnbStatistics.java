package tw.com.c_trec.rtmr.compat.world.convert;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.level.material.FluidState;

import java.util.BitSet;
import java.util.List;
import java.util.function.Function;

/**
 * The {@code statistics} compound of a C&amp;B 1.4.157 chiseled block entity, computed exactly as C&amp;B's own
 * {@code ChiseledBlockEntity.MutableStatistics.recalculate} + {@code serializeNBT} do it (with scena's Fabric
 * {@code FabricLevelBasedPropertyAccessor}, i.e. the vanilla block state properties of every bit's state).
 * <p>
 * Why it matters: statistics without {@code column_statistics} / {@code totalLightBlockLevel} / {@code collision_data}
 * make C&amp;B recalculate them a tick after loading, but the first update packet it sends (when the storage is synced
 * in) carries the collision map as far as it was lazily filled by then (often empty). The client, which never computes
 * collision bits itself, then builds an empty collision shape, which C&amp;B's per-block shape cache turns into a FULL
 * block and its content-keyed VoxelShapeManager cache keeps for every block with the same bits (players catch on the
 * invisible full block until the client restarts). With the complete statistics written here C&amp;B loads the block like
 * one of its own: no recalculation, the first packet complete.
 * <p>
 * Bit order: {@code cells[x * 256 + y * 16 + z]} (C&amp;B 1.20.4 storage / collision index), values = palette indices.
 */
public final class LegacyCnbStatistics {
    private static final BlockPos POS = BlockPos.ZERO;

    private LegacyCnbStatistics() {
    }

    /** per palette state: the C&amp;B properties of one bit of it */
    private record Props(boolean air, boolean weakPower, int emission, int lightBlock, boolean propagatesSkylight,
                         float friction, boolean collideable) {
    }

    public static CompoundTag build(List<BlockState> palette, int[] cells, Function<BlockState, CompoundTag> info) {
        int n = palette.size();
        Props[] props = new Props[n];
        int[] counts = new int[n];
        for (int c : cells) counts[c]++;
        for (int i = 0; i < n; i++) {
            BlockState s = palette.get(i);
            BlockGetter g = single(s);
            FluidState f = s.getFluidState();
            props[i] = new Props(s.isAir(), s.isRedstoneConductor(g, POS), s.getLightEmission(), s.getLightBlock(g, POS),
                    s.propagatesSkylightDown(g, POS), s.getBlock().getFriction(), f.isEmpty() && !s.isAir());
        }

        CompoundTag nbt = new CompoundTag();
        // primary: the non-air state with the most bits (C&B: air when there is none)
        int primary = -1;
        for (int i = 0; i < n; i++) {
            if (props[i].air || counts[i] == 0) continue;
            if (primary < 0 || counts[i] > counts[primary]) primary = i;
        }
        nbt.put("primary_block_information", info.apply(primary < 0 ? Blocks.AIR.defaultBlockState() : palette.get(primary)));

        // countMap without air (recalculate removes it)
        ListTag states = new ListTag();
        int blockCount = 0, weak = 0, light = 0, lightBlock = 0;
        for (int i = 0; i < n; i++) {
            if (counts[i] == 0 || props[i].air) continue;
            CompoundTag t = new CompoundTag();
            t.put("block_information", info.apply(palette.get(i)));
            t.putInt("count", counts[i]);
            states.add(t);
            blockCount += counts[i];
            if (props[i].weakPower) weak += counts[i];
            light += props[i].emission * counts[i];
            lightBlock += props[i].lightBlock * counts[i];
        }

        // one column per (x, z): row key x, column key z
        CompoundTag columns = new CompoundTag();
        for (int x = 0; x < 16; x++) {
            CompoundTag row = new CompoundTag();
            for (int z = 0; z < 16; z++) {
                BitSet skylightBlocking = new BitSet(16);
                short highest = -1;
                float friction = 0.0F;
                boolean propagates = true;
                for (int y = 0; y < 16; y++) {
                    Props p = props[cells[x * 256 + y * 16 + z]];
                    if (!p.propagatesSkylight) {
                        skylightBlocking.set(y);
                        propagates = false;
                    }
                    if (!p.air) {
                        highest = (short) y;
                        friction = p.friction;
                    }
                }
                CompoundTag col = new CompoundTag();
                col.putByteArray("skylight_blocking_bits", skylightBlocking.toByteArray());
                col.putByteArray("none_air_bits", new BitSet(16).toByteArray()); // never filled by C&B 1.4.157
                col.putShort("highestBit", highest);
                col.putFloat("highestBitFriction", friction);
                col.putBoolean("can_propagate_skylight_down", propagates);
                col.putBoolean("lowest_bit_can_sustain_grass", canSustainGrass(palette.get(cells[x * 256 + z])));
                row.put(String.valueOf(z), col);
            }
            columns.put(String.valueOf(x), row);
        }

        nbt.put("blockStates", states);
        nbt.put("column_statistics", columns);
        nbt.putInt("blockCount", blockCount);
        nbt.putInt("blockShouldCheckWeakPowerCount", weak);
        nbt.putInt("totalLightLevel", light);
        nbt.putInt("totalLightBlockLevel", lightBlock);

        BitSet noneAir = new BitSet(4096), collideable = new BitSet(4096), all = new BitSet(4096);
        for (int i = 0; i < 4096; i++) {
            Props p = props[cells[i]];
            if (!p.air) noneAir.set(i);
            if (p.collideable) collideable.set(i);
            all.set(i);
        }
        CompoundTag collision = new CompoundTag();
        collision.putLongArray("NONE_AIR", noneAir.toLongArray());
        collision.putLongArray("COLLIDEABLE_ONLY", collideable.toLongArray());
        collision.putLongArray("ALL", all.toLongArray());
        nbt.put("collision_data", collision);
        nbt.putBoolean("can_be_flooded", true);
        nbt.putBoolean("emits_light_based_on_full_block", false);
        return nbt;
    }

    /** C&amp;B ColumnStatistics.onBlockStateAdded for the bit at y = 0 (scena's canBeGrass is empty for other mods' blocks) */
    private static boolean canSustainGrass(BlockState s) {
        if (s.is(Blocks.SNOW) && s.getValue(SnowLayerBlock.LAYERS) == 1) return true;
        if (s.getFluidState().getAmount() == 8) return false;
        BlockGetter g = single(s);
        int i = LightEngine.getLightBlockInto(g, Blocks.GRASS_BLOCK.defaultBlockState(), POS.below(), s, POS, Direction.UP,
                s.getLightBlock(g, POS));
        return i < g.getMaxLightLevel();
    }

    /** C&amp;B's SingleBlockLevelReader without a level: the state at {@link #POS}, air elsewhere */
    private static BlockGetter single(BlockState s) {
        return new BlockGetter() {
            @Override
            public BlockEntity getBlockEntity(BlockPos pos) {
                return null;
            }

            @Override
            public BlockState getBlockState(BlockPos pos) {
                return pos.equals(POS) ? s : Blocks.AIR.defaultBlockState();
            }

            @Override
            public FluidState getFluidState(BlockPos pos) {
                return this.getBlockState(pos).getFluidState();
            }

            @Override
            public int getHeight() {
                return 384;
            }

            @Override
            public int getMinBuildHeight() {
                return -64;
            }
        };
    }
}
