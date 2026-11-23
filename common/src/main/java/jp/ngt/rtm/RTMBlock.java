/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.rtm;

import jp.ngt.ngtlib.block.BlockUtil;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyMaterial;
import jp.ngt.ngtlib.item.ItemBlockCustom;
import jp.ngt.ngtlib.item.ItemColoredBlock;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.block.*;
import tw.com.c_trec.rtmr.block.*;
import jp.ngt.rtm.block.BlockMirror.MirrorType;
import jp.ngt.rtm.block.tileentity.*;
import tw.com.c_trec.rtmr.block.tileentity.*;
import jp.ngt.rtm.electric.*;
import jp.ngt.rtm.electric.TileEntitySignalConverter.*;
import jp.ngt.rtm.rail.*;
import tw.com.c_trec.rtmr.rail.*;
import jp.ngt.rtm.rail.BlockMarker.MarkerType;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import dev.architectury.registry.client.rendering.RenderTypeRegistry;
import dev.architectury.registry.client.rendering.ColorHandlerRegistry;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

/**
 * 1.12 RTMBlock: same registry names (rtm:&lt;name&gt;) and unlocalized names. Tile entity ids: 1.12 registered
 * {@code minecraft:<key lower-case>}; here {@code rtm:<key lower-case>} (see docs/block-meta-map.md).
 * 1.12 {@code .setHardness/.setResistance} chained here moved into the block constructors (1.20 Properties).
 */
public final class RTMBlock {
    public static BlockMarker marker;
    public static BlockMarker markerSwitch;

    public static Block fluorescent;
    public static Block ironPillar;
    public static Block insulator;
    public static Block signal;
    public static Block crossingGate;
    public static Block linePole;
    public static Block connector;
    public static Block signalConverter;
    public static Block solidifiedPigIron;
    public static Block railroadSign;
    public static BlockTurnstile turnstile;
    public static Block point;
    public static Block signboard;
    public static Block trainWorkBench;
    public static Block ticketVendor;
    public static Block mirror;
    public static Block mirrorCube;
    public static Block stationCore;
    public static Block movingMachine;
    public static Block light;
    public static Block plant_ornament;
    public static Block speaker;
    public static Block mechanism;

    public static Block fireBrick;
    public static Block hotStoveBrick;
    public static Block pipe;
    public static Block slot;
    public static Block converterCore;
    public static Block converterBase;
    public static Block steelSlab;
    public static Block steelMaterial;
    public static Block scaffold;
    public static Block scaffoldStairs;
    public static Block framework;
    public static Block paint;
    public static Block flag;
    public static Block decoration;

    public static Block effect;

