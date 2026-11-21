package jp.ngt.rtm;

import tw.com.c_trec.rtmr.TrainServerSelfTest;

import tw.com.c_trec.rtmr.compat.pack.PackLoadReport;
import jp.ngt.rtm.modelpack.ModelPackManager;
import jp.ngt.rtm.modelpack.init.ModelPackLoadThread;
import dev.architectury.event.events.common.CommandRegistrationEvent;
import dev.architectury.event.events.common.TickEvent;
import dev.architectury.platform.Platform;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class RTMCore {
	public static final String MODID = "rtm";
	public static final String VERSION = "2.4.24";
	public static final int BUILD_NO = 43;
	public static final Logger LOGGER = LoggerFactory.getLogger("RTM");

	// 1.12.2 preInit read these from config/RTM.cfg: RTMConfig (loaded at the start of onInitialize)
	/** "Model / use ServerModelPack", default false */
	public static boolean useServerModelPack = false;
	/** "Rail / GeneratingDistance", default 64 */
	public static short railGeneratingDistance = 64;
	/** "Rail / GeneratingHeight", default 8 */
	public static short railGeneratingHeight = 8;
	/** "Rail / MarkerDisplayDistance", default 100 */
	public static short markerDisplayDistance = 100;
	/** "Sound / sound train" / 100, default 100 */
	public static float trainSoundVol = 1.0F;
	/** "Block / connector search range", default 32 */
	public static int connectorSearchRange = 32;

	public static final tw.com.c_trec.rtmr.compat.net.SimpleNetworkWrapper NETWORK_WRAPPER = new tw.com.c_trec.rtmr.compat.net.SimpleNetworkWrapper(MODID);
	public static final int PACKET_SIZE = 512;

	// 1.12 @SidedProxy(clientSide = "jp.ngt.rtm.ClientProxy", serverSide = "jp.ngt.rtm.CommonProxy")
	public static final CommonProxy proxy = createProxy();

	// 1.12 RTMCore key ids (PacketRTMKey)
	public static final byte KEY_Forward = 0;
	public static final byte KEY_Back = 1;
	public static final byte KEY_Horn = 2;
	public static final byte KEY_Chime = 3;
	public static final byte KEY_ControlPanel = 4;
	public static final byte KEY_Fire = 5;
	public static final byte KEY_ATS = 6;
	public static final byte KEY_LEFT = 7;
	public static final byte KEY_RIGHT = 8;
	public static final byte KEY_JUMP = 9;
	public static final byte KEY_SNEAK = 10;
	public static final byte KEY_EB = 11;

	private static CommonProxy createProxy() {
		// by name, like Forge @SidedProxy: a direct reference would make the verifier load the client class on servers
		if (Platform.getEnv() == net.fabricmc.api.EnvType.CLIENT) {
			try {
				return (CommonProxy) Class.forName("jp.ngt.rtm.ClientProxy").getDeclaredConstructor().newInstance();
			} catch (ReflectiveOperationException e) {
				throw new IllegalStateException(e);
			}
		}
		return new CommonProxy();
	}

	// 1.12 GUI ids (same order / values as 1.12 RTMCore)
	public static short guiIdSelectEntityModel = getNextGuiID();
	public static short guiIdSelectTileEntityModel = getNextGuiID();
	public static short guiIdSelectItemModel = getNextGuiID();
	public static short guiIdSelectTileEntityTexture = getNextGuiID();
	public static short guiIdSelectItemTexture = getNextGuiID();
	public static short guiIdSignboard = getNextGuiID();
	public static short guiIdFreightCar = getNextGuiID();
	public static short guiIdItemContainer = getNextGuiID();
	public static short guiIdTrainControlPanel = getNextGuiID();
	public static short guiIdTrainWorkBench = getNextGuiID();
	public static short guiIdSignalConverter = getNextGuiID();
	public static short guiIdTicketVendor = getNextGuiID();
	public static short guiIdStation = getNextGuiID();
	public static short guiIdPaintTool = getNextGuiID();
	public static short guiIdMovingMachine = getNextGuiID();
	public static short guiIdNPC = getNextGuiID();
	public static short guiIdMotorman = getNextGuiID();
	public static short guiIdRailMarker = getNextGuiID();
	public static short guiIdCamera = getNextGuiID();
	public static short guiIdConvertModel = getNextGuiID();
	public static short guiIdDecoration = getNextGuiID();
	public static short guiIdSpeaker = getNextGuiID();

	private static short guiId;

	private static short getNextGuiID() {
		return guiId++;
	}

	// 1.12 RTMCore permission names (PermissionManager) and constants
	public static final String EDIT_VEHICLE = "editVehicle";
	public static final String USE_RAZER = "useRazer";
	public static final String USE_GUN = "useGun";
	public static final String USE_CANNON = "useCannon";
	public static final String EDIT_RAIL = "editRail";
	public static final String DRIVE_TRAIN = "driveTrain";
	public static final String CHANGE_MODEL = "changeModel";
	public static final String EDIT_ORNAMENT = "editOrnament";
	public static final int ATOMIC_BOM_META = 2;

	public static final String AD_URL = "https://dl.dropboxusercontent.com/s/7rpcd4ycxjfnwrr/advertisement.json";

	private static boolean autoStopDone;

	/** main entrypoint (the loader glue calls it in the 1.20.4 Fabric entrypoint order) */
	public void onInitialize() {
		LOGGER.info("RTM (KaizPatchX 1.20.1 port, {}) initializing", dev.architectury.platform.Platform.isForge() ? "Forge" : "Fabric");
		// 1.12 RTM opens Swing windows (model pack load progress, colour chooser, DataMap editor, signboard font list)
		// with no fallback. 1.20 client Main sets java.awt.headless=true, and AWT caches the first isHeadless() answer;
		// the load thread created below asks it, so flip the property here, before anything touches AWT.
		// Not on macOS: AWT windows cannot coexist with the GLFW main-thread loop there.
		if (dev.architectury.platform.Platform.getEnv() == net.fabricmc.api.EnvType.CLIENT
				&& !System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("mac")) {
			System.setProperty("java.awt.headless", "false");
		}
		// port (pack manager, 0.0.16 start-up bug): config/rtm.cfg is read before fixRTM construct, which builds the model
		// pack list (FIXFileLoader) for ModelPack/packLoadMode; read later, a resourcepacks start-up scanned mods/ instead.
		// The 1.12 config values are only stored here (same values as when read after NGTLib preInit).
		RTMConfig.ensureLoaded();
		// fixRTM @Mod construct (FMLConstructionEvent: before every preInit): fix-rtm.cfg, crash callable, scripting mode
		tw.com.c_trec.rtmr.compat.script.ScriptModuleAccess.init(); // port (Forge): Nashorn module reads (before any script)
		com.anatawa12.fixRtm.FixRtm.INSTANCE.construct();
		// NGTLib is a separate @Mod in 1.12 that preInits before RTM
		jp.ngt.ngtlib.NGTCore.preInit();
		tw.com.c_trec.rtmr.compat.script.LegacyMappings.init();
		if (Boolean.getBoolean("rtm.selftest")) {
			tw.com.c_trec.rtmr.compat.script.ScriptSelfTest.run();
			tw.com.c_trec.rtmr.appleextended.script.GroovyScriptSelfTest.run(); // port: AppleExtended Groovy scripts, same names
		}

		// 1.12.2 preInit: config first (RTMConfig), then RTMResource.init()
		RTMConfig.ensureLoaded();
		RTMResource.init();

		// 1.12.2 preInit: RTMBlock.init(); RTMItem.init(); RTMEntity.init(); RTMRecipe.init(); (RTMAdvancement.init is empty in 1.12)
		CreativeTabRTM.init();
		RTMSound.init();
		RTMBlock.init();
		RTMItem.init();
		RTMEntity.init();
		RTMRecipe.init();
		// port: automatic conversion of 1.7.10 / 1.12.2 RTM worlds (placeholders, server warning, record)
		tw.com.c_trec.rtmr.compat.world.convert.LegacyWorldConversion.init();
		RTMPacket.init();
		// 1.12 NetworkRegistry.registerGuiHandler (RTMCore.init, FixRtm.init)
		tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.registerGuiHandler(MODID, new jp.ngt.rtm.gui.RTMGuiHandler());
		tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.registerGuiHandler("fix-rtm", new com.anatawa12.fixRtm.gui.GuiHandler());
		com.anatawa12.fixRtm.network.NetworkHandler.init();
		// fixRTM preInit (after RTM's: fixRTM depends on RTM): permissions, fix-rtm:test, login notice
		com.anatawa12.fixRtm.FixRtm.INSTANCE.preInit();

		// 1.12.2 init: proxy.init() -> CommonProxy / ClientProxy start "new ModelPackLoadThread(side)".
		// ClientProxy.init (key / tick handlers, initClient2) runs in RTMClient; RTM particles: RTMParticle (common) / RTMWorldClient.
		ModelPackLoadThread thread = new ModelPackLoadThread(Platform.getEnv());
		thread.start();
		// 1.12.2 complete (FMLLoadCompleteEvent): MSIMS.INSTANCE.loadData()
		jp.ngt.rtm.msims.MSIMS.registerLoadComplete();
		// 1.12.2 init: RTMTooltip.init(); MinecraftForge.EVENT_BUS.register(new RTMEventHandler())
		RTMTooltip.init();
		jp.ngt.rtm.event.RTMEventHandler.register();
		// port (perf): chunks that may hold conveyor scaffolds (tw.com.c_trec.rtmr.util.EntityPerfIndex)
		tw.com.c_trec.rtmr.platform.event.ServerChunkEvents.CHUNK_LOAD.register(tw.com.c_trec.rtmr.util.EntityPerfIndex::onChunkLoad);
		tw.com.c_trec.rtmr.platform.event.ServerChunkEvents.CHUNK_UNLOAD.register(tw.com.c_trec.rtmr.util.EntityPerfIndex::onChunkUnload);
		if (tw.com.c_trec.rtmr.util.EntityPerfIndex.CHECK) {
			dev.architectury.event.events.common.LifecycleEvent.SERVER_STOPPING.register(s -> LOGGER.info("[perfcheck] {}", tw.com.c_trec.rtmr.util.EntityPerfIndex.checkSummary()));
		}

		// fixRTM ThreadUtil: subscribed to TickEvent.ServerTickEvent without a phase check (runs at START and END)
		TickEvent.SERVER_PRE.register(server -> com.anatawa12.fixRtm.ThreadUtil.INSTANCE.onServerTick());
		TickEvent.SERVER_POST.register(server -> com.anatawa12.fixRtm.ThreadUtil.INSTANCE.onServerTick());

		// dev-only chain (-PrtmAll on runServer): the -Drtm.autostop run below as a step of its own (no listener)
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("autostop", false, null, () -> {
		});
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("entityservertest", Boolean.getBoolean("rtm.entityservertest"), tw.com.c_trec.rtmr.entitytest.EntityServerSelfTest.class, tw.com.c_trec.rtmr.entitytest.EntityServerSelfTest::register);
		// dev-only: -PrtmMptest (server half of the multiplayer self test; LAN host or dedicated server)
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("mptest", tw.com.c_trec.rtmr.mptest.MpSelfTestServer.enabled(), tw.com.c_trec.rtmr.mptest.MpSelfTestServer.class, tw.com.c_trec.rtmr.mptest.MpSelfTestServer::register);
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("trainservertest", Boolean.getBoolean("rtm.trainservertest"), TrainServerSelfTest.class, TrainServerSelfTest::register);

		// 1.12 RTMCore#init: ForgeChunkManager.setForcedChunkLoadingCallback(this, RTMChunkManager.INSTANCE)
		//  (the chunk loader tickets are saved with each level and handed back to the loaders on load)
		tw.com.c_trec.rtmr.compat.world.ForgeChunkManager.setForcedChunkLoadingCallback(jp.ngt.rtm.world.RTMChunkManager.INSTANCE);
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("tickettest", Boolean.getBoolean("rtm.tickettest"), tw.com.c_trec.rtmr.entitytest.TicketServerSelfTest.class, tw.com.c_trec.rtmr.entitytest.TicketServerSelfTest::register);
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("wiretest", Boolean.getBoolean("rtm.wiretest"), tw.com.c_trec.rtmr.entitytest.WireServerSelfTest.class, tw.com.c_trec.rtmr.entitytest.WireServerSelfTest::register);

		// RTMEventHandler#onLoadWorld (WorldEvent.Load): FormationManager.loadData (overworld only)
		dev.architectury.event.events.common.LifecycleEvent.SERVER_LEVEL_LOAD.register(world ->
				jp.ngt.rtm.entity.train.util.FormationManager.getInstance().loadData(world));

		// RTMEventHandler#onServerConnectionFromClient: send the model set names to clients of a multiplayer / LAN server.
		// 1.12 fired on the netty thread while the FML handshake ran; the packets are queued the same way here.
		tw.com.c_trec.rtmr.platform.event.ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			if (jp.ngt.ngtlib.util.NGTUtil.isSMP() || jp.ngt.ngtlib.util.NGTUtil.openedLANWorld()) {
				ModelPackManager.INSTANCE.sendModelSetsToClient(handler.player);
			}
		});
		// RTMEventHandler#onPlayerLoggedIn: DecorationStore.loadModels (decoration block models saved in the world)
		tw.com.c_trec.rtmr.platform.event.ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
				jp.ngt.rtm.block.decoration.DecorationStore.INSTANCE.loadModels(handler.player.level()));

		// port: optional Patchouli guide book rtm:guide (multiblock previews, the book once per player and world)
		tw.com.c_trec.rtmr.compat.patchouli.RTMGuideBook.init();

		// fixRTM: FixRtm.onServerTick rethrows a crash reported by the model pack threads on the server thread
		TickEvent.SERVER_POST.register(server -> {
			com.anatawa12.fixRtm.FixRtm.INSTANCE.onServerTick();
			// dev-only: -Drtm.autostop runs "/rtm packs" once model packs are constructed, then stops the server
			if ((Boolean.getBoolean("rtm.autostop") || tw.com.c_trec.rtmr.compat.pack.PackStartSelfTest.enabled()) && !autoStopDone && ModelPackManager.INSTANCE.modelConstructed) {
				autoStopDone = true;
				server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "rtm packs");
				if (tw.com.c_trec.rtmr.compat.pack.PackStartSelfTest.enabled()) tw.com.c_trec.rtmr.compat.pack.PackStartSelfTest.run();
				LOGGER.info("[rtm.autostop] model packs constructed, stopping server");
				server.halt(false);
			}
		});

		// 1.12 server commands: NGTCore#serverStarting (ngt, protect, permit, usage) and RTMCommand.init (npc, rtm, mctrl,
		// trec); "/rtm packs" (port addition) and add-on sub commands join the same "/rtm" literal below.
		// fixRTM FixRtm#preInit: PermissionManager.registerBuiltinPermissions (the /permit tab completion list)
		com.anatawa12.fixRtm.PermissionManager.registerBuiltinPermissions();
		CommandRegistrationEvent.EVENT.register((dispatcher, registryAccess, environment) -> {
			jp.ngt.rtm.command.RTMCommand.initNGT(dispatcher);
			jp.ngt.rtm.command.RTMCommand.init(dispatcher);
		});
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("commandtest", Boolean.getBoolean("rtm.commandtest"), tw.com.c_trec.rtmr.command.CommandServerSelfTest.class, tw.com.c_trec.rtmr.command.CommandServerSelfTest::register);
		// port: /rtm packs (load summary); pack manager phase 2: list / enable / disable / reload
		CommandRegistrationEvent.EVENT.register((dispatcher, registryAccess, environment) ->
				tw.com.c_trec.rtmr.compat.pack.PackCommands.register(dispatcher));
		// pack manager: after a reload of this server's packs, send the model list to the players again
		tw.com.c_trec.rtmr.compat.pack.RtmPackManager.installServerListResend();
	}
}
