package tw.com.c_trec.rtmr.compat.gui;

import jp.ngt.rtm.RTMCore;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import dev.architectury.networking.NetworkManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** client side of {@link LegacyGuiHandler} */
@Environment(EnvType.CLIENT)
public final class LegacyGuiHandlerClient {
    private LegacyGuiHandlerClient() {
    }

    public static void register() {
        NetworkManager.registerReceiver(NetworkManager.Side.S2C, LegacyGuiHandler.CHANNEL, (buf, context) -> {
            net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.getInstance();
            int windowId = buf.readVarInt();
            String modId = buf.readUtf();
            int guiId = buf.readVarInt();
            int x = buf.readInt();
            int y = buf.readInt();
            int z = buf.readInt();
            // on the client thread, queued before the container contents that follow the message
            client.execute(() -> openFromServer(windowId, modId, guiId, x, y, z));
        });
    }

    /** FML OpenGuiHandler: the client element with the server's window id */
    static void openFromServer(int windowId, String modId, int guiId, int x, int y, int z) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        IGuiHandler handler = LegacyGuiHandler.getHandler(modId);
        if (player == null || handler == null) return;
        Object gui = LegacyGuiHandler.withWindowId(windowId, () -> handler.getClientGuiElement(guiId, player, player.level(), x, y, z));
        show(gui);
        if (player.containerMenu.containerId != windowId) {
            // 1.12 then set "player.openContainer.windowId" on whatever container was open
            RTMCore.LOGGER.debug("[gui] {} GUI {}: no client container for window {}", modId, guiId, windowId);
        }
    }

    static void openLocal(IGuiHandler handler, int guiId, Player player, Level world, int x, int y, int z) {
        Object gui = LegacyGuiHandler.withWindowId(0, () -> handler.getClientGuiElement(guiId, player, world, x, y, z));
        show(gui);
    }

    /** FMLCommonHandler#showGuiScreen */
    private static void show(Object gui) {
        Minecraft.getInstance().setScreen((Screen) gui);
    }
}
