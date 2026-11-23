package tw.com.c_trec.rtmr.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import net.minecraft.resources.ResourceLocation;
import jp.apple.appleextended.rail.TileEntityLargeRailSectionCore;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.rail.*;
import tw.com.c_trec.rtmr.rail.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;

public class RTMClient {
	/** client entrypoint (the loader glue calls it in the 1.20.4 Fabric entrypoint order) */
	public void onInitializeClient() {
		// fixRTM client init: test train texture generator, fix-rtm:test renderer (sound channels: SoundLibraryMixin)
		com.anatawa12.fixRtm.FixRtm.INSTANCE.initClient();
		tw.com.c_trec.rtmr.ngtlib.renderer.compat.BlockEntityCulling.init();
		jp.ngt.rtm.electric.RenderElectricalWiring.init(); // port: wires drawn whenever within the render distance
		tw.com.c_trec.rtmr.rail.RailBallastInvalidator.init();
		tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyTranslucentPass.init();
		tw.com.c_trec.rtmr.compat.script.LegacyMappingsClient.init();
		// port (perf): chunks that may hold conveyor scaffolds (tw.com.c_trec.rtmr.util.EntityPerfIndex)
		tw.com.c_trec.rtmr.platform.client.ClientChunkEvents.CHUNK_LOAD.register(tw.com.c_trec.rtmr.util.EntityPerfIndex::onChunkLoad);
		tw.com.c_trec.rtmr.platform.client.ClientChunkEvents.CHUNK_UNLOAD.register(tw.com.c_trec.rtmr.util.EntityPerfIndex::onChunkUnload);
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("clienttest", Boolean.getBoolean("rtm.clienttest"), ClientRenderSelfTest.class, ClientRenderSelfTest::register);
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("railtest", Boolean.getBoolean("rtm.railtest"), RailRenderSelfTest.class, RailRenderSelfTest::register);
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("traintest", Boolean.getBoolean("rtm.traintest"), TrainRenderSelfTest.class, TrainRenderSelfTest::register);
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("macswingtest", Boolean.getBoolean("rtm.macswingtest"), MacSwingSelfTest.class, MacSwingSelfTest::register);
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("gapstest", Boolean.getBoolean("rtm.gapstest"), GapsClientSelfTest.class, GapsClientSelfTest::register);
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("rendergapstest", Boolean.getBoolean("rtm.rendergapstest"), RenderGapsSelfTest.class, RenderGapsSelfTest::register);
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("signaltest", Boolean.getBoolean("rtm.signaltest"), SignalRenderSelfTest.class, SignalRenderSelfTest::register);
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("guitest", Boolean.getBoolean("rtm.guitest"), GuiRenderSelfTest.class, GuiRenderSelfTest::register);
		if (tw.com.c_trec.rtmr.devtest.SelfTestChain.enabled() && Boolean.getBoolean("rtm.guitest")) {
			GuiRenderSelfTest.startWindowPoller(); // its startup check watches from client init, as a single run
		}
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("entitytest", Boolean.getBoolean("rtm.entitytest"), tw.com.c_trec.rtmr.client.entitytest.EntityRenderSelfTest.class, tw.com.c_trec.rtmr.client.entitytest.EntityRenderSelfTest::register);
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("modeltest", Boolean.getBoolean("rtm.modeltest"), ModelRenderSelfTest.class, ModelRenderSelfTest::register);
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("culltest", Boolean.getBoolean("rtm.culltest"), CullRenderSelfTest.class, CullRenderSelfTest::register);
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("wirerendertest", Boolean.getBoolean("rtm.wirerendertest"), WireRenderSelfTest.class, WireRenderSelfTest::register);
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("texhitchtest", Boolean.getBoolean("rtm.texhitchtest"), TexHitchSelfTest.class, TexHitchSelfTest::register);
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("ornamenttest", Boolean.getBoolean("rtm.ornamenttest"), OrnamentRenderSelfTest.class, OrnamentRenderSelfTest::register);
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("mediatest", Boolean.getBoolean("rtm.mediatest"), MediaRenderSelfTest.class, MediaRenderSelfTest::register);
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("worldcontenttest", Boolean.getBoolean("rtm.worldcontenttest"), WorldContentSelfTest.class, WorldContentSelfTest::register);
		// dev-only: -PrtmUsmptest (useServerModelPack on the integrated server)
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("usmptest", Boolean.getBoolean("rtm.usmptest"), UsmpSelfTest.class, UsmpSelfTest::register);
		// dev-only: -PrtmDismounttest (player dismount position, RTMConfig#dismountInPlace)
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("dismounttest", Boolean.getBoolean("rtm.dismounttest"), DismountSelfTest.class, DismountSelfTest::register);
		// dev-only: -PrtmRetracktest (trains leaving / re-entering the tracking range: model flicker, ghost trains)
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("retracktest", Boolean.getBoolean("rtm.retracktest"), RetrackSelfTest.class, RetrackSelfTest::register);
		// dev-only: -PrtmPackmgrtest (pack manager: mode switch, enable / disable / delete packs, repeated reload)
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("packmgrtest", Boolean.getBoolean("rtm.packmgrtest"), PackManagerSelfTest.class, PackManagerSelfTest::register);
		// dev-only: -PrtmJeitest / -PrtmReitest / -PrtmRecipeviewtest (optional JEI / REI recipe lookup plugins, or neither)
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("recipeviewtest", !System.getProperty("rtm.recipeviewtest", "").isEmpty(), RecipeViewSelfTest.class, RecipeViewSelfTest::register);
		// dev-only: -PrtmGuidetest (optional Patchouli guide book, or RTM without Patchouli)
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("guidetest", Boolean.getBoolean("rtm.guidetest"), GuideSelfTest.class, GuideSelfTest::register);
		// dev-only: -PrtmFlattentest on runClient: item models / names of the flattened items (next to any other client test)
		if (Boolean.getBoolean("rtm.flattentest")) FlatteningClientSelfTest.register();
		// dev-only: -PrtmAEScripttest (AppleExtended Groovy scripts, GIF script API, pack reload button)
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("aescripttest", Boolean.getBoolean("rtm.aescripttest"), AEScriptRenderSelfTest.class, AEScriptRenderSelfTest::register);
		// dev-only: -PrtmMptest=lan|join (multiplayer with real second clients, see MpSelfTestClient)
		tw.com.c_trec.rtmr.devtest.SelfTestChain.add("mptest", tw.com.c_trec.rtmr.mptest.MpSelfTestServer.enabled(), MpSelfTestClient.class, MpSelfTestClient::register);
		// dev-only: -PrtmAll / several test flags -> the drivers above one after another in this client (SelfTestChain)
		tw.com.c_trec.rtmr.devtest.SelfTestChainClient.init();
		// NGTEventHandler#onTick(ClientTickEvent): phase END, when a client world exists
		dev.architectury.event.events.client.ClientTickEvent.CLIENT_POST.register(mc -> {
			if (mc.level != null) {
				jp.ngt.ngtlib.event.TickProcessQueue.getInstance(net.fabricmc.api.EnvType.CLIENT).onTick(mc.level);
			}
		});
		// fixRTM ThreadUtil: TickEvent.ClientTickEvent without a phase check (START and END)
		dev.architectury.event.events.client.ClientTickEvent.CLIENT_PRE.register(mc -> com.anatawa12.fixRtm.ThreadUtil.INSTANCE.onClientTick());
		dev.architectury.event.events.client.ClientTickEvent.CLIENT_POST.register(mc -> com.anatawa12.fixRtm.ThreadUtil.INSTANCE.onClientTick());
		// port (user decision 2026-11-11): models skipped by a failed construct are noticed once per game start, on the
		// first world join after the model load; the full list is in the log (PackLoadReport#logFailures)
		// (AppleExtended pack reload: once more after each reload, PackLoadReport#getLoadGeneration)
		final int[] packNoticeDone = {-1};
		dev.architectury.event.events.client.ClientTickEvent.CLIENT_POST.register(mc -> {
			if (packNoticeDone[0] == tw.com.c_trec.rtmr.compat.pack.PackLoadReport.getLoadGeneration() || mc.player == null || !jp.ngt.rtm.modelpack.ModelPackManager.INSTANCE.modelConstructed) {
				return;
			}
			packNoticeDone[0] = tw.com.c_trec.rtmr.compat.pack.PackLoadReport.getLoadGeneration();
			int models = tw.com.c_trec.rtmr.compat.pack.PackLoadReport.getFailedModels().size();
			if (models > 0) {
				mc.gui.getChat().addMessage(net.minecraft.network.chat.Component.translatable("rtm.packload.incomplete",
						tw.com.c_trec.rtmr.compat.pack.PackLoadReport.failedPackCount(), models));
			}
			// port (user decision 2026-11-13): -Xmx below the estimate for the packs, or the load was throttled for low memory
			Object[] memory = tw.com.c_trec.rtmr.fixrtm.rtm.modelpack.init.PackLoadMemory.takeNotice();
			if (memory != null) {
				mc.gui.getChat().addMessage(net.minecraft.network.chat.Component.translatable((String) memory[0],
						java.util.Arrays.copyOfRange(memory, 1, memory.length)));
			}
			// port (async pack textures): the texture preload left textures out (video memory limit)
			Object[] tex = tw.com.c_trec.rtmr.compat.pack.PackTextures.takeNotice();
			if (tex != null) {
				mc.gui.getChat().addMessage(net.minecraft.network.chat.Component.translatable((String) tex[0],
						java.util.Arrays.copyOfRange(tex, 1, tex.length)));
			}
		});

		// 1.12 ClientProxy preInit / init
		// ClientProxy#preInit versionCheck (needs rtm.cfg), then NGTLib postInit (VersionChecker.checkVersion)
		((jp.ngt.rtm.ClientProxy) jp.ngt.rtm.RTMCore.proxy).versionCheck();
		jp.ngt.ngtlib.NGTCore.proxy.postInit();
		jp.ngt.rtm.RTMBlock.initClient();
		tw.com.c_trec.rtmr.compat.world.convert.LegacyWorldConversionClient.init();
		bindTileEntityRenderers();
		bindEntityRenderers();
		jp.ngt.rtm.event.RTMKeyHandlerClient.init();
		tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandlerClient.register();
		// AppleExtended ClientProxy: MinecraftForge.EVENT_BUS.register(new ReloadGuiHandler()) (title screen "ReLoad Packs")
		jp.apple.appleextended.reloader.ReloadGuiHandler.register();
		tw.com.c_trec.rtmr.compat.pack.PackReloadClient.register(); // port (pack manager): client side of the staged pack reload
		tw.com.c_trec.rtmr.compat.pack.gui.PackManagerEntryPoints.register(); // pack manager screen: pause menu, title screen, key
		jp.ngt.rtm.RTMItem.initClient();
		jp.ngt.rtm.RTMBlock.initClient2();
		jp.ngt.rtm.RTMItem.initClient2();
		// port (wip/port-gui): decoration block renderers, screenshot camera hooks
		tw.com.c_trec.rtmr.gui.RTMGuiClientInit.init();
		// AppleExtended (ARTPE preInit, client): SoundGuard (the AppleLibs blocks themselves were removed)
		jp.apple.appleextended.train.SoundGuard.register();
		// 1.12 RTMEventHandlerClient#onLoadSound (SoundLoadEvent, fired on every sound system (re)load)
		dev.architectury.registry.ReloadListenerRegistry.register(net.minecraft.server.packs.PackType.CLIENT_RESOURCES,
				(net.minecraft.server.packs.resources.ResourceManagerReloadListener) manager -> {
					jp.ngt.rtm.RTMSound.registerSoundDomains();
				}, new ResourceLocation("rtm", "sound_domains"));
		// 1.12 GUI sheet textures rebuilt from the 1.20.4 GUI sprites (widgets.png, tabs.png, stats_icons.png)
		dev.architectury.registry.ReloadListenerRegistry.register(net.minecraft.server.packs.PackType.CLIENT_RESOURCES,
				(net.minecraft.server.packs.resources.ResourceManagerReloadListener) manager -> {
					tw.com.c_trec.rtmr.compat.gui.LegacyGuiTextures.reload(manager);
				}, new ResourceLocation("rtm", "legacy_gui_textures"));
		tw.com.c_trec.rtmr.platform.client.RtmClientPlatform.registerCoreShader(new ResourceLocation("rtm", "legacy_gl"), DefaultVertexFormat.NEW_ENTITY, LegacyGL::setShader);
	}

