package tw.com.c_trec.rtmr.compat.net;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import dev.architectury.networking.NetworkManager;
import net.minecraft.client.Minecraft;

/** Client half of {@link SimpleNetworkWrapper}; separate so a dedicated server never loads client classes. */
@Environment(EnvType.CLIENT)
final class ClientNetworkBridge {
    private ClientNetworkBridge() {
    }

    static void register(SimpleNetworkWrapper w) {
        NetworkManager.registerReceiver(NetworkManager.Side.S2C, w.channel, (buf, context) -> {
            w.handle(w.toClient, buf, new MessageContext(Minecraft.getInstance().getConnection()), reply -> sendToServer(w, reply));
        });
    }

    static boolean canSendToServer(SimpleNetworkWrapper w) {
        // both: the server announced the channel, and the client is in the game (its connection is there only once the
        // game thread handled the join; Forge gets the announcement on the network thread before that, Fabric after)
        return NetworkManager.canServerReceive(w.channel) && Minecraft.getInstance().getConnection() != null;
    }

    static void sendToServer(SimpleNetworkWrapper w, IMessage message) {
        if (NetworkManager.canServerReceive(w.channel)) {
            NetworkManager.sendToServer(w.channel, w.encode(message));
        }
    }
}
