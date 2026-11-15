package jp.ngt.rtm.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import jp.ngt.ngtlib.renderer.compat.LegacyGL;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.rendering.v1.CoreShaderRegistrationCallback;
import net.minecraft.resources.ResourceLocation;
import jp.apple.appleextended.rail.TileEntityLargeRailSectionCore;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.rail.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;

public class RTMClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		// fixRTM client init: test train texture generator, fix-rtm:test renderer (sound channels: SoundLibraryMixin)
		com.anatawa12.fixRtm.FixRtm.INSTANCE.initClient();
		jp.ngt.ngtlib.renderer.compat.BlockEntityCulling.init();
		jp.ngt.rtm.electric.RenderElectricalWiring.init(); // port: wires drawn whenever within the render distance
		jp.ngt.rtm.rail.RailBallastInvalidator.init();
		jp.ngt.ngtlib.renderer.compat.LegacyTranslucentPass.init();
		jp.ngt.rtm.compat.script.LegacyMappingsClient.init();
		// port (perf): chunks that may hold conveyor scaffolds (jp.ngt.rtm.util.EntityPerfIndex)
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents.CHUNK_LOAD.register(jp.ngt.rtm.util.EntityPerfIndex::onChunkLoad);
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents.CHUNK_UNLOAD.register(jp.ngt.rtm.util.EntityPerfIndex::onChunkUnload);
		if (Boolean.getBoolean("rtm.clienttest")) {
			ClientRenderSelfTest.register();
		}
		if (Boolean.getBoolean("rtm.railtest")) {
			RailRenderSelfTest.register();
		}
		if (Boolean.getBoolean("rtm.traintest")) {
			TrainRenderSelfTest.register();
		}
		if (Boolean.getBoolean("rtm.macswingtest")) {
			MacSwingSelfTest.register();
		}
		if (Boolean.getBoolean("rtm.gapstest")) {
			GapsClientSelfTest.register();
		}
		if (Boolean.getBoolean("rtm.rendergapstest")) {
			RenderGapsSelfTest.register();
		}
		if (Boolean.getBoolean("rtm.signaltest")) {
			SignalRenderSelfTest.register();
		}
		if (Boolean.getBoolean("rtm.guitest")) {
			GuiRenderSelfTest.register();
		}
		if (Boolean.getBoolean("rtm.entitytest")) {
			jp.ngt.rtm.client.entitytest.EntityRenderSelfTest.register();
		}
		if (Boolean.getBoolean("rtm.modeltest")) {
			ModelRenderSelfTest.register();
		}
		if (Boolean.getBoolean("rtm.culltest")) {
			CullRenderSelfTest.register();
		}
		if (Boolean.getBoolean("rtm.texhitchtest")) {
			TexHitchSelfTest.register();
		}
		if (Boolean.getBoolean("rtm.aeblockstest")) {
			AeBlocksSelfTest.register();
		}
		if (Boolean.getBoolean("rtm.ornamenttest")) {
			OrnamentRenderSelfTest.register();
		}
		if (Boolean.getBoolean("rtm.mediatest")) {
			MediaRenderSelfTest.register();
		}
		if (Boolean.getBoolean("rtm.worldcontenttest")) {
			WorldContentSelfTest.register();
		}
		// dev-only: -PrtmUsmptest (useServerModelPack on the integrated server)
		if (Boolean.getBoolean("rtm.usmptest")) {
			UsmpSelfTest.register();
		}
		// dev-only: -PrtmDismounttest (player dismount position, RTMConfig#dismountInPlace)
		if (Boolean.getBoolean("rtm.dismounttest")) {
			DismountSelfTest.register();
		}
		// dev-only: -PrtmRetracktest (trains leaving / re-entering the tracking range: model flicker, ghost trains)
		if (Boolean.getBoolean("rtm.retracktest")) {
			RetrackSelfTest.register();
		}
		// dev-only: -PrtmPackmgrtest (pack manager: mode switch, enable / disable / delete packs, repeated reload)
		if (Boolean.getBoolean("rtm.packmgrtest")) {
			PackManagerSelfTest.register();
		}
		// dev-only: -PrtmJeitest / -PrtmReitest / -PrtmRecipeviewtest (optional JEI / REI recipe lookup plugins, or neither)
		if (!System.getProperty("rtm.recipeviewtest", "").isEmpty()) {
			RecipeViewSelfTest.register();
		}
		// dev-only: -PrtmGuidetest (optional Patchouli guide book, or RTM without Patchouli)
		if (Boolean.getBoolean("rtm.guidetest")) {
			GuideSelfTest.register();
		}
		// dev-only: -PrtmAEScripttest (AppleExtended Groovy scripts, GIF script API, pack reload button)
		if (Boolean.getBoolean("rtm.aescripttest")) {
			AEScriptRenderSelfTest.register();
		}
		// dev-only: -PrtmMptest=lan|join (multiplayer with real second clients, see MpSelfTestClient)
		if (jp.ngt.rtm.mptest.MpSelfTestServer.enabled()) {
			MpSelfTestClient.register();
		}
		// dev-only: -PrtmMtrtest (RTM trains on MTR rails; the test is in the MTR compat impl package)
		if (Boolean.getBoolean("rtm.mtrtest")) {
			jp.ngt.rtm.compat.mtr.MtrRailCompat.registerSelfTest();
		}
		// NGTEventHandler#onTick(ClientTickEvent): phase END, when a client world exists
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.level != null) {
				jp.ngt.ngtlib.event.TickProcessQueue.getInstance(net.fabricmc.api.EnvType.CLIENT).onTick(mc.level);
			}
		});
		// fixRTM ThreadUtil: TickEvent.ClientTickEvent without a phase check (START and END)
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.START_CLIENT_TICK.register(mc -> com.anatawa12.fixRtm.ThreadUtil.INSTANCE.onClientTick());
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> com.anatawa12.fixRtm.ThreadUtil.INSTANCE.onClientTick());
		// port (user decision 2026-11-11): models skipped by a failed construct are noticed once per game start, on the
		// first world join after the model load; the full list is in the log (PackLoadReport#logFailures)
		// (AppleExtended pack reload: once more after each reload, PackLoadReport#getLoadGeneration)
		final int[] packNoticeDone = {-1};
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (packNoticeDone[0] == jp.ngt.rtm.compat.pack.PackLoadReport.getLoadGeneration() || mc.player == null || !jp.ngt.rtm.modelpack.ModelPackManager.INSTANCE.modelConstructed) {
				return;
			}
			packNoticeDone[0] = jp.ngt.rtm.compat.pack.PackLoadReport.getLoadGeneration();
			int models = jp.ngt.rtm.compat.pack.PackLoadReport.getFailedModels().size();
			if (models > 0) {
				mc.gui.getChat().addMessage(net.minecraft.network.chat.Component.translatable("rtm.packload.incomplete",
						jp.ngt.rtm.compat.pack.PackLoadReport.failedPackCount(), models));
			}
			// port (user decision 2026-11-13): -Xmx below the estimate for the packs, or the load was throttled for low memory
			Object[] memory = com.anatawa12.fixRtm.rtm.modelpack.init.PackLoadMemory.takeNotice();
			if (memory != null) {
				mc.gui.getChat().addMessage(net.minecraft.network.chat.Component.translatable((String) memory[0],
						java.util.Arrays.copyOfRange(memory, 1, memory.length)));
			}
			// port (async pack textures): the texture preload left textures out (video memory limit)
			Object[] tex = jp.ngt.rtm.compat.pack.PackTextures.takeNotice();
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
		jp.ngt.rtm.compat.world.convert.LegacyWorldConversionClient.init();
		bindTileEntityRenderers();
		bindEntityRenderers();
		jp.ngt.rtm.event.RTMKeyHandlerClient.init();
		jp.ngt.rtm.compat.gui.LegacyGuiHandlerClient.register();
		// AppleExtended ClientProxy: MinecraftForge.EVENT_BUS.register(new ReloadGuiHandler()) (title screen "ReLoad Packs")
		jp.apple.appleextended.reloader.ReloadGuiHandler.register();
		jp.ngt.rtm.compat.pack.PackReloadClient.register(); // port (pack manager): client side of the staged pack reload
		jp.ngt.rtm.compat.pack.gui.PackManagerEntryPoints.register(); // pack manager screen: pause menu, title screen, key
		jp.ngt.rtm.RTMItem.initClient();
		jp.ngt.rtm.RTMBlock.initClient2();
		jp.ngt.rtm.RTMItem.initClient2();
		// port (wip/port-gui): decoration block renderers, screenshot camera hooks
		jp.ngt.rtm.gui.RTMGuiClientInit.init();
		jp.apple.appleextended.AppleLibContent.initClient();
		// 1.12 RTMEventHandlerClient#onLoadSound (SoundLoadEvent, fired on every sound system (re)load)
		net.fabricmc.fabric.api.resource.ResourceManagerHelper.get(net.minecraft.server.packs.PackType.CLIENT_RESOURCES).registerReloadListener(
				new net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener() {
					@Override
					public ResourceLocation getFabricId() {
						return new ResourceLocation("rtm", "sound_domains");
					}

					@Override
					public void onResourceManagerReload(net.minecraft.server.packs.resources.ResourceManager manager) {
						jp.ngt.rtm.RTMSound.registerSoundDomains();
					}
				});
		// 1.12 GUI sheet textures rebuilt from the 1.20.4 GUI sprites (widgets.png, tabs.png, stats_icons.png)
		net.fabricmc.fabric.api.resource.ResourceManagerHelper.get(net.minecraft.server.packs.PackType.CLIENT_RESOURCES).registerReloadListener(
				new net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener() {
					@Override
					public ResourceLocation getFabricId() {
						return new ResourceLocation("rtm", "legacy_gui_textures");
					}

					@Override
					public void onResourceManagerReload(net.minecraft.server.packs.resources.ResourceManager manager) {
						jp.ngt.rtm.compat.gui.LegacyGuiTextures.reload(manager);
					}
				});
		CoreShaderRegistrationCallback.EVENT.register(ctx ->
				ctx.register(new ResourceLocation("rtm", "legacy_gl"), DefaultVertexFormat.NEW_ENTITY, LegacyGL::setShader));
	}

	/** 1.12 RTMEntity.initClient (every RTM entity type; the artillery renderer is bound in RTMFirearmClient) */
	@SuppressWarnings({"unchecked", "rawtypes"})
	private static void bindEntityRenderers() {
		net.minecraft.client.renderer.entity.EntityRendererProvider vehicle = jp.ngt.rtm.entity.vehicle.RenderVehicleBase::new;
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(jp.ngt.rtm.RTMEntity.ELECTRIC_CAR, vehicle);
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(jp.ngt.rtm.RTMEntity.DIESEL_CAR, vehicle);
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(jp.ngt.rtm.RTMEntity.TEST_CAR, vehicle);
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(jp.ngt.rtm.RTMEntity.FREIGHT_CAR, vehicle);
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(jp.ngt.rtm.RTMEntity.TANKER, vehicle);
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(jp.ngt.rtm.RTMEntity.BOGIE, jp.ngt.rtm.entity.train.RenderBogie::new);
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(jp.ngt.rtm.RTMEntity.FLOOR, jp.ngt.rtm.entity.train.parts.RenderSeat::new);
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(jp.ngt.rtm.RTMEntity.ATC, com.anatawa12.fixRtm.rtm.entity.RenderEntityElectricalWiring::new);
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(jp.ngt.rtm.RTMEntity.TRAIN_DETECTOR, com.anatawa12.fixRtm.rtm.entity.RenderEntityElectricalWiring::new);
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(jp.ngt.rtm.RTMEntity.BUMPING_POST, jp.ngt.rtm.entity.RenderEntityInstalledObject::new);
		net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry.registerModelLayer(jp.ngt.rtm.entity.npc.RenderNPC.LAYER, jp.ngt.rtm.entity.npc.RenderNPC::createLayer);
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(jp.ngt.rtm.RTMEntity.MOTORMAN, jp.ngt.rtm.entity.npc.RenderNPC::new);
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(jp.ngt.rtm.RTMEntity.NPC, jp.ngt.rtm.entity.npc.RenderNPC::new);
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(jp.ngt.rtm.RTMEntity.BULLET, jp.ngt.rtm.entity.RenderBullet::new);
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(jp.ngt.rtm.RTMEntity.CONTAINER, jp.ngt.rtm.entity.train.parts.RenderContainer::new);
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(jp.ngt.rtm.RTMEntity.ARTILLERY, jp.ngt.rtm.entity.train.parts.RenderArtillery::new);
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(jp.ngt.rtm.RTMEntity.TIE, jp.ngt.rtm.entity.train.parts.RenderTie::new);
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(jp.ngt.rtm.RTMEntity.FLUID, jp.ngt.rtm.entity.fluid.RenderFluid::new);
		jp.ngt.rtm.client.RTMFirearmClient.register();
		// 1.12 RTMEntity.initClient: EntityVehicle -> RenderVehicleBase, EntityMMBoundingBox -> RenderMMBB, EntityTrolley -> RenderTrolley
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(jp.ngt.rtm.RTMEntity.CAR, vehicle);
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(jp.ngt.rtm.RTMEntity.SHIP, vehicle);
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(jp.ngt.rtm.RTMEntity.PLANE, vehicle);
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(jp.ngt.rtm.RTMEntity.LIFT, vehicle);
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(jp.ngt.rtm.RTMEntity.MMBB, jp.ngt.rtm.entity.RenderMMBB::new);
		net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(jp.ngt.rtm.RTMEntity.TROLLEY, jp.ngt.rtm.entity.vehicle.RenderTrolley::new);
	}

	/** 1.12 RTMBlock.initClient: ClientRegistry.bindTileEntitySpecialRenderer (all RTM tile entity renderers) */
	private static void bindTileEntityRenderers() {
		BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(TileEntityLargeRailNormalCore.class), ctx -> RenderLargeRail.INSTANCE);
		BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(TileEntityLargeRailSectionCore.class), ctx -> RenderLargeRail.INSTANCE);
		BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(TileEntityLargeRailSwitchCore.class), ctx -> RenderLargeRail.INSTANCE);
		BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(TileEntityTurnTableCore.class), ctx -> new RenderTurntable());
		BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(TileEntityMarker.class), ctx -> RenderMarkerBlock.INSTANCE);
		// 1.12 TileEntityInsulator, TileEntityConnector (subclasses In / Out): RenderElectricalWiring
		BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(jp.ngt.rtm.electric.TileEntityInsulator.class), ctx -> jp.ngt.rtm.electric.RenderElectricalWiring.INSTANCE);
		BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(jp.ngt.rtm.electric.TileEntityConnectorIn.class), ctx -> jp.ngt.rtm.electric.RenderElectricalWiring.INSTANCE);
		BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(jp.ngt.rtm.electric.TileEntityConnectorOut.class), ctx -> jp.ngt.rtm.electric.RenderElectricalWiring.INSTANCE);
		jp.ngt.rtm.electric.RenderSignal renderSignal = new jp.ngt.rtm.electric.RenderSignal();
		BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(jp.ngt.rtm.electric.TileEntitySignal.class), ctx -> renderSignal);
		// 1.12 machines: RenderMachine
		BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityTurnstile.class), ctx -> jp.ngt.rtm.block.tileentity.RenderMachine.INSTANCE);
		BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityPoint.class), ctx -> jp.ngt.rtm.block.tileentity.RenderMachine.INSTANCE);
		BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityCrossingGate.class), ctx -> jp.ngt.rtm.block.tileentity.RenderMachine.INSTANCE);
		BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(jp.ngt.rtm.electric.TileEntityTicketVendor.class), ctx -> jp.ngt.rtm.block.tileentity.RenderMachine.INSTANCE);
		BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityLight.class), ctx -> jp.ngt.rtm.block.tileentity.RenderMachine.INSTANCE);
		BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(jp.ngt.rtm.electric.TileEntitySpeaker.class), ctx -> jp.ngt.rtm.block.tileentity.RenderMachine.INSTANCE);
		// KaizPatchX behavior (user decision 2026-11-11): K RenderStation (station frame while holding the station block)
		BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityStation.class), ctx -> jp.ngt.rtm.block.tileentity.RenderStation.INSTANCE);
		BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityMovingMachine.class), ctx -> jp.ngt.rtm.block.tileentity.RenderMovingMachine.INSTANCE);
		BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityMechanism.class), ctx -> jp.ngt.rtm.block.tileentity.RenderMechanism.INSTANCE);
		// 1.12 ornaments: RenderOrnament (one instance per type, as 1.12), sign board, railroad sign, flag, paint
		BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityFluorescent.class), ctx -> new jp.ngt.rtm.block.tileentity.RenderOrnament<>());
		BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityPipe.class), ctx -> new jp.ngt.rtm.block.tileentity.RenderOrnament<>());
		BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityScaffoldStairs.class), ctx -> new jp.ngt.rtm.block.tileentity.RenderOrnament<>());
		BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityScaffold.class), ctx -> new jp.ngt.rtm.block.tileentity.RenderOrnament<>());
		BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityPole.class), ctx -> new jp.ngt.rtm.block.tileentity.RenderOrnament<>());
		BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityPlantOrnament.class), ctx -> new jp.ngt.rtm.block.tileentity.RenderOrnament<>());
		BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityRailroadSign.class), ctx -> new jp.ngt.rtm.block.tileentity.RenderRailroadSign());
		BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntitySignBoard.class), ctx -> new jp.ngt.rtm.block.tileentity.RenderSignBoard());
		BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityPaint.class), ctx -> new jp.ngt.rtm.block.tileentity.RenderPaint());
		BlockEntityRenderers.register(NGTRegHandler.getTileEntityType(jp.ngt.rtm.block.tileentity.TileEntityFlag.class), ctx -> new jp.ngt.rtm.block.tileentity.RenderFlag());
	}
}