	/** 1.12 RTMEntity.initClient (every RTM entity type; the artillery renderer is bound in RTMFirearmClient) */
	@SuppressWarnings({"unchecked", "rawtypes"})
	private static void bindEntityRenderers() {
		net.minecraft.client.renderer.entity.EntityRendererProvider vehicle = jp.ngt.rtm.entity.vehicle.RenderVehicleBase::new;
		dev.architectury.registry.client.level.entity.EntityRendererRegistry.register(() -> jp.ngt.rtm.RTMEntity.ELECTRIC_CAR, vehicle);
		dev.architectury.registry.client.level.entity.EntityRendererRegistry.register(() -> jp.ngt.rtm.RTMEntity.DIESEL_CAR, vehicle);
		dev.architectury.registry.client.level.entity.EntityRendererRegistry.register(() -> jp.ngt.rtm.RTMEntity.TEST_CAR, vehicle);
		dev.architectury.registry.client.level.entity.EntityRendererRegistry.register(() -> jp.ngt.rtm.RTMEntity.FREIGHT_CAR, vehicle);
		dev.architectury.registry.client.level.entity.EntityRendererRegistry.register(() -> jp.ngt.rtm.RTMEntity.TANKER, vehicle);
		dev.architectury.registry.client.level.entity.EntityRendererRegistry.register(() -> jp.ngt.rtm.RTMEntity.BOGIE, jp.ngt.rtm.entity.train.RenderBogie::new);
		dev.architectury.registry.client.level.entity.EntityRendererRegistry.register(() -> jp.ngt.rtm.RTMEntity.FLOOR, jp.ngt.rtm.entity.train.parts.RenderSeat::new);
		dev.architectury.registry.client.level.entity.EntityRendererRegistry.register(() -> jp.ngt.rtm.RTMEntity.ATC, com.anatawa12.fixRtm.rtm.entity.RenderEntityElectricalWiring::new);
		dev.architectury.registry.client.level.entity.EntityRendererRegistry.register(() -> jp.ngt.rtm.RTMEntity.TRAIN_DETECTOR, com.anatawa12.fixRtm.rtm.entity.RenderEntityElectricalWiring::new);
		dev.architectury.registry.client.level.entity.EntityRendererRegistry.register(() -> jp.ngt.rtm.RTMEntity.BUMPING_POST, jp.ngt.rtm.entity.RenderEntityInstalledObject::new);
		dev.architectury.registry.client.level.entity.EntityModelLayerRegistry.register(jp.ngt.rtm.entity.npc.RenderNPC.LAYER, jp.ngt.rtm.entity.npc.RenderNPC::createLayer);
		dev.architectury.registry.client.level.entity.EntityRendererRegistry.register(() -> jp.ngt.rtm.RTMEntity.MOTORMAN, jp.ngt.rtm.entity.npc.RenderNPC::new);
		dev.architectury.registry.client.level.entity.EntityRendererRegistry.register(() -> jp.ngt.rtm.RTMEntity.NPC, jp.ngt.rtm.entity.npc.RenderNPC::new);
		dev.architectury.registry.client.level.entity.EntityRendererRegistry.register(() -> jp.ngt.rtm.RTMEntity.BULLET, jp.ngt.rtm.entity.RenderBullet::new);
		dev.architectury.registry.client.level.entity.EntityRendererRegistry.register(() -> jp.ngt.rtm.RTMEntity.CONTAINER, jp.ngt.rtm.entity.train.parts.RenderContainer::new);
		dev.architectury.registry.client.level.entity.EntityRendererRegistry.register(() -> jp.ngt.rtm.RTMEntity.ARTILLERY, jp.ngt.rtm.entity.train.parts.RenderArtillery::new);
		dev.architectury.registry.client.level.entity.EntityRendererRegistry.register(() -> jp.ngt.rtm.RTMEntity.TIE, jp.ngt.rtm.entity.train.parts.RenderTie::new);
		dev.architectury.registry.client.level.entity.EntityRendererRegistry.register(() -> jp.ngt.rtm.RTMEntity.FLUID, jp.ngt.rtm.entity.fluid.RenderFluid::new);
		tw.com.c_trec.rtmr.client.RTMFirearmClient.register();
		// 1.12 RTMEntity.initClient: EntityVehicle -> RenderVehicleBase, EntityMMBoundingBox -> RenderMMBB, EntityTrolley -> RenderTrolley
		dev.architectury.registry.client.level.entity.EntityRendererRegistry.register(() -> jp.ngt.rtm.RTMEntity.CAR, vehicle);
		dev.architectury.registry.client.level.entity.EntityRendererRegistry.register(() -> jp.ngt.rtm.RTMEntity.SHIP, vehicle);
		dev.architectury.registry.client.level.entity.EntityRendererRegistry.register(() -> jp.ngt.rtm.RTMEntity.PLANE, vehicle);
		dev.architectury.registry.client.level.entity.EntityRendererRegistry.register(() -> jp.ngt.rtm.RTMEntity.LIFT, vehicle);
		dev.architectury.registry.client.level.entity.EntityRendererRegistry.register(() -> jp.ngt.rtm.RTMEntity.MMBB, jp.ngt.rtm.entity.RenderMMBB::new);
		dev.architectury.registry.client.level.entity.EntityRendererRegistry.register(() -> jp.ngt.rtm.RTMEntity.TROLLEY, jp.ngt.rtm.entity.vehicle.RenderTrolley::new);
	}

