package tw.com.c_trec.rtmr.mcte.world.gen;

import tw.com.c_trec.rtmr.compat.legacy.LegacyBlocks;
import tw.com.c_trec.rtmr.mcte.world.LegacyBiome;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Random;

/**
 * Caves and ravines of the MCTE pictorial generator on a {@link LegacyPrimer}, producing the same blocks as the
 * 1.12-era generator (so new chunks of converted worlds line up with the old ones), plus the block-identity helpers
 * the generator's surface code uses.
 * <p>
 * Clean-room implementation: written only from a functional specification of the required behaviour
 * (cleanroom/MCTE_terrain_spec.md). It contains no Mojang code and was written without looking at any. The random
 * draws (method, bound, order), the float / double precision and the evaluation order of every expression follow the
 * specification exactly; the result is compared block for block, so do not reorder draws or "simplify" arithmetic.
 * <p>
 * One instance per generated chunk; not thread-safe.
 */
public final class LegacyCaveCarver {
    /** the biome of a world block column */
    @FunctionalInterface
    public interface BiomeLookup {
        LegacyBiome get(int x, int z);
    }

    /** chunks around the target that may start a cave / ravine reaching into it */
    private static final int REACH_CHUNKS = 8;
    /** longest tunnel in steps */
    private static final int LONGEST = REACH_CHUNKS * 16 - 16;
    private static final float PI_F = (float) Math.PI;
    private static final float FULL_TURN_F = (float) (Math.PI * 2.0D);
    private static final float QUARTER_TURN_F = (float) (Math.PI / 2.0D);

    /** the pre-flattening blocks the carver tests against, resolved on first use (needs the registries) */
    private static final class Legacy {
        static final LegacyBlocks.LegacyBlock STONE = LegacyBlocks.byName("stone");
        static final LegacyBlocks.LegacyBlock DIRT = LegacyBlocks.byName("dirt");
        static final LegacyBlocks.LegacyBlock GRASS = LegacyBlocks.byName("grass");
        static final LegacyBlocks.LegacyBlock HARDENED_CLAY = LegacyBlocks.byName("hardened_clay");
        static final LegacyBlocks.LegacyBlock STAINED_HARDENED_CLAY = LegacyBlocks.byName("stained_hardened_clay");
        static final LegacyBlocks.LegacyBlock SANDSTONE = LegacyBlocks.byName("sandstone");
        static final LegacyBlocks.LegacyBlock RED_SANDSTONE = LegacyBlocks.byName("red_sandstone");
        static final LegacyBlocks.LegacyBlock MYCELIUM = LegacyBlocks.byName("mycelium");
        static final LegacyBlocks.LegacyBlock SNOW_LAYER = LegacyBlocks.byName("snow_layer");
        static final LegacyBlocks.LegacyBlock SAND = LegacyBlocks.byName("sand");
        static final LegacyBlocks.LegacyBlock GRAVEL = LegacyBlocks.byName("gravel");
        /** always dug by caves */
        static final LegacyBlocks.LegacyBlock[] CAVE_DIGGABLE = {STONE, DIRT, GRASS, HARDENED_CLAY, STAINED_HARDENED_CLAY,
                SANDSTONE, RED_SANDSTONE, MYCELIUM, SNOW_LAYER};
    }

    private final long worldSeed;
    private final BiomeLookup biomes;
    /** the candidate-chunk generator, reseeded for every candidate */
    private final Random chunkRandom = new Random();

    // the chunk being carved (set by each pass)
    private int targetX;
    private int targetZ;
    private LegacyPrimer primer;

    public LegacyCaveCarver(long worldSeed, BiomeLookup biomes) {
        this.worldSeed = worldSeed;
        this.biomes = biomes;
    }

    // ------------------------------------------------------------------ block identity

    /** the state is the given pre-flattening block */
    public static boolean isLegacy(BlockState state, LegacyBlocks.LegacyBlock block) {
        return block != null && LegacyBlocks.blockOf(state) == block;
    }

    /** the state is pre-flattening stone (granite, diorite, andesite included) */
    public static boolean isLegacyStone(BlockState state) {
        return isLegacy(state, Legacy.STONE);
    }

    /** same pre-flattening block; two 1.20-only states compare by their 1.20 block */
    public static boolean sameLegacyBlock(BlockState a, BlockState b) {
        LegacyBlocks.LegacyBlock la = LegacyBlocks.blockOf(a);
        LegacyBlocks.LegacyBlock lb = LegacyBlocks.blockOf(b);
        if (la == null && lb == null) {
            return a.getBlock() == b.getBlock();
        }
        return la == lb;
    }

