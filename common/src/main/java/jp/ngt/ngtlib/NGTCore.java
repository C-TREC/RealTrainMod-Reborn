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

package jp.ngt.ngtlib;

import jp.ngt.ngtlib.event.TickProcessQueue;
import jp.ngt.ngtlib.network.PacketNBT;
import jp.ngt.ngtlib.network.PacketNBTHandlerClient;
import jp.ngt.ngtlib.network.PacketNBTHandlerServer;
import jp.ngt.ngtlib.network.PacketNotice;
import jp.ngt.ngtlib.network.PacketNoticeHandlerClient;
import jp.ngt.ngtlib.network.PacketNoticeHandlerServer;
import jp.ngt.ngtlib.network.PacketProtection;
import tw.com.c_trec.rtmr.compat.net.SimpleNetworkWrapper;
import net.fabricmc.api.EnvType;
import dev.architectury.event.events.common.TickEvent;
import dev.architectury.platform.Platform;

/**
 * 1.12 NGTLib @Mod. preInit / init are {@link #preInit} (called first from RTMCore#onInitialize), postInit is
 * ClientProxy#postInit (called by RTMClient after the RTM version check list is filled).
 * RecipeManager: RTMRecipe.init registers its serializers. Not here: the server commands (/ngt, /protect, /permit, /usage).
 */
public class NGTCore {
    public static final String MODID = "ngtlib";
    public static final String VERSION = "2.4.21";//major.minor.rev
    public static final int BUILD_NO = 38;

    // 1.12 @SidedProxy: ClientProxy on the client, CommonProxy on the dedicated server (set by {@link #preInit})
    public static CommonProxy proxy;

    public static final SimpleNetworkWrapper NETWORK_WRAPPER = new SimpleNetworkWrapper(MODID);

    public static String shaderModName;
    public static boolean versionCheck;
    public static boolean debugLog;

    public static jp.ngt.ngtlib.item.ItemProtectionKey protection_key;

    public static final String TWI_KEY = "koqhu1xcba0f33bdhZEvhDa2GG4PPzO6kRHAxRYs01kz6vc462WRja0SAt6f1ymVnxy63OI6ihT7juPjNvzp8W7qLV7F5jGzVOog";
    public static final String CERTIFICATION_URL = "https://dl.dropboxusercontent.com/s/tukcqsaylqfhx7j/key.ngt";
    public static final String LIB_INSTALLERTION_URL = "https://dl.dropboxusercontent.com/s/nqjqg4qur7jriwz/lib_installation.txt";

    private static boolean initialized;

    /** port: the 1.12 preInit / init parts that are ported; called first from RTMCore#onInitialize */
    public static void preInit() {
        if (initialized) return;
        initialized = true;
        proxy = Platform.getEnv() == EnvType.CLIENT ? createClientProxy() : new CommonProxy();

        // preInit: config/ngtlib.cfg (Forge suggested configuration file of modid ngtlib), same categories / keys
        tw.com.c_trec.rtmr.compat.config.LegacyConfiguration cfg = new tw.com.c_trec.rtmr.compat.config.LegacyConfiguration(
                Platform.getConfigFolder().resolve(MODID + ".cfg").toFile());
        try {
            cfg.load();

            tw.com.c_trec.rtmr.compat.config.LegacyConfiguration.Property modPro1 = cfg.get("Mod", "version check", true);
            modPro1.setComment("");
            versionCheck = modPro1.getBoolean();

            tw.com.c_trec.rtmr.compat.config.LegacyConfiguration.Property modPro2 = cfg.get("Mod", "shadersmod name", "ShadersModCore");
            modPro2.setComment("File name of ShadersMod");
            shaderModName = modPro2.getString();

            tw.com.c_trec.rtmr.compat.config.LegacyConfiguration.Property modPro3 = cfg.get("Mod", "debug log", false);
            modPro3.setComment("");
            debugLog = modPro3.getBoolean();
        } catch (Exception e) {
            jp.ngt.ngtlib.io.NGTLog.logger.error("Error Message", e); // 1.12 FMLLog.log(Level.ERROR, e, "Error Message")
        } finally {
            cfg.save();
        }

        protection_key = jp.ngt.ngtlib.util.NGTRegHandler.register(new jp.ngt.ngtlib.item.ItemProtectionKey(), "protection_key", "protection_key", null, MODID);

        proxy.preInit();
        NETWORK_WRAPPER.registerMessage(PacketNoticeHandlerClient.class, PacketNotice.class, 0, EnvType.CLIENT);
        NETWORK_WRAPPER.registerMessage(PacketNoticeHandlerServer.class, PacketNotice.class, 1, EnvType.SERVER);
        NETWORK_WRAPPER.registerMessage(PacketNBTHandlerClient.class, PacketNBT.class, 2, EnvType.CLIENT);
        NETWORK_WRAPPER.registerMessage(PacketNBTHandlerServer.class, PacketNBT.class, 3, EnvType.SERVER);
        NETWORK_WRAPPER.registerMessage(PacketProtection.class, PacketProtection.class, 4, EnvType.CLIENT);

        // init: NGTEventHandler#onTick(WorldTickEvent), server side, phase END, once per world
        TickEvent.SERVER_LEVEL_POST.register(world -> TickProcessQueue.getInstance(EnvType.SERVER).onTick(world));
        // init: the other NGTEventHandler events (protection, login sync, world load)
        jp.ngt.ngtlib.event.NGTEventHandler.register();

        // init: Usage.INSTANCE.add(protection_key, -1, "usage.item.protection_key")
        jp.ngt.ngtlib.util.Usage.INSTANCE.add(protection_key, -1, "usage.item.protection_key");

        // init: PermissionManager.INSTANCE.load()
        try {
            jp.ngt.ngtlib.util.PermissionManager.INSTANCE.load();
        } catch (java.io.IOException e) {
            e.printStackTrace();
        }
        // the client half (ClientTickEvent END) is registered by tw.com.c_trec.rtmr.client.RTMClient
    }

    private static CommonProxy createClientProxy() {
        // by name, like Forge @SidedProxy: a direct reference would make the verifier load the client class on servers
        try {
            return (CommonProxy) Class.forName("jp.ngt.ngtlib.ClientProxy").getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
