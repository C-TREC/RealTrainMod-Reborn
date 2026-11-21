package tw.com.c_trec.rtmr.compat.net;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

/** Forge 1.12 {@code simpleimpl.MessageContext}: {@code ctx.side}, {@code ctx.getServerHandler().player}. */
public final class MessageContext {
    public final EnvType side;
    private final Object clientHandler;

    /** what 1.12 code reaches through {@code getServerHandler()} (NetHandlerPlayServer) */
    public static final class ServerHandler {
        public final ServerPlayer player;
        public final ServerGamePacketListenerImpl connection;

        ServerHandler(ServerPlayer player, ServerGamePacketListenerImpl connection) {
            this.player = player;
            this.connection = connection;
        }
    }

    /** field access as some 1.12 code did ({@code ctx.serverHandler.player}) */
    public final ServerHandler serverHandler;

    MessageContext(ServerPlayer player, ServerGamePacketListenerImpl connection) {
        this.side = EnvType.SERVER;
        this.serverHandler = new ServerHandler(player, connection);
        this.clientHandler = null;
    }

    MessageContext(Object clientHandler) {
        this.side = EnvType.CLIENT;
        this.serverHandler = null;
        this.clientHandler = clientHandler;
    }

    public ServerHandler getServerHandler() {
        return this.serverHandler;
    }

    @Environment(EnvType.CLIENT)
    public ClientPacketListener getClientHandler() {
        return (ClientPacketListener) this.clientHandler;
    }

}
