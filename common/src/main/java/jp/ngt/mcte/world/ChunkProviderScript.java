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

package jp.ngt.mcte.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.random.WeightedRandomList;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.structure.StructureSet;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.stream.Stream;

/**
 * World type "script" (1.12 {@code WorldTypeScript#getChunkGenerator}): stone where the mandelbox iteration at
 * (x, y, z) * 1e-5 escapes late (y 0..127), biome OCEAN, nothing populated, no structures, no mob spawns.
 * port: generated exactly as 1.12 (double math, {@code Vec3d#lengthVector} through the float {@code MathHelper.sqrt}).
 */
public class ChunkProviderScript extends ChunkGenerator {
    public static final Codec<ChunkProviderScript> CODEC = RecordCodecBuilder.create(i -> i.group(
                    BiomeSource.CODEC.fieldOf("biome_source").forGetter(ChunkGenerator::getBiomeSource))
            .apply(i, i.stable(ChunkProviderScript::new)));

    private static final BlockState STONE = Blocks.STONE.defaultBlockState();

    public ChunkProviderScript(BiomeSource biomeSource) {
        super(biomeSource);
    }

    @Override
    protected Codec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    /** 1.12 WorldTypeScript#getMinimumSpawnHeight */
    @Override
    public int getSpawnHeight(LevelHeightAccessor level) {
        return 150;
    }

    @Override
    public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> lookup, RandomState randomState, long seed) {
        // 1.12: generateStructures false, recreateStructures empty
        return ChunkGeneratorStructureState.createForFlat(randomState, seed, this.biomeSource, Stream.empty());
    }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Executor executor, Blender blender, RandomState randomState, StructureManager structureManager, ChunkAccess chunk) {
        int x = chunk.getPos().getMinBlockX();
        int z = chunk.getPos().getMinBlockZ();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        Heightmap ocean = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
        Heightmap surface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        for (int i = 0; i < 16; ++i) {
            for (int j = 0; j < 16; ++j) {
                for (int k = 0; k < 128; ++k) {
                    //初期C値をYで変化させる
                    double m = mandelbox(x + i, k, z + j);
                    if (m >= 0.5D && !chunk.isOutsideBuildHeight(k)) {
                        chunk.setBlockState(pos.set(x + i, k, z + j), STONE, false);
                        ocean.update(i, k, j, STONE);
                        surface.update(i, k, j, STONE);
                    }
                }
            }
        }
        return CompletableFuture.completedFuture(chunk);
    }

    //バニラの生成最大値は30000000
    //16777216
    protected static final double RANGE = 1.0D / 100000.0D;

    /** 1.12 MathHelper.sqrt(double) returns a float */
    private static double length(double x, double y, double z) {
        return (double) (float) Math.sqrt(x * x + y * y + z * z);
    }

    //クソ重い
    public static double mandelbox(int x, int y, int z) {
        double x2 = (double) x * RANGE;
        double y2 = (double) y * RANGE;
        double z2 = (double) z * RANGE;

        double limit = 5.0D;
        double r = 0.5D;
        double s = 1.5D;
        int maxCount = 256;
        double vx = 0.0D, vy = 0.0D, vz = 0.0D;
        for (int count = 0; count < maxCount; ++count) {
            double xd = vx;
            double yd = vy;
            double zd = vz;
            if (xd > 1.0D) {
                xd = 2.0D - xd;
            } else if (xd < -1.0D) {
                xd = -2.0D - xd;
            }

            if (yd > 1.0D) {
                yd = 2.0D - yd;
            } else if (yd < -1.0D) {
                yd = -2.0D - yd;
            }

            if (zd > 1.0D) {
                zd = 2.0D - zd;
            } else if (yd < -1.0D) { // 1.12 checks yd here (kept)
                zd = -2.0D - zd;
            }

            vx = xd;
            vy = yd;
            vz = zd;

            double len = length(vx, vy, vz);

            if (len > 0.0D) {
                double l2 = len;
                if (len < r) {
                    l2 = len / (r * r);
                } else if (len < 1.0D) {
                    l2 = 1.0D / len;
                }
                double f = l2 / len;
                vx = vx * f;
                vy = vy * f;
                vz = vz * f;
            }

            vx = vx * s + x2;
            vy = vy * s + y2;
            vz = vz * s + z2;

            if (length(vx, vy, vz) > limit) {
                return (double) count / (double) maxCount;
            }
        }
        return 1.0D;
    }

    @Override
    public void applyCarvers(WorldGenRegion region, long seed, RandomState randomState, BiomeManager biomeManager, StructureManager structureManager, ChunkAccess chunk, GenerationStep.Carving step) {
    }

    @Override
    public void buildSurface(WorldGenRegion region, StructureManager structureManager, RandomState randomState, ChunkAccess chunk) {
    }

    /** 1.12 populate: nothing */
    @Override
    public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structureManager) {
    }

    @Override
    public void spawnOriginalMobs(WorldGenRegion region) {
    }

    /** 1.12 getPossibleCreatures: empty list */
    @Override
    public WeightedRandomList<MobSpawnSettings.SpawnerData> getMobsAt(Holder<Biome> biome, StructureManager structureManager, MobCategory category, BlockPos pos) {
        return WeightedRandomList.create();
    }

    @Override
    public int getGenDepth() {
        return 384;
    }

    @Override
    public int getSeaLevel() {
        return 63;
    }

    @Override
    public int getMinY() {
        return -64;
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState randomState) {
        for (int y = 127; y >= 0; --y) {
            if (mandelbox(x, y, z) >= 0.5D && type.isOpaque().test(STONE)) return Math.max(level.getMinBuildHeight(), y + 1);
        }
        return level.getMinBuildHeight();
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState randomState) {
        BlockState[] out = new BlockState[level.getHeight()];
        for (int i = 0; i < out.length; i++) {
            int y = level.getMinBuildHeight() + i;
            out[i] = y >= 0 && y < 128 && mandelbox(x, y, z) >= 0.5D ? STONE : Blocks.AIR.defaultBlockState();
        }
        return new NoiseColumn(level.getMinBuildHeight(), out);
    }

    @Override
    public void addDebugScreenInfo(List<String> list, RandomState randomState, BlockPos pos) {
        list.add("MCTE script (mandelbox)");
    }
}
