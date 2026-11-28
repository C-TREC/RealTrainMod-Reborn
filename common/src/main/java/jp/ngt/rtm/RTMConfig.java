package jp.ngt.rtm;

import tw.com.c_trec.rtmr.compat.config.LegacyConfiguration;
import dev.architectury.platform.Platform;

/**
 * config/rtm.cfg (Forge's suggested file of mod id "rtm"), the 1.12.2 AppleExtended RTM properties with their 1.12
 * categories, names, defaults and comments (A RTMCore#preInit); the values go to the same RTMCore fields.
 * Loaded by RTMCore#onInitialize before the pack loader starts ({@link #ensureLoaded}, as the 1.12 preInit read it
 * first: useServerModelPack is read by that loader); the second "main" entrypoint then finds it loaded.
 * KaizPatchX behavior (user decision 2026-11-11): K's config screen (RTMConfigGuiFactory, jp.ngt.rtm.gui) edits this
 * file and re-runs {@link #syncConfig()} (K RTMTickHandlerClient#onConfigChanged).
 */
public final class RTMConfig {
    public static LegacyConfiguration cfg;

    /** "Sound / sound gun" / 100 (ItemGun, EntityBullet, EntityArtillery) */
    public static float gunSoundVol = 1.0F;
    public static boolean gunBreakBlock = true;
    public static boolean deleteBat = false;
    public static boolean smoothing = true;
    public static boolean versionCheck = true;
    /** port addition: AppleExtended per-car light gradient (K/A item 3; false = KaizPatchX, single entity brightness) */
    public static boolean vehicleLightGradient = true; // user decision 2026-11-12: AppleExtended per-car light gradient on by default
    /**
     * port addition: a player getting off a train / seat stays where they sat (true) instead of being put beside the
     * car (false = 1.12 EntityVehicleBase#fixRiderPosOnDismount). Server side, live. Non-player passengers (mobs, NPCs)
     * always get the 1.12 placement.
     */
    public static boolean dismountInPlace = true; // user decision 2026-11-13: in-place dismount for players by default
    /** port addition (user decision 2026-11-28): "Disable Auto Split" checked on rail items whose player never chose it */
    public static boolean disableAutoSplitByDefault = false;
    /** the server's disableAutoSplitByDefault on a client (PacketServerSettings), null = none received */
    public static volatile Boolean serverDisableAutoSplit;
    /** port addition (user decision 2026-11-14): restore placeholders whose old id is a registered id of the same name (no meta / tile entity); takes effect at once */
    public static boolean autoRestoreSameName = false;
    /** port addition (user decision 2026-11-14): decode + upload every model texture while the model packs load (client, live) */
    public static boolean preloadTextures = false;
    /** port addition (memory, user decision 2026-11-22): construct model sets on first use instead of at load (client; next pack load) */
    public static boolean lazyModelConstruct = false;
    /** port (pack manager): the first syncConfig (start-up) sets the pack load mode without a reload */
    private static boolean synced;

    /** entrypoint, called by the loader glue (1.20.4 Fabric entrypoint order) */
    public void onInitialize() {
        ensureLoaded();
    }

    /** loads config/rtm.cfg once (RTMCore#onInitialize calls this before starting the pack loader) */
    public static void ensureLoaded() {
        if (cfg == null) {
            init(new LegacyConfiguration(Platform.getConfigFolder().resolve(RTMCore.MODID + ".cfg").toFile()));
        }
    }

    public static void init(LegacyConfiguration config) {
        cfg = config;
        try {
            cfg.load();
            syncConfig();
        } catch (RuntimeException e) {
            RTMCore.LOGGER.error("[config] {}", cfg.getConfigFile(), e);
        }
    }

