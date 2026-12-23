package tw.com.c_trec.rtmr.serverpack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.function.Consumer;

/** Server packs: {@link ClientServerPacks.Env} of the game client */
final class ClientServerPacksMc implements ClientServerPacks.Env {
    /**
     * the server the player last connected to, as {@link #serverAddress}; null before the first connection.
     * Kept from the start of the connection because the server's offer arrives on the network thread before the
     * client's player exists, while Minecraft#getCurrentServer still answers null; read later it would give another key.
     */
    private static volatile String connectedTo;

    /** every join of a multiplayer server (server list, direct connect, LAN, quick play) */
    static void connecting(ServerAddress a) {
        connectedTo = (a.getHost() + ":" + a.getPort()).toLowerCase(Locale.ROOT);
    }

    /** the address the player joined as "host:port" (the default port written out), lower case; "local" when none */
    @Override
    public String serverAddress() {
        String a = connectedTo;
        return a == null ? "local" : a;
    }

    /** the question waiting to be shown ({@link #showPendingConsent}), null when none */
    private static volatile Pending pending;

    /** @param page the page of the consent screen the player is on (a screen shown again starts there) */
    private record Pending(ClientServerPacks.Consent consent, Consumer<Boolean> answer, int[] page) {
    }

    @Override
    public void askConsent(ClientServerPacks.Consent c, Consumer<Boolean> answer) {
        pending = new Pending(c, answer, new int[1]);
    }

    /**
     * client tick: the consent screen is shown once the player is in the world with no other screen open (not over the
     * loading screen, which would replace it), and again if another screen took its place before it was answered
     */
    static void showPendingConsent(Minecraft mc) {
        Pending p = pending;
        if (p == null || mc.player == null || mc.screen != null) {
            return;
        }
        mc.setScreen(new ServerPackConsentScreen(null, p.consent(), ok -> {
            if (pending == p) {
                pending = null;
                p.answer().accept(ok);
            }
        }, p.page()));
    }

    /** the player has not answered yet: no download line (nothing is downloaded before the answer) */
    static boolean consentPending() {
        return pending != null;
    }

    /** leaving the server: an unanswered question goes */
    static void clearPendingConsent() {
        pending = null;
    }

    @Override
    public void message(Component c) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.player != null) {
                mc.player.displayClientMessage(c, false);
            }
        });
    }

    // ---- a new version of the server's packs (the server reloaded them): load now or at the next join

    /** the question about a downloaded new version, null when none waits */
    private static volatile Consumer<Boolean> pendingUpdate;

    /**
     * the command of the chat buttons about a new version of the server's packs: answered on the client when clicked
     * (ScreenServerPackClickMixin), never sent to the server
     */
    public static final String COMMAND = "rtm serverpack";

    @Override
    public void askApplyUpdate(ClientServerPacks.Update u, Consumer<Boolean> answer) {
        pendingUpdate = answer;
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.player == null) {
                return;
            }
            String size = String.format("%.1f", u.bytesDownloaded() / (1024.0 * 1024.0));
            net.minecraft.network.chat.MutableComponent line = Component.translatable("rtmr.serverpack.update.ready",
                    u.packsAdded().size(), u.packsRemoved().size(), u.filesChanged(), size).withStyle(net.minecraft.ChatFormatting.YELLOW);
            line.append(" ").append(button("rtmr.serverpack.update.now", "rtmr.serverpack.update.now.hover", "apply", net.minecraft.ChatFormatting.GREEN));
            line.append(" ").append(button("rtmr.serverpack.update.later", "rtmr.serverpack.update.later.hover", "later", net.minecraft.ChatFormatting.GRAY));
            mc.player.displayClientMessage(line, false);
            mc.getToasts().addToast(net.minecraft.client.gui.components.toasts.SystemToast.multiline(mc,
                    net.minecraft.client.gui.components.toasts.SystemToast.SystemToastIds.PERIODIC_NOTIFICATION,
                    Component.translatable("rtmr.serverpack.update.toast.title"), Component.translatable("rtmr.serverpack.update.toast")));
        });
    }

    private static Component button(String text, String hover, String arg, net.minecraft.ChatFormatting colour) {
        return Component.literal("[").append(Component.translatable(text)).append("]").withStyle(style -> style.withColor(colour)
                .withClickEvent(new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.RUN_COMMAND, "/" + COMMAND + " " + arg))
                .withHoverEvent(new net.minecraft.network.chat.HoverEvent(net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT, Component.translatable(hover))));
    }

    /** a click event's command: {@code /rtm serverpack apply|later} answered here, true; anything else false */
    static boolean handleClick(String command) {
        String c = command == null ? "" : command.trim();
        if (c.equals("/" + COMMAND + " apply")) {
            answerUpdate(true);
            return true;
        }
        if (c.equals("/" + COMMAND + " later")) {
            answerUpdate(false);
            return true;
        }
        return false;
    }

    private static int answerUpdate(boolean now) {
        Consumer<Boolean> a = pendingUpdate;
        pendingUpdate = null;
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.player != null) {
                mc.player.displayClientMessage(Component.translatable(a == null ? "rtmr.serverpack.update.none"
                        : now ? "rtmr.serverpack.update.loading" : "rtmr.serverpack.update.deferred"), false);
            }
        });
        if (a != null) {
            a.accept(now);
        }
        return 1;
    }

    /** leaving the server: an unanswered question about a new version goes (the cache has it for the next join) */
    static void clearPendingUpdate() {
        pendingUpdate = null;
    }

    @Override
    public void loadPacks(Runnable done) {
        // also when the reload failed (the packs are not coming any more)
        tw.com.c_trec.rtmr.compat.pack.RtmPackManager.reload(null).whenComplete((r, t) -> Minecraft.getInstance().execute(done));
    }
}
