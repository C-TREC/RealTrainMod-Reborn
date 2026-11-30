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

import tw.com.c_trec.rtmr.mcte.world.LegacyBiome;
import tw.com.c_trec.rtmr.mcte.world.MCTEWorldGen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import tw.com.c_trec.rtmr.mcte.world.gen.LegacyCaveCarver;
import tw.com.c_trec.rtmr.mcte.world.gen.LegacyTerrainNoise;
import tw.com.c_trec.rtmr.mcte.world.gen.LegacyPrimer;
import tw.com.c_trec.rtmr.compat.legacy.LegacyBlocks;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import net.minecraft.world.level.levelgen.structure.StructureSet;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.stream.Stream;

/**
 * The pictorial world's chunk generator (1.12 {@code WorldTypePictorial#getChunkGenerator}).
 * <ul>
 * <li>With a terrain image: the 1.12 MCTE generator, reproduced block for block — base terrain from the image,
 * 1.12 {@code genBiomeTerrain} surface + bedrock (1.12 noise, 1.12 chunk random), and when map features are on the
 * 1.12 caves and ravines. layout "1.12.2" = AppleExtended's code (including its swapped
 * {@code ChunkPrimer.setBlockState(x, z, y)} call: terrain in y 0..15; kept for converted 1.12 worlds so their new chunks match), "1.7.10" =
 * KaizPatchX's (the Block[] version; caves always): converted 1.7.10 worlds and, by the user decision of 2026-11-13, every new
 * world (preset / GUI). A missing field means "1.12.2" (the codec default; new worlds always store "1.7.10").</li>
 * <li>Without one: 1.12 fell back to the vanilla overworld generator; here the 1.20 overworld noise generator
 * (a NoiseBasedChunkGenerator delegate with its own RandomState: 1.20 gives non-noise generators a dummy one), with this world's biome provider.</li>
 * </ul>
 * Structures, decoration (ores, trees, lakes, dungeons...), mob spawning use 1.20's systems (1.12's MapGenStructure /
 * BiomeDecorator do not exist): structure sets are limited to the ones 1.12 pictorial worlds had (villages,
 * mineshafts, strongholds, temples / witch huts / igloos).
 */
public class ChunkProviderPictorialCustom extends ChunkGenerator {
    public static final String LAYOUT_1122 = "1.12.2";
    public static final String LAYOUT_1710 = "1.7.10";

    public static final Codec<ChunkProviderPictorialCustom> CODEC = RecordCodecBuilder.create(i -> i.group(
                    RegistryOps.retrieveGetter(Registries.BIOME),
                    RegistryOps.retrieveGetter(Registries.NOISE),
                    NoiseGeneratorSettings.CODEC.fieldOf("settings").forGetter(g -> g.delegate.generatorSettings()),
                    Codec.STRING.optionalFieldOf("options", "").forGetter(g -> g.options),
                    Codec.STRING.optionalFieldOf("layout", LAYOUT_1122).forGetter(g -> g.layout))
            .apply(i, i.stable(ChunkProviderPictorialCustom::new)));

    /** structure sets a 1.12 pictorial world generated (MapGenVillage / Mineshaft / Stronghold / ScatteredFeature) */
    private static final Set<ResourceLocation> LEGACY_STRUCTURE_SETS = Set.of(
            new ResourceLocation("villages"), new ResourceLocation("mineshafts"), new ResourceLocation("strongholds"),
            new ResourceLocation("desert_pyramids"), new ResourceLocation("jungle_temples"), new ResourceLocation("swamp_huts"),
            new ResourceLocation("igloos"));

    /** 1.12 World#getSeaLevel (WorldServer: always 63), used by genBiomeTerrain */
    private static final int WORLD_SEA_LEVEL = 63;
    private static final BlockState BEDROCK = Blocks.BEDROCK.defaultBlockState();
    private static final BlockState WATER = Blocks.WATER.defaultBlockState();
    private static final BlockState ICE = Blocks.ICE.defaultBlockState();
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();
    private static final BlockState GRAVEL = Blocks.GRAVEL.defaultBlockState();
    private static final BlockState SANDSTONE = Blocks.SANDSTONE.defaultBlockState();
    private static final BlockState RED_SANDSTONE = Blocks.RED_SANDSTONE.defaultBlockState();

