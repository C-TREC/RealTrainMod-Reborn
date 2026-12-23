package tw.com.c_trec.rtmr.serverpack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

/**
 * Server packs, client side: the download line at the top left (progress, speed, time left, or the place in the
 * server's queue) while the packs come; gone once they are loaded. Also the client hooks of the server packs (leaving
 * the server, showing the consent screen).
 */
public final class ServerPackHud {
    private ServerPackHud() {
    }

    public static void register() {
        dev.architectury.event.events.client.ClientPlayerEvent.CLIENT_PLAYER_QUIT.register(player -> {
            ClientServerPacksMc.clearPendingConsent();
            ClientServerPacksMc.clearPendingUpdate();
            ClientServerPacks.onDisconnect();
        });
        dev.architectury.event.events.client.ClientTickEvent.CLIENT_POST.register(ClientServerPacksMc::showPendingConsent);
        dev.architectury.event.events.client.ClientGuiEvent.RENDER_HUD.register((graphics, tickDelta) -> render(graphics));
    }

    /** a connection to a server starts (ConnectScreenServerPackMixin) */
    public static void connecting(ServerAddress address) {
        ClientServerPacksMc.connecting(address);
    }

    /** a chat button of the server packs clicked (ScreenServerPackClickMixin): true when it was one and is answered */
    public static boolean handleClick(String command) {
        return ClientServerPacksMc.handleClick(command);
    }

    static void render(GuiGraphics g) {
        ClientServerPacks.Progress p = ClientServerPacks.progress;
        Minecraft mc = Minecraft.getInstance();
        if (p == null || p.finished() || mc.options.hideGui || mc.player == null || ClientServerPacksMc.consentPending()) {
            return;
        }
        Component line;
        if (p.error() != null) {
            return;
        } else if (p.queuePosition() > 0) {
            line = Component.translatable("rtmr.serverpack.hud.queued", p.queuePosition());
        } else if (p.totalBytes() <= 0) {
            line = Component.translatable("rtmr.serverpack.hud.connecting");
        } else {
            int pct = (int) Math.min(100, p.doneBytes() * 100 / p.totalBytes());
            // below 0.8 MB/s in KB/s (0.1 MB steps say too little there)
            String speed = p.bytesPerSec() < 0.8 * 1024 * 1024
                    ? String.format("%.0f KB/s", p.bytesPerSec() / 1024.0)
                    : mb(p.bytesPerSec()) + " MB/s";
            String left = "--:--";
            if (p.bytesPerSec() > 1) {
                long s = (long) ((p.totalBytes() - p.doneBytes()) / p.bytesPerSec());
                left = String.format("%d:%02d", s / 60, s % 60);
            }
            line = Component.translatable("rtmr.serverpack.hud.progress", pct, mb(p.doneBytes()), mb(p.totalBytes()), speed, left);
        }
        int w = mc.font.width(line);
        g.fill(2, 2, 8 + w, 14, 0x80000000);
        g.drawString(mc.font, line, 5, 4, 0xFFFFFF, false);
        int barW = w + 6;
        int filled = p.totalBytes() <= 0 ? 0 : (int) (barW * Math.min(1.0, (double) p.doneBytes() / p.totalBytes()));
        g.fill(2, 14, 2 + barW, 16, 0x80404040);
        g.fill(2, 14, 2 + filled, 16, 0xFF55FF55);
    }

    private static String mb(double bytes) {
        return String.format("%.1f", bytes / (1024.0 * 1024.0));
    }
}
