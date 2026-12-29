package tw.com.c_trec.rtmr.compat.world.convert;

import jp.ngt.rtm.RTMCore;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A world saved by 1.7.10 (KaizPatchX / RTM) or 1.12.2 (RTM / AppleExtended) Forge.
 * <p>
 * Forge stored a per-world numeric id table in level.dat ({@code FML.ItemData} in 1.7.10, {@code FML.Registries} in
 * 1.12). Vanilla 1.20 upgrades old chunks lazily (when they are loaded) and reads numeric ids with the vanilla table,
 * and it rewrites level.dat without the FML section on the first save. So the first time such a world is opened the
 * table is copied to {@value #FILE_NAME} in the world folder; that file is also the record that the RTM conversion
 * applies to this world (source version, mod list, when it started, per-type counters). It is never deleted:
 * chunks that were not loaded yet still need it.
 */
public final class LegacyWorld {
    public static final String FILE_NAME = "rtm_legacy_world.dat";
    /** 1.13 (the flattening): chunks below this data version carry numeric block ids */
    public static final int FLATTENING_DATA_VERSION = 1451;

    public enum Source {
        V1710("1.7.10"), V1122("1.12.2");
        public final String name;

        Source(String name) {
            this.name = name;
        }

        static Source byName(String s) {
            for (Source v : values()) if (v.name.equals(s)) return v;
            return null;
        }
    }

    private static final Map<Path, LegacyWorld> CACHE = new ConcurrentHashMap<>();
    private static final LegacyWorld NONE = new LegacyWorld(null, null, new String[0], new String[0], new CompoundTag());

    public final Path root;
    public final Source source;
    /** numeric id -> registry name as the world had it (e.g. "RTM:LRBase", "rtm:large_rail_base", "minecraft:stone") */
    private final String[] blockNames;
    private final String[] itemNames;
    private final CompoundTag record;
    private final boolean originalItems;
    private boolean started;
    /** a chunk or player was converted since this record was loaded */
    private volatile boolean converting;
    final ConversionStats stats = new ConversionStats();

    private LegacyWorld(Path root, Source source, String[] blocks, String[] items, CompoundTag record) {
        this.root = root;
        this.source = source;
        this.blockNames = blocks;
        this.itemNames = items;
        this.record = record;
        this.originalItems = LegacyOriginalRtm.originalItems(record.getString("RtmVersion"));
        this.started = record.contains("ConversionStarted");
        if (record.contains("Stats", Tag.TAG_COMPOUND)) this.stats.read(record.getCompound("Stats"));
    }

    public boolean isLegacy() {
        return this.source != null;
    }

    public boolean is1710() {
        return this.source == Source.V1710;
    }

    public String blockName(int id) {
        return id >= 0 && id < this.blockNames.length ? this.blockNames[id] : null;
    }

    /** every id with a name is below this number */
    int blockIds() {
        return this.blockNames.length;
    }

    static final int VANILLA = 0, RTM = 1, OTHER = 2;
    private byte[] kinds;

    /**
     * VANILLA (left to vanilla's upgrade), RTM, OTHER (another mod: mapped by {@link LegacyModContent}, else placeholder /
     * removed; also vanilla blocks this world gives another number than vanilla does, see {@link LegacyVanillaIds})
     */
    int blockKind(int id) {
        byte[] k = this.kinds;
        if (k == null) {
            k = new byte[this.blockNames.length];
            for (int i = 0; i < k.length; i++) {
                String n = this.blockName(i);
                // no name: an id Forge no longer maps (mod removed; 1.7.10 level.dat BlockedItemIds) -> air in the old
                // game. Vanilla blocks are always in the table, so this is not vanilla even below 256 (vanilla's fixer
                // would read e.g. 165 as slime_block, 182/183 as red sandstone slab / spruce fence gate)
                if (n == null) k[i] = OTHER;
                else if (n.startsWith("minecraft:")) k[i] = (byte) (vanillaReads(i, n) ? VANILLA : OTHER);
                else k[i] = (byte) (LegacyIds.isRtmName(n) ? RTM : OTHER);
            }
            this.kinds = k;
        }
        return id >= 0 && id < k.length ? k[id] : OTHER;
    }

    /** whether vanilla's upgrade can have the number of this minecraft: block: its own one, or an unknown name in vanilla's range */
    private static boolean vanillaReads(int id, String name) {
        int own = LegacyVanillaIds.block(name);
        return own == id || own == 0 && id < 256;
    }

    private LegacyModContent.Target[][] mapped;

    /**
     * Target of an OTHER block: vanilla's own number for a vanilla block (same metadata), {@link LegacyModContent}
     * (UpToDate) for another mod's; null when it is not mapped (a placeholder)
     */
    LegacyModContent.Target mappedTarget(int id, int meta) {
        LegacyModContent.Target[][] m = this.mapped;
        if (m == null) {
            synchronized (this) {
                if (this.mapped == null) {
                    LegacyModContent.Target[][] t = new LegacyModContent.Target[this.blockNames.length][];
                    for (int i = 0; i < t.length; i++) {
                        String n = this.blockName(i);
                        if (this.blockKind(i) != OTHER) continue;
                        int own = LegacyVanillaIds.block(n);
                        if (own != 0) {
                            t[i] = new LegacyModContent.Target[16];
                            Arrays.fill(t[i], LegacyModContent.vanillaBlock(own));
                            continue;
                        }
                        if (!LegacyModContent.hasBlock(n)) continue;
                        t[i] = new LegacyModContent.Target[16];
                        for (int j = 0; j < 16; j++) t[i][j] = LegacyModContent.blockTarget(n, j);
                    }
                    this.mapped = t;
                }
                m = this.mapped;
            }
        }
        return id >= 0 && id < m.length && m[id] != null ? m[id][meta & 15] : null;
    }

    private volatile LegacyNumericIds numeric;

    /** this world's own target of a block id its id table does not name (LegacyNumericIds), null = placeholder */
    LegacyModContent.Target numericTarget(int id, int meta, net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        LegacyNumericIds n = this.numeric;
        if (n == null) this.numeric = n = LegacyNumericIds.load(this.root);
        return n.target(id, meta, dimension);
    }

    public String itemName(int id) {
        return id >= 0 && id < this.itemNames.length ? this.itemNames[id] : null;
    }

    /** whether the RTM version that saved this 1.7.10 world numbers its installed objects as the original RTM does */
    boolean hasOriginalItems() {
        return this.originalItems;
    }

    public boolean conversionStarted() {
        return this.started;
    }

    public String describe() {
        return "Minecraft " + this.source.name + " Forge world (" + this.record.getString("RtmVersion") + ")";
    }

    // ------------------------------------------------------------------ lookup

    /** the legacy world for a world root folder; NONE (not legacy) when it has neither our record nor an FML id table */
    /** the world whose level.dat is being read (LevelStorageSourceMixin -> PrimaryLevelDataMixin) */
    public static final ThreadLocal<LegacyWorld> READING_LEVEL_DAT = new ThreadLocal<>();

    public static LegacyWorld forRoot(Path root) {
        if (root == null) return NONE;
        Path key = root.toAbsolutePath().normalize();
        return CACHE.computeIfAbsent(key, LegacyWorld::load);
    }

    /** the world root of a dimension / region folder (region -> DIM-1 -> root, dimensions/ns/name -> root) */
    public static LegacyWorld forStoragePath(Path path) {
        Path p = path.toAbsolutePath().normalize();
        if (p.getFileName() != null && p.getFileName().toString().equals("region")) p = p.getParent();
        // dimension folders: <root>/DIM-1, <root>/DIM1 (old Forge DIM folders may hold a stale level.dat of their own),
        // <root>/dimensions/<namespace>/<name>
        if (p != null && p.getFileName() != null && p.getFileName().toString().matches("DIM-?\\d+")) p = p.getParent();
        Path dims = p != null && p.getParent() != null ? p.getParent().getParent() : null;
        if (dims != null && dims.getFileName() != null && dims.getFileName().toString().equals("dimensions")) p = dims.getParent();
        for (int i = 0; i < 2 && p != null; i++, p = p.getParent()) {
            if (Files.isRegularFile(p.resolve("level.dat")) || Files.isRegularFile(p.resolve(FILE_NAME))) {
                return forRoot(p);
            }
        }
        return NONE;
    }

    /** drop cached state (world closed) so a re-opened world re-reads its record */
    public static void forget(Path root) {
        if (root != null) CACHE.remove(root.toAbsolutePath().normalize());
    }

    private static LegacyWorld load(Path root) {
        Path file = root.resolve(FILE_NAME);
        try {
            if (Files.isRegularFile(file)) {
                CompoundTag rec = NbtIo.readCompressed(file.toFile());
                Source src = Source.byName(rec.getString("Source"));
                if (src == null) return NONE;
                return new LegacyWorld(root, src, readIds(rec.getCompound("Blocks")), readIds(rec.getCompound("Items")), rec);
            }
            Path levelDat = root.resolve("level.dat");
            if (!Files.isRegularFile(levelDat)) return NONE;
            CompoundTag level = NbtIo.readCompressed(levelDat.toFile());
            LegacyWorld w = fromLevelDat(root, level);
            if (w != NONE) {
                w.save();
                RTMCore.LOGGER.warn("[RTM world conversion] {} is a {}; its Forge id table was saved to {}", root.getFileName(), w.describe(), FILE_NAME);
            }
            return w;
        } catch (IOException | RuntimeException e) {
            RTMCore.LOGGER.error("[RTM world conversion] cannot read the legacy id table of {}", root, e);
            return NONE;
        }
    }

    private static LegacyWorld fromLevelDat(Path root, CompoundTag level) {
        CompoundTag data = level.getCompound("Data");
        int dataVersion = data.contains("DataVersion", Tag.TAG_ANY_NUMERIC) ? data.getInt("DataVersion") : -1;
        if (dataVersion >= FLATTENING_DATA_VERSION) return NONE; // already 1.13+
        if (!level.contains("FML", Tag.TAG_COMPOUND)) return NONE;  // not a Forge world: vanilla ids only
        CompoundTag fml = level.getCompound("FML");
        String[] blocks = new String[4096];
        String[] items = new String[32768];
        Source src;
        if (fml.contains("ItemData", Tag.TAG_LIST)) {
            src = Source.V1710;
            ListTag list = fml.getList("ItemData", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag e = list.getCompound(i);
                String k = e.getString("K");
                int v = e.getInt("V");
                if (k.isEmpty()) continue;
                if (k.charAt(0) == '\u0001' && v >= 0 && v < blocks.length) blocks[v] = k.substring(1);
                else if (k.charAt(0) == '\u0002' && v >= 0 && v < items.length) items[v] = k.substring(1);
            }
        } else if (fml.contains("Registries", Tag.TAG_COMPOUND)) {
            src = Source.V1122;
            CompoundTag regs = fml.getCompound("Registries");
            blocks = readRegistry(regs.getCompound("minecraft:blocks"), blocks);
            items = readRegistry(regs.getCompound("minecraft:items"), items);
        } else {
            return NONE;
        }
        CompoundTag rec = new CompoundTag();
        rec.putString("Source", src.name);
        rec.putInt("LevelDataVersion", dataVersion);
        rec.putString("RtmVersion", rtmVersion(fml));
        rec.putLong("Created", System.currentTimeMillis());
        rec.putString("CreatedBy", RTMCore.VERSION);
        rec.put("Blocks", writeIds(blocks));
        rec.put("Items", writeIds(items));
        return new LegacyWorld(root, src, blocks, items, rec);
    }

    private static String rtmVersion(CompoundTag fml) {
        ListTag mods = fml.getList("ModList", Tag.TAG_COMPOUND);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < mods.size(); i++) {
            CompoundTag m = mods.getCompound(i);
            String id = m.getString("ModId");
            if (id.equalsIgnoreCase("RTM") || id.equalsIgnoreCase("fix-rtm") || id.equalsIgnoreCase("appleextended") || id.equalsIgnoreCase("kaizpatchx")) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(id).append(' ').append(m.getString("ModVersion"));
            }
        }
        return sb.length() == 0 ? "no RTM" : sb.toString();
    }

    /** the names of a registry by number, in {@code out} or, with JustEnoughIDs' numbers above vanilla's limit, in a longer copy */
    private static String[] readRegistry(CompoundTag reg, String[] out) {
        ListTag ids = reg.getList("ids", Tag.TAG_COMPOUND);
        for (int i = 0; i < ids.size(); i++) {
            CompoundTag e = ids.getCompound(i);
            int v = e.getInt("V");
            if (v < 0) continue;
            if (v >= out.length) out = Arrays.copyOf(out, Math.max(v + 1, out.length * 2));
            out[v] = e.getString("K");
        }
        return out;
    }

    private static CompoundTag writeIds(String[] names) {
        CompoundTag t = new CompoundTag();
        for (int i = 0; i < names.length; i++) if (names[i] != null) t.putString(Integer.toString(i), names[i]);
        return t;
    }

    private static String[] readIds(CompoundTag t) {
        int max = 0;
        for (String k : t.getAllKeys()) max = Math.max(max, Integer.parseInt(k) + 1);
        String[] out = new String[Math.max(max, 4096)];
        for (String k : t.getAllKeys()) out[Integer.parseInt(k)] = t.getString(k);
        return out;
    }

    // ------------------------------------------------------------------ record

    /** first converted chunk / player: logged once and recorded in the file; each run logs what it makes of the id table */
    void markStarted() {
        if (this.converting) return;
        synchronized (this) {
            if (this.converting) return;
            this.converting = true;
            this.logVanillaIds();
            if (this.started) return;
            this.started = true;
            this.record.putLong("ConversionStarted", System.currentTimeMillis());
            this.record.putString("ConvertedBy", RTMCore.VERSION);
            RTMCore.LOGGER.warn("[RTM world conversion] converting {} ({}) to 1.20.1: chunks are converted when they are first loaded",
                    this.root.getFileName(), this.describe());
            this.save();
        }
    }

    private void logVanillaIds() {
        int vanilla = 0, moved = 0;
        List<String> unknown = new ArrayList<>();
        for (int i = 1; i < this.blockNames.length; i++) {
            String n = this.blockNames[i];
            if (n == null || !n.startsWith("minecraft:")) continue;
            vanilla++;
            int own = LegacyVanillaIds.block(n);
            if (own == 0) unknown.add(n + " (" + i + ")");
            else if (own != i) moved++;
        }
        RTMCore.LOGGER.info("[RTM world conversion] {}: {} of {} vanilla blocks have another id than in vanilla and are converted by name; unknown minecraft: names: {}",
                this.root.getFileName(), moved, vanilla, unknown.isEmpty() ? "none" : String.join(", ", unknown));
    }

    /** write the record (id tables, start time, counters) */
    public synchronized void save() {
        if (this.root == null) return;
        this.record.put("Stats", this.stats.write());
        try {
            Path tmp = this.root.resolve(FILE_NAME + ".tmp");
            NbtIo.writeCompressed(this.record, tmp.toFile());
            Files.move(tmp, this.root.resolve(FILE_NAME), java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            RTMCore.LOGGER.error("[RTM world conversion] cannot write {}", this.root.resolve(FILE_NAME), e);
        }
    }

    /** save every world whose counters changed (server save / stop) */
    public static void saveAll() {
        for (LegacyWorld w : CACHE.values()) {
            if (w.isLegacy() && w.stats.takeDirty()) w.save();
        }
    }

    public ConversionStats stats() {
        return this.stats;
    }
}
