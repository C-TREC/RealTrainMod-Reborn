package tw.com.c_trec.rtmr.platform.client;

import tw.com.c_trec.rtmr.platform.PlatformEvent;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.chat.Component;

/** a game (system) message reached the client (Fabric: ClientReceiveMessageEvents.GAME) */
@Environment(EnvType.CLIENT)
public final class ClientReceiveMessageEvents {
    public static final PlatformEvent<Game> GAME = new PlatformEvent<>();

    private ClientReceiveMessageEvents() {
    }

    @FunctionalInterface
    public interface Game {
        void onReceiveGameMessage(Component message, boolean overlay);
    }
}
