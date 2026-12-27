package tw.com.c_trec.rtmr.compat.world.convert;

import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.modelpack.state.ResourceState;
import dev.architectury.event.events.common.LifecycleEvent;
import dev.architectury.event.events.common.TickEvent;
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
        LegacySrbxRoadbed.init();
        LegacyChiselsAndBits.init();
        LegacyForgeMultipart.init();
        LegacyProjectRed.init();
        LegacyChickenChunks.init();
        dev.architectury.event.events.common.CommandRegistrationEvent.EVENT.register((dispatcher, registryAccess, environment) ->
                LegacyCommands.register(dispatcher));

        // 1.12 loaded and constructed the model packs during Forge start-up, before any world. Here they load in the
        // background: a dedicated server that loads chunks first fails to create tile entities that need pack data
        // (TileEntitySignBoard -> StationTimeTable NPE before TimeTableManager.load) and drops them, which loses old
        // world data. Wait before the worlds load (the client waits in WorldOpenFlowsMixin).
        LifecycleEvent.SERVER_BEFORE_START.register(server -> {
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

        LifecycleEvent.SERVER_BEFORE_START.register(server -> {
            LegacyWorld w = LegacyWorld.forRoot(root(server));
            ResourceState.zeroIsNoColor = w.is1710();
            if (!w.isLegacy()) return;
            if (!w.conversionStarted()) {
                String banner = "=".repeat(78);
                RTMCore.LOGGER.warn(banner);
                RTMCore.LOGGER.warn("[RTM world conversion] '{}' is a {}.", root(server).getFileName(), w.describe());
                RTMCore.LOGGER.warn("[RTM world conversion] RTM rails, signals, installed objects and trains are converted to 1.20.1 when");
                RTMCore.LOGGER.warn("[RTM world conversion] their chunks load; UpToDate blocks and items become their vanilla equivalents; all other");
                RTMCore.LOGGER.warn("[RTM world conversion] mods' blocks, items, tile entities and entities are kept as placeholders with their original");
                RTMCore.LOGGER.warn("[RTM world conversion] data (blocks: {}), restorable later by mappings or the same-name option (Legacy/autoRestoreSameName).",
                        LegacyPlaceholderStore.DIR);
                RTMCore.LOGGER.warn("[RTM world conversion] Converted chunks are saved in the 1.20.1 format: THIS CANNOT BE UNDONE.");
                if (server.isDedicatedServer()) {
                    RTMCore.LOGGER.warn("[RTM world conversion] Dedicated servers make no backup: stop now and copy the world folder if you have none.");
                }
                RTMCore.LOGGER.warn("[RTM world conversion] Record and id table: {}", root(server).resolve(LegacyWorld.FILE_NAME));
                RTMCore.LOGGER.warn(banner);
            } else {
                RTMCore.LOGGER.info("[RTM world conversion] '{}' ({}): unconverted chunks are converted when they load", root(server).getFileName(), w.describe());
            }
        });
        TickEvent.SERVER_POST.register(server -> {
            if (++saveTimer % 600 == 0) LegacyPlaceholderStore.saveAll();
            if (saveTimer >= 6000) {
                saveTimer = 0;
                LegacyWorld.saveAll();
            }
        });
        LifecycleEvent.SERVER_STOPPED.register(server -> {
            LegacyWorld w = LegacyWorld.forRoot(root(server));
            if (w.isLegacy()) {
                // the totals of the whole conversion, kept in the world record: logged only when this run converted
                // something (otherwise a converted world prints the same totals at every stop)
                if (w.stats().addedThisRun()) logSummary(w);
                w.save();
            }
            ResourceState.zeroIsNoColor = false;
            LegacyWorld.saveAll();
            LegacyPlaceholderStore.closeAll();
            LegacyWorld.forget(root(server));
        });

        // conversions outside a running server (world optimisation) or a crash: write what is still in memory
        Runtime.getRuntime().addShutdownHook(new Thread(LegacyPlaceholderStore::closeAll, "RTM legacy placeholder store"));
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
