package tw.com.c_trec.rtmr.train;

import jp.ngt.rtm.RTMConfig;
import jp.ngt.rtm.RTMCore;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import tw.com.c_trec.rtmr.network.PacketDriverHeightChoice;

import java.util.Map;
import java.util.UUID;

/** The client's side of {@link DriverHeightCommand}: the setting is in its rtm.cfg, and the server is told of it */
public final class DriverHeightClient {
    /** the server takes a player it has heard nothing of for one with the default */
    private static DriverHeight toldServer = DriverHeight.DEFAULT;

    private DriverHeightClient() {
    }

    /** every client tick: the setting can change on the config screen, by the command and between two servers */
    public static void tick() {
        DriverHeight height = RTMConfig.driverHeight;
        if (height == toldServer || !RTMCore.NETWORK_WRAPPER.canSendToServer()) return;
        toldServer = height;
        RTMCore.NETWORK_WRAPPER.sendToServer(new PacketDriverHeightChoice(height));
    }

    /** in the world of a server; a proxy can bring the player to another one without a disconnect */
    public static void joined() {
        toldServer = DriverHeight.DEFAULT;
        DriverHeights.forget();
    }

    /** network thread: queued behind the login packet, which forgets the heights of the server before ({@link #joined}) */
    public static void onHeights(Map<UUID, DriverHeight> heights) {
        Minecraft.getInstance().execute(() -> DriverHeights.received(heights));
    }

    /** @param height null = only show the current one */
    public static void onCommand(@Nullable DriverHeight height) {
        if (height != null) {
            RTMConfig.cfg.get("Entity", DriverHeight.CONFIG_KEY, DriverHeight.DEFAULT.configValue).set(height.configValue);
            RTMConfig.syncConfig(); // saves rtm.cfg
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        mc.player.sendSystemMessage(Component.translatable(height == null ? "rtm.cmd.driverheight.current" : "rtm.cmd.driverheight.set",
                RTMConfig.driverHeight.configValue));
    }
}
