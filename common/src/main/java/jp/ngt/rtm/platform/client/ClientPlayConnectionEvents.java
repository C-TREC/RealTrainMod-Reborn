package jp.ngt.rtm.platform.client;

import jp.ngt.rtm.platform.PlatformEvent;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;

/** the client's play connection is ready / was closed (Fabric: ClientPlayConnectionEvents) */
@Environment(EnvType.CLIENT)
public final class ClientPlayConnectionEvents {
    public static final PlatformEvent<Join> JOIN = new PlatformEvent<>();
    public static final PlatformEvent<Disconnect> DISCONNECT = new PlatformEvent<>();

    private ClientPlayConnectionEvents() {
    }

    @FunctionalInterface
    public interface Join {
        /** @param sender the loader's packet sender (unused by RTM) */
        void onPlayReady(ClientPacketListener handler, Object sender, Minecraft client);
    }

    @FunctionalInterface
    public interface Disconnect {
        void onPlayDisconnect(ClientPacketListener handler, Minecraft client);
    }
}
