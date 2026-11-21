package tw.com.c_trec.rtmr.mcte.world;

import jp.ngt.mcte.world.WorldData;

import com.mojang.serialization.Dynamic;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * port: what the MCTE pictorial generator needs of a 1.12 {@code Biome}: the name written to mcte.cfg
 * ({@code Biome#getBiomeName}, e.g. "Extreme Hills"), its {@code topBlock} / {@code fillerBlock} fields, the base
 * temperature (ice instead of water below sea level when &lt; 0.15) and the 1.20 biome stored in the chunk.
 * <p>
 * The 1.12 vanilla biomes are listed with their 1.12 values (Biome.registerBiomes + the constructors of BiomeDesert,
 * BiomeBeach, BiomeMesa...). Their 1.20 biome is what vanilla's world upgrade turns that biome id into
 * ({@code ChunkHeightAndBiomeFix} 1.17 names, then the BIOME data fixes up to the current version), so a converted
 * 1.12 chunk and a newly generated one get the same 1.20 biome. Biomes chosen in the port (1.20 ids) get the
 * values of the 1.12 biome that upgrades to them, else the 1.12 {@code Biome} defaults (grass / dirt).
 */
public final class LegacyBiome {
    /** name in mcte.cfg: a 1.12 biome name, or a 1.20 biome id for biomes chosen in the port */
    public final String cfgName;
    public final ResourceKey<Biome> key;
    public final BlockState topBlock;
    public final BlockState fillerBlock;
    /** 1.12 {@code Biome#getDefaultTemperature} */
    public final float temperature;
    /** the 1.12 biome object identity, for {@code == Biomes.BEACH} style checks; null for a 1.20-only biome */
    public final String legacyId;

    private LegacyBiome(String cfgName, ResourceKey<Biome> key, BlockState top, BlockState filler, float temperature, String legacyId) {
        this.cfgName = cfgName;
        this.key = key;
        this.topBlock = top;
        this.fillerBlock = filler;
        this.temperature = temperature;
        this.legacyId = legacyId;
    }

    public boolean is(String legacyId) {
        return legacyId.equals(this.legacyId);
    }

    @Override
    public String toString() {
        return this.cfgName + "->" + this.key.location();
    }

    // ------------------------------------------------------------------ 1.12 table

    private static final Map<String, LegacyBiome> BY_NAME = new LinkedHashMap<>();
    private static final Map<ResourceKey<Biome>, LegacyBiome> BY_KEY = new HashMap<>();
    private static final Map<Integer, LegacyBiome> BY_ID = new HashMap<>();
    public static final LegacyBiome PLAINS;
    public static final LegacyBiome OCEAN;

    private static void add(int id, String legacyId, String name, float temp, BlockState top, BlockState filler, String name117) {
        ResourceKey<Biome> key = ResourceKey.create(Registries.BIOME, upgrade(name117));
        LegacyBiome b = new LegacyBiome(name, key, top, filler, temp, legacyId);
        BY_NAME.put(name, b);
        BY_ID.put(id, b);
        BY_KEY.putIfAbsent(key, b); // the first (lowest id) 1.12 biome stands for its 1.20 biome
    }

    /** a 1.17 biome name through the BIOME data fixes (1.18 merges / renames), as vanilla upgrades old chunks */
    private static ResourceLocation upgrade(String name117) {
        try {
            Dynamic<Tag> in = new Dynamic<>(NbtOps.INSTANCE, StringTag.valueOf(name117));
            Dynamic<Tag> out = DataFixers.getDataFixer().update(References.BIOME, in, 2832,
                    SharedConstants.getCurrentVersion().getDataVersion().getVersion());
            return new ResourceLocation(out.getValue().getAsString());
        } catch (RuntimeException e) {
            return new ResourceLocation(name117);
        }
    }

    static {
        BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
        BlockState dirt = Blocks.DIRT.defaultBlockState();
        BlockState sand = Blocks.SAND.defaultBlockState();
        BlockState stone = Blocks.STONE.defaultBlockState();
        BlockState mycelium = Blocks.MYCELIUM.defaultBlockState();
        BlockState redSand = Blocks.RED_SAND.defaultBlockState();
        BlockState clay = Blocks.WHITE_TERRACOTTA.defaultBlockState(); // STAINED_HARDENED_CLAY default (meta 0)
        BlockState snow = Blocks.SNOW_BLOCK.defaultBlockState();
        // id, 1.12 registry name, Biome#getBiomeName, temperature, topBlock, fillerBlock, 1.17 name (ChunkHeightAndBiomeFix)
        add(0, "ocean", "Ocean", 0.5F, grass, dirt, "minecraft:ocean");
        add(1, "plains", "Plains", 0.8F, grass, dirt, "minecraft:plains");
        add(2, "desert", "Desert", 2.0F, sand, sand, "minecraft:desert");
        add(3, "extreme_hills", "Extreme Hills", 0.2F, grass, dirt, "minecraft:mountains");
        add(4, "forest", "Forest", 0.7F, grass, dirt, "minecraft:forest");
        add(5, "taiga", "Taiga", 0.25F, grass, dirt, "minecraft:taiga");
        add(6, "swampland", "Swampland", 0.8F, grass, dirt, "minecraft:swamp");
        add(7, "river", "River", 0.5F, grass, dirt, "minecraft:river");
        add(8, "hell", "Hell", 2.0F, grass, dirt, "minecraft:nether_wastes");
        add(9, "sky", "The End", 0.5F, dirt, dirt, "minecraft:the_end");
        add(10, "frozen_ocean", "FrozenOcean", 0.0F, grass, dirt, "minecraft:frozen_ocean");
        add(11, "frozen_river", "FrozenRiver", 0.0F, grass, dirt, "minecraft:frozen_river");
        add(12, "ice_flats", "Ice Plains", 0.0F, grass, dirt, "minecraft:snowy_tundra");
        add(13, "ice_mountains", "Ice Mountains", 0.0F, grass, dirt, "minecraft:snowy_mountains");
        add(14, "mushroom_island", "MushroomIsland", 0.9F, mycelium, dirt, "minecraft:mushroom_fields");
        add(15, "mushroom_island_shore", "MushroomIslandShore", 0.9F, mycelium, dirt, "minecraft:mushroom_field_shore");
        add(16, "beaches", "Beach", 0.8F, sand, sand, "minecraft:beach");
        add(17, "desert_hills", "DesertHills", 2.0F, sand, sand, "minecraft:desert_hills");
        add(18, "forest_hills", "ForestHills", 0.7F, grass, dirt, "minecraft:wooded_hills");
        add(19, "taiga_hills", "TaigaHills", 0.25F, grass, dirt, "minecraft:taiga_hills");
        add(20, "smaller_extreme_hills", "Extreme Hills Edge", 0.2F, grass, dirt, "minecraft:mountain_edge");
        add(21, "jungle", "Jungle", 0.95F, grass, dirt, "minecraft:jungle");
        add(22, "jungle_hills", "JungleHills", 0.95F, grass, dirt, "minecraft:jungle_hills");
        add(23, "jungle_edge", "JungleEdge", 0.95F, grass, dirt, "minecraft:jungle_edge");
        add(24, "deep_ocean", "Deep Ocean", 0.5F, grass, dirt, "minecraft:deep_ocean");
        add(25, "stone_beach", "Stone Beach", 0.2F, stone, stone, "minecraft:stone_shore");
        add(26, "cold_beach", "Cold Beach", 0.05F, sand, sand, "minecraft:snowy_beach");
        add(27, "birch_forest", "Birch Forest", 0.6F, grass, dirt, "minecraft:birch_forest");
        add(28, "birch_forest_hills", "Birch Forest Hills", 0.6F, grass, dirt, "minecraft:birch_forest_hills");
        add(29, "roofed_forest", "Roofed Forest", 0.7F, grass, dirt, "minecraft:dark_forest");
        add(30, "taiga_cold", "Cold Taiga", -0.5F, grass, dirt, "minecraft:snowy_taiga");
        add(31, "taiga_cold_hills", "Cold Taiga Hills", -0.5F, grass, dirt, "minecraft:snowy_taiga_hills");
        add(32, "redwood_taiga", "Mega Taiga", 0.3F, grass, dirt, "minecraft:giant_tree_taiga");
        add(33, "redwood_taiga_hills", "Mega Taiga Hills", 0.3F, grass, dirt, "minecraft:giant_tree_taiga_hills");
        add(34, "extreme_hills_with_trees", "Extreme Hills+", 0.2F, grass, dirt, "minecraft:wooded_mountains");
        add(35, "savanna", "Savanna", 1.2F, grass, dirt, "minecraft:savanna");
        add(36, "savanna_rock", "Savanna Plateau", 1.0F, grass, dirt, "minecraft:savanna_plateau");
        add(37, "mesa", "Mesa", 2.0F, redSand, clay, "minecraft:badlands");
        add(38, "mesa_rock", "Mesa Plateau F", 2.0F, redSand, clay, "minecraft:wooded_badlands_plateau");
        add(39, "mesa_clear_rock", "Mesa Plateau", 2.0F, redSand, clay, "minecraft:badlands_plateau");
        add(127, "void", "The Void", 0.5F, grass, dirt, "minecraft:the_void");
        add(129, "mutated_plains", "Sunflower Plains", 0.8F, grass, dirt, "minecraft:sunflower_plains");
        add(130, "mutated_desert", "Desert M", 2.0F, sand, sand, "minecraft:desert_lakes");
        add(131, "mutated_extreme_hills", "Extreme Hills M", 0.2F, grass, dirt, "minecraft:gravelly_mountains");
        add(132, "mutated_forest", "Flower Forest", 0.7F, grass, dirt, "minecraft:flower_forest");
        add(133, "mutated_taiga", "Taiga M", 0.25F, grass, dirt, "minecraft:taiga_mountains");
        add(134, "mutated_swampland", "Swampland M", 0.8F, grass, dirt, "minecraft:swamp_hills");
        add(140, "mutated_ice_flats", "Ice Plains Spikes", 0.0F, snow, dirt, "minecraft:ice_spikes");
        add(149, "mutated_jungle", "Jungle M", 0.95F, grass, dirt, "minecraft:modified_jungle");
        add(151, "mutated_jungle_edge", "JungleEdge M", 0.95F, grass, dirt, "minecraft:modified_jungle_edge");
        add(155, "mutated_birch_forest", "Birch Forest M", 0.6F, grass, dirt, "minecraft:tall_birch_forest");
        add(156, "mutated_birch_forest_hills", "Birch Forest Hills M", 0.6F, grass, dirt, "minecraft:tall_birch_hills");
        add(157, "mutated_roofed_forest", "Roofed Forest M", 0.7F, grass, dirt, "minecraft:dark_forest_hills");
        add(158, "mutated_taiga_cold", "Cold Taiga M", -0.5F, grass, dirt, "minecraft:snowy_taiga_mountains");
        add(160, "mutated_redwood_taiga", "Mega Spruce Taiga", 0.25F, grass, dirt, "minecraft:giant_spruce_taiga");
        add(161, "mutated_redwood_taiga_hills", "Redwood Taiga Hills M", 0.25F, grass, dirt, "minecraft:giant_spruce_taiga_hills");
        add(162, "mutated_extreme_hills_with_trees", "Extreme Hills+ M", 0.2F, grass, dirt, "minecraft:modified_gravelly_mountains");
        add(163, "mutated_savanna", "Savanna M", 1.1F, grass, dirt, "minecraft:shattered_savanna");
        add(164, "mutated_savanna_rock", "Savanna Plateau M", 1.0F, grass, dirt, "minecraft:shattered_savanna_plateau");
        add(165, "mutated_mesa", "Mesa (Bryce)", 2.0F, redSand, clay, "minecraft:eroded_badlands");
        add(166, "mutated_mesa_rock", "Mesa Plateau F M", 2.0F, redSand, clay, "minecraft:modified_wooded_badlands_plateau");
        add(167, "mutated_mesa_clear_rock", "Mesa Plateau M", 2.0F, redSand, clay, "minecraft:modified_badlands_plateau");
        PLAINS = BY_NAME.get("Plains");
        OCEAN = BY_NAME.get("Ocean");
    }

    /**
     * 1.12 {@code WorldData.getBiomeFromName}: a biome by its 1.12 name; "Plains" when there is none. The port also
     * accepts a 1.20 biome id (written by the port's create-world screen); temperature then comes from
     * {@code modernTemperature} (null = the 1.12 default 0.5).
     */
    public static LegacyBiome byName(String name, java.util.function.Function<ResourceKey<Biome>, Float> modernTemperature) {
        LegacyBiome b = BY_NAME.get(name);
        if (b != null) return b;
        ResourceLocation rl = name.indexOf(':') > 0 ? ResourceLocation.tryParse(name) : null;
        if (rl != null) {
            ResourceKey<Biome> key = ResourceKey.create(Registries.BIOME, rl);
            Float t = modernTemperature != null ? modernTemperature.apply(key) : null;
            if (t != null || modernTemperature == null) return forModern(key, t != null ? t : 0.5F);
        }
        return PLAINS;
    }

    /** a 1.20 biome chosen in the port: the values of the 1.12 biome that upgrades to it, else Biome defaults */
    public static LegacyBiome forModern(ResourceKey<Biome> key, float temperature) {
        LegacyBiome old = BY_KEY.get(key);
        if (old != null) {
            return new LegacyBiome(key.location().toString(), key, old.topBlock, old.fillerBlock, old.temperature, old.legacyId);
        }
        return new LegacyBiome(key.location().toString(), key, Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT.defaultBlockState(), temperature, null);
    }

    /** a 1.12 biome by numeric id (tests: biome arrays of 1.12 chunks), null when unknown */
    public static LegacyBiome byLegacyId(int id) {
        return BY_ID.get(id);
    }

    /** the 1.12 biome names (GUI order = 1.12 registry order) */
    public static List<LegacyBiome> legacyBiomes() {
        return Collections.unmodifiableList(new ArrayList<>(BY_NAME.values()));
    }

    /** 1.12 name of the biome that upgrades to this 1.20 biome, or null */
    public static String legacyNameOf(ResourceKey<Biome> key) {
        LegacyBiome b = BY_KEY.get(key);
        return b != null ? b.cfgName : null;
    }
}
