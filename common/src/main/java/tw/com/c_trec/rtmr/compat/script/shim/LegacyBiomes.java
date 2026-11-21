package tw.com.c_trec.rtmr.compat.script.shim;

import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 1.12 / 1.7.10 numeric biome ids and Chunk#getBiomeArray for pack scripts.
 * <p>
 * Ids: the 1.12 number of the biome where 1.20 still has it (plains 1, snowy plains / ice plains 12 ...), the 1.13 -
 * 1.16 number for biomes added then, and a number from 176 up, given in order of first use, for newer ones.
 * <p>
 * getBiomeArray: one byte per column (index z << 4 | x), read at the surface (1.12 biomes were per column; 1.20 keeps
 * a biome per 4x4x4 cell). Changes a script writes into the array are applied by Chunk#markDirty to the whole column
 * height of the 4x4 cell, and the chunk's biomes are resent to the players (1.20 /fillbiome does the same).
 */
public final class LegacyBiomes {
    private LegacyBiomes() {
    }

    private static final Map<ResourceKey<Biome>, Integer> IDS = new HashMap<>();
    private static final Map<Integer, ResourceKey<Biome>> KEYS = new HashMap<>();
    private static int nextId = 176;

    static {
        put(0, Biomes.OCEAN);
        put(1, Biomes.PLAINS);
        put(2, Biomes.DESERT);
        put(3, Biomes.WINDSWEPT_HILLS);
        put(4, Biomes.FOREST);
        put(5, Biomes.TAIGA);
        put(6, Biomes.SWAMP);
        put(7, Biomes.RIVER);
        put(8, Biomes.NETHER_WASTES);
        put(9, Biomes.THE_END);
        put(10, Biomes.FROZEN_OCEAN);
        put(11, Biomes.FROZEN_RIVER);
        put(12, Biomes.SNOWY_PLAINS);
        put(14, Biomes.MUSHROOM_FIELDS);
        put(16, Biomes.BEACH);
        put(21, Biomes.JUNGLE);
        put(23, Biomes.SPARSE_JUNGLE);
        put(24, Biomes.DEEP_OCEAN);
        put(25, Biomes.STONY_SHORE);
        put(26, Biomes.SNOWY_BEACH);
        put(27, Biomes.BIRCH_FOREST);
        put(29, Biomes.DARK_FOREST);
        put(30, Biomes.SNOWY_TAIGA);
        put(32, Biomes.OLD_GROWTH_PINE_TAIGA);
        put(34, Biomes.WINDSWEPT_FOREST);
        put(35, Biomes.SAVANNA);
        put(36, Biomes.SAVANNA_PLATEAU);
        put(37, Biomes.BADLANDS);
        put(38, Biomes.WOODED_BADLANDS);
        put(40, Biomes.SMALL_END_ISLANDS);
        put(41, Biomes.END_MIDLANDS);
        put(42, Biomes.END_HIGHLANDS);
        put(43, Biomes.END_BARRENS);
        put(44, Biomes.WARM_OCEAN);
        put(45, Biomes.LUKEWARM_OCEAN);
        put(46, Biomes.COLD_OCEAN);
        put(48, Biomes.DEEP_LUKEWARM_OCEAN);
        put(49, Biomes.DEEP_COLD_OCEAN);
        put(50, Biomes.DEEP_FROZEN_OCEAN);
        put(127, Biomes.THE_VOID);
        put(129, Biomes.SUNFLOWER_PLAINS);
        put(131, Biomes.WINDSWEPT_GRAVELLY_HILLS);
        put(132, Biomes.FLOWER_FOREST);
        put(140, Biomes.ICE_SPIKES);
        put(155, Biomes.OLD_GROWTH_BIRCH_FOREST);
        put(160, Biomes.OLD_GROWTH_SPRUCE_TAIGA);
        put(163, Biomes.WINDSWEPT_SAVANNA);
        put(165, Biomes.ERODED_BADLANDS);
        put(168, Biomes.BAMBOO_JUNGLE);
        put(170, Biomes.SOUL_SAND_VALLEY);
        put(171, Biomes.CRIMSON_FOREST);
        put(172, Biomes.WARPED_FOREST);
        put(173, Biomes.BASALT_DELTAS);
        put(174, Biomes.DRIPSTONE_CAVES);
        put(175, Biomes.LUSH_CAVES);
    }

