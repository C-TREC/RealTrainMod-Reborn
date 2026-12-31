package tw.com.c_trec.rtmr.client;

import tw.com.c_trec.rtmr.gui.config.ConfigScreenKey;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import net.minecraft.resources.ResourceLocation;
import jp.apple.appleextended.rail.TileEntityLargeRailSectionCore;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.rail.*;
import tw.com.c_trec.rtmr.rail.*;
import tw.com.c_trec.rtmr.train.DriverHeightClient;
import tw.com.c_trec.rtmr.train.spray.SnowSpray;
import tw.com.c_trec.rtmr.train.weather.TrainShelter;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;

public class RTMClient {
	/** client entrypoint (the loader glue calls it in the 1.20.4 Fabric entrypoint order) */
	public void onInitializeClient() {
		// fixRTM client init: test train texture generator, fix-rtm:test renderer (sound channels: SoundLibraryMixin)
		com.anatawa12.fixRtm.FixRtm.INSTANCE.initClient();
		tw.com.c_trec.rtmr.ngtlib.renderer.compat.BlockEntityCulling.init();
		jp.ngt.rtm.electric.RenderElectricalWiring.init(); // wires drawn whenever within the render distance
		tw.com.c_trec.rtmr.rail.RailBallastInvalidator.init();
		RoadbedSnow.init();
		StormSnow.init();
		SnowSpray.init();
		TrainShelter.init();
		// the models of the objects the client knows are read back from the geometry file before they are drawn
		jp.ngt.rtm.modelpack.state.ResourceState.onResolved = tw.com.c_trec.rtmr.modelpack.ModelWarmup::known;
		dev.architectury.event.events.client.ClientTickEvent.CLIENT_POST.register(mc -> tw.com.c_trec.rtmr.modelpack.IdleModelUnload.onClientTick());
		dev.architectury.event.events.client.ClientTickEvent.CLIENT_POST.register(mc -> DriverHeightClient.tick());
		tw.com.c_trec.rtmr.platform.client.ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> DriverHeightClient.joined());
		// static rail lists of loaded rails compiled before they are first on screen (tw.com.c_trec.rtmr.render.RailListPrewarm)
		tw.com.c_trec.rtmr.platform.client.WorldRenderEvents.END.register(ctx -> tw.com.c_trec.rtmr.render.RailListPrewarm.frame(ctx.tickDelta()));
		// the colours of rails from above for the Distant Horizons far view (tw.com.c_trec.rtmr.compat.dh)
		tw.com.c_trec.rtmr.platform.client.WorldRenderEvents.END.register(ctx -> tw.com.c_trec.rtmr.compat.dh.RailTopColors.frame());
		tw.com.c_trec.rtmr.platform.client.WorldRenderEvents.END.register(ctx -> tw.com.c_trec.rtmr.compat.dh.FarModels.frame());
		tw.com.c_trec.rtmr.platform.client.ClientChunkEvents.CHUNK_LOAD.register(tw.com.c_trec.rtmr.compat.dh.FarModels::chunkLoaded);
		dev.architectury.event.events.client.ClientTickEvent.CLIENT_POST.register(mc -> {
			tw.com.c_trec.rtmr.compat.dh.FarModels.tick();
			tw.com.c_trec.rtmr.compat.dh.FarTrains.tick();
		});
		tw.com.c_trec.rtmr.platform.client.WorldRenderEvents.END.register(ctx -> tw.com.c_trec.rtmr.compat.dh.FarTrains.frame());
		tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyTranslucentPass.init();
		// window / framebuffer size, GL renderer and the draw batching path, once at start-up
		dev.architectury.event.events.client.ClientLifecycleEvent.CLIENT_STARTED.register(mc -> tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL.logStartup());
		tw.com.c_trec.rtmr.compat.script.LegacyMappingsClient.init();
		// chunks that may hold conveyor scaffolds (tw.com.c_trec.rtmr.util.EntityPerfIndex)
		tw.com.c_trec.rtmr.platform.client.ClientChunkEvents.CHUNK_LOAD.register(tw.com.c_trec.rtmr.util.EntityPerfIndex::onChunkLoad);
		tw.com.c_trec.rtmr.platform.client.ClientChunkEvents.CHUNK_UNLOAD.register(tw.com.c_trec.rtmr.util.EntityPerfIndex::onChunkUnload);
		// rail base blocks waiting for a chunk before their client setup can go on (tw.com.c_trec.rtmr.rail.RailBaseTicking)
		tw.com.c_trec.rtmr.platform.client.ClientChunkEvents.CHUNK_LOAD.register(tw.com.c_trec.rtmr.rail.RailBaseTicking::onClientChunkLoad);
		// the server settings (PacketServerSettings) end with the connection
		tw.com.c_trec.rtmr.platform.client.ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> jp.ngt.rtm.RTMConfig.clearServerSettings());
		tw.com.c_trec.rtmr.platform.client.ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> tw.com.c_trec.rtmr.compat.dh.FarModels.left());
		// NGTEventHandler#onTick(ClientTickEvent): phase END, when a client world exists
		dev.architectury.event.events.client.ClientTickEvent.CLIENT_POST.register(mc -> {
			if (mc.level != null) {
				jp.ngt.ngtlib.event.TickProcessQueue.getInstance(net.fabricmc.api.EnvType.CLIENT).onTick(mc.level);
			}
		});
		// one-shot sounds due while the client stood still are dropped (SoundEngineState)
		dev.architectury.event.events.client.ClientTickEvent.CLIENT_PRE.register(mc -> tw.com.c_trec.rtmr.ngtlib.sound.SoundEngineState.onClientTick());
		// fixRTM ThreadUtil: TickEvent.ClientTickEvent without a phase check (START and END)
		dev.architectury.event.events.client.ClientTickEvent.CLIENT_PRE.register(mc -> com.anatawa12.fixRtm.ThreadUtil.INSTANCE.onClientTick(mc.level != null));
		// after the packets of the tick (ThreadUtil), before the vehicles
		dev.architectury.event.events.client.ClientTickEvent.CLIENT_PRE.register(mc -> {
			if (!mc.isPaused()) tw.com.c_trec.rtmr.train.VehicleClock.SHARED.tick();
		});
		tw.com.c_trec.rtmr.platform.client.ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> tw.com.c_trec.rtmr.train.VehicleClock.SHARED.clear());
		// rail map samples kept for the render thread (tw.com.c_trec.rtmr.rail.RailSampleMemo)
		dev.architectury.event.events.client.ClientTickEvent.CLIENT_PRE.register(mc -> tw.com.c_trec.rtmr.rail.RailSampleMemo.onClientTick());
		dev.architectury.event.events.client.ClientTickEvent.CLIENT_POST.register(mc -> com.anatawa12.fixRtm.ThreadUtil.INSTANCE.onClientTick(mc.level != null));
		// models skipped by a failed construct are noticed once per game start, on the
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
			// -Xmx below the estimate for the packs, or the load was throttled for low memory
			Object[] memory = tw.com.c_trec.rtmr.fixrtm.rtm.modelpack.init.PackLoadMemory.takeNotice();
			if (memory != null) {
				mc.gui.getChat().addMessage(net.minecraft.network.chat.Component.translatable((String) memory[0],
						java.util.Arrays.copyOfRange(memory, 1, memory.length)));
			}
			// the texture preload left textures out (video memory limit)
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
		// before the key handler, which acts on the presses the controller's buttons add
		tw.com.c_trec.rtmr.train.controller.TrainControllerClient.init();
		jp.ngt.rtm.event.RTMKeyHandlerClient.init();
		tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandlerClient.register();
		// AppleExtended ClientProxy: MinecraftForge.EVENT_BUS.register(new ReloadGuiHandler()) (title screen "ReLoad Packs")
		jp.apple.appleextended.reloader.ReloadGuiHandler.register();
		tw.com.c_trec.rtmr.compat.pack.PackReloadClient.register(); // client side of the staged pack reload
		tw.com.c_trec.rtmr.serverpack.ServerPackHud.register(); // RTMR server packs: leave = unload, download HUD
		tw.com.c_trec.rtmr.compat.pack.gui.PackManagerEntryPoints.register(); // pack manager screen: pause menu, title screen, key
		ConfigScreenKey.register();
		jp.ngt.rtm.RTMItem.initClient();
		tw.com.c_trec.rtmr.item.flag.client.SignalFlagClient.init();
		tw.com.c_trec.rtmr.formation.client.FormationClient.init();
		jp.ngt.rtm.RTMBlock.initClient2();
		jp.ngt.rtm.RTMItem.initClient2();
		// decoration block renderers, screenshot camera hooks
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
		// KaizPatchX behavior: K RenderStation (station frame while holding the station block)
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
