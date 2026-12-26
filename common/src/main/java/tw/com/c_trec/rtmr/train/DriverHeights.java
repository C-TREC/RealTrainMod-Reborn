package tw.com.c_trec.rtmr.train;

import jp.ngt.rtm.RTMConfig;
import jp.ngt.rtm.RTMCore;
import dev.architectury.event.events.common.LifecycleEvent;
import dev.architectury.event.events.common.PlayerEvent;
import net.minecraft.world.entity.player.Player;
import tw.com.c_trec.rtmr.network.PacketDriverHeights;
import tw.com.c_trec.rtmr.platform.event.ServerPlayConnectionEvents;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The {@link DriverHeight} every player of the server has chosen, so that the others see a driver at the height that
 * driver uses. A client tells the server its choice, the server passes it on; only choices other than the default are
 * kept. It is only what clients show: the server places every driver at the default height.
 */
public final class DriverHeights {
    /** server thread */
    private static final Map<UUID, DriverHeight> CHOSEN = new HashMap<>();
    /** client thread: what the server has told this client */
    private static final Map<UUID, DriverHeight> SEEN = new HashMap<>();

    private DriverHeights() {
    }

    public static void register() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (!CHOSEN.isEmpty()) RTMCore.NETWORK_WRAPPER.sendTo(new PacketDriverHeights(CHOSEN), handler.player);
        });
        // players of a closed single player world do not quit one by one
        LifecycleEvent.SERVER_STOPPED.register(server -> CHOSEN.clear());
        PlayerEvent.PLAYER_QUIT.register(player -> choose(player.getUUID(), DriverHeight.DEFAULT));
    }

    /** server thread: the player uses {@code height} from now on; everybody is told when that is new */
    public static void choose(UUID player, DriverHeight height) {
        DriverHeight before = height == DriverHeight.DEFAULT ? CHOSEN.remove(player) : CHOSEN.put(player, height);
        if (height != (before == null ? DriverHeight.DEFAULT : before)) {
            RTMCore.NETWORK_WRAPPER.sendToAll(new PacketDriverHeights(Map.of(player, height)));
        }
    }

    /** client thread */
    public static void received(Map<UUID, DriverHeight> heights) {
        SEEN.putAll(heights);
    }

    /** client thread: another server, which has told nothing yet */
    public static void forget() {
        SEEN.clear();
    }

    /** the height at which this side shows {@code player} in the driver position */
    public static DriverHeight of(Player player) {
        if (player.isLocalPlayer()) return RTMConfig.driverHeight;
        return player.level().isClientSide ? SEEN.getOrDefault(player.getUUID(), DriverHeight.DEFAULT) : DriverHeight.DEFAULT;
    }
}
