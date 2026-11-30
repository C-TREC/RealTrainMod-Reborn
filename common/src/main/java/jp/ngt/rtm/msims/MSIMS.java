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


package jp.ngt.rtm.msims;

import jp.ngt.ngtlib.io.NGTFileLoader;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.rtm.block.tileentity.TileEntityStation;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import dev.architectury.event.events.common.LifecycleEvent;
import dev.architectury.platform.Platform;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

/**
 * Minecraft Station Information Management System
 */
public final class MSIMS {
    public static final MSIMS INSTANCE = new MSIMS();

    private final Map<String, TileEntityStation> stationMap = new HashMap<>();
    private final File dataFolder;

    private MSIMS() {
        this.dataFolder = new File(NGTFileLoader.getModsDir().get(0), "rtm/msims");
    }

    public void add(TileEntityStation station) {
        if (NGTUtil.isServer()) {
            this.stationMap.put(station.getName(), station);
        }
    }

    public void loadData() {
        if (!this.dataFolder.exists()) {
            this.copySampleData();
        }

        ;//csv読み込み
    }

    private void copySampleData() {
        this.dataFolder.mkdirs();
    }

    /**
     * port: 1.12 RTMCore#complete (FMLLoadCompleteEvent, once per game start, after every mod's init) called
     * {@link #loadData()}. Fabric has no load-complete event: the client runs it when the client has started
     * (before the title screen, as FML did), the dedicated server before its first world loads.
     */
    public static void registerLoadComplete() {
        if (Platform.getEnv() == EnvType.CLIENT) {
            Client.register();
        } else {
            LifecycleEvent.SERVER_BEFORE_START.register(server -> INSTANCE.loadData());
        }
    }

    @Environment(EnvType.CLIENT)
    private static final class Client {
        static void register() {
            dev.architectury.event.events.client.ClientLifecycleEvent.CLIENT_STARTED.register(mc -> INSTANCE.loadData());
        }
    }
}