    private static BlockState defaultOf(BlockState state) {
        LegacyBlocks.LegacyBlock legacy = LegacyBlocks.blockOf(state);
        return legacy != null ? legacy.getDefaultState() : state.getBlock().defaultBlockState();
    }

    private static boolean isWater(BlockState state) {
        return state.is(Blocks.WATER);
    }

    /** what a cave digs regardless of the biome: the listed blocks, sand / gravel unless water is above */
    private static boolean caveDiggable(BlockState cur, BlockState above) {
        LegacyBlocks.LegacyBlock legacy = LegacyBlocks.blockOf(cur);
        if (legacy == null) {
            return false;
        }
        for (LegacyBlocks.LegacyBlock b : Legacy.CAVE_DIGGABLE) {
            if (b != null && b == legacy) {
                return true;
            }
        }
        if ((Legacy.SAND != null && legacy == Legacy.SAND) || (Legacy.GRAVEL != null && legacy == Legacy.GRAVEL)) {
            return !isWater(above);
        }
        return false;
    }

    // ------------------------------------------------------------------ passes

    public void carveCaves(int chunkX, int chunkZ, LegacyPrimer primer) {
        this.forEachCandidate(chunkX, chunkZ, primer, true);
    }

    public void carveRavines(int chunkX, int chunkZ, LegacyPrimer primer) {
        this.forEachCandidate(chunkX, chunkZ, primer, false);
    }

    private void forEachCandidate(int chunkX, int chunkZ, LegacyPrimer primer, boolean caves) {
        this.targetX = chunkX;
        this.targetZ = chunkZ;
        this.primer = primer;
        Random rnd = this.chunkRandom;
        rnd.setSeed(this.worldSeed);
        long mulX = rnd.nextLong();
        long mulZ = rnd.nextLong();
        for (int cx = chunkX - REACH_CHUNKS; cx <= chunkX + REACH_CHUNKS; cx++) {
            for (int cz = chunkZ - REACH_CHUNKS; cz <= chunkZ + REACH_CHUNKS; cz++) {
                long mixed = (long) cx * mulX ^ (long) cz * mulZ ^ this.worldSeed;
                rnd.setSeed(mixed);
                if (caves) {
                    this.caveStarts(cx, cz);
                } else {
                    this.ravineStart(cx, cz);
                }
            }
        }
    }

    /** the caves a candidate chunk starts (all from one point per cave system) */
    private void caveStarts(int cx, int cz) {
        Random rnd = this.chunkRandom;
        int first = rnd.nextInt(15);
        int second = rnd.nextInt(first + 1);
        int systems = rnd.nextInt(second + 1);
        if (rnd.nextInt(7) != 0) {
            systems = 0;
        }
        for (int sys = 0; sys < systems; sys++) {
            double sx = (double) (cx * 16 + rnd.nextInt(16));
            int yBound = rnd.nextInt(120);
            double sy = (double) rnd.nextInt(yBound + 8);
            double sz = (double) (cz * 16 + rnd.nextInt(16));
            int tunnels = 1;
            if (rnd.nextInt(4) == 0) {
                long roomSeed = rnd.nextLong();
                float roomWidth = 1.0F + rnd.nextFloat() * 6.0F;
                this.caveTunnel(roomSeed, sx, sy, sz, roomWidth, 0.0F, 0.0F, -1, -1, 0.5D);
                tunnels = 1 + rnd.nextInt(4);
            }
            for (int t = 0; t < tunnels; t++) {
                float yaw = rnd.nextFloat() * FULL_TURN_F;
                float pitch = (rnd.nextFloat() - 0.5F) * 2.0F / 8.0F;
                float twice = rnd.nextFloat() * 2.0F;
                float width = twice + rnd.nextFloat();
                if (rnd.nextInt(10) == 0) {
                    float c = rnd.nextFloat();
                    float d = rnd.nextFloat();
                    width = width * (c * d * 3.0F + 1.0F);
                }
                long seed = rnd.nextLong();
                this.caveTunnel(seed, sx, sy, sz, width, yaw, pitch, 0, 0, 1.0D);
            }
        }
    }

