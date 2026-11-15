package jp.ngt.rtm.compat.world.convert;

import jp.ngt.rtm.RTMCore;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Path;
import java.util.Map;

/**
 * Entry point of the automatic old-world conversion (1.7.10 KaizPatchX / RTM, 1.12.2 RTM / AppleExtended worlds):
 * placeholder registration, the dedicated-server warning, saving the per-world record.
 * The conversion itself runs in {@code ChunkStorageMixin}, {@code PlayerDataStorageMixin} and
 * {@code LevelStorageSourceMixin}; singleplayer asks for a backup in {@code WorldOpenFlowsMixin}.
 */
public final class LegacyWorldConversion {
    private static int saveTimer;

    private LegacyWorldConversion() {
    }

    public static void init() {
        LegacyPlaceholders.init();
        LegacyRestore.init();
        LegacyChiselsAndBits.init();
        net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                LegacyCommands.register(dispatcher));

        // 1.12 loaded and constructed the model packs during Forge start-up, before any world. Here they load in the
        // background: a dedicated server that loads chunks first fails to create tile entities that need pack data
        // (TileEntitySignBoard -> StationTimeTable NPE before TimeTableManager.load) and drops them, which loses old
        // world data. Wait before the worlds load (the client waits in WorldOpenFlowsMixin).
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            if (!server.isDedicatedServer() || jp.ngt.rtm.modelpack.ModelPackManager.INSTANCE.modelConstructed) return;
            RTMCore.LOGGER.info("Waiting for the RTM model packs before loading the worlds");
            long start = System.currentTimeMillis(), nextNotice = start + 60_000L;
            while (!jp.ngt.rtm.modelpack.ModelPackManager.INSTANCE.modelConstructed) {
                // A failed construct never sets modelConstructed. 1.12.2 crashed the server on its next tick with the
                // crash report fixRTM's construct thread handed over; no tick runs while we wait, so rethrow it here
                // (ReportedException -> crash-reports/, server stops) before any world is loaded or converted.
                com.anatawa12.fixRtm.FixRtm.INSTANCE.onServerTick();
                if (System.currentTimeMillis() >= nextNotice) {
                    nextNotice += 60_000L;
                    RTMCore.LOGGER.info("Still waiting for the RTM model packs ({} s)", (System.currentTimeMillis() - start) / 1000L);
                }
                try {
                    Thread.sleep(100L);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        });

        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            LegacyWorld w = LegacyWorld.forRoot(root(server));
            if (!w.isLegacy()) return;
            if (!w.conversionStarted()) {
                String banner = "=".repeat(78);
                RTMCore.LOGGER.warn(banner);
                RTMCore.LOGGER.warn("[RTM world conversion] '{}' is a {}.", root(server).getFileName(), w.describe());
                RTMCore.LOGGER.warn("[RTM world conversion] RTM rails, signals, installed objects and trains are converted to 1.20.4 when");
                RTMCore.LOGGER.warn("[RTM world conversion] their chunks load; known other-mod blocks (UpToDate) become their vanilla equivalents, other");
                RTMCore.LOGGER.warn("[RTM world conversion] mods' blocks become placeholders (original data kept in {}), their entities are removed.",
                        LegacyPlaceholderStore.DIR);
                RTMCore.LOGGER.warn("[RTM world conversion] Converted chunks are saved in the 1.20.4 format: THIS CANNOT BE UNDONE.");
                if (server.isDedicatedServer()) {
                    RTMCore.LOGGER.warn("[RTM world conversion] Dedicated servers make no backup: stop now and copy the world folder if you have none.");
                }
                RTMCore.LOGGER.warn("[RTM world conversion] Record and id table: {}", root(server).resolve(LegacyWorld.FILE_NAME));
                RTMCore.LOGGER.warn(banner);
            } else {
                RTMCore.LOGGER.info("[RTM world conversion] '{}' ({}): unconverted chunks are converted when they load", root(server).getFileName(), w.describe());
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (++saveTimer % 600 == 0) LegacyPlaceholderStore.saveAll();
            if (saveTimer >= 6000) {
                saveTimer = 0;
                LegacyWorld.saveAll();
            }
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            LegacyWorld w = LegacyWorld.forRoot(root(server));
            if (w.isLegacy()) {
                logSummary(w);
                w.save();
            }
            LegacyWorld.saveAll();
            LegacyPlaceholderStore.closeAll();
            LegacyWorld.forget(root(server));
        });

        // conversions outside a running server (world optimisation) or a crash: write what is still in memory
        Runtime.getRuntime().addShutdownHook(new Thread(LegacyPlaceholderStore::closeAll, "RTM legacy placeholder store"));

        if (Boolean.getBoolean("rtm.worldtest")) {
            if (Boolean.getBoolean("rtm.worldtest.all")) WorldConversionFullTest.register();
            else WorldConversionSelfTest.register();
        }
        if (Boolean.getBoolean("rtm.legacyrestoretest")) {
            LegacyRestoreSelfTest.register();
        }
        if (Boolean.getBoolean("rtm.modcontenttest")) {
            LegacyModContentSelfTest.register();
        }
    }

    static Path root(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
    }

    static void logSummary(LegacyWorld w) {
        Map<String, Long> s = w.stats().snapshot();
        RTMCore.LOGGER.info("[RTM world conversion] {} totals ({} entries):", w.root.getFileName(), s.size());
        s.forEach((k, v) -> RTMCore.LOGGER.info("[RTM world conversion]   {} = {}", k, v));
    }
}
