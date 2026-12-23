package tw.com.c_trec.rtmr.compat.pack;

import com.anatawa12.fixRtm.io.FIXFileLoader;
import com.anatawa12.fixRtm.io.FIXModelPack;
import com.anatawa12.fixRtm.rtm.modelpack.modelset.dummies.GeneratedResourcePack;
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
import tw.com.c_trec.rtmr.item.flag.client.SignalFlagSignals;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Exposes the assets of every RTM add-on pack (zips / folders in mods, found by {@link FIXFileLoader}) to the
 * 1.20.4 resource manager as one client resource pack, under {@link PackPaths#sanitize sanitized} paths.
 * <ul>
 *   <li>Lookups map the sanitized path back to the raw zip entry (first pack wins, like 1.12 resource order).</li>
 *   <li>Textures RTM content names are looked up with their case kept ({@link PackPaths#toMinecraftTexture}): a
 *       file named exactly so wins over one whose name differs only in case, whatever the pack order (1.7.10 names
 *       were case-sensitive); without one, a file of any case is served (the lower-cased index). Names
 *       Minecraft asks for itself carry no case and are served from the lower-cased index.</li>
 *   <li>{@code sounds.json} of all packs in a namespace is merged and its event/sound names sanitized.</li>
 *   <li>Only sound files (sounds/**.ogg) and signal flag actions ({@link SignalFlagSignals#FOLDER}/**.json) are listed
 *       via {@link #listResources}: 1.12-format block/item models, fonts, shaders and lang files must not be picked up by
 *       Minecraft's loaders that scan directories. They stay reachable by exact lookup. SoundManager (its sound file
 *       cache) and SignalFlagSignals need the listing.</li>
 * </ul>
 * one instance stays in the resource manager; a pack reload
 * replaces what it serves ({@link #rebuild}) and {@link #changesSince} tells what that changed, so that a reload that
 * only changed model textures does not need Minecraft's resource reload.
 */
public final class RTMPackResources implements PackResources {
    public static final String ID = "rtm_addon_packs";

    /** a served file: its pack, raw entry name and content stamp (FIXModelPack#entryStamp, -1 = unknown) */
    private record Entry(FIXModelPack pack, String rawName, long stamp) {
    }

    /** what the bridge serves; a pack reload replaces it as a whole */
    public static final class Snapshot {
        /** namespace -> sanitized path -> entry */
        private final Map<String, Map<String, Entry>> index = new HashMap<>();
        /**
         * namespace -> case-kept path ({@link PackPaths#sanitizeCase}) -> the first entry named exactly so, for the
         * entries whose name has upper case, and for a lower-case one whose lower-cased slot in {@link #index} went
         * to an earlier file named in other case
         */
        private final Map<String, Map<String, Entry>> exact = new HashMap<>();
        /** namespace -> every sounds.json of that namespace, pack order */
        private final Map<String, List<Entry>> soundJsons = new HashMap<>();
        private final Map<String, byte[]> mergedSounds = new ConcurrentHashMap<>();
        /** every sound file and sounds.json of every pack, also the ones another pack hides, pack order */
        private final List<String> soundFiles = new ArrayList<>();
        /** every deco*.png of every pack (DecorationStore stitches them into the block atlas at resource reload) */
        private final List<String> decoFiles = new ArrayList<>();
    }

    private volatile Snapshot snap;
    /** namespaces of the last built bridge (read by LegacyAttenuation on the sound thread) */
    private static volatile Set<String> addonNamespaces = Set.of();

    public RTMPackResources() {
        this.snap = build();
    }

    private static Snapshot build() {
        Snapshot s = new Snapshot();
        int files = 0;
        // in RESOURCEPACKS mode a .jar in resourcepacks/rtm is a pack, not a Fabric mod, and the
        // packs come in priority order (first found wins = the top pack)
        boolean modsMode = FIXFileLoader.getLoadedMode() == PackLoadMode.MODS;
        for (FIXModelPack pack : FIXFileLoader.INSTANCE.getAllModelPacks()) {
            // mod jars already serve their assets through Fabric; only add-on zips/folders need the bridge
            if (modsMode && !(pack instanceof tw.com.c_trec.rtmr.fixrtm.io.BuiltinModelPack)
                    && !tw.com.c_trec.rtmr.serverpack.ServerPacks.isVirtual(pack) // RTMR server pack: never a mod jar
                    && pack.getFile().getName().toLowerCase(java.util.Locale.ROOT).endsWith(".jar")) continue;
            for (String raw : pack.getEntryNames()) {
                if (!raw.startsWith("assets/")) continue;
                int slash = raw.indexOf('/', 7);
                if (slash < 0 || slash == raw.length() - 1) continue;
                String fileName = raw.substring(raw.lastIndexOf('/') + 1);
                if (fileName.startsWith("deco") && fileName.endsWith(".png")) {
                    s.decoFiles.add(pack.getFile().getPath() + "!" + raw + "@" + pack.entryStamp(raw));
                }
                String ns = PackPaths.sanitizeNamespace(raw.substring(7, slash));
                String rawPath = raw.substring(slash + 1);
                String path = PackPaths.sanitize(rawPath);
                if (isBlocked(path)) continue;
                Entry e = new Entry(pack, raw, pack.entryStamp(raw));
                if (isSound(path) && !raw.endsWith("/")) s.soundFiles.add(pack.getFile().getPath() + "!" + raw + "@" + e.stamp());
                if (path.equals("sounds.json")) {
                    s.soundJsons.computeIfAbsent(ns, k -> new ArrayList<>()).add(e);
                    continue;
                }
                Entry first = s.index.computeIfAbsent(ns, k -> new HashMap<>()).putIfAbsent(path, e);
                if (first == null) files++;
                String casePath = PackPaths.sanitizeCase(rawPath);
                if (!casePath.equals(path) || first != null && !first.rawName().endsWith("/" + rawPath)) {
                    s.exact.computeIfAbsent(ns, k -> new HashMap<>()).putIfAbsent(casePath, e);
                }
            }
        }
        for (String ns : s.soundJsons.keySet()) {
            s.index.computeIfAbsent(ns, k -> new HashMap<>());
        }
        RTMCore.LOGGER.info("RTM add-on resources: {} files in {} namespaces, sounds.json in {}", files, s.index.size(), s.soundJsons.keySet());
        addonNamespaces = Set.copyOf(s.index.keySet());
        return s;
    }

    /**
     * serves the current pack list (after FIXFileLoader#rescan) from now on, also to the resource
     * manager that holds this pack
     *
     * @return what was served before
     */
    public synchronized Snapshot rebuild() {
        Snapshot old = this.snap;
        this.snap = build();
        return old;
    }

    /** "namespace:path" of every file served, to release textures of packs a reload removed */
    public Set<String> servedKeys() {
        return servedKeys(this.snap);
    }

    public static Set<String> servedKeys(Snapshot s) {
        Set<String> keys = new HashSet<>();
        for (String ns : s.index.keySet()) {
            for (String path : served(s, ns).keySet()) {
                keys.add(ns + ":" + path);
            }
        }
        return keys;
    }

    /** every path of a namespace with the entry {@link #lookup} serves for it */
    private static Map<String, Entry> served(Snapshot s, String ns) {
        Map<String, Entry> m = new HashMap<>(s.index.getOrDefault(ns, Map.of()));
        for (Map.Entry<String, Entry> e : s.exact.getOrDefault(ns, Map.of()).entrySet()) {
            if (withCase(ns, e.getKey())) m.put(e.getKey(), e.getValue());
        }
        return m;
    }

    /** a path that names a file with its case: it has upper case, or RTM content named it so */
    private static boolean withCase(String ns, String path) {
        return !PackPaths.fold(path).equals(path) || PackPaths.isCaseNamed(ns, path);
    }

    /** the file served for a (sanitized) path: the one named exactly so (a name with its case), else one of any case */
    private static Entry lookup(Snapshot s, String ns, String path) {
        Map<String, Entry> ex = s.exact.get(ns);
        Entry e = ex == null ? null : ex.get(path);
        if (e != null && withCase(ns, path)) return e;
        Map<String, Entry> m = s.index.get(ns);
        return m == null ? null : m.get(PackPaths.fold(path));
    }

    /** true when this bridge serves the (sanitized) location */
    public boolean serves(ResourceLocation location) {
        return lookup(this.snap, location.getNamespace(), location.getPath()) != null;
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

    private static boolean isSound(String path) {
        return path.equals("sounds.json") || path.startsWith("sounds/");
    }

    private static boolean isSignalFlagAction(String path) {
        return path.startsWith(SignalFlagSignals.FOLDER + "/") && path.endsWith(".json");
    }

    private static boolean isTexture(String path) {
        return path.endsWith(".png") || path.endsWith(".png.mcmeta");
    }

    // ------------------------------------------------------------------ resource reload skip

    /**
     * "namespace:path" of every lookup Minecraft made through this pack outside its texture loading (found or not):
     * what its resource reload reads besides the registered textures (sounds.json, lang files, atlas sprites, fonts,
     * colormaps, ...). A pack reload that changes one of these files needs the resource reload. Not recorded: textures
     * looked up on the render thread (TextureManager loading a bound texture, also when a resource reload resets it)
     * and RTM's own texture reads ({@link #rtmRead}).
     */
    private static final Set<String> MINECRAFT_READS = ConcurrentHashMap.newKeySet();
    private static final ThreadLocal<int[]> RTM_READ = ThreadLocal.withInitial(() -> new int[1]);

    /** lookups of RTM's own texture loading ({@link PackTextures}) are not Minecraft's (see MINECRAFT_READS) */
    public static void rtmRead(boolean begin) {
        RTM_READ.get()[0] += begin ? 1 : -1;
    }

    private static void noteRead(String ns, String path) {
        if (RTM_READ.get()[0] > 0) return;
        if (isTexture(path) && com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread()) return;
        MINECRAFT_READS.add(ns + ":" + path);
    }

    /** what a pack reload changed in the served files, and whether Minecraft's resource reload is needed for it */
    public record Change(String fullReason, Set<ResourceLocation> textures, Set<ResourceLocation> removedTextures,
                         int changedFiles, int otherFiles) {
        public boolean needsResourceReload() {
            return this.fullReason != null;
        }
    }

    /**
     * The files served now that differ from {@code old} (added, gone, served by another pack file, or other content).
     * The resource reload is needed when a namespace was added or removed, a sound file or sounds.json of any pack
     * changed (also hidden ones: RTMSound lists them at reload), a deco*.png of any pack changed (block atlas), a signal
     * flag action changed (also a new one, which no reload has looked up yet), or a
     * changed file is one Minecraft's reload looks up ({@link #MINECRAFT_READS}), a GUI texture (RTM's 1.12 GUI
     * sheets are made from them at reload) or a PBR map (*_n.png / *_s.png, kept by a shader pack). Otherwise the
     * changed textures are listed (a .png.mcmeta counts
     * for its .png) and the other changed files are ones only RTM reads (models, scripts, json: the pack reload itself
     * reads them again).
     */
    public Change changesSince(Snapshot old) {
        Snapshot now = this.snap;
        Set<ResourceLocation> textures = new HashSet<>();
        Set<ResourceLocation> removed = new HashSet<>();
        String reason = null;
        if (!old.index.keySet().equals(now.index.keySet())) {
            Set<String> added = new TreeSet<>(now.index.keySet());
            added.removeAll(old.index.keySet());
            Set<String> gone = new TreeSet<>(old.index.keySet());
            gone.removeAll(now.index.keySet());
            reason = "namespaces changed (added " + added + ", removed " + gone + ")";
        } else if (!new HashSet<>(old.soundFiles).equals(new HashSet<>(now.soundFiles))) {
            reason = "sound files changed (" + firstDiff(old.soundFiles, now.soundFiles) + ")";
        } else if (!old.decoFiles.equals(now.decoFiles)) {
            reason = "decoration block textures changed (" + firstDiff(old.decoFiles, now.decoFiles) + ")";
        }
        int changed = 0, other = 0;
        Set<String> namespaces = new TreeSet<>(old.index.keySet());
        namespaces.addAll(now.index.keySet());
        for (String ns : namespaces) {
            Map<String, Entry> a = served(old, ns);
            Map<String, Entry> b = served(now, ns);
            Set<String> paths = new HashSet<>(a.keySet());
            paths.addAll(b.keySet());
            for (String path : paths) {
                // directory entries of a zip carry no content (a rewritten zip may add or drop them)
                if (path.endsWith("/") && !MINECRAFT_READS.contains(ns + ":" + path)) continue;
                Entry ea = a.get(path), eb = b.get(path);
                if (sameContent(ea, eb)) continue;
                ++changed;
                String key = ns + ":" + path;
                if (reason != null) continue;
                if (isSound(path)) {
                    reason = "sound file changed: " + key;
                } else if (isSignalFlagAction(path)) {
                    reason = "signal flag action changed: " + key;
                } else if (MINECRAFT_READS.contains(key)) {
                    reason = "file Minecraft's resource reload reads changed: " + key;
                } else if (isTexture(path)) {
                    if (path.startsWith("textures/gui/")) {
                        reason = "GUI texture changed: " + key;
                        continue;
                    }
                    String png = path.endsWith(".mcmeta") ? path.substring(0, path.length() - ".mcmeta".length()) : path;
                    if (png.endsWith("_n.png") || png.endsWith("_s.png")) {
                        // PBR maps: a shader pack (Iris / Oculus) keeps its own copies until a resource reload
                        reason = "PBR map changed: " + key;
                        continue;
                    }
                    ResourceLocation rl = ResourceLocation.tryBuild(ns, png);
                    if (rl == null) {
                        reason = "texture name not valid: " + key;
                    } else if (eb == null && path.equals(png)) {
                        removed.add(rl);
                    } else {
                        textures.add(rl);
                    }
                } else {
                    ++other;
                }
            }
        }
        return new Change(reason, textures, removed, changed, other);
    }

    /** one element only in the old set and one only in the new set, for the log */
    private static String firstDiff(java.util.Collection<String> old, java.util.Collection<String> now) {
        String gone = old.stream().filter(s -> !now.contains(s)).findFirst().orElse("-");
        String added = now.stream().filter(s -> !old.contains(s)).findFirst().orElse("-");
        return "before " + gone + ", now " + added;
    }

    private static boolean sameContent(Entry a, Entry b) {
        if (a == null || b == null) return a == b;
        if (!a.rawName().equals(b.rawName())) return false;
        if (a.stamp() == -1L || b.stamp() == -1L) return a.pack() == b.pack();
        return a.stamp() == b.stamp() && a.pack().getFile().equals(b.pack().getFile());
    }

    // ------------------------------------------------------------------ PackResources

    @Override
    public IoSupplier<InputStream> getRootResource(String... elements) {
        return null;
    }

    @Override
    public IoSupplier<InputStream> getResource(PackType type, ResourceLocation location) {
        if (type != PackType.CLIENT_RESOURCES) return null;
        String ns = location.getNamespace();
        noteRead(ns, location.getPath());
        Snapshot s = this.snap;
        if (location.getPath().equals("sounds.json")) {
            if (!s.soundJsons.containsKey(ns)) return null;
            byte[] data = s.mergedSounds.computeIfAbsent(ns, n -> mergeSounds(s, n));
            return () -> new ByteArrayInputStream(data);
        }
        // fixRTM's generated files (1.12: a virtual default resource pack), made from files of these packs
        byte[] generated = GeneratedResourcePack.getGeneratedFile(ns, location.getPath(), rl -> {
            Entry src = lookup(s, rl.getNamespace(), rl.getPath());
            return src == null ? null : src.pack().openEntry(src.rawName());
        });
        if (generated != null) return () -> new ByteArrayInputStream(generated);
        Entry e = lookup(s, ns, location.getPath());
        if (e == null) return null;
        return () -> {
            InputStream in = e.pack().openEntry(e.rawName());
            if (in == null) throw new IOException("vanished: " + e.rawName());
            return in;
        };
    }

    /** merge like 1.12 SoundHandler: duplicate events append their sounds; names are sanitized */
    private static byte[] mergeSounds(Snapshot s, String ns) {
        Map<String, JsonObject> events = new LinkedHashMap<>();
        for (Entry e : s.soundJsons.get(ns)) {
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
            } catch (IOException | RuntimeException ex) {
                // pack data: wrong JSON types throw ClassCastException / IllegalStateException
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
        // only these are listed (see class doc): SoundManager builds its sound file cache by listing
        // "sounds" (*.ogg) and drops sounds.json events whose file is not in that listing
        String extension = inFolder(path, "sounds") ? ".ogg" : inFolder(path, SignalFlagSignals.FOLDER) ? ".json" : null;
        if (type != PackType.CLIENT_RESOURCES || extension == null) return;
        Map<String, Entry> m = this.snap.index.get(namespace);
        if (m == null) return;
        String prefix = path.endsWith("/") ? path : path + "/";
        for (Map.Entry<String, Entry> en : m.entrySet()) {
            String p = en.getKey();
            if (p.startsWith(prefix) && p.endsWith(extension)) {
                ResourceLocation rl = ResourceLocation.tryBuild(namespace, p);
                IoSupplier<InputStream> in = rl == null ? null : this.getResource(type, rl);
                if (in != null) output.accept(rl, in);
            }
        }
    }

    private static boolean inFolder(String path, String folder) {
        return path.equals(folder) || path.startsWith(folder + "/");
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        return type == PackType.CLIENT_RESOURCES ? Collections.unmodifiableSet(this.snap.index.keySet()) : Set.of();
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
