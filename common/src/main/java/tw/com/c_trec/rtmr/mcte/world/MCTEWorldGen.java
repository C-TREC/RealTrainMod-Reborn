package tw.com.c_trec.rtmr.mcte.world;

import jp.ngt.mcte.world.ChunkManagerPictorialCustom;
import jp.ngt.mcte.world.ChunkProviderMegaCity;
import jp.ngt.mcte.world.ChunkProviderPictorialCustom;
import jp.ngt.mcte.world.ChunkProviderScript;
import jp.ngt.mcte.world.WorldData;
import jp.ngt.mcte.world.WorldTypePictorial;
import jp.ngt.mcte.world.WorldTypeScript;

import jp.ngt.mcte.MCTE;
import dev.architectury.event.events.common.LifecycleEvent;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.storage.LevelResource;

import java.io.File;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * port: registration of the MCTE world generation (1.12 {@code WorldTypePictorial.init()}, {@code WorldTypeScript.init()},
 * {@code DimensionType.register("MEGA_CITY", ...)}) as 1.20 chunk generator / biome source types; the world presets,
 * the MEGA_CITY dimension and its dimension type are data (data/mcte/...).
 * <p>
 * The 1.12 generators read their settings from the world folder ({@code World#getSaveHandler}); 1.20 decodes the
 * generators before the levels exist, so the folder of the running server is recorded at SERVER_STARTING (before the
 * levels are created) and the settings are read on first use.
 */
public final class MCTEWorldGen {
    private MCTEWorldGen() {
    }

    private static volatile Path worldDir;
    private static volatile boolean mapFeatures = true;
    private static final Map<String, Optional<WorldData>> WORLD_DATA = new HashMap<>();

    public static void init() {
        tw.com.c_trec.rtmr.platform.RtmRegistry.register(net.minecraft.core.registries.Registries.CHUNK_GENERATOR, new ResourceLocation(MCTE.MODID, "pictorial"), ChunkProviderPictorialCustom.CODEC);
        tw.com.c_trec.rtmr.platform.RtmRegistry.register(net.minecraft.core.registries.Registries.CHUNK_GENERATOR, new ResourceLocation(MCTE.MODID, "script"), ChunkProviderScript.CODEC);
        tw.com.c_trec.rtmr.platform.RtmRegistry.register(net.minecraft.core.registries.Registries.CHUNK_GENERATOR, new ResourceLocation(MCTE.MODID, "mega_city"), ChunkProviderMegaCity.CODEC);
        tw.com.c_trec.rtmr.platform.RtmRegistry.register(net.minecraft.core.registries.Registries.BIOME_SOURCE, new ResourceLocation(MCTE.MODID, "pictorial"), ChunkManagerPictorialCustom.CODEC);

        tw.com.c_trec.rtmr.devtest.DevHooks.site("mcte.world"); // dev-only: -Dmcte.worldtest
        LifecycleEvent.SERVER_STARTING.register(server -> {
            synchronized (WORLD_DATA) {
                WORLD_DATA.clear();
            }
            worldDir = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
            // 1.12 WorldInfo#isMapFeaturesEnabled (caves / ravines of the pictorial generator)
            mapFeatures = server.getWorldData().worldGenOptions().generateStructures();
        });
        LifecycleEvent.SERVER_STOPPED.register(server -> {
            worldDir = null;
            synchronized (WORLD_DATA) {
                WORLD_DATA.clear();
            }
        });
    }

    public static boolean mapFeatures() {
        return mapFeatures;
    }

    public static Path worldDir() {
        return worldDir;
    }

    /**
     * 1.12 {@code WorldData.getWorldData(world, generatorOptions)}, once per running world (1.12 re-read it for the
     * biome provider, the chunk generator and the horizon; the result is the same except when copying the settings
     * failed half way: then 1.12's later calls found the mcte folder and loaded it, which is what the retry does).
     * Null while no server runs or when the world has no MCTE settings.
     */
    public static WorldData worldData(String options, Function<ResourceKey<Biome>, Float> modernBiomes) {
        Path dir = worldDir;
        if (dir == null) {
            return null;
        }
        synchronized (WORLD_DATA) {
            Optional<WorldData> data = WORLD_DATA.get(options);
            if (data == null) {
                File saveDir = dir.toFile();
                WorldData d = WorldData.getWorldData(saveDir, options, modernBiomes);
                if (d == null && new File(saveDir, "mcte").exists()) {
                    d = WorldData.getWorldData(saveDir, null, modernBiomes);
                }
                if (d != null) {
                    MCTE.LOGGER.info("[MCTE] pictorial world settings {}: terrain image {}, biome image {}, base {}, minY {}, yScale {}, sea level {}, {} biome colors",
                            new File(saveDir, "mcte"), d.getWorldGenerator().hasTerrainData(), d.getWorldGenerator().hasBiomesData(),
                            d.baseBlock, d.minY, d.yScale, d.seaLevel, d.biomeMap.size());
                }
                data = Optional.ofNullable(d);
                WORLD_DATA.put(options, data);
            }
            return data.orElse(null);
        }
    }
}