    /** a candidate chunk starts a ravine once in 50 */
    private void ravineStart(int cx, int cz) {
        Random rnd = this.chunkRandom;
        if (rnd.nextInt(50) != 0) {
            return;
        }
        double sx = (double) (cx * 16 + rnd.nextInt(16));
        int yBound = rnd.nextInt(40);
        double sy = (double) (rnd.nextInt(yBound + 8) + 20);
        double sz = (double) (cz * 16 + rnd.nextInt(16));
        float yaw = rnd.nextFloat() * FULL_TURN_F;
        float pitch = (rnd.nextFloat() - 0.5F) * 2.0F / 8.0F;
        float twice = rnd.nextFloat() * 2.0F;
        float width = (twice + rnd.nextFloat()) * 2.0F;
        long seed = rnd.nextLong();
        this.ravineTunnel(seed, sx, sy, sz, width, yaw, pitch, 0, 0, 3.0D);
    }

    // ------------------------------------------------------------------ tunnels

    /** a random walk; start -1 = a room (carves once, at its first suitable step) */
    private void caveTunnel(long seed, double x, double y, double z, float width, float yaw, float pitch, int start, int end, double heightScale) {
        double centreX = (double) (this.targetX * 16 + 8);
        double centreZ = (double) (this.targetZ * 16 + 8);
        float turnYaw = 0.0F;
        float turnPitch = 0.0F;
        Random walk = new Random(seed);
        if (end <= 0) {
            end = LONGEST - walk.nextInt(LONGEST / 4);
        }
        boolean room = false;
        if (start == -1) {
            start = end / 2;
            room = true;
        }
        int forkStep = walk.nextInt(end / 2) + end / 4;
        boolean steep = walk.nextInt(6) == 0;

        for (int step = start; step < end; step++) {
            double radius = 1.5D + (double) (tableSinOfStep(step, end) * width);
            double halfHeight = radius * heightScale;

            float cosPitch = LegacyTerrainNoise.tableCos(pitch);
            float sinPitch = LegacyTerrainNoise.tableSin(pitch);
            x = x + (double) (LegacyTerrainNoise.tableCos(yaw) * cosPitch);
            y = y + (double) sinPitch;
            z = z + (double) (LegacyTerrainNoise.tableSin(yaw) * cosPitch);

            pitch = pitch * (steep ? 0.92F : 0.7F);
            pitch = pitch + turnPitch * 0.1F;
            yaw = yaw + turnYaw * 0.1F;
            turnPitch = turnPitch * 0.9F;
            turnYaw = turnYaw * 0.75F;
            turnPitch = turnPitch + jitter(walk, 2.0F);
            turnYaw = turnYaw + jitter(walk, 4.0F);

            if (!room && step == forkStep && width > 1.0F && end > 0) {
                long leftSeed = walk.nextLong();
                float leftWidth = walk.nextFloat() * 0.5F + 0.5F;
                this.caveTunnel(leftSeed, x, y, z, leftWidth, yaw - QUARTER_TURN_F, pitch / 3.0F, step, end, 1.0D);
                long rightSeed = walk.nextLong();
                float rightWidth = walk.nextFloat() * 0.5F + 0.5F;
                this.caveTunnel(rightSeed, x, y, z, rightWidth, yaw + QUARTER_TURN_F, pitch / 3.0F, step, end, 1.0D);
                return;
            }
            if (!room && walk.nextInt(4) == 0) {
                continue;
            }
            if (!this.canStillReach(x, z, centreX, centreZ, end - step, width)) {
                return;
            }
            if (!isNear(x, z, centreX, centreZ, radius)) {
                continue;
            }
            Box box = this.box(x, y, z, radius, halfHeight);
            if (this.waterAround(box)) {
                continue;
            }
            this.digCave(box, x, y, z, radius, halfHeight);
            if (room) {
                return;
            }
        }
    }

