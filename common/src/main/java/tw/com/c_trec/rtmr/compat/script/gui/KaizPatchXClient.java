package tw.com.c_trec.rtmr.compat.script.gui;

import jp.ngt.rtm.RTMConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import tw.com.c_trec.rtmr.compat.script.KaizPatchXPacks;
import tw.com.c_trec.rtmr.compat.script.PackPersona;

import java.util.ArrayList;
import java.util.List;

/**
 * Client side of the per-pack KaizPatchX persona (PackPersona): saving the list from the screens (rtm.cfg
 * Script/kaizPatchXPersonaPacks) and the server's list (PacketServerSettings).
 */
@Environment(EnvType.CLIENT)
public final class KaizPatchXClient {
    private KaizPatchXClient() {
    }

    /** writes the list to rtm.cfg (re-synced, saved); scripts set up from now on use it */
    public static void save(String list) {
        if (list.equals(PackPersona.packs())) return;
        RTMConfig.cfg.get("Script", "kaizPatchXPersonaPacks", PackPersona.DEFAULT_PACKS).set(list);
        RTMConfig.syncConfig();
    }

    /**
     * the server's list arrived (on joining it): from now on this client sets scripts up with it (PackPersona), as
     * the server does; packs it decides differently from this client's own list are named in the chat, because the
     * scripts already loaded were set up with the client's list (they follow the server's after a pack reload)
     */
    public static void onServerList(String serverList) {
        Minecraft mc = Minecraft.getInstance();
        // single player / LAN host: the integrated server reads the same rtm.cfg (and follows changes made on the screens)
        if (mc.hasSingleplayerServer()) return;
        PackPersona.setServerPacks(serverList);
        if (mc.player == null) return;
        List<String> differ = new ArrayList<>();
        for (KaizPatchXPacks.Entry e : KaizPatchXPacks.withChecks()) {
            if (PackPersona.isPersonaPack(PackPersona.packs(), e.fileName()) != PackPersona.isPersonaPack(serverList, e.fileName())) {
                differ.add(e.displayName() + " → " + (PackPersona.isPersonaPack(serverList, e.fileName()) ? "KaizPatchX" : "1.12"));
            }
        }
        if (!differ.isEmpty()) {
            mc.player.sendSystemMessage(Component.translatable("rtm.kpx.server_differs", String.join(", ", differ)).withStyle(ChatFormatting.YELLOW));
        }
    }
}
