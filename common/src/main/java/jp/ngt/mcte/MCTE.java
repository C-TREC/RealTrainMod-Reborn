/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.mcte;

import tw.com.c_trec.rtmr.mcte.MCTEScriptMembers;

import jp.ngt.mcte.block.BlockMinesweeper;
import jp.ngt.mcte.block.BlockMiniature;
import jp.ngt.mcte.block.BlockPort;
import jp.ngt.mcte.block.RSPortSet.PortType;
import jp.ngt.mcte.block.TileEntityMinesweeper;
import jp.ngt.mcte.block.TileEntityMiniature;
import jp.ngt.mcte.editor.EntityEditor;
import jp.ngt.mcte.gui.MCTEGuiHandler;
import jp.ngt.mcte.item.ItemEditor;
import jp.ngt.mcte.item.ItemGenerator;
import jp.ngt.mcte.item.ItemMiniature;
import jp.ngt.mcte.item.ItemPainter;
import jp.ngt.mcte.network.PacketEditor;
import jp.ngt.mcte.network.PacketEditorBlockData;
import jp.ngt.mcte.network.PacketExportData;
import jp.ngt.mcte.network.PacketFilter;
import jp.ngt.mcte.network.PacketGenerator;
import jp.ngt.mcte.network.PacketMCTEKey;
import jp.ngt.mcte.network.PacketRenderBlocks;
import jp.ngt.mcte.network.PacketResetSlot;
import jp.ngt.ngtlib.util.IMod;
import jp.ngt.ngtlib.util.NGTRegHandler;
import tw.com.c_trec.rtmr.compat.config.LegacyConfiguration;
import tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler;
import tw.com.c_trec.rtmr.compat.net.SimpleNetworkWrapper;
import net.fabricmc.api.EnvType;
import dev.architectury.event.events.common.CommandRegistrationEvent;
import dev.architectury.platform.Platform;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * 1.12 {@code @Mod(modid = "mcte", name = "MCTerrainEditor")}, a separate mod in the AppleExtended jar. Registry
 * names stay in the {@code mcte} namespace (fabric.mod.json "provides": mcte, so {@code Loader.isModLoaded("mcte")}
 * is true as in 1.12).
 * <p>
 * port: preInit / init run from this Fabric main entrypoint (listed after RTMCore, so NGTLib is initialized).
 * The world types "pictorial" / "script" and the MEGA_CITY dimension: {@link tw.com.c_trec.rtmr.mcte.world.MCTEWorldGen}
 * (chunk generator / biome source types; presets, dimension and dimension type are data in data/mcte). MCTEGenerator
 * (an empty IWorldGenerator) is not ported (it did nothing).
 */
public class MCTE implements IMod {
    public static final String MODID = "mcte";
    public static final String VERSION = "2.4.12";//major.minor.rev
    public static final int BUILD_NO = 26;
    public static final Logger LOGGER = LogManager.getLogger("MCTE");

    /** 1.12 @Instance(MODID) */
    public static MCTE instance;

    /** 1.12 @SidedProxy(clientSide = "jp.ngt.mcte.ClientProxy", serverSide = "jp.ngt.mcte.CommonProxy") */
    public static CommonProxy proxy;

    public static final SimpleNetworkWrapper NETWORK_WRAPPER = new SimpleNetworkWrapper(MODID);

    public static short guiIdEditor = 1700;
    public static short guiIdGenerator = 1701;
    public static short guiIdPainter = 1702;
    public static short guiIdItemMiniature = 1703;

    public static final byte KEY_EditMode = 0;
    public static final byte KEY_Clear = 6;
    public static final byte KEY_EditMenu = 7;
    public static final byte KEY_Undo = 8;

    public static final int DIMID_MEGA_CITY = 100;
    /** 1.12 public static DimensionType MEGA_CITY (port: a level key) */
    public static final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> MEGA_CITY = jp.ngt.mcte.world.WorldProviderMegaCity.LEVEL;

    public static final String USE_EDITOR = "useEditor";

    public static Block minesweeper;
    public static Block miniature;
    public static Block portIn;
    public static Block portOut;

    public static Item editor;
    public static Item generator;
    public static Item painter;
    public static Item itemMiniature;

    public static float rotationInterval;
    public static int numberOfUndo;

    /** port: entity / block entity types (1.12 registered classes) */
    public static EntityType<EntityEditor> EDITOR;
    public static BlockEntityType<TileEntityMinesweeper> TE_MINESWEEPER;
    public static BlockEntityType<TileEntityMiniature> TE_MINIATURE;

    /** entrypoint, called by the loader glue after RTMConfig (1.20.4 Fabric "main" order) */
    public void onInitialize() {
        instance = this;
        this.preInit();
        this.init();
        MCTEScriptMembers.register();
        // 1.12 FMLServerStartingEvent: event.registerServerCommand(new CommandMCTE())
        CommandRegistrationEvent.EVENT.register((dispatcher, registryAccess, environment) -> CommandMCTE.register(dispatcher));
    }

