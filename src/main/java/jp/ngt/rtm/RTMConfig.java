package jp.ngt.rtm;

import jp.ngt.rtm.compat.config.LegacyConfiguration;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;

/**
 * config/rtm.cfg (Forge's suggested file of mod id "rtm"), the 1.12.2 AppleExtended RTM properties with their 1.12
 * categories, names, defaults and comments (A RTMCore#preInit); the values go to the same RTMCore fields.
 * Loaded by RTMCore#onInitialize before the pack loader starts ({@link #ensureLoaded}, as the 1.12 preInit read it
 * first: useServerModelPack is read by that loader); the second "main" entrypoint then finds it loaded.
 * KaizPatchX behavior (user decision 2026-11-11): K's config screen (RTMConfigGuiFactory, jp.ngt.rtm.gui) edits this
 * file and re-runs {@link #syncConfig()} (K RTMTickHandlerClient#onConfigChanged).
 */
public final class RTMConfig implements ModInitializer {
    public static LegacyConfiguration cfg;

    /** "Sound / sound gun" / 100 (ItemGun, EntityBullet, EntityArtillery) */
    public static float gunSoundVol = 1.0F;
    public static boolean gunBreakBlock = true;
    public static boolean deleteBat = false;
    public static boolean smoothing = true;
    public static boolean versionCheck = true;
    public static int mirrorTextureSize = 512;
    public static byte mirrorRenderingFrequency = 1;
    /** port addition: RTM trains run on MTR (Minecraft Transit Railway) rails, jp.ngt.rtm.compat.mtr (server side, live) */
    public static boolean mtrRailCompat = true;
    /** port addition: RTM trains on MTR rails occupy MTR signal blocks (MTR trains stop behind them) */
    public static boolean mtrSignalOccupancy = true;
    /** port addition: AppleExtended per-car light gradient (K/A item 3; false = KaizPatchX, single entity brightness) */
    public static boolean vehicleLightGradient = true; // user decision 2026-11-12: AppleExtended per-car light gradient on by default
    /**
     * port addition: a player getting off a train / seat stays where they sat (true) instead of being put beside the
     * car (false = 1.12 EntityVehicleBase#fixRiderPosOnDismount). Server side, live. Non-player passengers (mobs, NPCs)
     * always get the 1.12 placement.
     */
    public static boolean dismountInPlace = true; // user decision 2026-11-13: in-place dismount for players by default
    /** port addition (user decision 2026-11-14): restore placeholders whose old id is a registered id of the same name (no meta / tile entity); takes effect at once */
    public static boolean autoRestoreSameName = false;
    /** port addition (user decision 2026-11-14): decode + upload every model texture while the model packs load (client, live) */
    public static boolean preloadTextures = false;
    /** port (pack manager): the first syncConfig (start-up) sets the pack load mode without a reload */
    private static boolean synced;

    @Override
    public void onInitialize() {
        ensureLoaded();
    }

    /** loads config/rtm.cfg once (RTMCore#onInitialize calls this before starting the pack loader) */
    public static void ensureLoaded() {
        if (cfg == null) {
            init(new LegacyConfiguration(FabricLoader.getInstance().getConfigDir().resolve(RTMCore.MODID + ".cfg").toFile()));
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
            // port additions (MTR rail compat): take effect at once, no restart
            LegacyConfiguration.Property railPro4 = cfg.get("Rail", "mtrRailCompat", true);
            railPro4.setComment("Let RTM trains run on MTR (Minecraft Transit Railway 4.0.5) rails. Server side. (default:true)");
            LegacyConfiguration.Property railPro5 = cfg.get("Rail", "mtrSignalOccupancy", true);
            railPro5.setComment("RTM trains on MTR rails occupy MTR signal blocks, so MTR trains stop behind them. Server side. (default:true)");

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
            packPro1.setValidValues(jp.ngt.rtm.compat.pack.PackLoadMode.CONFIG_VALUES);
            LegacyConfiguration.Property modPro1 = cfg.get("Mod", "version check", true);
            modPro1.setComment("");
            LegacyConfiguration.Property blockPro1 = cfg.get("Block", "mirror texture size", 512);
            blockPro1.setComment("FrameBuffer size for mirror. (Recomended size : 256~2048)");
            LegacyConfiguration.Property blockPro2 = cfg.get("Block", "mirror render frequency", 1);
            blockPro2.setComment("Frequency of rendering mirror. (1 : Full tick)");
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
            blockPro1.setRequiresMcRestart(true);
            blockPro2.setRequiresMcRestart(true);

            RTMCore.trainSoundVol = (float) soundPro1.getInt() / 100.0F;
            gunSoundVol = (float) soundPro3.getInt() / 100.0F;
            RTMCore.railGeneratingDistance = (short) railPro1.getInt();
            RTMCore.railGeneratingHeight = (short) railPro2.getInt();
            RTMCore.markerDisplayDistance = (short) railPro3.getInt();
            mtrRailCompat = railPro4.getBoolean();
            mtrSignalOccupancy = railPro5.getBoolean();
            gunBreakBlock = itemPro1.getBoolean();
            deleteBat = entityPro1.getBoolean();
            dismountInPlace = entityPro2.getBoolean();
            boolean sameName = legacyPro1.getBoolean();
            if (synced && sameName != autoRestoreSameName) {
                autoRestoreSameName = sameName;
                jp.ngt.rtm.compat.world.convert.LegacyRestore.onSameNameOptionChanged(sameName);
            }
            autoRestoreSameName = sameName;
            RTMCore.useServerModelPack = modelPro1.getBoolean();
            smoothing = modelPro2.getBoolean();
            vehicleLightGradient = modelPro3.getBoolean();
            boolean preload = modelPro4.getBoolean();
            if (synced && preload && !preloadTextures && FabricLoader.getInstance().getEnvironmentType() == net.fabricmc.api.EnvType.CLIENT) {
                preloadTextures = true;
                jp.ngt.rtm.compat.pack.PackTextures.preloadInBackground();
            }
            preloadTextures = preload;
            versionCheck = modPro1.getBoolean();
            mirrorTextureSize = blockPro1.getInt();
            mirrorRenderingFrequency = (byte) blockPro2.getInt();
            RTMCore.connectorSearchRange = blockPro3.getInt();
            jp.ngt.ngtlib.renderer.media.MediaLimits.maxBytes = Math.max(1, mediaPro1.getInt()) * 1024L;
            jp.ngt.ngtlib.renderer.media.MediaLimits.maxImageSize = Math.max(1, mediaPro2.getInt());
            jp.ngt.rtm.compat.pack.PackLoadMode mode = jp.ngt.rtm.compat.pack.PackLoadMode.fromConfig(packPro1.getString());
            jp.ngt.rtm.compat.pack.PackLoadMode oldMode = jp.ngt.rtm.compat.pack.PackLoadMode.setFromConfig(mode);
            if (synced && oldMode != mode) {
                jp.ngt.rtm.compat.pack.RtmPackManager.onModeChanged(oldMode, mode);
            } else if (!synced && mode == jp.ngt.rtm.compat.pack.PackLoadMode.RESOURCEPACKS) {
                jp.ngt.rtm.compat.pack.PackSelection.ensureDir();
            }
            synced = true;
        } catch (RuntimeException e) {
            RTMCore.LOGGER.error("[config] {}", cfg.getConfigFile(), e);
        } finally {
            cfg.save();
        }
    }
}
