package tw.com.c_trec.rtmr.mcte.world.gen;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * port: 1.12 {@code ChunkPrimer} (16 x 256 x 16, index {@code x << 12 | z << 8 | y}). The index is kept exactly,
 * including what it does with out-of-range arguments: 1.12 MCTE's pictorial generator calls
 * {@code setBlockState(x, z, height)} (y and z swapped), which this reproduces bit for bit.
 */
public final class LegacyPrimer {
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private final BlockState[] data = new BlockState[65536];

    private static int index(int x, int y, int z) {
        return x << 12 | z << 8 | y;
    }

    public BlockState getBlockState(int x, int y, int z) {
        BlockState s = this.data[index(x, y, z)];
        return s == null ? AIR : s;
    }

    public void setBlockState(int x, int y, int z, BlockState state) {
        this.data[index(x, y, z)] = state;
    }

    /** the primer's index in the 1.7.10 Block[] layout ({@code (x * 16 + z) * 256 + y}, identical numbers) */
    public BlockState get(int index) {
        BlockState s = this.data[index];
        return s == null ? AIR : s;
    }

    public void set(int index, BlockState state) {
        this.data[index] = state;
    }

    /** highest non-air y of a column + 1 (0 when empty) for the heightmap type */
    public int height(int x, int z, Heightmap.Types type) {
        for (int y = 255; y >= 0; --y) {
            BlockState s = this.data[index(x, y, z)];
            if (s != null && type.isOpaque().test(s)) return y + 1;
        }
        return 0;
    }

    public BlockState[] column(int x, int z) {
        BlockState[] out = new BlockState[256];
        for (int y = 0; y < 256; ++y) out[y] = this.getBlockState(x, y, z);
        return out;
    }

    /** 1.12 {@code new Chunk(world, primer, x, z)}: copy every non-air block (y 0..255) into the 1.20 chunk */
    public void copyTo(ChunkAccess chunk) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        Heightmap ocean = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
        Heightmap surface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        int baseX = chunk.getPos().getMinBlockX();
        int baseZ = chunk.getPos().getMinBlockZ();
        for (int x = 0; x < 16; ++x) {
            for (int z = 0; z < 16; ++z) {
                for (int y = 0; y < 256; ++y) {
                    BlockState s = this.data[index(x, y, z)];
                    if (s == null || s.isAir()) continue;
                    if (chunk.isOutsideBuildHeight(y)) continue;
                    chunk.setBlockState(pos.set(baseX + x, y, baseZ + z), s, false);
                    ocean.update(x, y, z, s);
                    surface.update(x, y, z, s);
                }
            }
        }
    }
}