    public void preInit() {
        LegacyConfiguration cfg = new LegacyConfiguration(Platform.getConfigFolder().resolve(MODID + ".cfg").toFile());
        try {
            cfg.load();

            LegacyConfiguration.Property prop1 = cfg.get("Block", "MiniatureRotationInterval", 15.0D);
            LegacyConfiguration.Property prop2 = cfg.get("Editor", "NumberOfUndo", 5);

            rotationInterval = (float) prop1.getDouble();
            numberOfUndo = prop2.getInt();
        } catch (Exception e) {
            LOGGER.error("Error Message", e);
        } finally {
            cfg.save();
        }

        // 1.12 CreativeTabs.TOOLS = the vanilla "Tools & Utilities" tab
        CreativeModeTab tools = BuiltInRegistries.CREATIVE_MODE_TAB.getOrThrow(CreativeModeTabs.TOOLS_AND_UTILITIES);

        minesweeper = NGTRegHandler.register(new BlockMinesweeper(), "minesweeper", "mcte:minesweeper", null, MODID);
        miniature = NGTRegHandler.register(new BlockMiniature(), "miniature", "mcte:miniature", null, MODID);
        portIn = NGTRegHandler.register(new BlockPort(PortType.IN), "port_in", "mcte:port_in", tools, MODID);
        portOut = NGTRegHandler.register(new BlockPort(PortType.OUT), "port_out", "mcte:port_out", tools, MODID);

        editor = NGTRegHandler.register(new ItemEditor(), "editor", "mcte:editor", tools, MODID);
        generator = NGTRegHandler.register(new ItemGenerator(), "generator", "mcte:generator", tools, MODID);
        painter = NGTRegHandler.register(new ItemPainter(), "painter", "mcte:painter", tools, MODID);
        itemMiniature = NGTRegHandler.register(new ItemMiniature(), "item_miniature", "mcte:itemMiniature", tools, MODID);

        TE_MINESWEEPER = NGTRegHandler.registerTileEntity(TileEntityMinesweeper.class, TileEntityMinesweeper::new, "TEMinesweeper", MODID, minesweeper);
        TE_MINIATURE = NGTRegHandler.registerTileEntity(TileEntityMiniature.class, TileEntityMiniature::new, "TEMiniature", MODID, miniature);

        // 1.12 NGTRegHandler.register(EntityEditor.class, "editor", "mcte.e.editor", 0, 256, 3, false, this) (size: 1.12 Entity default 0.6 x 1.8)
        EDITOR = NGTRegHandler.register(EntityEditor.class, EntityEditor::new, "editor", "mcte.e.editor", 0, 256, 3, false, MODID, 0.6F, 1.8F);

        // Architectury modifyBuiltin = Fabric ItemGroupEvents.modifyEntriesEvent (appended at the end of the vanilla tab)
        dev.architectury.registry.CreativeTabRegistry.modifyBuiltin(net.minecraft.core.registries.BuiltInRegistries.CREATIVE_MODE_TAB.getOrThrow(CreativeModeTabs.TOOLS_AND_UTILITIES),
                (flags, output, canUseGameMasterBlocks) -> output.acceptAll(NGTRegHandler.getTabContents(tools)));

        proxy = Platform.getEnv() == EnvType.CLIENT ? createClientProxy() : new CommonProxy();
        proxy.preInit();

        NETWORK_WRAPPER.registerMessage(PacketMCTEKey.class, PacketMCTEKey.class, 0, EnvType.SERVER);
        NETWORK_WRAPPER.registerMessage(PacketEditor.class, PacketEditor.class, 1, EnvType.SERVER);
        NETWORK_WRAPPER.registerMessage(PacketResetSlot.class, PacketResetSlot.class, 2, EnvType.SERVER);
        NETWORK_WRAPPER.registerMessage(PacketGenerator.class, PacketGenerator.class, 3, EnvType.SERVER);
        NETWORK_WRAPPER.registerMessage(PacketRenderBlocks.class, PacketRenderBlocks.class, 4, EnvType.CLIENT);
        NETWORK_WRAPPER.registerMessage(PacketEditorBlockData.class, PacketEditorBlockData.class, 5, EnvType.SERVER);
        NETWORK_WRAPPER.registerMessage(PacketExportData.class, PacketExportData.class, 6, EnvType.CLIENT);
        NETWORK_WRAPPER.registerMessage(PacketFilter.class, PacketFilter.class, 7, EnvType.SERVER);

        LegacyGuiHandler.registerGuiHandler(MODID, new MCTEGuiHandler());

        // 1.12 WorldTypePictorial.init(); WorldTypeScript.init(); (port: generator types + data world presets)
        tw.com.c_trec.rtmr.mcte.world.MCTEWorldGen.init();
    }

    public void init() {
        proxy.init();

        // 1.12 MEGA_CITY = DimensionType.register("MEGA_CITY", "_mega", DIMID_MEGA_CITY, WorldProviderMegaCity.class, false);
        //  DimensionManager.registerDimension(DIMID_MEGA_CITY, MEGA_CITY): port = data/mcte/dimension/mega_city.json
        //  (jp.ngt.mcte.world.WorldProviderMegaCity). GameRegistry.registerWorldGenerator(new MCTEGenerator(), 5):
        //  MCTEGenerator#generate had an empty body, not ported.

        MCTETooltip.init();
    }

    private static CommonProxy createClientProxy() {
        // by name, like Forge @SidedProxy: a direct reference would make the verifier load the client class on servers
        try {
            return (CommonProxy) Class.forName("jp.ngt.mcte.ClientProxy").getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public String getId() {
        return MODID;
    }
}