    /** A RTMCore#preInit property definitions; saves the file */
    public static void syncConfig() {
        try {
            LegacyConfiguration.Property soundPro1 = cfg.get("Sound", "sound train", 100);
            soundPro1.setComment("Train sound volume. (0 ~ 100)");
            LegacyConfiguration.Property soundPro3 = cfg.get("Sound", "sound gun", 100);
            soundPro3.setComment("Gun sound volume. (0 ~ 100)");

            LegacyConfiguration.Property railPro1 = cfg.get("Rail", "GeneratingDistance", 64);
            railPro1.setComment("Distance for generating a rail. (default:64, recomended max value:256, It depends on server side)");
            LegacyConfiguration.Property railPro2 = cfg.get("Rail", "GeneratingHeight", 8);
            railPro2.setComment("Height for generating a rail. (default:8, recomended max value:256)");
            LegacyConfiguration.Property railPro3 = cfg.get("Rail", "MarkerDisplayDistance", 100);
            railPro3.setComment("(default length:100)");
            // port addition (user decision 2026-11-28): server side (sent to the clients when they join), takes effect at once
            LegacyConfiguration.Property railPro4 = cfg.get("Rail", "disableAutoSplitByDefault", false);
            railPro4.setComment("Rail items whose player never set \"Disable Auto Split\" (rail model screen) lay rails without splitting them into one part per chunk. false = they split (KaizPatchX 1.10 / AppleExtended default). A player's own choice on an item always wins. Server side. (default:false)");

            LegacyConfiguration.Property itemPro1 = cfg.get("Item", "Gun Break Block", true);
            LegacyConfiguration.Property entityPro1 = cfg.get("Entity", "delete bat", false);
            entityPro1.setComment("Delete bat");
            // port addition (user decision 2026-11-13): where a player gets off a train; takes effect at once
            LegacyConfiguration.Property entityPro2 = cfg.get("Entity", "dismountInPlace", true);
            entityPro2.setComment("A player getting off a train (driver seat or seat) stays where they sat; the train floor holds them. When that spot is inside blocks the 1.12 placement beside the car is used. false = 1.12: beside the car. Mobs / NPCs always get off beside the car. Server side. (default:true)");
            LegacyConfiguration.Property modelPro1 = cfg.get("Model", "use ServerModelPack", false);
            modelPro1.setComment("Download ModelPacks from Server (or Permit download ModelPacks).");
            LegacyConfiguration.Property modelPro2 = cfg.get("Model", "do smoothing", true);
            // port addition (K/A item 3 light gradient, see PORTING.md): client side, takes effect at once
            LegacyConfiguration.Property modelPro3 = cfg.get("Model", "vehicleLightGradient", true);
            modelPro3.setComment("AppleExtended light gradient: a car body is lit from the light at its front end to the light at its rear end instead of the light at its centre (1.12 AppleExtended look). false = KaizPatchX. Client side. (default:false)");
            // port addition (async pack textures, user decision 2026-11-14): client side, takes effect at once
            LegacyConfiguration.Property modelPro4 = cfg.get("Model", "preloadTextures", false);
            modelPro4.setComment("Decode and upload every model texture of the add-on packs while the model packs load (the load window stays open until they are ready), so no model is drawn without its texture for a moment the first time it comes into view. Uses video memory for every model texture (at most half the video memory; the rest load on first use). Switching it on in game preloads in the background. Client side. (default:false)");
            // port addition (pack manager, user decision 2026-11-13): where add-on packs load from; takes effect at once (pack reload)
            LegacyConfiguration.Property packPro1 = cfg.get("ModelPack", "packLoadMode", "mods");
            packPro1.setComment("Where RTM add-on packs are loaded from: mods = every pack in mods/ (1.12 behaviour), resourcepacks = the packs enabled in resourcepacks/rtm/ (config/rtm_modelpacks.json; packs in mods/ are ignored). Changing it reloads the packs at once. (default:mods)");
            packPro1.setValidValues(tw.com.c_trec.rtmr.compat.pack.PackLoadMode.CONFIG_VALUES);
            // port addition (memory, user decision 2026-11-22): lazy model construction; read when the packs load (restart or pack reload)
            LegacyConfiguration.Property packPro2 = cfg.get("ModelPack", "lazyModelConstruct", false);
            packPro2.setComment("Save memory: the models of the add-on packs are built the first time they are needed (placed, shown, selected) instead of all while the packs load. Loading is faster and uses less memory; using a model for the first time makes the game pause for a moment. Takes effect the next time the packs load (restart or pack reload). Client side. (default:false)");
            LegacyConfiguration.Property modPro1 = cfg.get("Mod", "version check", true);
            modPro1.setComment("");
            LegacyConfiguration.Property blockPro3 = cfg.get("Block", "connector search range", 32);
            blockPro3.setComment("Range of searching connector on right click.");

            // port addition (user decision 2026-11-13): limits for the images media monitors load from a URL; client side, take effect at once
            LegacyConfiguration.Property mediaPro1 = cfg.get("Media", "maxDownloadKB", 4096);
            mediaPro1.setComment("Largest response (KB) a picture / EBB monitor downloads from a URL; larger ones are not shown. Client side. (default:4096)");
            LegacyConfiguration.Property mediaPro2 = cfg.get("Media", "maxImageSize", 4096);
            mediaPro2.setComment("Largest width / height (pixels) of an image or GIF frame a picture / EBB monitor loads from a URL; larger ones are not shown. Client side. (default:4096)");

            // port addition (user decision 2026-11-14): old-world placeholders; server side, takes effect at once
            LegacyConfiguration.Property legacyPro1 = cfg.get("Legacy", "autoRestoreSameName", false);
            legacyPro1.setComment("Converted old worlds: a placeholder of another mod's block / item whose old id is now a registered block / item of the same id (and had no metadata / tile entity / item NBT) becomes that block / item. Mappings in config/rtm_legacy_mappings/ always apply. Server side, takes effect at once. (default:false)");

            // read only at start-up / when models are built: marked in the config screen (1.12 did not mark them)
            modelPro1.setRequiresMcRestart(true);
            modelPro2.setRequiresMcRestart(true);
            modPro1.setRequiresMcRestart(true);

            RTMCore.trainSoundVol = (float) soundPro1.getInt() / 100.0F;
            gunSoundVol = (float) soundPro3.getInt() / 100.0F;
            RTMCore.railGeneratingDistance = (short) railPro1.getInt();
            RTMCore.railGeneratingHeight = (short) railPro2.getInt();
            RTMCore.markerDisplayDistance = (short) railPro3.getInt();
            gunBreakBlock = itemPro1.getBoolean();
            deleteBat = entityPro1.getBoolean();
            dismountInPlace = entityPro2.getBoolean();
            boolean noSplit = railPro4.getBoolean();
            if (synced && noSplit != disableAutoSplitByDefault && jp.ngt.ngtlib.util.NGTUtil.getServer() != null) {
                disableAutoSplitByDefault = noSplit;
                RTMCore.NETWORK_WRAPPER.sendToAll(tw.com.c_trec.rtmr.network.PacketServerSettings.fromConfig());
            }
            disableAutoSplitByDefault = noSplit;
            boolean sameName = legacyPro1.getBoolean();
            if (synced && sameName != autoRestoreSameName) {
                autoRestoreSameName = sameName;
                tw.com.c_trec.rtmr.compat.world.convert.LegacyRestore.onSameNameOptionChanged(sameName);
            }
            autoRestoreSameName = sameName;
            RTMCore.useServerModelPack = modelPro1.getBoolean();
            smoothing = modelPro2.getBoolean();
            vehicleLightGradient = modelPro3.getBoolean();
            boolean preload = modelPro4.getBoolean();
            if (synced && preload && !preloadTextures && Platform.getEnv() == net.fabricmc.api.EnvType.CLIENT) {
                preloadTextures = true;
                tw.com.c_trec.rtmr.compat.pack.PackTextures.preloadInBackground();
            }
            preloadTextures = preload;
            lazyModelConstruct = packPro2.getBoolean();
            versionCheck = modPro1.getBoolean();
            RTMCore.connectorSearchRange = blockPro3.getInt();
            tw.com.c_trec.rtmr.ngtlib.renderer.media.MediaLimits.maxBytes = Math.max(1, mediaPro1.getInt()) * 1024L;
            tw.com.c_trec.rtmr.ngtlib.renderer.media.MediaLimits.maxImageSize = Math.max(1, mediaPro2.getInt());
            tw.com.c_trec.rtmr.compat.pack.PackLoadMode mode = tw.com.c_trec.rtmr.compat.pack.PackLoadMode.fromConfig(packPro1.getString());
            tw.com.c_trec.rtmr.compat.pack.PackLoadMode oldMode = tw.com.c_trec.rtmr.compat.pack.PackLoadMode.setFromConfig(mode);
            if (synced && oldMode != mode) {
                tw.com.c_trec.rtmr.compat.pack.RtmPackManager.onModeChanged(oldMode, mode);
            } else if (!synced && mode == tw.com.c_trec.rtmr.compat.pack.PackLoadMode.RESOURCEPACKS) {
                tw.com.c_trec.rtmr.compat.pack.PackSelection.ensureDir();
            }
            synced = true;
        } catch (RuntimeException e) {
            RTMCore.LOGGER.error("[config] {}", cfg.getConfigFile(), e);
        } finally {
            cfg.save();
        }
    }

    /**
     * port addition: whether a rail item whose player never chose "Disable Auto Split" splits its rails: the server's
     * setting on a client that received it, else this game's own config (server, single player before the join packet)
     */
    public static boolean defaultAutoSplit() {
        Boolean server = serverDisableAutoSplit;
        return !(server != null ? server : disableAutoSplitByDefault);
    }

    /** port addition: the client left the server; its settings no longer apply */
    public static void clearServerSettings() {
        serverDisableAutoSplit = null;
    }
}
