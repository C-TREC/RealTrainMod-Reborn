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

package jp.apple.appleextended.arse.core;

import jp.apple.appleextended.AppleLibContent;
import jp.apple.appleextended.arse.block.ARSEBlocks;
import jp.apple.appleextended.arse.network.PacketArsePlaySound;
import jp.apple.appleextended.arse.network.PacketArseSetSound;
import jp.apple.appleextended.arse.proxy.CommonProxy;
import jp.apple.appleextended.arse.tileentity.TileEntitySoundRemover;
import jp.apple.appleextended.arse.tileentity.TileEntitySounder;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.compat.net.SimpleNetworkWrapper;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;

/**
 * 1.12 {@code @Mod(modid = "arse")}: sound blocks that give RTM trains passing by a sound (Sounder) or take it away
 * (SoundRemover). port: not a separate Fabric mod; {@link #preInit} is called from {@link AppleLibContent#init}.
 * Registry names / tile entity ids / channel are the 1.12 ones (arse:sounder, arse:sound_remover; tile entities
 * arse:sounder, arse:tile_remover; channel "arse").
 */
public class ARSE {
    public static final String MODID = "arse";
    public static final String VERSION = "1.0.0";
    public static final String NAME = "ARSE";

    public static final ARSE INSTANCE = new ARSE();

    // 1.12 @SidedProxy(clientSide = ".arse.proxy.ClientProxy", serverSide = ".arse.proxy.CommonProxy")
    public static final CommonProxy proxy = createProxy();

    public static SimpleNetworkWrapper network;

    private static CommonProxy createProxy() {
        // by name, like Forge @SidedProxy (see RTMCore#createProxy)
        if (FabricLoader.getInstance().getEnvironmentType() == EnvType.CLIENT) {
            try {
                return (CommonProxy) Class.forName("jp.apple.appleextended.arse.proxy.ClientProxy").getDeclaredConstructor().newInstance();
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        }
        return new CommonProxy();
    }

    /** 1.12 registerBlocks + registerItems (RegistryEvent) and preInit */
    public void preInit() {
        new ARSEBlocks().preInit();
        // 1.12 registerItems: new ItemBlock(block) with the block's registry name; the block's creative tab
        NGTRegHandler.register(ARSEBlocks.sounder, "sounder", "sounder", AppleLibContent.tabAppleLib, MODID);
        NGTRegHandler.register(ARSEBlocks.soundRemover, "sound_remover", "sound_remover", AppleLibContent.tabAppleLib, MODID);
        proxy.preInit();

        network = new SimpleNetworkWrapper(ARSE.MODID);
        network.registerMessage(PacketArsePlaySound.Handler.class, PacketArsePlaySound.class, 0, EnvType.CLIENT);
        network.registerMessage(PacketArseSetSound.Handler.class, PacketArseSetSound.class, 1, EnvType.SERVER);
        NGTRegHandler.registerTileEntity(TileEntitySounder.class, TileEntitySounder::new, "sounder", MODID, ARSEBlocks.sounder);
        NGTRegHandler.registerTileEntity(TileEntitySoundRemover.class, TileEntitySoundRemover::new, "tile_remover", MODID, ARSEBlocks.soundRemover);
    }
}
