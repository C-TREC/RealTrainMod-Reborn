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

    static void sendToServer(SimpleNetworkWrapper w, IMessage message) {
        if (NetworkManager.canServerReceive(w.channel)) {
            NetworkManager.sendToServer(w.channel, w.encode(message));
        }
    }
}