    public static void init() {
        insulator = NGTRegHandler.register(new BlockInsulator(), "insulator", "rtm:insulator", null, RTMCore.MODID);
        signal = NGTRegHandler.register(new BlockSignal(), "signal", "rtm:signal", null, RTMCore.MODID);
        crossingGate = NGTRegHandler.register(new BlockCrossingGate(), "crossing", "rtm:crossing", null, RTMCore.MODID);
        connector = NGTRegHandler.register(new BlockConnector(), "connector", "rtm:connector", null, RTMCore.MODID);
        railroadSign = NGTRegHandler.register(new BlockRailroadSign(), "rrs", "rtm:rrs", null, RTMCore.MODID);
        turnstile = NGTRegHandler.register(new BlockTurnstile(), "turnstile", "rtm:turnstile", null, RTMCore.MODID);
        point = NGTRegHandler.register(new BlockPoint(), "point", "rtm:point", null, RTMCore.MODID);
        signboard = NGTRegHandler.register(new BlockSignBoard(), "signboard", "rtm:signboard", null, RTMCore.MODID);
        ticketVendor = NGTRegHandler.register(new BlockTicketVendor(), "ticket_vendor", "rtm:ticket_vendor", null, RTMCore.MODID);
        light = NGTRegHandler.register(new BlockLight(), "light_block", "rtm:right", null, RTMCore.MODID);
        flag = NGTRegHandler.register(new BlockFlag(), "flag", "flag", null, RTMCore.MODID);
        fluorescent = NGTRegHandler.register(new BlockFluorescent(), "fluorescent", "rtm:fluorescent", null, RTMCore.MODID);
        linePole = NGTRegHandler.register(new BlockLinePole(), "linepole", "rtm:linepole", null, RTMCore.MODID);
        scaffold = NGTRegHandler.register(new BlockScaffold(), "scaffold", "rtm:scaffold", null, RTMCore.MODID);
        scaffoldStairs = NGTRegHandler.register(new BlockScaffoldStairs(scaffold), "scaffold_stairs", "rtm:scaffold_stairs", null, RTMCore.MODID);
        framework = NGTRegHandler.register(new BlockLinePole(), "framework", "rtm:framework", null, RTMCore.MODID);
        pipe = NGTRegHandler.register(new BlockPipe(), "pipe", "rtm:pipe", null, RTMCore.MODID);
        plant_ornament = NGTRegHandler.register(new BlockPlant(), "plant_ornament", "plant_ornament", null, RTMCore.MODID);
        speaker = NGTRegHandler.register(new BlockSpeaker(), "speaker", "speaker", null, RTMCore.MODID);
        mechanism = NGTRegHandler.register(new BlockMechanism(), "mechanism", "mechanism", null, RTMCore.MODID);

        converterCore = NGTRegHandler.register(new BlockConverter(true), "converter_core", "rtm:converter_core", null, RTMCore.MODID);
        converterBase = NGTRegHandler.register(new BlockConverter(false), "converter_base", "rtm:converter_base", null, RTMCore.MODID);
        paint = NGTRegHandler.register(new BlockPaint(), "paint", "rtm:paint", null, RTMCore.MODID);
        effect = NGTRegHandler.register(new BlockEffect(), "effect", "rtm:effect", CreativeTabRTM.TOOLS, RTMCore.MODID);
        mirror = NGTRegHandler.register(new BlockMirror(MirrorType.Mono_Panel), "mirror", "rtm:mirror", null, RTMCore.MODID);
        mirrorCube = NGTRegHandler.register(new BlockMirror(MirrorType.Hexa_Cube), "mirror_cube", "rtm:mirror", null, RTMCore.MODID);
        decoration = NGTRegHandler.register(new BlockDecoration(), "decoration", "decoration", null, RTMCore.MODID);

        ironPillar = NGTRegHandler.register(new BlockIronPillar(), "iron_pillar", "rtm:iron_pillar", CreativeTabRTM.RAILWAY, RTMCore.MODID);
        steelSlab = NGTRegHandler.register(new BlockMetalSlab(), "steel_slab", "rtm:steel_slab", null, RTMCore.MODID);
        // 1.12: new Block(Material.IRON, MapColor.IRON).setHardness(2.0F).setResistance(10.0F) (opaque full cube)
        steelMaterial = NGTRegHandler.register(new Block(LegacyBlockProps.of(LegacyMaterial.IRON).opaqueCube().hardness(2.0F).resistance(10.0F).build()),
                "steel_material", "rtm:steel_material", CreativeTabRTM.INDUSTRY, RTMCore.MODID);
        stationCore = NGTRegHandler.register(new BlockStation(), "station_core", "rtm:station_core", CreativeTabRTM.RAILWAY, RTMCore.MODID);

        // KaizPatchX behavior (user decision 2026-11-11): K ItemBlockMarker (marker height setting) instead of ItemColored
        marker = NGTRegHandler.register(new BlockMarker(MarkerType.STANDARD), "marker", "rtm:marker", CreativeTabRTM.RAILWAY, jp.ngt.rtm.item.ItemBlockMarker::new, RTMCore.MODID);
        // port (item flattening, docs/ItemFlattening.md): the other 1.12 metas of a block item are items of their own
        tw.com.c_trec.rtmr.item.flattening.ItemFlattening.registerBlockKinds(marker, "marker", b -> new jp.ngt.rtm.item.ItemBlockMarker(b, true), "rtm:marker", true);
        markerSwitch = NGTRegHandler.register(new BlockMarker(MarkerType.SWITCH), "marker_switch", "rtm:marker_switch", CreativeTabRTM.RAILWAY, jp.ngt.rtm.item.ItemBlockMarker::new, RTMCore.MODID);
        tw.com.c_trec.rtmr.item.flattening.ItemFlattening.registerBlockKinds(markerSwitch, "marker_switch", b -> new jp.ngt.rtm.item.ItemBlockMarker(b, true), "rtm:marker_switch", true);
        signalConverter = NGTRegHandler.register(new BlockSignalConverter(), "signal_converter", "rtm:signal_converter", CreativeTabRTM.RAILWAY, ItemBlockCustom::new, RTMCore.MODID);
        tw.com.c_trec.rtmr.item.flattening.ItemFlattening.registerBlockKinds(signalConverter, "signal_converter", b -> new ItemBlockCustom(b, true), "rtm:signal_converter", false);
        trainWorkBench = NGTRegHandler.register(new BlockTrainWorkBench(), "train_workbench", "rtm:train_workbench", CreativeTabRTM.RAILWAY, ItemBlockCustom::new, RTMCore.MODID);
        tw.com.c_trec.rtmr.item.flattening.ItemFlattening.registerBlockKinds(trainWorkBench, "train_workbench", b -> new ItemBlockCustom(b, true), "rtm:train_workbench", false);
        slot = NGTRegHandler.register(new BlockSlot(), "slot", "rtm:slot", CreativeTabRTM.INDUSTRY, RTMCore.MODID);
        fireBrick = NGTRegHandler.register(new BlockFireBrick(false), "fire_brick", "rtm:fire_brick", CreativeTabRTM.INDUSTRY, RTMCore.MODID);
        hotStoveBrick = NGTRegHandler.register(new BlockFireBrick(true), "hot_stove_brick", "rtm:hot_stove_brick", CreativeTabRTM.INDUSTRY, RTMCore.MODID);
        movingMachine = NGTRegHandler.register(new BlockMovingMachine(), "moving_machine", "rtm:moving_machine", CreativeTabRTM.RAILWAY, ItemBlockCustom::new, RTMCore.MODID);
        tw.com.c_trec.rtmr.item.flattening.ItemFlattening.registerBlockKinds(movingMachine, "moving_machine", b -> new ItemBlockCustom(b, true), "rtm:moving_machine", false);

        RTMRail.init();
        RTMFluid.init();
        RTMParticle.init();

        te(TileEntityFluorescent.class, TileEntityFluorescent::new, "fluorescent", fluorescent);
        te(TileEntityInsulator.class, TileEntityInsulator::new, "TEInsulator", insulator);
        te(TileEntitySignal.class, TileEntitySignal::new, "TESignal", signal);
        te(TileEntityCrossingGate.class, TileEntityCrossingGate::new, "TECrossingGate", crossingGate);
        te(TileEntityConnectorIn.class, TileEntityConnectorIn::new, "TEConnectorIn", connector);
        te(TileEntityConnectorOut.class, TileEntityConnectorOut::new, "TEConnectorOut", connector);

        te(TileEntitySC_RSIn.class, TileEntitySC_RSIn::new, "TESC_RSIn", signalConverter);
        te(TileEntitySC_RSOut.class, TileEntitySC_RSOut::new, "TESC_RSOut", signalConverter);
        te(TileEntitySC_Increment.class, TileEntitySC_Increment::new, "TESC_Inc", signalConverter);
        te(TileEntitySC_Decrement.class, TileEntitySC_Decrement::new, "TESC_Dec", signalConverter);
        te(TileEntitySC_Wireless.class, TileEntitySC_Wireless::new, "TESC_Wireless", signalConverter);

        te(TileEntityRailroadSign.class, TileEntityRailroadSign::new, "TERailroadSign", railroadSign);
        te(TileEntityTurnstile.class, TileEntityTurnstile::new, "TETurnstile", turnstile);
        te(TileEntityPoint.class, TileEntityPoint::new, "TEPoint", point);
        te(TileEntitySignBoard.class, TileEntitySignBoard::new, "TESignBoard", signboard);
        te(TileEntityTrainWorkBench.class, TileEntityTrainWorkBench::new, "TETrainWorkBench", trainWorkBench);
        te(TileEntityTicketVendor.class, TileEntityTicketVendor::new, "TETicketVendor", ticketVendor);
        te(TileEntityMirror.class, TileEntityMirror::new, "TEMirror", mirror, mirrorCube);
        te(TileEntityStation.class, TileEntityStation::new, "TEStation", stationCore);
        te(TileEntityMovingMachine.class, TileEntityMovingMachine::new, "TEMovingMachine", movingMachine);
        te(TileEntityLight.class, TileEntityLight::new, "TELight", light);
        te(TileEntitySpeaker.class, TileEntitySpeaker::new, "TESpeaker", speaker);
        te(TileEntityMechanism.class, TileEntityMechanism::new, "TEMechanism", mechanism);

        te(TileEntityPipe.class, TileEntityPipe::new, "TEPipe", pipe);
        te(TileEntityConverter.class, TileEntityConverter::new, "TEConverter", converterBase);
        te(TileEntityConverterCore.class, TileEntityConverterCore::new, "TEConverterCore", converterCore);
        te(TileEntitySlot.class, TileEntitySlot::new, "TESlot", slot);
        te(TileEntityScaffold.class, TileEntityScaffold::new, "TEScaffold", scaffold);
        te(TileEntityScaffoldStairs.class, TileEntityScaffoldStairs::new, "TEScaffoldStairs", scaffoldStairs);
        te(TileEntityPaint.class, TileEntityPaint::new, "TEPaint", paint);
        te(TileEntityFlag.class, TileEntityFlag::new, "TEFlag", flag);
        te(TileEntityPole.class, TileEntityPole::new, "TEPole", linePole, framework);
        te(TileEntityPlantOrnament.class, TileEntityPlantOrnament::new, "TEPlantOrnament", plant_ornament);
        te(TileEntityDecoration.class, TileEntityDecoration::new, "TEDecoration", decoration);

        te(TileEntityEffect.class, TileEntityEffect::new, "TEEffect", effect);
    }

