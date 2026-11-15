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

package jp.apple.appleextended.artpe;

import jp.apple.appleextended.artpe.network.PacketFinishEditing;
import jp.apple.appleextended.artpe.network.PacketPreloadModels;
import jp.ngt.rtm.compat.gui.LegacyGuiHandler;
import jp.ngt.rtm.compat.net.SimpleNetworkWrapper;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

/**
 * 1.12 {@code @Mod(modid = "artpe", dependencies = "required-after:rtm")}: the formation maker block (pick up to 20
 * cars, export a formation item) and that item, which places the whole formation on a rail.
 * port: not a separate Fabric mod; {@link #preInit} is called from AppleLibContent#init. GUI handler / channel id
 * "artpe", artpe:trainplacerblock, artpe:artpe_train, tile entity artpe:tile_train_placer.
 */
public class ARTPECore {
    public static final String MODID = "artpe";
    public static final String NAME = "ARTPE";
    public static final String VERSION = "1.0";
    public static final boolean COMPAT_MODE = false;
    public static SimpleNetworkWrapper network;
    public static final ARTPECore instance = new ARTPECore();
    public static Block trainPlacerBlock;
    public static Item itemArtpeTrain;

    public void preInit() {
        LegacyGuiHandler.registerGuiHandler(MODID, new ARTPEGuiHandler());
        // 1.12 RegistryHandler (RegistryEvent.Register<Block> / <Item>, registerTileEntities)
        RegistryHandler.registerBlocks();
        RegistryHandler.registerItems();
        RegistryHandler.registerTileEntities();

        network = new SimpleNetworkWrapper(MODID);

        network.registerMessage(PacketFinishEditing.Handler.class, PacketFinishEditing.class, 1, EnvType.SERVER);

        // 1.12 MinecraftForge.EVENT_BUS.register(this): this class has no event handlers

        if (FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT) {
            // SoundGuard.register(): client event, see ARTPEClient#init
            network.registerMessage(PacketPreloadModels.Handler.class, PacketPreloadModels.class, 2, EnvType.CLIENT);
        }
    }
}
