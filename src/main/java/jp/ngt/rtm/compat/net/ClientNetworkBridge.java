package jp.ngt.rtm.compat.net;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** Client half of {@link SimpleNetworkWrapper}; separate so a dedicated server never loads client classes. */
@Environment(EnvType.CLIENT)
final class ClientNetworkBridge {
    private ClientNetworkBridge() {
    }

    static void register(SimpleNetworkWrapper w) {
        ClientPlayNetworking.registerGlobalReceiver(w.channel, (client, listener, buf, sender) -> {
            w.handle(w.toClient, buf, new MessageContext(listener), reply -> sendToServer(w, reply));
        });
    }

    static void sendToServer(SimpleNetworkWrapper w, IMessage message) {
        if (ClientPlayNetworking.canSend(w.channel)) {
            ClientPlayNetworking.send(w.channel, w.encode(message));
        }
    }
}