    /** a ravine: like a tunnel, flatter turns, a random width profile per height, jittered radii */
    private void ravineTunnel(long seed, double x, double y, double z, float width, float yaw, float pitch, int start, int end, double heightScale) {
        Random walk = new Random(seed);
        double centreX = (double) (this.targetX * 16 + 8);
        double centreZ = (double) (this.targetZ * 16 + 8);
        float turnYaw = 0.0F;
        float turnPitch = 0.0F;
        if (end <= 0) {
            end = LONGEST - walk.nextInt(LONGEST / 4);
        }
        boolean room = false;
        if (start == -1) {
            start = end / 2;
            room = true;
        }
        float[] profile = new float[256];
        float m = 1.0F;
        for (int level = 0; level < 256; level++) {
            if (level == 0 || walk.nextInt(3) == 0) {
                float a = walk.nextFloat();
                float b = walk.nextFloat();
                m = 1.0F + a * b;
            }
            profile[level] = m * m;
        }

        for (int step = start; step < end; step++) {
            double radius = 1.5D + (double) (tableSinOfStep(step, end) * width);
            double halfHeight = radius * heightScale;
            radius = radius * ((double) walk.nextFloat() * 0.25D + 0.75D);
            halfHeight = halfHeight * ((double) walk.nextFloat() * 0.25D + 0.75D);

            float cosPitch = LegacyTerrainNoise.tableCos(pitch);
            float sinPitch = LegacyTerrainNoise.tableSin(pitch);
            x = x + (double) (LegacyTerrainNoise.tableCos(yaw) * cosPitch);
            y = y + (double) sinPitch;
            z = z + (double) (LegacyTerrainNoise.tableSin(yaw) * cosPitch);

            pitch = pitch * 0.7F;
            pitch = pitch + turnPitch * 0.05F;
            yaw = yaw + turnYaw * 0.05F;
            turnPitch = turnPitch * 0.8F;
            turnYaw = turnYaw * 0.5F;
            turnPitch = turnPitch + jitter(walk, 2.0F);
            turnYaw = turnYaw + jitter(walk, 4.0F);

            if (!room && walk.nextInt(4) == 0) {
                continue;
            }
            if (!this.canStillReach(x, z, centreX, centreZ, end - step, width)) {
                return;
            }
            if (!isNear(x, z, centreX, centreZ, radius)) {
                continue;
            }
            Box box = this.box(x, y, z, radius, halfHeight);
            if (this.waterAround(box)) {
                continue;
            }
            this.digRavine(box, x, y, z, radius, halfHeight, profile);
            if (room) {
                return;
            }
        }
    }

    /** sin(pi * step / end) through the table, in float */
    private static float tableSinOfStep(int step, int end) {
        float angle = (float) step * PI_F / (float) end;
        return LegacyTerrainNoise.tableSin(angle);
    }

    /** (a - b) * c * scale from three draws */
    private static float jitter(Random walk, float scale) {
        float a = walk.nextFloat();
        float b = walk.nextFloat();
        float c = walk.nextFloat();
        return (a - b) * c * scale;
    }

    /** false once the remaining steps cannot bring the walk back within reach of the target chunk */
    private boolean canStillReach(double x, double z, double centreX, double centreZ, int remainingSteps, float width) {
        double dx = x - centreX;
        double dz = z - centreZ;
        double rem = (double) remainingSteps;
        float limitF = width + 2.0F + 16.0F;
        double limit = (double) limitF;
        return !(dx * dx + dz * dz - rem * rem > limit * limit);
    }

    private static boolean isNear(double x, double z, double centreX, double centreZ, double radius) {
        double margin = radius * 2.0D;
        return x >= centreX - 16.0D - margin && z >= centreZ - 16.0D - margin
                && x <= centreX + 16.0D + margin && z <= centreZ + 16.0D + margin;
    }

    // ------------------------------------------------------------------ box, water, digging

    /** the local block range one step may touch: x / z half-open, y the clamped bounds */
    private record Box(int x0, int x1, int y0, int y1, int z0, int z1) {
    }

    private Box box(double x, double y, double z, double radius, double halfHeight) {
        int baseX = this.targetX * 16;
        int baseZ = this.targetZ * 16;
        int x0 = LegacyTerrainNoise.floorInt(x - radius) - baseX - 1;
        int x1 = LegacyTerrainNoise.floorInt(x + radius) - baseX + 1;
        int y0 = LegacyTerrainNoise.floorInt(y - halfHeight) - 1;
        int y1 = LegacyTerrainNoise.floorInt(y + halfHeight) + 1;
        int z0 = LegacyTerrainNoise.floorInt(z - radius) - baseZ - 1;
        int z1 = LegacyTerrainNoise.floorInt(z + radius) - baseZ + 1;
        if (x0 < 0) x0 = 0;
        if (x1 > 16) x1 = 16;
        if (y0 < 1) y0 = 1;
        if (y1 > 248) y1 = 248;
        if (z0 < 0) z0 = 0;
        if (z1 > 16) z1 = 16;
        return new Box(x0, x1, y0, y1, z0, z1);
    }

