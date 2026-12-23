package tw.com.c_trec.rtmr.serverpack;

import dev.architectury.platform.Platform;
import jp.ngt.rtm.RTMCore;
import net.minecraft.server.MinecraftServer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Server packs: the server's download log, {@code logs/rtmr_server_packs.log}, one line per event: a player accepted
 * the packs and terms, a download ended (packs, files and bytes sent), so the server owner knows who downloaded the
 * packs and when. Each line also says whether the player's UUID was checked ({@link #auth}): on a server without
 * Mojang's check the UUID comes from the name the player typed, so such lines prove nothing about who the player was.
 */
public final class DownloadLog {
    /** the server checked the player with Mojang */
    static final String ONLINE = "auth=online";
    /** a proxy that checked the player forwarded its identity (Velocity modern forwarding) */
    static final String PROXY = "auth=proxy";
    /** nobody checked who the player was */
    static final String UNVERIFIED = "auth=unverified";
    /**
     * config files of the mods that take player identities forwarded by Velocity (FabricProxy-Lite; Proxy Compatible
     * Forge, now and in older versions): the forwarding needs its secret there, so the file is there when it is in use
     */
    private static final List<String> PROXY_CONFIGS = List.of("FabricProxy-Lite.toml", "proxy-compatible-forge.toml", "pcf-common.toml");

    private DownloadLog() {
    }

    /** whether the server knows its players are who they say ({@link #ONLINE} / {@link #PROXY} / {@link #UNVERIFIED}) */
    static String auth(MinecraftServer server) {
        if (server.usesAuthentication()) {
            return ONLINE;
        }
        Path config = Platform.getConfigFolder();
        for (String f : PROXY_CONFIGS) {
            if (Files.isRegularFile(config.resolve(f))) {
                return PROXY;
            }
        }
        return UNVERIFIED;
    }

    public static Path file() {
        return Platform.getGameFolder().resolve("logs").resolve("rtmr_server_packs.log");
    }

    static void accepted(ServerPackService.Session s, String shown) {
        write("ACCEPT", s, "shown=" + shown + " terms=" + (ServerPackService.terms.isEmpty() ? "none"
                : SpHash.hex(SpHash.sha256(ServerPackService.terms.getBytes(StandardCharsets.UTF_8))).substring(0, 16)));
    }

    static void finished(ServerPackService.Session s, ServerPackRepository repo) {
        List<String> names = new ArrayList<>();
        for (SpMessage.PackInfo p : repo.packs()) {
            names.add(p.name().replace(' ', '_'));
        }
        write("DOWNLOAD", s, "files=" + s.sentFiles + " bytes=" + s.sentBytes + " packs=" + String.join(",", names));
    }

    private static synchronized void write(String what, ServerPackService.Session s, String rest) {
        UUID u = s.player.getUUID();
        String line = OffsetDateTime.now().truncatedTo(ChronoUnit.SECONDS).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME) + " " + what
                + " player=" + s.player.getGameProfile().getName() + " uuid=" + u + " " + auth(s.player.server) + " " + rest
                + System.lineSeparator();
        try {
            Path f = file();
            Files.createDirectories(f.getParent());
            Files.writeString(f, line, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            RTMCore.LOGGER.warn("[RTM] Server packs: cannot write the download log", e);
        }
    }
}
