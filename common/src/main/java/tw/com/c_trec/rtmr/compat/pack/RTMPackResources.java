package tw.com.c_trec.rtmr.compat.pack;

import com.anatawa12.fixRtm.io.FIXFileLoader;
import com.anatawa12.fixRtm.io.FIXModelPack;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import jp.ngt.rtm.RTMCore;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.metadata.pack.PackMetadataSection;
import net.minecraft.server.packs.resources.IoSupplier;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Exposes the assets of every RTM add-on pack (zips / folders in mods, found by {@link FIXFileLoader}) to the
 * 1.20.4 resource manager as one client resource pack, under {@link PackPaths#sanitize sanitized} paths.
 * <ul>
 *   <li>Lookups map the sanitized path back to the raw zip entry (first pack wins, like 1.12 resource order).</li>
 *   <li>{@code sounds.json} of all packs in a namespace is merged and its event/sound names sanitized.</li>
 *   <li>Only sound files (sounds/**.ogg) are listed via {@link #listResources}: 1.12-format block/item models, fonts,
 *       shaders and lang files must not be picked up by 1.20.4 loaders that scan directories. They stay reachable by
 *       exact lookup. The 1.20 SoundManager needs the listing (its sound file cache).</li>
 * </ul>
 */
public final class RTMPackResources implements PackResources {
    public static final String ID = "rtm_addon_packs";

    private record Entry(FIXModelPack pack, String rawName) {
    }

    /** namespace -> sanitized path -> entry */
    private final Map<String, Map<String, Entry>> index = new HashMap<>();
    /** namespace -> every sounds.json of that namespace, pack order */
    private final Map<String, List<Entry>> soundJsons = new HashMap<>();
    private final Map<String, byte[]> mergedSounds = new HashMap<>();
    /** port: namespaces of the last built bridge (read by LegacyAttenuation on the sound thread) */
    private static volatile Set<String> addonNamespaces = Set.of();

    public RTMPackResources() {
        int files = 0;
        // port (pack manager): in RESOURCEPACKS mode a .jar in resourcepacks/rtm is a pack, not a Fabric mod, and the
        // packs come in priority order (first found wins = the top pack)
        boolean modsMode = FIXFileLoader.getLoadedMode() == PackLoadMode.MODS;
        for (FIXModelPack pack : FIXFileLoader.INSTANCE.getAllModelPacks()) {
            // mod jars already serve their assets through Fabric; only add-on zips/folders need the bridge
            if (modsMode && !(pack instanceof tw.com.c_trec.rtmr.fixrtm.io.BuiltinModelPack)
                    && pack.getFile().getName().toLowerCase(java.util.Locale.ROOT).endsWith(".jar")) continue;
            for (String raw : pack.getEntryNames()) {
                if (!raw.startsWith("assets/")) continue;
                int slash = raw.indexOf('/', 7);
                if (slash < 0 || slash == raw.length() - 1) continue;
                String ns = PackPaths.sanitizeNamespace(raw.substring(7, slash));
                String path = PackPaths.sanitize(raw.substring(slash + 1));
                if (isBlocked(path)) continue;
                Entry e = new Entry(pack, raw);
                if (path.equals("sounds.json")) {
                    this.soundJsons.computeIfAbsent(ns, k -> new ArrayList<>()).add(e);
                    continue;
                }
                if (this.index.computeIfAbsent(ns, k -> new HashMap<>()).putIfAbsent(path, e) == null) files++;
            }
        }
        for (String ns : this.soundJsons.keySet()) {
            this.index.computeIfAbsent(ns, k -> new HashMap<>());
        }
        RTMCore.LOGGER.info("RTM add-on resources: {} files in {} namespaces, sounds.json in {}", files, this.index.size(), this.soundJsons.keySet());
        addonNamespaces = Set.copyOf(this.index.keySet());
    }

    /** port (pack manager): "namespace:path" of every file served, to release textures of packs a reload removed */
    public Set<String> servedKeys() {
        Set<String> keys = new java.util.HashSet<>();
        for (Map.Entry<String, Map<String, Entry>> e : this.index.entrySet()) {
            for (String path : e.getValue().keySet()) {
                keys.add(e.getKey() + ":" + path);
            }
        }
        return keys;
    }

    /** port (async pack textures): true when this bridge serves the (sanitized) location */
    public boolean serves(ResourceLocation location) {
        Map<String, Entry> m = this.index.get(location.getNamespace());
        return m != null && m.containsKey(location.getPath());
    }

    /** true for a (sanitized) namespace served from RTM add-on packs */
    public static boolean isAddonNamespace(String namespace) {
        return addonNamespaces.contains(namespace);
    }

    /** 1.12-format data that would break or confuse 1.20.4 loaders even by exact lookup */
    private static boolean isBlocked(String path) {
        return path.startsWith("shaders/") || path.startsWith("font/") || path.startsWith("blockstates/")
                || path.startsWith("models/block/") || path.startsWith("models/item/") || path.startsWith("texts/")
                || path.equals("pack.mcmeta");
    }

    @Override
    public IoSupplier<InputStream> getRootResource(String... elements) {
        return null;
    }

    @Override
    public IoSupplier<InputStream> getResource(PackType type, ResourceLocation location) {
        if (type != PackType.CLIENT_RESOURCES) return null;
        String ns = location.getNamespace();
        if (location.getPath().equals("sounds.json")) {
            if (!this.soundJsons.containsKey(ns)) return null;
            byte[] data = this.mergedSounds.computeIfAbsent(ns, this::mergeSounds);
            return () -> new ByteArrayInputStream(data);
        }
        Map<String, Entry> m = this.index.get(ns);
        if (m == null) return null;
        Entry e = m.get(location.getPath());
        if (e == null) return null;
        return () -> {
            InputStream in = e.pack().openEntry(e.rawName());
            if (in == null) throw new IOException("vanished: " + e.rawName());
            return in;
        };
    }

    /** merge like 1.12 SoundHandler: duplicate events append their sounds; names are sanitized */
    private byte[] mergeSounds(String ns) {
        Map<String, JsonObject> events = new LinkedHashMap<>();
        for (Entry e : this.soundJsons.get(ns)) {
            try (InputStream in = e.pack().openEntry(e.rawName())) {
                if (in == null) continue;
                JsonElement root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                if (!root.isJsonObject()) continue;
                for (Map.Entry<String, JsonElement> ev : root.getAsJsonObject().entrySet()) {
                    if (!ev.getValue().isJsonObject()) continue;
                    JsonObject src = sanitizeEvent(ev.getValue().getAsJsonObject(), ns);
                    String key = PackPaths.sanitize(ev.getKey());
                    JsonObject dst = events.get(key);
                    if (dst == null || (src.has("replace") && src.get("replace").getAsBoolean())) {
                        events.put(key, src);
                    } else if (src.has("sounds")) {
                        JsonArray arr = dst.has("sounds") ? dst.getAsJsonArray("sounds") : new JsonArray();
                        arr.addAll(src.getAsJsonArray("sounds"));
                        dst.add("sounds", arr);
                    }
                }
            } catch (Exception ex) {
                RTMCore.LOGGER.warn("Broken sounds.json in {}: {}", e.pack().getFile().getName(), ex.toString());
            }
        }
        JsonObject out = new JsonObject();
        events.forEach(out::add);
        return out.toString().getBytes(StandardCharsets.UTF_8);
    }

    private static JsonObject sanitizeEvent(JsonObject ev, String ns) {
        JsonObject out = ev.deepCopy();
        if (!out.has("sounds") || !out.get("sounds").isJsonArray()) return out;
        JsonArray arr = new JsonArray();
        for (JsonElement s : out.getAsJsonArray("sounds")) {
            if (s.isJsonPrimitive()) {
                arr.add(sanitizeSoundName(s.getAsString(), ns));
            } else if (s.isJsonObject()) {
                JsonObject o = s.getAsJsonObject().deepCopy();
                if (o.has("name")) {
                    boolean isEvent = o.has("type") && "event".equals(o.get("type").getAsString());
                    String n = o.get("name").getAsString();
                    o.addProperty("name", isEvent ? sanitizeEventRef(n) : sanitizeSoundName(n, ns));
                }
                arr.add(o);
            }
        }
        out.add("sounds", arr);
        return out;
    }

    /** "domain:path" or "path"; 1.12 implied the file's own domain when none was given */
    static String sanitizeSoundName(String name, String ns) {
        int colon = name.indexOf(':');
        if (colon < 0) return ns + ":" + PackPaths.sanitize(name);
        return PackPaths.sanitizeNamespace(name.substring(0, colon)) + ":" + PackPaths.sanitize(name.substring(colon + 1));
    }

    static String sanitizeEventRef(String name) {
        int colon = name.indexOf(':');
        if (colon < 0) return PackPaths.sanitize(name);
        return PackPaths.sanitizeNamespace(name.substring(0, colon)) + ":" + PackPaths.sanitize(name.substring(colon + 1));
    }

    @Override
    public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
        // only sound files are listed (see class doc): the 1.20 SoundManager builds its sound file cache by listing
        // "sounds" (*.ogg) and drops sounds.json events whose file is not in that listing
        if (type != PackType.CLIENT_RESOURCES || !(path.equals("sounds") || path.startsWith("sounds/"))) return;
        Map<String, Entry> m = this.index.get(namespace);
        if (m == null) return;
        String prefix = path.endsWith("/") ? path : path + "/";
        for (Map.Entry<String, Entry> en : m.entrySet()) {
            String p = en.getKey();
            if (p.startsWith(prefix) && p.endsWith(".ogg")) {
                ResourceLocation rl = ResourceLocation.tryBuild(namespace, p);
                IoSupplier<InputStream> in = rl == null ? null : this.getResource(type, rl);
                if (in != null) output.accept(rl, in);
            }
        }
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        return type == PackType.CLIENT_RESOURCES ? Collections.unmodifiableSet(this.index.keySet()) : Set.of();
    }

    @SuppressWarnings("unchecked")
    @Override
    public <T> T getMetadataSection(MetadataSectionSerializer<T> serializer) {
        if (serializer == PackMetadataSection.TYPE) {
            return (T) new PackMetadataSection(Component.literal("RTM add-on packs"), SharedConstants.getCurrentVersion().getPackVersion(PackType.CLIENT_RESOURCES));
        }
        return null;
    }

    @Override
    public String packId() {
        return ID;
    }

    @Override
    public boolean isBuiltin() {
        return true;
    }

    @Override
    public void close() {
        // zip handles belong to FIXFileLoader
    }
}