    /** water on the box's shell: the full height of the side columns, the cells just above / below the inner ones */
    private boolean waterAround(Box b) {
        int top = b.y1 + 1;
        int bottom = b.y0 - 1;
        for (int lx = b.x0; lx < b.x1; lx++) {
            for (int lz = b.z0; lz < b.z1; lz++) {
                boolean side = lx == b.x0 || lx == b.x1 - 1 || lz == b.z0 || lz == b.z1 - 1;
                for (int ly = top; ly >= bottom; ly--) {
                    if (!side && ly != top && ly != bottom) {
                        continue;
                    }
                    if (ly < 0 || ly >= 256) {
                        continue;
                    }
                    if (isWater(this.primer.getBlockState(lx, ly, lz))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean grassTopBiome(LegacyBiome biome) {
        return biome.is("beaches") || biome.is("desert");
    }

    private static boolean ravineExceptionBiome(LegacyBiome biome) {
        return biome.is("beaches") || biome.is("desert") || biome.is("mushroom_island") || biome.is("mushroom_island_shore");
    }

    private void digCave(Box b, double x, double y, double z, double radius, double halfHeight) {
        LegacyPrimer p = this.primer;
        int baseX = this.targetX * 16;
        int baseZ = this.targetZ * 16;
        for (int lx = b.x0; lx < b.x1; lx++) {
            double nx = ((double) (lx + baseX) + 0.5D - x) / radius;
            for (int lz = b.z0; lz < b.z1; lz++) {
                double nz = ((double) (lz + baseZ) + 0.5D - z) / radius;
                boolean topFound = false;
                if (!(nx * nx + nz * nz < 1.0D)) {
                    continue;
                }
                for (int ly = b.y1; ly > b.y0; ly--) {
                    double ny = ((double) (ly - 1) + 0.5D - y) / halfHeight;
                    if (!(ny > -0.7D && nx * nx + ny * ny + nz * nz < 1.0D)) {
                        continue;
                    }
                    BlockState cur = p.getBlockState(lx, ly, lz);
                    BlockState above = p.getBlockState(lx, ly + 1, lz);
                    LegacyBiome biome = this.biomes.get(lx + baseX, lz + baseZ);
                    if (grassTopBiome(biome) && isLegacy(cur, Legacy.GRASS)) {
                        topFound = true;
                    }
                    BlockState top = biome.topBlock;
                    BlockState filler = biome.fillerBlock;
                    if (caveDiggable(cur, above) || sameLegacyBlock(cur, top) || sameLegacyBlock(cur, filler)) {
                        this.dig(lx, ly, lz, topFound, top, filler);
                    }
                }
            }
        }
    }

    private void digRavine(Box b, double x, double y, double z, double radius, double halfHeight, float[] profile) {
        LegacyPrimer p = this.primer;
        int baseX = this.targetX * 16;
        int baseZ = this.targetZ * 16;
        for (int lx = b.x0; lx < b.x1; lx++) {
            double nx = ((double) (lx + baseX) + 0.5D - x) / radius;
            for (int lz = b.z0; lz < b.z1; lz++) {
                double nz = ((double) (lz + baseZ) + 0.5D - z) / radius;
                boolean topFound = false;
                if (!(nx * nx + nz * nz < 1.0D)) {
                    continue;
                }
                for (int ly = b.y1; ly > b.y0; ly--) {
                    double ny = ((double) (ly - 1) + 0.5D - y) / halfHeight;
                    if (!((nx * nx + nz * nz) * (double) profile[ly - 1] + ny * ny / 6.0D < 1.0D)) {
                        continue;
                    }
                    BlockState cur = p.getBlockState(lx, ly, lz);
                    LegacyBiome biome = this.biomes.get(lx + baseX, lz + baseZ);
                    boolean exception = ravineExceptionBiome(biome);
                    if (exception && isLegacy(cur, Legacy.GRASS)) {
                        topFound = true;
                    }
                    BlockState top = exception ? Blocks.GRASS_BLOCK.defaultBlockState() : biome.topBlock;
                    BlockState filler = exception ? Blocks.DIRT.defaultBlockState() : biome.fillerBlock;
                    if (isLegacy(cur, Legacy.STONE) || sameLegacyBlock(cur, top) || sameLegacyBlock(cur, filler)) {
                        this.dig(lx, ly, lz, topFound, top, filler);
                    }
                }
            }
        }
    }

    /** lava at y 10 and below, else air; a filler block uncovered below a removed grass top becomes the top block */
    private void dig(int lx, int ly, int lz, boolean topFound, BlockState top, BlockState filler) {
        LegacyPrimer p = this.primer;
        if (ly - 1 < 10) {
            p.setBlockState(lx, ly, lz, Blocks.LAVA.defaultBlockState());
            return;
        }
        p.setBlockState(lx, ly, lz, Blocks.AIR.defaultBlockState());
        if (topFound && sameLegacyBlock(p.getBlockState(lx, ly - 1, lz), filler)) {
            p.setBlockState(lx, ly - 1, lz, defaultOf(top));
        }
    }
}