    /** the 1.20 overworld generator, used without a terrain image (1.12 ChunkGeneratorOverworld) */
    private final NoiseBasedChunkGenerator delegate;
    private final HolderGetter<NormalNoise.NoiseParameters> noises;
    private volatile RandomState noiseState;
    final String options;
    final String layout;
    private final ChunkManagerPictorialCustom pictorialBiomes;
    private volatile long seed;
    private volatile LegacyTerrainNoise.SimplexOctaves stoneNoiseGen;
    private final Map<Long, LegacyPrimer> primers = new LinkedHashMap<>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, LegacyPrimer> eldest) {
            return this.size() > 64;
        }
    };

    public ChunkProviderPictorialCustom(HolderGetter<Biome> biomes, HolderGetter<NormalNoise.NoiseParameters> noises, Holder<NoiseGeneratorSettings> settings, String options, String layout) {
        this(new ChunkManagerPictorialCustom(biomes, options), noises, settings, options, layout);
    }

    private ChunkProviderPictorialCustom(ChunkManagerPictorialCustom biomeSource, HolderGetter<NormalNoise.NoiseParameters> noises, Holder<NoiseGeneratorSettings> settings, String options, String layout) {
        super(biomeSource);
        this.delegate = new NoiseBasedChunkGenerator(biomeSource, settings);
        this.noises = noises;
        this.pictorialBiomes = biomeSource;
        this.options = options == null ? "" : options;
        this.layout = LAYOUT_1710.equals(layout) ? LAYOUT_1710 : LAYOUT_1122;
    }

    @Override
    protected Codec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    public WorldData worldData() {
        return this.pictorialBiomes.worldData();
    }

    /** a terrain image: the MCTE generator; else the vanilla one (1.12 ChunkGeneratorOverworld) */
    public boolean hasTerrain() {
        WorldData data = this.worldData();
        return data != null && data.getWorldGenerator() != null && data.getWorldGenerator().hasTerrainData();
    }

    public String options() {
        return this.options;
    }

    public String layout() {
        return this.layout;
    }

    public boolean is1710() {
        return this.layout == LAYOUT_1710;
    }

    // ------------------------------------------------------------------ world type values

    /** 1.12 WorldTypePictorial#getMinimumSpawnHeight = (int) getHorizon + 1, horizon = mcte.cfg seaLevel or 63 */
    @Override
    public int getSpawnHeight(LevelHeightAccessor level) {
        WorldData data = this.worldData();
        return (data != null ? data.seaLevel : 63) + 1;
    }

    @Override
    public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> lookup, RandomState randomState, long seed) {
        this.seed = seed;
        this.noiseState = RandomState.create(this.delegate.generatorSettings().value(), this.noises, seed);
        if (!this.hasTerrain()) {
            return super.createState(lookup, this.noiseState, seed);
        }
        HolderLookup<StructureSet> legacy = new HolderLookup.Delegate<>(lookup) {
            @Override
            public Stream<Holder.Reference<StructureSet>> listElements() {
                return this.parent.listElements().filter(h -> LEGACY_STRUCTURE_SETS.contains(h.key().location()));
            }
        };
        return ChunkGeneratorStructureState.createForNormal(randomState, seed, this.biomeSource, legacy);
    }

    // ------------------------------------------------------------------ generation

    @Override
    public CompletableFuture<ChunkAccess> createBiomes(Executor executor, RandomState randomState, Blender blender, StructureManager structureManager, ChunkAccess chunk) {
        if (!this.hasTerrain()) {
            return this.delegate.createBiomes(executor, this.noise(randomState), blender, structureManager, chunk);
        }
        return CompletableFuture.supplyAsync(Util.wrapThreadWithTaskName("init_biomes", () -> {
            chunk.fillBiomesFromNoise(this.biomeSource, randomState.sampler());
            return chunk;
        }), Util.backgroundExecutor());
    }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Executor executor, Blender blender, RandomState randomState, StructureManager structureManager, ChunkAccess chunk) {
        if (!this.hasTerrain()) {
            return this.delegate.fillFromNoise(executor, blender, this.noise(randomState), structureManager, chunk);
        }
        ChunkPos pos = chunk.getPos();
        this.primer(pos.x, pos.z).copyTo(chunk);
        return CompletableFuture.completedFuture(chunk);
    }

    @Override
    public void buildSurface(WorldGenRegion region, StructureManager structureManager, RandomState randomState, ChunkAccess chunk) {
        if (!this.hasTerrain()) {
            this.delegate.buildSurface(region, structureManager, this.noise(randomState), chunk);
        }
        // MCTE: genBiomeTerrain ran with the base terrain (fillFromNoise), as in 1.12 generateChunk
    }

    @Override
    public void applyCarvers(WorldGenRegion region, long seed, RandomState randomState, BiomeManager biomeManager, StructureManager structureManager, ChunkAccess chunk, GenerationStep.Carving step) {
        if (!this.hasTerrain()) {
            this.delegate.applyCarvers(region, seed, this.noise(randomState), biomeManager, structureManager, chunk, step);
        }
        // MCTE: 1.12 MapGenCaves / MapGenRavine ran on the primer (fillFromNoise)
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState randomState) {
        if (!this.hasTerrain()) {
            return this.delegate.getBaseHeight(x, z, type, level, this.noise(randomState));
        }
        return Math.max(level.getMinBuildHeight(), this.primer(x >> 4, z >> 4).height(x & 15, z & 15, type));
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState randomState) {
        if (!this.hasTerrain()) {
            return this.delegate.getBaseColumn(x, z, level, this.noise(randomState));
        }
        BlockState[] col = this.primer(x >> 4, z >> 4).column(x & 15, z & 15);
        BlockState[] out = new BlockState[level.getHeight()];
        for (int i = 0; i < out.length; i++) {
            int y = level.getMinBuildHeight() + i;
            out[i] = y >= 0 && y < 256 ? col[y] : Blocks.AIR.defaultBlockState();
        }
        return new NoiseColumn(level.getMinBuildHeight(), out);
    }

    @Override
    public void addDebugScreenInfo(List<String> list, RandomState randomState, BlockPos pos) {
        if (!this.hasTerrain()) {
            this.delegate.addDebugScreenInfo(list, this.noise(randomState), pos);
        }
        LegacyBiome b = this.pictorialBiomes.getLegacyBiome(pos.getX(), pos.getZ());
        list.add("MCTE pictorial " + (this.hasTerrain() ? "layout " + this.layout : "(no terrain image: vanilla)") + " biome " + b.cfgName);
    }

    /** the overworld noise RandomState of this world (the level's own is a dummy for a non-noise generator) */
    private RandomState noise(RandomState given) {
        RandomState s = this.noiseState;
        return s != null ? s : given;
    }

    @Override
    public void spawnOriginalMobs(WorldGenRegion region) {
        this.delegate.spawnOriginalMobs(region);
    }

    @Override
    public int getGenDepth() {
        return this.delegate.getGenDepth();
    }

    @Override
    public int getSeaLevel() {
        return this.delegate.getSeaLevel();
    }

    @Override
    public int getMinY() {
        return this.delegate.getMinY();
    }

    // ------------------------------------------------------------------ 1.12 MCTE generation on a primer

    /** the chunk as 1.12 generateChunk built it (base, surface, caves): cached for base-height queries */
    public LegacyPrimer primer(int chunkX, int chunkZ) {
        long key = ChunkPos.asLong(chunkX, chunkZ);
        synchronized (this.primers) {
            LegacyPrimer p = this.primers.get(key);
            if (p != null) return p;
        }
        LegacyPrimer p = this.generatePrimer(chunkX, chunkZ, MCTEWorldGen.mapFeatures());
        synchronized (this.primers) {
            this.primers.put(key, p);
        }
        return p;
    }

    private LegacyTerrainNoise.SimplexOctaves stoneNoise() {
        LegacyTerrainNoise.SimplexOctaves p = this.stoneNoiseGen;
        if (p == null) {
            // 1.12 constructor: new Random(seed); noiseOct0 (16), noiseOct1 (16), noiseOct2 (8), noisePer0 (4 simplex)
            Random rand = new Random(this.seed);
            LegacyTerrainNoise.consumeOctaveNoise(rand, 16);
            LegacyTerrainNoise.consumeOctaveNoise(rand, 16);
            LegacyTerrainNoise.consumeOctaveNoise(rand, 8);
            this.stoneNoiseGen = p = new LegacyTerrainNoise.SimplexOctaves(rand, 4);
        }
        return p;
    }

    public LegacyPrimer generatePrimer(int x, int z, boolean mapFeatures) {
        WorldData data = this.worldData();
        Random rand = new Random((long) x * 341873128712L + (long) z * 132897987541L);
        LegacyPrimer primer = new LegacyPrimer();
        if (this.is1710()) {
            this.setBlocksInChunk1710(data, x, z, primer);
        } else {
            this.setBlocksInChunk(data, x, z, primer);
        }
        LegacyBiome[] biomes = this.getBiomesForGeneration(x * 16, z * 16);
        this.replaceBlocksForBiome(data, x, z, primer, biomes, rand);
        // 1.12: caves / ravines only with map features; 1.7.10 (KaizPatchX): always
        if (mapFeatures || this.is1710()) {
            LegacyCaveCarver gen = new LegacyCaveCarver(this.seed, this.pictorialBiomes::getLegacyBiome);
            gen.carveCaves(x, z, primer);
            gen.carveRavines(x, z, primer);
        }
        return primer;
    }

    /** 1.12 BiomeProvider#getBiomesForGeneration(.., x, z, 16, 16): index i * 16 + j = biome at (x + j, z + i) */
    private LegacyBiome[] getBiomesForGeneration(int x, int z) {
        LegacyBiome[] out = new LegacyBiome[256];
        for (int i = 0; i < 16; ++i) {
            for (int j = 0; j < 16; ++j) {
                out[i * 16 + j] = this.pictorialBiomes.getLegacyBiome(x + j, z + i);
            }
        }
        return out;
    }

    /**
     * 地形のベースと海の生成 (1.12.2 AppleExtended). Kept as written: {@code setBlockState(i, j, k)} is
     * (x, y = z index, z = height) — "jとk逆では?(動作未確認)" — so the 1.12 terrain lands in y 0..15.
     */
    private void setBlocksInChunk(WorldData data, int par1, int par2, LegacyPrimer par3) {
        int x = par1 << 4;
        int z = par2 << 4;
        BlockState base = data.baseBlock;
        for (int i = 0; i < 16; ++i) {
            for (int j = 0; j < 16; ++j) {
                int height = data.getWorldGenerator().getHeight(x + i, z + j);
                int y = height;
                if (data.seaLevel > y) {
                    y = data.seaLevel;
                }
                for (int k = 0; k < y; ++k) {
                    if (k < height) {
                        //jとk逆では?(動作未確認)
                        par3.setBlockState(i, j, k, base);
                    } else {
                        par3.setBlockState(i, j, k, WATER);
                    }
                }
            }
        }
    }

    /** 1.7.10 KaizPatchX func_147424_a: {@code par3[k + j * 256 + i * 4096]} = (x i, z j, y k) */
    private void setBlocksInChunk1710(WorldData data, int par1, int par2, LegacyPrimer par3) {
        int x = par1 << 4;
        int z = par2 << 4;
        BlockState base = data.baseBlock;
        for (int i = 0; i < 16; ++i) {
            for (int j = 0; j < 16; ++j) {
                int height = data.getWorldGenerator().getHeight(x + i, z + j);
                int y = height;
                if (data.seaLevel > y) {
                    y = data.seaLevel;
                }
                for (int k = 0; k < y; ++k) {
                    if (k > 255) break; // 1.7.10: seaLevel 256 would index the next column (never reached: y <= 255 after clamp? kept safe)
                    par3.set(k + j * 256 + i * 4096, k < height ? base : WATER);
                }
            }
        }
    }

    /** 岩盤の生成もここで行われる */
    private void replaceBlocksForBiome(WorldData data, int par1, int par2, LegacyPrimer par4, LegacyBiome[] par5, Random rand) {
        double d0 = 0.03125D;
        double[] stoneNoise = this.stoneNoise().region(null, (double) (par1 * 16), (double) (par2 * 16), 16, 16, d0 * 2.0D, d0 * 2.0D, 1.0D);
        for (int k = 0; k < 16; ++k) {
            for (int l = 0; l < 16; ++l) {
                LegacyBiome biome = par5[l + k * 16];
                if (this.is1710()) {
                    this.genBiomeTerrain1710(data, biome, rand, par4, par1 * 16 + k, par2 * 16 + l, stoneNoise[l + k * 16]);
                } else {
                    this.genBiomeTerrain(biome, rand, par4, par1 * 16 + k, par2 * 16 + l, stoneNoise[l + k * 16]);
                }
            }
        }
    }

    /** 1.12.2 genBiomeTerrain (replaces Blocks.STONE only, world sea level 63) */
    private void genBiomeTerrain(LegacyBiome biome, Random rand, LegacyPrimer primer, int x, int z, double noise) {
        int i = WORLD_SEA_LEVEL;
        BlockState iblockstate = biome.topBlock;
        BlockState iblockstate1 = biome.fillerBlock;
        int j = -1;
        int k = (int) (noise / 3.0D + 3.0D + rand.nextDouble() * 0.25D);
        int l = x & 15;
        int i1 = z & 15;

        for (int j1 = 255; j1 >= 0; --j1) {
            if (j1 <= rand.nextInt(5)) {
                primer.setBlockState(i1, j1, l, BEDROCK);
            } else {
                BlockState iblockstate2 = primer.getBlockState(i1, j1, l);

                if (iblockstate2.isAir()) {
                    j = -1;
                } else if (LegacyCaveCarver.isLegacyStone(iblockstate2)) {
                    if (j == -1) {
                        if (k <= 0) {
                            iblockstate = null;
                            iblockstate1 = STONE;
                        } else if (j1 >= i - 4 && j1 <= i + 1) {
                            iblockstate = biome.topBlock;
                            iblockstate1 = biome.fillerBlock;
                        }

                        if (j1 < i && (iblockstate == null || iblockstate.isAir())) {
                            // biome.getTemperature(pos): y < 64 -> the base temperature
                            if (biome.temperature < 0.15F) {
                                iblockstate = ICE;
                            } else {
                                iblockstate = WATER;
                            }
                        }

                        j = k;

                        if (j1 >= i - 1) {
                            primer.setBlockState(i1, j1, l, iblockstate); // null = air (1.12 primer id -1)
                        } else if (j1 < i - 7 - k) {
                            iblockstate = null;
                            iblockstate1 = STONE;
                            primer.setBlockState(i1, j1, l, GRAVEL);
                        } else {
                            primer.setBlockState(i1, j1, l, iblockstate1);
                        }
                    } else if (j > 0) {
                        --j;
                        primer.setBlockState(i1, j1, l, iblockstate1);

                        if (j == 0 && LegacyBlocks.blockOf(iblockstate1) == LegacyBlocks.byName("sand")) {
                            j = rand.nextInt(4) + Math.max(0, j1 - 63);
                            iblockstate1 = iblockstate1.is(Blocks.RED_SAND) ? RED_SANDSTONE : SANDSTONE;
                        }
                    }
                }
            }
        }
    }

    /** 1.7.10 KaizPatchX genBiomeTerrain (replaces the base block, sea level from mcte.cfg) */
    private void genBiomeTerrain1710(WorldData data, LegacyBiome biome, Random random, LegacyPrimer blocks, int x, int z, double noise) {
        BlockState block = biome.topBlock;
        BlockState block1 = biome.fillerBlock;
        int k = -1;
        int l = (int) (noise / 3.0D + 3.0D + random.nextDouble() * 0.25D);
        int x0 = x & 15;
        int z0 = z & 15;
        int k1 = 256;
        int sea = data.seaLevel;
        BlockState base = data.baseBlock;

        for (int i = 255; i >= 0; --i) {
            int i2 = (z0 * 16 + x0) * k1 + i;

            if (i <= random.nextInt(5)) {
                blocks.set(i2, BEDROCK);
            } else {
                BlockState block2 = blocks.get(i2);

                if (!block2.isAir()) {
                    if (LegacyCaveCarver.sameLegacyBlock(block2, base)) {
                        if (k == -1) {
                            if (l <= 0) {
                                block = null;
                                block1 = base;
                            } else if (i >= sea - 4 && i <= sea + 1) {
                                block = biome.topBlock;
                                block1 = biome.fillerBlock;
                            }

                            if (i < sea && (block == null || block.isAir())) {
                                if (temperature1710(biome, x, i, z) < 0.15F) {
                                    block = ICE;
                                } else {
                                    block = WATER;
                                }
                            }

                            k = l;

                            if (i >= sea - 1) {
                                blocks.set(i2, block);
                            } else if (i < sea - 7 - l) {
                                block = null;
                                block1 = base;
                                blocks.set(i2, GRAVEL);
                            } else {
                                blocks.set(i2, block1);
                            }
                        } else if (k > 0) {
                            --k;
                            blocks.set(i2, block1);

                            if (k == 0 && block1.is(Blocks.SAND)) {
                                k = random.nextInt(4) + Math.max(0, i - sea);
                                block1 = SANDSTONE;
                            }
                        }
                    }
                } else {
                    k = -1;
                }
            }
        }
    }

    /** 1.7.10 BiomeGenBase#getFloatTemperature(x, y, z) */
    private static float temperature1710(LegacyBiome biome, int x, int y, int z) {
        if (y > 64) {
            float f = (float) LegacyTerrainNoise.BIOME_TEMPERATURE_NOISE.sample((double) x * 1.0D / 8.0D, (double) z * 1.0D / 8.0D) * 4.0F;
            return biome.temperature - (f + (float) y - 64.0F) * 0.05F / 30.0F;
        }
        return biome.temperature;
    }

    /** the 1.20 biome key a 1.12 biome became (debug / tests) */
    public static ResourceKey<Biome> keyOf(LegacyBiome b) {
        return b.key;
    }
}
