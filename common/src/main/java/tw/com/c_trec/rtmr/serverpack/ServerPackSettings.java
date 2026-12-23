package tw.com.c_trec.rtmr.serverpack;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import jp.ngt.rtm.RTMCore;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Client side: what the player chose in the pack manager for the packs of each server, in
 * {@code config/rtmr_server_pack_settings.json}, by the server's address ("host:port", lower case): the packs turned off
 * (still downloaded, not loaded), where the packs stand among the local packs, and the persona the player gave a pack.
 * <pre>{"version":1,"servers":{"&lt;address&gt;":{"order":["server:A.zip","local.zip",...],"disabled":["B.zip"],
 * "persona":{"A.zip":true}}}}</pre>
 * {@code order}: the list of the pack manager when last saved, top first: server packs as {@code server:<name>}, local
 * packs by their file name. A server pack is put back above the local pack that was below it then (the bottom when
 * none of those is enabled any more); a server pack not in it (new) goes on top, as before the player sorted anything.
 */
public final class ServerPackSettings {
    public static final String SERVER = "server:";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static Map<String, Server> servers;

    /** one server's settings (pack names as the server sends them) */
    public static final class Server {
        public final List<String> order = new ArrayList<>();
        public final Set<String> disabled = new LinkedHashSet<>();
        public final Map<String, Boolean> persona = new LinkedHashMap<>();

        Server copy() {
            Server s = new Server();
            s.order.addAll(this.order);
            s.disabled.addAll(this.disabled);
            s.persona.putAll(this.persona);
            return s;
        }
    }

    private ServerPackSettings() {
    }

    static Path file() {
        return dev.architectury.platform.Platform.getConfigFolder().resolve("rtmr_server_pack_settings.json");
    }

    /** a copy of the settings of a server (empty when there are none) */
    public static synchronized Server get(String server) {
        ensureLoaded();
        Server s = servers.get(server);
        return s == null ? new Server() : s.copy();
    }

    public static synchronized void put(String server, Server settings) {
        ensureLoaded();
        servers.put(server, settings.copy());
        save();
    }

    private static void ensureLoaded() {
        if (servers != null) return;
        servers = new HashMap<>();
        Path f = file();
        if (!Files.isRegularFile(f)) return;
        try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
            JsonElement root = JsonParser.parseReader(r);
            if (!root.isJsonObject() || !(root.getAsJsonObject().get("servers") instanceof JsonObject all)) return;
            for (Map.Entry<String, JsonElement> e : all.entrySet()) {
                if (!(e.getValue() instanceof JsonObject o)) continue;
                Server s = new Server();
                if (o.get("order") instanceof JsonArray a) {
                    for (JsonElement x : a) if (x.isJsonPrimitive()) s.order.add(x.getAsString());
                }
                if (o.get("disabled") instanceof JsonArray a) {
                    for (JsonElement x : a) if (x.isJsonPrimitive()) s.disabled.add(x.getAsString());
                }
                if (o.get("persona") instanceof JsonObject p) {
                    for (Map.Entry<String, JsonElement> x : p.entrySet()) {
                        if (x.getValue().isJsonPrimitive()) s.persona.put(x.getKey(), x.getValue().getAsBoolean());
                    }
                }
                servers.put(e.getKey(), s);
            }
        } catch (IOException | RuntimeException e) {
            // a file players may edit: wrong JSON types throw ClassCastException / IllegalStateException
            RTMCore.LOGGER.error("[RTM] Server packs: could not read {}; the server packs start as the server sends them", f, e);
        }
    }

    private static void save() {
        JsonObject all = new JsonObject();
        for (Map.Entry<String, Server> e : servers.entrySet()) {
            Server s = e.getValue();
            JsonObject o = new JsonObject();
            JsonArray order = new JsonArray();
            s.order.forEach(order::add);
            o.add("order", order);
            JsonArray disabled = new JsonArray();
            s.disabled.forEach(disabled::add);
            o.add("disabled", disabled);
            JsonObject persona = new JsonObject();
            s.persona.forEach(persona::addProperty);
            o.add("persona", persona);
            all.add(e.getKey(), o);
        }
        JsonObject root = new JsonObject();
        root.addProperty("version", 1);
        root.add("servers", all);
        Path f = file();
        try {
            Files.createDirectories(f.getParent());
            Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
            try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                GSON.toJson(root, w);
            }
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            RTMCore.LOGGER.error("[RTM] Server packs: could not write {}", f, e);
        }
    }

    /**
     * the load order, top first: the local packs ({@code localTopFirst}, file names) with the server packs
     * ({@code serverPacks}, the enabled ones in the server's order) put in as {@code s.order} says; server packs as
     * {@link #SERVER} + name. RTM's built-in content stays below everything (not in the list).
     */
    public static List<String> mix(List<String> localTopFirst, List<String> serverPacks, Server s) {
        Set<String> local = new LinkedHashSet<>(localTopFirst);
        List<String> top = new ArrayList<>();
        Map<String, List<String>> above = new HashMap<>(); // local pack (or "" = the bottom) -> server packs right above it
        // the saved ones in their saved order, the new ones (not in the saved order) on top in the server's order
        List<String> saved = new ArrayList<>();
        for (String t : s.order) {
            if (t.startsWith(SERVER) && serverPacks.contains(t.substring(SERVER.length()))) saved.add(t.substring(SERVER.length()));
        }
        for (String p : serverPacks) {
            if (!saved.contains(p)) top.add(p);
        }
        for (String p : saved) {
            int i = s.order.indexOf(SERVER + p);
            String anchor = "";
            for (int j = i + 1; j < s.order.size(); j++) {
                if (local.contains(s.order.get(j))) {
                    anchor = s.order.get(j);
                    break;
                }
            }
            above.computeIfAbsent(anchor, k -> new ArrayList<>()).add(p);
        }
        List<String> out = new ArrayList<>();
        for (String p : top) out.add(SERVER + p);
        for (String l : localTopFirst) {
            for (String p : above.getOrDefault(l, List.of())) out.add(SERVER + p);
            out.add(l);
        }
        for (String p : above.getOrDefault("", List.of())) out.add(SERVER + p);
        return out;
    }

    static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }
}
