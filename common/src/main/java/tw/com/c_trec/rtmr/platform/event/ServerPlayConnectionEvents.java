package tw.com.c_trec.rtmr.platform.event;

import tw.com.c_trec.rtmr.platform.PlatformEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

/**
 * A player's play connection is ready (Fabric: ServerPlayConnectionEvents.JOIN, same point; the Architectury
 * PlayerEvent.PLAYER_JOIN fires later, at the end of PlayerList#placeNewPlayer).
 */
public final class ServerPlayConnectionEvents {
    public static final PlatformEvent<Join> JOIN = new PlatformEvent<>();

    private ServerPlayConnectionEvents() {
    }

    @FunctionalInterface
    public interface Join {
        /** @param sender the loader's packet sender (unused by RTM) */
        void onPlayReady(ServerGamePacketListenerImpl handler, Object sender, MinecraftServer server);
    }
}