    private static void put(int id, ResourceKey<Biome> key) {
        IDS.put(key, id);
        KEYS.put(id, key);
    }

    /** the legacy id of a biome (a ResourceKey, a Holder or a Biome value is accepted); -1 when it is not a biome */
    public static synchronized int idOf(Object biome) {
        ResourceKey<Biome> key = keyOf(biome);
        if (key == null) return -1;
        Integer id = IDS.get(key);
        if (id == null) {
            if (nextId > 255) return 1; // more biomes than a 1.12 byte holds: read as plains
            id = nextId++;
            put(id, key);
        }
        return id;
    }

    public static synchronized ResourceKey<Biome> keyOf(int id) {
        return KEYS.get(id & 255);
    }

    @SuppressWarnings("unchecked")
    private static ResourceKey<Biome> keyOf(Object biome) {
        if (biome instanceof ResourceKey<?> k) {
            return k.isFor(Registries.BIOME) ? (ResourceKey<Biome>) k : null;
        }
        if (biome instanceof Holder<?> h) {
            return h.unwrapKey().filter(k -> k.isFor(Registries.BIOME)).map(k -> (ResourceKey<Biome>) k).orElse(null);
        }
        if (biome instanceof Biome) {
            // a Biome value: look it up in the registry of a loaded level
            Level level = jp.ngt.ngtlib.util.NGTUtil.getServer() != null ? jp.ngt.ngtlib.util.NGTUtil.getServer().overworld() : null;
            if (level == null) return null;
            return level.registryAccess().registryOrThrow(Registries.BIOME).getResourceKey((Biome) biome).orElse(null);
        }
        return null;
    }

    // ------------------------------------------------------------------------------------------- Chunk biome array

    private record Snapshot(byte[] array, byte[] read) {
    }

    private static final Map<LevelChunk, Snapshot> ARRAYS = Collections.synchronizedMap(new WeakHashMap<>());

    /** 1.12 Chunk#getBiomeArray: read now; the array stays the chunk's until markDirty applies what was written */
    public static byte[] getBiomeArray(LevelChunk chunk) {
        byte[] a = new byte[256];
        int minX = chunk.getPos().getMinBlockX(), minZ = chunk.getPos().getMinBlockZ();
        int minY = chunk.getMinBuildHeight(), maxY = chunk.getMaxBuildHeight() - 1;
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int y = Math.max(minY, Math.min(maxY, chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) + 1));
                Holder<Biome> h = chunk.getNoiseBiome(QuartPos.fromBlock(minX + x), QuartPos.fromBlock(y), QuartPos.fromBlock(minZ + z));
                int id = idOf(h);
                a[z << 4 | x] = (byte) (id < 0 ? 1 : id);
            }
        }
        ARRAYS.put(chunk, new Snapshot(a, a.clone()));
        return a;
    }

    /** 1.12 Chunk#markDirty (1.7.10 setChunkModified): applies the biome array changes, then saves and resends */
    public static void markDirty(LevelChunk chunk) {
        chunk.setUnsaved(true);
        Snapshot s = ARRAYS.remove(chunk);
        if (s == null) return;
        Level level = chunk.getLevel();
        var registry = level.registryAccess().registryOrThrow(Registries.BIOME);
        boolean changed = false;
        for (int i = 0; i < 256; i++) {
            if (s.array[i] == s.read[i]) continue;
            ResourceKey<Biome> key = keyOf(s.array[i] & 255);
            Holder<Biome> holder = key == null ? null : registry.getHolder(key).orElse(null);
            if (holder == null) continue;
            setColumn(chunk, i & 15, i >> 4, holder);
            changed = true;
        }
        if (changed && level instanceof ServerLevel server) {
            server.getChunkSource().chunkMap.resendBiomesForChunks(List.of(chunk));
        }
    }

    @SuppressWarnings("unchecked")
    private static void setColumn(LevelChunk chunk, int x, int z, Holder<Biome> biome) {
        int qx = (x >> 2) & 3, qz = (z >> 2) & 3;
        for (LevelChunkSection section : chunk.getSections()) {
            if (section.getBiomes() instanceof PalettedContainer<?> c) {
                PalettedContainer<Holder<Biome>> biomes = (PalettedContainer<Holder<Biome>>) c;
                for (int qy = 0; qy < 4; qy++) {
                    biomes.getAndSetUnchecked(qx, qy, qz, biome);
                }
            }
        }
    }
}
