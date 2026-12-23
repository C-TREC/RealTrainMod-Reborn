package tw.com.c_trec.rtmr.serverpack;

import jp.ngt.rtm.RTMCore;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Server packs, client side: what the player agreed to per server ({@code config/rtmr_server_pack_consents.txt}, one
 * {@code address SHA-256(what was shown)} per line, the address "host:port" in lower case). The packs and terms of a
 * server are asked once, and again when they change ({@link ClientServerPacks.Consent#hash}).
 */
final class Consents {
    private Consents() {
    }

    static Path file() {
        return dev.architectury.platform.Platform.getConfigFolder().resolve("rtmr_server_pack_consents.txt");
    }

    static synchronized boolean agreed(String address, byte[] shown) {
        return SpHash.hex(shown).equals(read().get(address));
    }

    static synchronized void remember(String address, byte[] shown) {
        Map<String, String> map = read();
        map.put(address, SpHash.hex(shown));
        StringBuilder sb = new StringBuilder("# RTM:Reborn server packs the player agreed to (server address, SHA-256 of what was shown)\n");
        map.forEach((k, v) -> sb.append(k).append(' ').append(v).append('\n'));
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            RTMCore.LOGGER.error("[RTM] Server packs: cannot save {}", file(), e);
        }
    }

    private static Map<String, String> read() {
        Map<String, String> map = new LinkedHashMap<>();
        try {
            if (Files.isRegularFile(file())) {
                for (String line : Files.readAllLines(file(), StandardCharsets.UTF_8)) {
                    String[] p = line.trim().split("\\s+");
                    if (p.length == 2 && !p[0].startsWith("#")) {
                        map.put(p[0], p[1]);
                    }
                }
            }
        } catch (IOException e) {
            RTMCore.LOGGER.warn("[RTM] Server packs: cannot read {}", file(), e);
        }
        return map;
    }
}