	/** 1.12 RTMBlock.initClient: ClientRegistry.bindTileEntitySpecialRenderer (all RTM tile entity renderers) */
	@SuppressWarnings({"unchecked", "rawtypes"})
	private static void bindTileEntityRenderers() {
		dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register((net.minecraft.world.level.block.entity.BlockEntityType) NGTRegHandler.getTileEntityType(TileEntityLargeRailNormalCore.class), ctx -> RenderLargeRail.INSTANCE);
		dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register((net.minecraft.world.level.block.entity.BlockEntityType) NGTRegHandler.getTileEntityType(TileEntityLargeRailSectionCore.class), ctx -> RenderLargeRail.INSTANCE);
		dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register((net.minecraft.world.level.block.entity.BlockEntityType) NGTRegHandler.getTileEntityType(TileEntityLargeRailSwitchCore.class), ctx -> RenderLargeRail.INSTANCE);
		dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register((net.minecraft.world.level.block.entity.BlockEntityType) NGTRegHandler.getTileEntityType(TileEntityTurnTableCore.class), ctx -> new RenderTurntable());
		dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register((net.minecraft.world.level.block.entity.BlockEntityType) NGTRegHandler.getTileEntityType(TileEntityMarker.class), ctx -> RenderMarkerBlock.INSTANCE);
		// 1.12 TileEntityInsulator, TileEntityConnector (subclasses In / Out): RenderElectricalWiring
		dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register((net.minecraft.world.level.block.entity.BlockEntityType) NGTRegHandler.getTileEntityType(jp.ngt.rtm.electric.TileEntityInsulator.class), ctx -> jp.ngt.rtm.electric.RenderElectricalWiring.INSTANCE);
		dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register((net.minecraft.world.level.block.entity.BlockEntityType) NGTRegHandler.getTileEntityType(jp.ngt.rtm.electric.TileEntityConnectorIn.class), ctx -> jp.ngt.rtm.electric.RenderElectricalWiring.INSTANCE);
		dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register((net.minecraft.world.level.block.entity.BlockEntityType) NGTRegHandler.getTileEntityType(jp.ngt.rtm.electric.TileEntityConnectorOut.class), ctx -> jp.ngt.rtm.electric.RenderElectricalWiring.INSTANCE);
		jp.ngt.rtm.electric.RenderSignal renderSignal = new jp.ngt.rtm.electric.RenderSignal();
		dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register((net.minecraft.world.level.block.entity.BlockEntityType) NGTRegHandler.getTileEntityType(jp.ngt.rtm.electric.TileEntitySignal.class), ctx -> renderSignal);
		// 1.12 machines: RenderMachine
		dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register((net.minecraft.world.level.block.entity.BlockEntityType) NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityTurnstile.class), ctx -> jp.ngt.rtm.block.tileentity.RenderMachine.INSTANCE);
		dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register((net.minecraft.world.level.block.entity.BlockEntityType) NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityPoint.class), ctx -> jp.ngt.rtm.block.tileentity.RenderMachine.INSTANCE);
		dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register((net.minecraft.world.level.block.entity.BlockEntityType) NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityCrossingGate.class), ctx -> jp.ngt.rtm.block.tileentity.RenderMachine.INSTANCE);
		dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register((net.minecraft.world.level.block.entity.BlockEntityType) NGTRegHandler.getTileEntityType(jp.ngt.rtm.electric.TileEntityTicketVendor.class), ctx -> jp.ngt.rtm.block.tileentity.RenderMachine.INSTANCE);
		dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register((net.minecraft.world.level.block.entity.BlockEntityType) NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityLight.class), ctx -> jp.ngt.rtm.block.tileentity.RenderMachine.INSTANCE);
		dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register((net.minecraft.world.level.block.entity.BlockEntityType) NGTRegHandler.getTileEntityType(jp.ngt.rtm.electric.TileEntitySpeaker.class), ctx -> jp.ngt.rtm.block.tileentity.RenderMachine.INSTANCE);
		// KaizPatchX behavior (user decision 2026-11-11): K RenderStation (station frame while holding the station block)
		dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register((net.minecraft.world.level.block.entity.BlockEntityType) NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityStation.class), ctx -> jp.ngt.rtm.block.tileentity.RenderStation.INSTANCE);
		dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register((net.minecraft.world.level.block.entity.BlockEntityType) NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityMovingMachine.class), ctx -> jp.ngt.rtm.block.tileentity.RenderMovingMachine.INSTANCE);
		dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register((net.minecraft.world.level.block.entity.BlockEntityType) NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityMechanism.class), ctx -> jp.ngt.rtm.block.tileentity.RenderMechanism.INSTANCE);
		// 1.12 ornaments: RenderOrnament (one instance per type, as 1.12), sign board, railroad sign, flag, paint
		dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register((net.minecraft.world.level.block.entity.BlockEntityType) NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityFluorescent.class), ctx -> new jp.ngt.rtm.block.tileentity.RenderOrnament<>());
		dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register((net.minecraft.world.level.block.entity.BlockEntityType) NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityPipe.class), ctx -> new jp.ngt.rtm.block.tileentity.RenderOrnament<>());
		dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register((net.minecraft.world.level.block.entity.BlockEntityType) NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityScaffoldStairs.class), ctx -> new jp.ngt.rtm.block.tileentity.RenderOrnament<>());
		dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register((net.minecraft.world.level.block.entity.BlockEntityType) NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityScaffold.class), ctx -> new jp.ngt.rtm.block.tileentity.RenderOrnament<>());
		dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register((net.minecraft.world.level.block.entity.BlockEntityType) NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityPole.class), ctx -> new jp.ngt.rtm.block.tileentity.RenderOrnament<>());
		dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register((net.minecraft.world.level.block.entity.BlockEntityType) NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityPlantOrnament.class), ctx -> new jp.ngt.rtm.block.tileentity.RenderOrnament<>());
		dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register((net.minecraft.world.level.block.entity.BlockEntityType) NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityRailroadSign.class), ctx -> new jp.ngt.rtm.block.tileentity.RenderRailroadSign());
		dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register((net.minecraft.world.level.block.entity.BlockEntityType) NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntitySignBoard.class), ctx -> new jp.ngt.rtm.block.tileentity.RenderSignBoard());
		dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register((net.minecraft.world.level.block.entity.BlockEntityType) NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityPaint.class), ctx -> new jp.ngt.rtm.block.tileentity.RenderPaint());
		dev.architectury.registry.client.rendering.BlockEntityRendererRegistry.register((net.minecraft.world.level.block.entity.BlockEntityType) NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityFlag.class), ctx -> new jp.ngt.rtm.block.tileentity.RenderFlag());
	}
}