    /** 1.12 GameRegistry.registerTileEntity(clazz, key); 1.20 also needs the blocks that create it */
    static <T extends BlockEntity> BlockEntityType<T> te(Class<T> clazz, BlockEntityType.BlockEntitySupplier<T> factory, String key, Block... blocks) {
        return NGTRegHandler.registerTileEntity(clazz, factory, key, RTMCore.MODID, blocks);
    }

    /**
     * 1.12 initClient (block item models: assets/rtm/models/item) + getBlockLayer.
     * TESR bindings (RenderMachine, RenderOrnament, RenderSignal, ...): tw.com.c_trec.rtmr.client.RTMClient#bindTileEntityRenderers.
     */
    @Environment(EnvType.CLIENT)
    public static void initClient() {
        // 1.12 ClientRegistry.bindTileEntitySpecialRenderer: rail part in tw.com.c_trec.rtmr.client.RTMClient#bindTileEntityRenderers
        // (lambdas returning client classes cannot live in this common class: the verifier would load them on servers)
        RenderTypeRegistry.register(RenderType.cutout(), ironPillar);
        RenderTypeRegistry.register(RenderType.cutoutMipped(), hotStoveBrick);
        RenderTypeRegistry.register(RenderType.cutoutMipped(), marker, markerSwitch);
        RTMFluid.initClient();
        tw.com.c_trec.rtmr.client.RTMWorldClient.init();
    }

    /** 1.12 initClient2: block colors */
    @Environment(EnvType.CLIENT)
    public static void initClient2() {
        ColorHandlerRegistry.registerBlockColors((state, world, pos, tintIndex) -> {
            int meta = BlockUtil.getMetadata(state);
            int c0 = (meta << 4) & 255;
            return 0xFFFFFF - (c0 << 8) - c0;
        }, hotStoveBrick);

        ColorHandlerRegistry.registerBlockColors((state, world, pos, tintIndex) -> {
            BlockMarker block = (BlockMarker) state.getBlock();
            return block.markerType.color;
        }, marker, markerSwitch);

        ColorHandlerRegistry.registerBlockColors((state, world, pos, tintIndex) -> {
            int meta = BlockUtil.getMetadata(state);
            int c0 = (meta << 4) & 255;
            return 0xffffff - (c0 << 8) - c0;
        }, steelSlab);
    }
}
