/*
 *
 *  * RealTrainMod
 *  *
 *  * Original code (c) NGT-5479 (RealTrainMod), distributed with permission; see LICENSE.txt.
 *  * Modifications (c) 2021 Kaiz_JP and other contributors (KaizPatchX).
 *  * Modifications (c) 2026 Applepie and other contributors (AppleExtended).
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): rewritten for Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * The KaizPatchX, AppleExtended and RealTrainMod:Reborn changes are licensed under the GNU Lesser
 *  * General Public License version 3 (with the Original RTM Author Exception).
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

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
    /** port addition (TrainControl, user decision 2026-12-10): HUD shows lever / effective command / channel (client) */
    public static boolean showControlSource = true;
    /** port addition (TrainControl, user decision 2026-12-10): a power notch by the driver ends an automatic operation (server) */
    public static boolean driverOverridesAuto = false;
    /** the server's disableAutoSplitByDefault on a client (PacketServerSettings), null = none received */
    public static volatile Boolean serverDisableAutoSplit;
    /** port addition (user decision 2026-11-14): restore placeholders whose old id is a registered id of the same name (no meta / tile entity); takes effect at once */
    public static boolean autoRestoreSameName = false;
    /**
     * port addition (user decision 2026-12-08, Forge only): IForgeBlockGetter#getExistingBlockEntity called off the server
     * thread (the light engine, through CB Multipart) does not load / wait for the chunk (Forge 1.20.1 lacks vanilla
     * Level#getBlockEntity's thread check: it can deadlock the server); read from the chunk in memory instead. Live.
     */
    public static boolean offThreadBlockEntityFix = true;
    /**
     * port addition (user decision 2026-12-10): vehicle / bogie movement updates only when changed (plus a heartbeat
     * and new trackers), one batch packet per player and tick (tw.com.c_trec.rtmr.network.VehicleMovementSync).
     * Server side, live; off = 1.12 one packet per car / bogie every FREQ_VEHICLE ticks.
     */
    public static boolean vehicleMovementBatching = true;
    /**
     * port addition (perf, user decision 2026-12-11): a synced DataMap value a server script writes again unchanged is
     * not sent to the players again (they have it). Server side, live; off = 1.12 one packet to every player per write.
     */
    public static boolean dataMapSkipUnchangedSync = true;
    /** port addition (user decision 2026-11-14): decode + upload every model texture while the model packs load (client, live) */
    public static boolean preloadTextures = false;
    /** port addition (memory, user decision 2026-11-22): construct model sets on first use instead of at load (client; next pack load) */
    public static boolean lazyModelConstruct = false;
    /**
     * port addition (perf, user decision 2026-11-30): render options of the client (category Render; take effect at once,
     * tw.com.c_trec.rtmr.render.RenderConfig): A = batched draws carried across block entities (RenderPerf.crossbatch),
     * the batch fallback for GPUs without multi draw indirect (RenderPerf.instanced: multi draw calls, macOS; default on since
     * the Mac measurement of 2026-12-01),
     * C = distant rail scripts replayed instead of run every frame (RailScriptThrottle), its near distance (blocks),
     * per-frame time budget (ms) and staleness bound (ms); near rail scripts replayed while they draw the same (replayUnchangedModels)
     */
    public static boolean crossBlockEntityBatching = true;
    public static boolean instancedBatchFallback = true;
    public static boolean distantRailScriptThrottle = true;
    /** port addition (user decision 2026-12-01): vehicle animations (doors, pantographs, wheels, seats, rollsign) drawn between ticks (AnimSmoothing) */
    public static boolean smoothVehicleAnimation = true;
    public static int distantRailScriptNear = 64;
    public static double distantRailScriptBudgetMs = 1.5D;
    public static int distantRailScriptMaxStaleMs = 1000;
    /** port addition (perf, user decision 2026-12-02): frustum test under shader pack programs, main pass only (RenderPerf.iriscull) */
    public static boolean shaderPackViewCulling = true;
    /** port addition (perf, user decision 2026-12-02): replayed records draw baked runs (RenderPerf.replaybake, ReplayBake) */
    public static boolean bakeReplayedDraws = true;
    /**
     * port addition (user decision 2026-12-02): the switches that only a JVM argument turned on before, as options (default
     * off as before): RenderPerf.mergebake (display lists merged across transforms, a few edge pixels differ) and
     * RenderPerf.crossgroup (opaque cross-block-entity draws grouped by state, depth ties can differ)
     */
    public static boolean mergeTransformedListDraws = false;
    public static boolean groupBlockEntityDrawsByState = false;
    /** port addition (perf, user decision 2026-12-05): static rail lists compiled before the rail is first on screen (RailListPrewarm), time per frame (ms) */
    public static boolean railListPrewarm = true;
    public static double railListPrewarmBudgetMs = 2.0D;
    /**
     * port addition (perf, retained renderer P4, user decision 2026-12-05): one option for every model drawn again from what
     * it drew while nothing about it changed (standing trains: VehicleRenderCache; near rail scripts: RailScriptThrottle#nearReplay;
     * insulators and wires: WiringRenderCache; ornaments, railroad signs, machines, signals, rails: retained.BlockEntityKinds),
     * and one for drawing those together per block region (retained.SectionStore). Replaces vehicleRenderReplay,
     * nearRailScriptReplay, wireRenderReplay, blockEntityReplay / wireRegionMerge, blockEntityRegionMerge (values not carried
     * over, keys removed from rtm.cfg: user decision). Each part still has its -Drtm.perf.* switch (RenderConfig)
     */
    public static boolean replayUnchangedModels = true;
    public static boolean replayRegionMerge = true;
    /** rtm.cfg Render keys of before 2026-12-05 replaced by replayUnchangedModels / replayRegionMerge, removed when the file is read */
    private static final String[] OLD_RENDER_KEYS = {"vehicleRenderReplay", "nearRailScriptReplay", "wireRenderReplay", "wireRegionMerge", "blockEntityReplay", "blockEntityRegionMerge"};
    /**
     * port addition (user decision 2026-11-30): pack identifiers (file / folder names, * and ? wildcards) whose scripts
     * read RTMCore.VERSION as KaizPatchX ("2.4.24 KaizPatchX/1.10.4"), see tw.com.c_trec.rtmr.compat.script.PackPersona;
     * read when the scripts are set up (next pack load)
     */
    public static String kaizPatchXPersonaPacks = tw.com.c_trec.rtmr.compat.script.PackPersona.DEFAULT_PACKS;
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

            // port addition (TrainControl, user decisions 2026-12-10): take effect at once
            LegacyConfiguration.Property trainPro1 = cfg.get("Train", "showControlSource", true);
            trainPro1.setComment("While an automatic system (ATS, ATC, ATO ...) makes the train run otherwise than the driver's lever, the train HUD shows both and the system, e.g. \"P5 -> B4 [ATC]\". Client side, takes effect at once. (default:true)");
            LegacyConfiguration.Property trainPro2 = cfg.get("Train", "driverOverridesAuto", false);
            trainPro2.setComment("While an automatic operation system (ATO, TASC) drives the train: false = the driver's power notches are ignored (braking harder than the system always brakes); true = moving the lever to a power notch ends the automatic operation and the driver takes over. Server side, takes effect at once. (default:false)");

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
            // port addition (pack manager, user decision 2026-11-13): where add-on packs load from; takes effect at once (pack reload).
            // Default resourcepacks since 0.3.0-beta (user decision 2026-11-30; was mods)
            LegacyConfiguration.Property packPro1 = cfg.get("ModelPack", "packLoadMode", "resourcepacks");
            packPro1.setComment("Where RTM add-on packs are loaded from: mods = every pack in mods/ (1.12 behaviour), resourcepacks = the packs enabled in resourcepacks/rtm/ (config/rtm_modelpacks.json; packs in mods/ are ignored). Changing it reloads the packs at once. An existing rtm.cfg keeps its value. (default:resourcepacks)");
            packPro1.setValidValues(tw.com.c_trec.rtmr.compat.pack.PackLoadMode.CONFIG_VALUES);
            // port addition (memory, user decision 2026-11-22): lazy model construction; read when the packs load (restart or pack reload)
            LegacyConfiguration.Property packPro2 = cfg.get("ModelPack", "lazyModelConstruct", false);
            packPro2.setComment("Save memory: the models of the add-on packs are built the first time they are needed (placed, shown, selected) instead of all while the packs load. Loading is faster and uses less memory; using a model for the first time makes the game pause for a moment. Takes effect the next time the packs load (restart or pack reload). Client side. (default:false)");
            LegacyConfiguration.Property modPro1 = cfg.get("Mod", "version check", true);
            modPro1.setComment("");
            // port addition (user decision 2026-12-08): Forge only, server side, takes effect at once
            LegacyConfiguration.Property modPro2 = cfg.get("Mod", "offThreadBlockEntityFix", true);
            modPro2.setComment("Forge only: when another mod reads a block entity from outside the server thread (CB Multipart does while light is calculated), it is read from the chunk in memory instead of waiting for the server thread to load the chunk, which can freeze the server for good (both wait for each other). Has no effect on Fabric. Server side, takes effect at once. (default:true)");
            // port addition (user decision 2026-12-10): server side, takes effect at once
            LegacyConfiguration.Property modPro3 = cfg.get("Mod", "vehicleMovementBatching", true);
            modPro3.setComment("Send the position of a train car / bogie (and other RTM vehicles) to the players only when it changed, and again once a second while it stands, with all positions of a server tick in one packet per player. Without it every car and bogie sends a packet of its own ten times a second, moving or not, which with many trains makes the ping very high although the TPS is fine. Trains move and look the same either way. Players need this version of the mod. Server side, takes effect at once. (default:true)");
            // port addition (user decision 2026-12-11): server side, takes effect at once
            LegacyConfiguration.Property modPro4 = cfg.get("Mod", "dataMapSkipUnchangedSync", true);
            modPro4.setComment("When a model pack script on the server writes a synced DataMap value (TIDS displays, ATP and other train scripts do this every tick), send it to the players only when it differs from what they were last sent. Without it every write goes to every player on the server, which with many such blocks or trains keeps the server busy, makes chunks arrive slowly and pulls flying players back. Players who come near later still get the current values. Server side, takes effect at once. (default:true)");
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

            // port addition (perf, user decision 2026-11-30): client render options, take effect at once
            LegacyConfiguration.Property renderPro1 = cfg.get("Render", "crossBlockEntityBatching", true);
            renderPro1.setComment("Draw the opaque parts of neighbouring RTM block entities (rails, poles, insulators ...) together in fewer GPU calls. Same picture, faster with many block entities. Needs OpenGL multi draw indirect, or without it instancedBatchFallback (off by itself otherwise). Turn off only if something looks wrong with other mods. Client side, takes effect at once. (default:true)");
            LegacyConfiguration.Property renderPro6 = cfg.get("Render", "instancedBatchFallback", true);
            renderPro6.setComment("Graphics without OpenGL multi draw indirect (macOS and some older GPUs): draw RTM models with fewer GPU calls (several meshes per call). Same picture. Not used where multi draw indirect works. About 1.5 times the frame rate at a large rail yard on an Apple M5. Turn off only if something looks wrong. Client side, takes effect at once. (default:true)");
            LegacyConfiguration.Property renderPro8 = cfg.get("Render", "smoothVehicleAnimation", true);
            renderPro8.setComment("Draw the animations of trains and other vehicles (doors, pantographs, wheels, seat rotation, rollsign) smoothly between game ticks instead of in the 20 steps per second they advance in; only how they are drawn changes, the train itself works as before. Client side, takes effect at once. (default:true)");
            LegacyConfiguration.Property renderPro2 = cfg.get("Render", "distantRailScriptThrottle", true);
            renderPro2.setComment("Turnouts (and other rails whose pack script draws moving parts) farther than distantRailScriptNear blocks do not run their script every frame: what the script drew is drawn again, and the script runs again when the turnout moves, at most distantRailScriptMaxStaleMs later, and in turns within distantRailScriptBudgetMs per frame. Nearer ones run every frame as before unless replayUnchangedModels. Scripts that cannot be repeated this way run every frame. Client side, takes effect at once. (default:true)");
            LegacyConfiguration.Property renderPro3 = cfg.get("Render", "distantRailScriptNear", 64);
            renderPro3.setComment("Blocks from the camera within which rail scripts run every frame (distantRailScriptThrottle; see replayUnchangedModels). (default:64)");
            LegacyConfiguration.Property renderPro4 = cfg.get("Render", "distantRailScriptBudgetMs", 1.5D);
            renderPro4.setComment("Time (milliseconds) per frame for running the scripts of distant rails in turns (distantRailScriptThrottle); at least one runs every frame. Moving turnouts do not wait for it. (default:1.5)");
            LegacyConfiguration.Property renderPro5 = cfg.get("Render", "distantRailScriptMaxStaleMs", 1000);
            renderPro5.setComment("Longest time (milliseconds) a distant rail shows what its script drew before the script runs again (distantRailScriptThrottle): brightness changes and the like show at most this late. (default:1000)");
            LegacyConfiguration.Property renderPro10 = cfg.get("Render", "shaderPackViewCulling", true);
            renderPro10.setComment("With a shader pack: RTM models outside the camera's view are not drawn in the main view (they never show there). The shadow pass still draws everything, so shadows of models behind the camera stay. Turn off only if something looks wrong with a shader pack that moves geometry a lot. Client side, takes effect at once. (default:true)");
            LegacyConfiguration.Property renderPro11 = cfg.get("Render", "bakeReplayedDraws", true);
            renderPro11.setComment("Turnouts and standing trains drawn again from what their script drew (distantRailScriptThrottle, replayUnchangedModels): the many small parts drawn with the same settings and transform are combined into one model once, so they are drawn with far fewer GPU calls, most of all with a shader pack. Uses some more video memory. The picture is the same. Client side, takes effect at once. (default:true)");
            LegacyConfiguration.Property renderPro12 = cfg.get("Render", "mergeTransformedListDraws", false);
            renderPro12.setComment("When RTM models are prepared, also combine parts that are moved, turned or mirrored inside a model, so they draw with fewer GPU calls. Positions are rounded differently, so a few edge pixels can differ. Models are prepared again when this changes. Client side. (default:false)");
            LegacyConfiguration.Property renderPro13 = cfg.get("Render", "groupBlockEntityDrawsByState", false);
            renderPro13.setComment("With crossBlockEntityBatching: draw the opaque parts of neighbouring RTM block entities grouped by their render settings, with fewer GPU calls. The drawing order between groups changes, so surfaces at exactly the same depth can show the other one. Client side, takes effect at once. (default:false)");
            LegacyConfiguration.Property renderPro14 = cfg.get("Render", "railListPrewarm", true);
            renderPro14.setComment("Rails that have not been on screen yet are prepared for drawing a little at a time in the background, instead of all in the frame that first shows them (turning around, enabling a shader pack). Removes the stutter when many rails come into view at once; they look the same. Client side, takes effect at once. (default:true)");
            LegacyConfiguration.Property renderPro15 = cfg.get("Render", "railListPrewarmBudgetMs", 2.0D);
            renderPro15.setComment("Time (milliseconds) per frame, on average, for preparing rails that have not been on screen yet (railListPrewarm). (default:2.0)");
            // port addition (perf, retained renderer P4, user decision 2026-12-05): the replay options of the kinds merged
            // into two; the old keys are dropped from the file (their values are not carried over: user decision)
            for (String old : OLD_RENDER_KEYS) cfg.getCategory("Render").remove(old);
            LegacyConfiguration.Property renderPro16 = cfg.get("Render", "replayUnchangedModels", true);
            renderPro16.setComment("Models that keep drawing exactly the same are drawn again from what they drew instead of running their model scripts every frame: standing trains, turnouts within distantRailScriptNear blocks, insulators and the wires they hold, ornaments, railroad signs, machines, signals and rails. A model is drawn anew at once when something about it changes (model, placement, data from the server, doors, lights, signal, redstone, neighbouring blocks, brightness), and at least every few seconds. Models whose scripts read the time, the camera or a tick counter, or animate by themselves, keep drawing every frame. The scripts' own counters update less often. Much faster with many objects, most of all with a shader pack. Client side, takes effect at once. (default:true)");
            LegacyConfiguration.Property renderPro17 = cfg.get("Render", "replayRegionMerge", true);
            renderPro17.setComment("Insulators, ornaments, railroad signs, machines, signals and rails drawn again from what they drew (replayUnchangedModels) are drawn together, one draw per 16 x 16 block area instead of one per object. The picture is the same; with a shader pack it is much faster, since every separate draw is expensive there. An object that changes is drawn on its own at once. Client side, takes effect at once. (default:true)");

            // port addition (user decision 2026-11-30): per-pack KaizPatchX persona; read when scripts are set up. Edited on
            // the "KaizPatchX compatibility" screen (button on this config screen, toggles in the pack manager)
            LegacyConfiguration.Property scriptPro1 = cfg.get("Script", "kaizPatchXPersonaPacks", tw.com.c_trec.rtmr.compat.script.PackPersona.DEFAULT_PACKS);
            scriptPro1.setComment("Add-on packs whose scripts are told they run on KaizPatchX: RTMCore.VERSION reads \"2.4.24 KaizPatchX/1.10.4\" for them (their KaizPatchX branches run), \"2.4.24\" for every other pack. Pack file or folder names as in mods/ (or resourcepacks/rtm/), separated by commas; * matches any text, ? one character; case is ignored. A script included from another pack (//include) follows the pack of the script that includes it. On a server the server's list is used by its clients too. Takes effect the next time the packs load (restart or pack reload). (default:" + tw.com.c_trec.rtmr.compat.script.PackPersona.DEFAULT_PACKS + ")");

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
            showControlSource = trainPro1.getBoolean();
            driverOverridesAuto = trainPro2.getBoolean();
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
            crossBlockEntityBatching = renderPro1.getBoolean();
            instancedBatchFallback = renderPro6.getBoolean();
            distantRailScriptThrottle = renderPro2.getBoolean();
            smoothVehicleAnimation = renderPro8.getBoolean();
            distantRailScriptNear = Math.max(0, renderPro3.getInt());
            distantRailScriptBudgetMs = Math.max(0.0D, renderPro4.getDouble());
            distantRailScriptMaxStaleMs = Math.max(0, renderPro5.getInt());
            shaderPackViewCulling = renderPro10.getBoolean();
            bakeReplayedDraws = renderPro11.getBoolean();
            mergeTransformedListDraws = renderPro12.getBoolean();
            groupBlockEntityDrawsByState = renderPro13.getBoolean();
            railListPrewarm = renderPro14.getBoolean();
            railListPrewarmBudgetMs = Math.max(0.0D, renderPro15.getDouble());
            replayUnchangedModels = renderPro16.getBoolean();
            replayRegionMerge = renderPro17.getBoolean();
            kaizPatchXPersonaPacks = scriptPro1.getString();
            tw.com.c_trec.rtmr.compat.script.PackPersona.setPacks(kaizPatchXPersonaPacks);
            if (Platform.getEnv() == net.fabricmc.api.EnvType.CLIENT) {
                tw.com.c_trec.rtmr.render.RenderConfig.apply();
            }
            versionCheck = modPro1.getBoolean();
            offThreadBlockEntityFix = modPro2.getBoolean();
            vehicleMovementBatching = modPro3.getBoolean();
            dataMapSkipUnchangedSync = modPro4.getBoolean();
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
        tw.com.c_trec.rtmr.compat.script.PackPersona.setServerPacks(null);
    }
}
