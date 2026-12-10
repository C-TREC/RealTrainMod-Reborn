package tw.com.c_trec.rtmr.compat.world.convert;

import jp.ngt.rtm.RTMCore;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Original data of other mods' blocks that the world conversion replaced by placeholder blocks
 * ({@code rtm:legacy_block}, {@code rtm:legacy_air}; no block entity per block: chisel / asphalt worlds have tens of
 * millions). Kept beside the world, one file per region and dimension:
 * {@code <world>/rtm_legacy/placeholders/<namespace>/<dimension>/r.<rx>.<rz>.dat} (compressed NBT).
 * <pre>
 * { Version: 1, Chunks: { "&lt;cx&gt;,&lt;cz&gt;": {
 *     Palette: [ {Name: "asphaltmod:asphalt", Meta: 3}, ... ],      registry name as the old Forge id table had it
 *     Source: "1.7.10",
 *     Sections: [ {Y: 4, Blocks: byte[4096]} or {Y: 4, Packed: int[]} ],
 *         Blocks: palette index + 1 per section index (y << 8 | z << 4 | x), 0 = none;
 *         Packed: (palette index << 12 | section index) for sparse sections
 *     TileEntities: [ original tile entity NBT (old format, x / y / z, numeric item ids per the world's
 *                     rtm_legacy_world.dat Items table) ] } } }
 * </pre>
 * Entries are only meaningful while the block at that position is still a placeholder; breaking / replacing / restoring
 * the placeholder moves its entry to the region file's {@code Restored} list (archive: {X, Y, Z, Name, Meta, Source,
 * TileEntity?, Reason, Time}, or for placeholders restored together {CX, CZ, Name, Meta, Source, Reason, Time, Blocks:
 * int[]}; never deleted, user decision 2026-11-14). A port of the other mod restores its content with {@link #chunk} + {@link #remove}
 * (e.g. when a chunk loads: set its own block / block entity from each entry, then remove it).
 */
public final class LegacyPlaceholderStore {
    public static final String DIR = "rtm_legacy/placeholders";
    /** in-memory budget of loaded region data (bytes of block arrays); least recently used regions are written and dropped beyond it */
    private static final long MEMORY_BUDGET = 96L << 20;

    /** one placeholder: the original block, its metadata, the source game version and its tile entity (or null) */
    public record Entry(BlockPos pos, String name, int meta, String source, CompoundTag tileEntity) {
        /** the registry namespace of the original block ("asphaltmod"), or "#" for a numeric id without a name */
        public String namespace() {
            int c = this.name.indexOf(':');
            return c >= 0 ? this.name.substring(0, c) : "#";
        }
    }

    private static final Map<Path, Region> REGIONS = new LinkedHashMap<>(16, 0.75F, true);

    private LegacyPlaceholderStore() {
    }

    // ================================================================== public API

    /** the placeholder at {@code pos}, if the block there is (still) a placeholder and the store knows it */
    public static Optional<Entry> get(ServerLevel level, BlockPos pos) {
        if (!LegacyPlaceholders.isPlaceholder(level.getBlockState(pos))) return Optional.empty();
        return Optional.ofNullable(read(root(level), level.dimension(), pos));
    }

    /** every placeholder of a chunk (entries whose block is no longer a placeholder are skipped when the chunk is loaded) */
    public static List<Entry> chunk(ServerLevel level, ChunkPos pos) {
        List<Entry> out = new ArrayList<>();
        CompoundTag c = withRegion(root(level), level.dimension(), pos.x, pos.z, r -> {
            CompoundTag t = r.chunk(pos.x, pos.z);
            return t == null ? null : t.copy();
        });
        if (c == null) return out;
        boolean loaded = level.hasChunk(pos.x, pos.z);
        for (Entry e : decode(c, pos.x, pos.z)) {
            if (!loaded || LegacyPlaceholders.isPlaceholder(level.getBlockState(e.pos()))) out.add(e);
        }
        return out;
    }

    /** every entry the store has for a chunk, whether or not its block is still a placeholder (dev checks) */
    static List<Entry> chunkRaw(ServerLevel level, ChunkPos pos) {
        CompoundTag c = withRegion(root(level), level.dimension(), pos.x, pos.z, r -> {
            CompoundTag t = r.chunk(pos.x, pos.z);
            return t == null ? null : t.copy();
        });
        return c == null ? new ArrayList<>() : decode(c, pos.x, pos.z);
    }

    /**
     * The placeholders of a chunk whose original name passes {@code names}; the chunk's palette is checked first, so a
     * chunk without such names costs no decoding (automatic restore on chunk load).
     */
    static List<Entry> chunkMatching(ServerLevel level, ChunkPos pos, java.util.function.Predicate<String> names) {
        CompoundTag c = withRegion(root(level), level.dimension(), pos.x, pos.z, r -> {
            CompoundTag t = r.chunk(pos.x, pos.z);
            if (t == null) return null;
            ListTag pal = t.getList("Palette", Tag.TAG_COMPOUND);
            for (int i = 0; i < pal.size(); i++) {
                if (names.test(pal.getCompound(i).getString("Name"))) return t.copy();
            }
            return null;
        });
        List<Entry> out = new ArrayList<>();
        if (c == null) return out;
        boolean loaded = level.hasChunk(pos.x, pos.z);
        for (Entry e : decode(c, pos.x, pos.z)) {
            if (names.test(e.name()) && (!loaded || LegacyPlaceholders.isPlaceholder(level.getBlockState(e.pos())))) out.add(e);
        }
        return out;
    }

    /**
     * Forget the placeholder at {@code pos} (restored, or the block was replaced). Its original data is not deleted:
     * it moves to the region file's {@code Restored} list (user decision 2026-11-14: never drop old-world data).
     */
    public static void remove(ServerLevel level, BlockPos pos) {
        remove(root(level), level.dimension(), pos, "removed");
    }

    /** the placeholder at {@code pos} was restored ({@code reason}: by what / to what); its original data is archived */
    public static void markRestored(ServerLevel level, BlockPos pos, String reason) {
        remove(root(level), level.dimension(), pos, "restored: " + reason);
    }

    /**
     * set while a restorer replaces placeholders whose entries it archives itself afterwards ({@link #archiveRestored}):
     * the placeholders' onRemove then leaves the store alone (server thread)
     */
    private static int quiet;

    /** the placeholder block was replaced or broken: archive its data with that reason */
    static void replaced(ServerLevel level, BlockPos pos, String reason) {
        if (quiet > 0) return;
        remove(root(level), level.dimension(), pos, reason);
    }

    /** {@link #replaced} does nothing until {@link #endQuiet} (pairs, server thread) */
    static void beginQuiet() {
        quiet++;
    }

    static void endQuiet() {
        quiet--;
    }

    /** placeholders of one chunk restored the same way: old name / meta / source, archive reason, positions */
    record RestoredGroup(String name, int meta, String source, String reason, it.unimi.dsi.fastutil.ints.IntArrayList blocks) {
        /** chunk-local position: {@code y << 8 | (z & 15) << 4 | (x & 15)} (y signed) */
        static int pack(BlockPos p) {
            return p.getY() << 8 | (p.getZ() & 15) << 4 | (p.getX() & 15);
        }
    }

    /**
     * Archives restored placeholders of one chunk (entries without a tile entity) in one go: their live entries are
     * cleared and each group becomes one archive record {CX, CZ, Name, Meta, Source, Reason, Time, Blocks: int[]}
     * ({@link RestoredGroup#pack}), the same data as one {X, Y, Z, ...} record per block ({@link #expand}). Positions
     * that are no longer live entries are left out.
     */
    static void archiveRestored(ServerLevel level, ChunkPos cp, List<RestoredGroup> groups) {
        if (groups.isEmpty()) return;
        withRegion(root(level), level.dimension(), cp.x, cp.z, r -> {
            CompoundTag c = r.chunk(cp.x, cp.z);
            if (c == null) return null;
            // section y -> section indices to clear
            Map<Integer, java.util.BitSet> clear = new java.util.HashMap<>();
            for (RestoredGroup g : groups) {
                for (int i = 0; i < g.blocks().size(); i++) {
                    int v = g.blocks().getInt(i);
                    int y = v >> 8;
                    clear.computeIfAbsent(y >> 4, k -> new java.util.BitSet(4096)).set((y & 15) << 8 | (v & 255));
                }
            }
            Map<Integer, java.util.BitSet> wasLive = new java.util.HashMap<>();
            ListTag secs = c.getList("Sections", Tag.TAG_COMPOUND);
            for (int i = 0; i < secs.size(); i++) {
                CompoundTag s = secs.getCompound(i);
                java.util.BitSet bits = clear.get(s.getInt("Y"));
                if (bits == null) continue;
                java.util.BitSet was = new java.util.BitSet(4096);
                if (s.get("Blocks") instanceof ByteArrayTag b) {
                    byte[] a = b.getAsByteArray();
                    for (int j = bits.nextSetBit(0); j >= 0; j = bits.nextSetBit(j + 1)) {
                        if (a[j] != 0) was.set(j);
                        a[j] = 0;
                    }
                } else if (s.get("Blocks") instanceof IntArrayTag b) {
                    int[] a = b.getAsIntArray();
                    for (int j = bits.nextSetBit(0); j >= 0; j = bits.nextSetBit(j + 1)) {
                        if (a[j] != 0) was.set(j);
                        a[j] = 0;
                    }
                } else {
                    int[] packed = s.getIntArray("Packed");
                    int[] kept = new int[packed.length];
                    int n = 0;
                    for (int v : packed) {
                        if (bits.get(v & 4095)) was.set(v & 4095);
                        else kept[n++] = v;
                    }
                    if (n != packed.length) s.putIntArray("Packed", java.util.Arrays.copyOf(kept, n));
                }
                wasLive.put(s.getInt("Y"), was);
            }
            long now = System.currentTimeMillis();
            for (RestoredGroup g : groups) {
                it.unimi.dsi.fastutil.ints.IntArrayList kept = new it.unimi.dsi.fastutil.ints.IntArrayList(g.blocks().size());
                for (int i = 0; i < g.blocks().size(); i++) {
                    int v = g.blocks().getInt(i);
                    int y = v >> 8;
                    java.util.BitSet was = wasLive.get(y >> 4);
                    if (was != null && was.get((y & 15) << 8 | (v & 255))) kept.add(v);
                }
                if (kept.isEmpty()) continue;
                CompoundTag a = new CompoundTag();
                a.putInt("CX", cp.x);
                a.putInt("CZ", cp.z);
                a.putString("Name", g.name());
                a.putInt("Meta", g.meta());
                a.putString("Source", g.source());
                a.putString("Reason", g.reason());
                a.putLong("Time", now);
                a.putIntArray("Blocks", kept.toIntArray());
                r.restored.add(a);
                r.bytes += 96 + 4L * kept.size();
            }
            r.dirty = true;
            return null;
        });
    }

    /**
     * an archive record as one {X, Y, Z, Name, Meta, Source, TileEntity?, Reason, Time} record per block (a grouped
     * record of {@link #archiveRestored} gives one per position; others are returned as they are)
     */
    static List<CompoundTag> expand(CompoundTag a) {
        if (!a.contains("Blocks", Tag.TAG_INT_ARRAY) || !a.contains("CX")) return List.of(a);
        int bx = a.getInt("CX") << 4, bz = a.getInt("CZ") << 4;
        int[] blocks = a.getIntArray("Blocks");
        List<CompoundTag> out = new ArrayList<>(blocks.length);
        for (int v : blocks) {
            CompoundTag t = new CompoundTag();
            t.putInt("X", bx | (v & 15));
            t.putInt("Y", v >> 8);
            t.putInt("Z", bz | (v >> 4 & 15));
            t.putString("Name", a.getString("Name"));
            t.putInt("Meta", a.getInt("Meta"));
            t.putString("Source", a.getString("Source"));
            t.putString("Reason", a.getString("Reason"));
            t.putLong("Time", a.getLong("Time"));
            out.add(t);
        }
        return out;
    }

    /** archived (restored / replaced) entries of a chunk: {X, Y, Z, Name, Meta, Source, TileEntity?, Reason, Time} (grouped records expanded) */
    static List<CompoundTag> archived(ServerLevel level, ChunkPos pos) {
        return withRegion(root(level), level.dimension(), pos.x, pos.z, r -> {
            List<CompoundTag> out = new ArrayList<>();
            for (int i = 0; i < r.restored.size(); i++) {
                CompoundTag t = r.restored.getCompound(i);
                if (t.contains("CX")) {
                    if (t.getInt("CX") == pos.x && t.getInt("CZ") == pos.z) out.addAll(expand(t.copy()));
                } else if (t.getInt("X") >> 4 == pos.x && t.getInt("Z") >> 4 == pos.z) {
                    out.add(t.copy());
                }
            }
            return out;
        });
    }

    /**
     * Sets {@code key = value} on the archived entry at {@code pos} whose {@code Reason} is {@code reason} and that has no
     * {@code key} yet (a restorer marking entries it looked at again, e.g. the C&amp;B re-restore). Nothing is removed.
     */
    static void markArchived(ServerLevel level, BlockPos pos, String reason, String key, String value) {
        withRegion(root(level), level.dimension(), pos.getX() >> 4, pos.getZ() >> 4, r -> {
            for (int i = 0; i < r.restored.size(); i++) {
                CompoundTag t = r.restored.getCompound(i);
                if (t.getInt("X") == pos.getX() && t.getInt("Y") == pos.getY() && t.getInt("Z") == pos.getZ()
                        && reason.equals(t.getString("Reason")) && !t.contains(key)) {
                    t.putString(key, value);
                    t.putLong(key + "Time", System.currentTimeMillis());
                    r.dirty = true;
                    break;
                }
            }
            return null;
        });
    }

    /**
     * an archived entry (read only): dimension, {X, Y, Z, Name, Meta, Source, TileEntity?, Reason, Time}, or a grouped
     * record of placeholders restored together ({@link #archiveRestored}, never with a tile entity; {@link #expand})
     */
    interface ArchiveVisitor {
        void visit(ResourceKey<Level> dim, CompoundTag entry);
    }

    /**
     * Every archived entry of a world (all dimensions), from memory for loaded regions and from the files otherwise
     * (without caching them). Thread safe (like {@link #visitAll}).
     */
    static void visitArchived(Path root, ArchiveVisitor v) throws IOException {
        Path base = root.resolve(DIR);
        if (!Files.isDirectory(base)) return;
        List<Path> files;
        try (java.util.stream.Stream<Path> s = Files.walk(base)) {
            files = s.filter(p -> {
                String n = p.getFileName().toString();
                return n.startsWith("r.") && n.endsWith(".dat") && Files.isRegularFile(p);
            }).sorted().toList();
        }
        for (Path f : files) {
            Path rel = base.relativize(f.getParent());
            if (rel.getNameCount() < 2) continue;
            ResourceLocation dl = ResourceLocation.tryBuild(rel.getName(0).toString(),
                    rel.subpath(1, rel.getNameCount()).toString().replace('\\', '/'));
            if (dl == null) continue;
            ResourceKey<Level> dim = ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, dl);
            Region loaded;
            synchronized (REGIONS) {
                loaded = REGIONS.get(f.toAbsolutePath().normalize());
            }
            ListTag list = null;
            if (loaded != null) {
                synchronized (loaded) {
                    if (!loaded.evicted) list = loaded.restored.copy();
                }
            }
            if (list == null) {
                try {
                    list = NbtIo.readCompressed(f.toFile()).getList("Restored", Tag.TAG_COMPOUND);
                } catch (IOException e) {
                    RTMCore.LOGGER.error("[RTM legacy] cannot read placeholder data {}", f, e);
                    continue;
                }
            }
            for (int i = 0; i < list.size(); i++) v.visit(dim, list.getCompound(i));
        }
    }

    /** a stored chunk's data (read only; {@link #decode}): dimension, chunk x / z */
    interface ChunkVisitor {
        void visit(ResourceKey<Level> dim, int cx, int cz, CompoundTag data);
    }

    /**
     * Every stored chunk of a world (all dimensions), from memory for loaded regions and from the files otherwise
     * (without caching them). Thread safe; used by {@code /rtm legacy scan / restore} off the server thread.
     */
    static void visitAll(Path root, ChunkVisitor v) throws IOException {
        Path base = root.resolve(DIR);
        if (!Files.isDirectory(base)) return;
        List<Path> files;
        try (java.util.stream.Stream<Path> s = Files.walk(base)) {
            files = s.filter(p -> {
                String n = p.getFileName().toString();
                return n.startsWith("r.") && n.endsWith(".dat") && Files.isRegularFile(p);
            }).sorted().toList();
        }
        for (Path f : files) {
            Path rel = base.relativize(f.getParent());
            if (rel.getNameCount() < 2) continue;
            String ns = rel.getName(0).toString();
            String path = rel.subpath(1, rel.getNameCount()).toString().replace('\\', '/');
            ResourceLocation dl = ResourceLocation.tryBuild(ns, path);
            if (dl == null) continue;
            ResourceKey<Level> dim = ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, dl);
            Path key = f.toAbsolutePath().normalize();
            Region loaded;
            synchronized (REGIONS) {
                loaded = REGIONS.get(key);
            }
            CompoundTag chunks;
            if (loaded != null) {
                synchronized (loaded) {
                    chunks = loaded.evicted ? read(f) : loaded.chunks.copy();
                }
            } else {
                chunks = read(f);
            }
            if (chunks == null) continue;
            for (String k : chunks.getAllKeys()) {
                int c = k.indexOf(',');
                if (c < 0) continue;
                try {
                    v.visit(dim, Integer.parseInt(k.substring(0, c)), Integer.parseInt(k.substring(c + 1)), chunks.getCompound(k));
                } catch (NumberFormatException ignored) {
                }
            }
        }
    }

    private static CompoundTag read(Path f) {
        try {
            return NbtIo.readCompressed(f.toFile()).getCompound("Chunks");
        } catch (IOException e) {
            RTMCore.LOGGER.error("[RTM legacy] cannot read placeholder data {}", f, e);
            return null;
        }
    }

    /** the store file of a chunk's region (backups) */
    static Path regionFile(ServerLevel level, int cx, int cz) {
        return file(root(level), level.dimension(), cx >> 5, cz >> 5);
    }

    /** the registry name an old numeric item id had in this world (item stacks inside stored tile entities), or null */
    public static String legacyItemName(ServerLevel level, int id) {
        LegacyWorld w = LegacyWorld.forRoot(root(level));
        return w.isLegacy() ? w.itemName(id) : null;
    }

    // ================================================================== conversion side

    /** builds the data of one converted chunk */
    static final class ChunkBuilder {
        private final Map<String, Integer> palette = new LinkedHashMap<>();
        private final Map<Integer, int[]> sections = new java.util.TreeMap<>();
        private final ListTag tiles = new ListTag();
        int count;

        int add(int sectionY, int index, String name, int meta) {
            int p = this.palette.computeIfAbsent(name + "\u0000" + meta, k -> this.palette.size());
            this.sections.computeIfAbsent(sectionY, k -> new int[4096])[index] = p + 1;
            this.count++;
            return p;
        }

        void tileEntity(CompoundTag te) {
            this.tiles.add(te);
        }

        boolean isEmpty() {
            return this.count == 0;
        }

        CompoundTag build(String source) {
            CompoundTag c = new CompoundTag();
            ListTag pal = new ListTag();
            for (String k : this.palette.keySet()) {
                int z = k.indexOf('\u0000');
                CompoundTag e = new CompoundTag();
                e.putString("Name", k.substring(0, z));
                e.putInt("Meta", Integer.parseInt(k.substring(z + 1)));
                pal.add(e);
            }
            c.put("Palette", pal);
            c.putString("Source", source);
            ListTag secs = new ListTag();
            boolean bytes = this.palette.size() < 256;
            for (Map.Entry<Integer, int[]> e : this.sections.entrySet()) {
                int[] a = e.getValue();
                int n = 0;
                for (int v : a) if (v != 0) n++;
                CompoundTag s = new CompoundTag();
                s.putInt("Y", e.getKey());
                if (n <= 512) {
                    int[] packed = new int[n];
                    int j = 0;
                    for (int i = 0; i < 4096; i++) if (a[i] != 0) packed[j++] = (a[i] - 1) << 12 | i;
                    s.putIntArray("Packed", packed);
                } else if (bytes) {
                    byte[] b = new byte[4096];
                    for (int i = 0; i < 4096; i++) b[i] = (byte) a[i];
                    s.putByteArray("Blocks", b);
                } else {
                    s.putIntArray("Blocks", a);
                }
                secs.add(s);
            }
            c.put("Sections", secs);
            if (!this.tiles.isEmpty()) c.put("TileEntities", this.tiles);
            return c;
        }
    }

    /** a chunk was converted: its placeholder data replaces whatever the store had for it (null / empty: none) */
    static void put(Path root, ResourceKey<Level> dim, int cx, int cz, ChunkBuilder b, String source) {
        CompoundTag data = b == null || b.isEmpty() ? null : b.build(source);
        withRegion(root, dim, cx, cz, r -> {
            r.put(cx, cz, data);
            return null;
        });
    }

    // ================================================================== regions

    private static Path root(ServerLevel level) {
        return level.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
    }

    static Path file(Path root, ResourceKey<Level> dim, int rx, int rz) {
        return root.resolve(DIR).resolve(dim.location().getNamespace()).resolve(dim.location().getPath())
                .resolve("r." + rx + "." + rz + ".dat");
    }

    /**
     * Runs {@code f} on the (loaded) region of a chunk under its lock. Loading and dropping regions happen under the
     * map lock, so a region is never read from its file while a dropped copy of it is still being written.
     */
    private static <T> T withRegion(Path root, ResourceKey<Level> dim, int cx, int cz, java.util.function.Function<Region, T> f) {
        Path file = file(root, dim, cx >> 5, cz >> 5);
        T result;
        while (true) {
            Region r;
            synchronized (REGIONS) {
                r = REGIONS.get(file);
                if (r == null) {
                    r = new Region(file);
                    r.load();
                    REGIONS.put(file, r);
                }
            }
            synchronized (r) {
                if (r.evicted) continue; // dropped between the lookup and the lock: look it up again
                result = f.apply(r);
            }
            break;
        }
        trim();
        return result;
    }

    private static Entry read(Path root, ResourceKey<Level> dim, BlockPos pos) {
        int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
        return withRegion(root, dim, cx, cz, r -> {
            CompoundTag c = r.chunk(cx, cz);
            if (c == null) return null;
            int p = paletteIndex(c, pos, false);
            return p < 0 ? null : entry(c, p, pos);
        });
    }

    private static void remove(Path root, ResourceKey<Level> dim, BlockPos pos, String reason) {
        int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
        withRegion(root, dim, cx, cz, r -> {
            CompoundTag c = r.chunk(cx, cz);
            if (c == null) return null;
            int p = paletteIndex(c, pos, false);
            if (p < 0) return null;
            Entry e = entry(c, p, pos);
            paletteIndex(c, pos, true);
            ListTag tiles = c.getList("TileEntities", Tag.TAG_COMPOUND);
            for (int i = tiles.size() - 1; i >= 0; i--) {
                CompoundTag t = tiles.getCompound(i);
                if (t.getInt("x") == pos.getX() && t.getInt("y") == pos.getY() && t.getInt("z") == pos.getZ()) tiles.remove(i);
            }
            // archived, never deleted
            CompoundTag a = new CompoundTag();
            a.putInt("X", pos.getX());
            a.putInt("Y", pos.getY());
            a.putInt("Z", pos.getZ());
            a.putString("Name", e.name());
            a.putInt("Meta", e.meta());
            a.putString("Source", e.source());
            if (e.tileEntity() != null) a.put("TileEntity", e.tileEntity());
            a.putString("Reason", reason);
            a.putLong("Time", System.currentTimeMillis());
            r.restored.add(a);
            r.bytes += 96;
            r.dirty = true;
            return null;
        });
    }

    /**
     * whether the chunk data still has a (not archived) placeholder whose palette index passes {@code palette} and whose
     * entry passes {@code entry}: the palette keeps the names of restored / replaced entries, only the section arrays
     * are cleared. {@code palette} is the cheap pre-filter; entries are only built for indices it accepts.
     */
    static boolean hasLiveEntry(CompoundTag c, int cx, int cz, java.util.function.IntPredicate palette, java.util.function.Predicate<Entry> entry) {
        ListTag secs = c.getList("Sections", Tag.TAG_COMPOUND);
        for (int i = 0; i < secs.size(); i++) {
            CompoundTag s = secs.getCompound(i);
            int sy = s.getInt("Y");
            if (s.get("Blocks") instanceof ByteArrayTag b) {
                byte[] a = b.getAsByteArray();
                for (int j = 0; j < a.length; j++) {
                    int p = (a[j] & 255) - 1;
                    if (p >= 0 && palette.test(p) && entry.test(entry(c, p, pos(cx, sy, cz, j)))) return true;
                }
            } else if (s.get("Blocks") instanceof IntArrayTag b) {
                int[] a = b.getAsIntArray();
                for (int j = 0; j < a.length; j++) {
                    int p = a[j] - 1;
                    if (p >= 0 && palette.test(p) && entry.test(entry(c, p, pos(cx, sy, cz, j)))) return true;
                }
            } else {
                for (int v : s.getIntArray("Packed")) {
                    int p = v >>> 12;
                    if (palette.test(p) && entry.test(entry(c, p, pos(cx, sy, cz, v & 4095)))) return true;
                }
            }
        }
        return false;
    }

    /** palette index at pos (-1: none); {@code clear} removes it */
    private static int paletteIndex(CompoundTag c, BlockPos pos, boolean clear) {
        int sy = pos.getY() >> 4, idx = (pos.getY() & 15) << 8 | (pos.getZ() & 15) << 4 | (pos.getX() & 15);
        ListTag secs = c.getList("Sections", Tag.TAG_COMPOUND);
        for (int i = 0; i < secs.size(); i++) {
            CompoundTag s = secs.getCompound(i);
            if (s.getInt("Y") != sy) continue;
            if (s.get("Blocks") instanceof ByteArrayTag b) {
                byte[] a = b.getAsByteArray();
                int v = a[idx] & 255;
                if (clear) a[idx] = 0;
                return v - 1;
            }
            if (s.get("Blocks") instanceof IntArrayTag b) {
                int[] a = b.getAsIntArray();
                int v = a[idx];
                if (clear) a[idx] = 0;
                return v - 1;
            }
            int[] packed = s.getIntArray("Packed");
            for (int j = 0; j < packed.length; j++) {
                if ((packed[j] & 4095) != idx) continue;
                int v = packed[j] >>> 12;
                if (clear) {
                    int[] n = new int[packed.length - 1];
                    System.arraycopy(packed, 0, n, 0, j);
                    System.arraycopy(packed, j + 1, n, j, packed.length - j - 1);
                    s.putIntArray("Packed", n);
                }
                return v;
            }
            return -1;
        }
        return -1;
    }

    private static Entry entry(CompoundTag c, int p, BlockPos pos) {
        CompoundTag e = c.getList("Palette", Tag.TAG_COMPOUND).getCompound(p);
        CompoundTag te = null;
        ListTag tiles = c.getList("TileEntities", Tag.TAG_COMPOUND);
        for (int i = 0; i < tiles.size(); i++) {
            CompoundTag t = tiles.getCompound(i);
            if (t.getInt("x") == pos.getX() && t.getInt("y") == pos.getY() && t.getInt("z") == pos.getZ()) te = t.copy();
        }
        return new Entry(pos.immutable(), e.getString("Name"), e.getInt("Meta"), c.getString("Source"), te);
    }

    /** every entry of one chunk's data (palette names / tile entities looked up once per chunk) */
    static List<Entry> decode(CompoundTag c, int cx, int cz) {
        List<Entry> out = new ArrayList<>();
        ListTag pal = c.getList("Palette", Tag.TAG_COMPOUND);
        String[] names = new String[pal.size()];
        int[] metas = new int[pal.size()];
        for (int i = 0; i < names.length; i++) {
            names[i] = pal.getCompound(i).getString("Name");
            metas[i] = pal.getCompound(i).getInt("Meta");
        }
        String source = c.getString("Source");
        it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<CompoundTag> tiles = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();
        ListTag tl = c.getList("TileEntities", Tag.TAG_COMPOUND);
        for (int i = 0; i < tl.size(); i++) {
            CompoundTag t = tl.getCompound(i);
            tiles.put(BlockPos.asLong(t.getInt("x"), t.getInt("y"), t.getInt("z")), t); // the last one wins, like entry()
        }
        ListTag secs = c.getList("Sections", Tag.TAG_COMPOUND);
        for (int i = 0; i < secs.size(); i++) {
            CompoundTag s = secs.getCompound(i);
            int sy = s.getInt("Y");
            if (s.get("Blocks") instanceof ByteArrayTag b) {
                byte[] a = b.getAsByteArray();
                for (int j = 0; j < a.length; j++) if (a[j] != 0) out.add(entry(names, metas, source, tiles, (a[j] & 255) - 1, pos(cx, sy, cz, j)));
            } else if (s.get("Blocks") instanceof IntArrayTag b) {
                int[] a = b.getAsIntArray();
                for (int j = 0; j < a.length; j++) if (a[j] != 0) out.add(entry(names, metas, source, tiles, a[j] - 1, pos(cx, sy, cz, j)));
            } else {
                for (int v : s.getIntArray("Packed")) out.add(entry(names, metas, source, tiles, v >>> 12, pos(cx, sy, cz, v & 4095)));
            }
        }
        return out;
    }

    private static Entry entry(String[] names, int[] metas, String source, it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<CompoundTag> tiles, int p, BlockPos pos) {
        CompoundTag te = tiles.get(pos.asLong());
        // an index past the palette: what entry() gives for it (empty name, meta 0)
        boolean in = p >= 0 && p < names.length;
        return new Entry(pos, in ? names[p] : "", in ? metas[p] : 0, source, te == null ? null : te.copy());
    }

    private static BlockPos pos(int cx, int sy, int cz, int i) {
        return new BlockPos(cx << 4 | (i & 15), sy << 4 | (i >> 8 & 15), cz << 4 | (i >> 4 & 15));
    }

    /** write every changed region (periodically, server stop) */
    public static void saveAll() {
        List<Region> list;
        synchronized (REGIONS) {
            list = new ArrayList<>(REGIONS.values());
        }
        for (Region r : list) {
            synchronized (r) {
                r.save();
            }
        }
    }

    /** write and drop every region (server stopped / world closed) */
    public static void closeAll() {
        synchronized (REGIONS) {
            for (Region r : REGIONS.values()) {
                synchronized (r) {
                    r.save();
                    r.evicted = true;
                }
            }
            REGIONS.clear();
        }
    }

    /** keep the loaded data within the budget: write and drop the least recently used regions (under the map lock) */
    private static void trim() {
        synchronized (REGIONS) {
            long total = 0;
            for (Region r : REGIONS.values()) total += r.bytes;
            Iterator<Region> it = REGIONS.values().iterator();
            while (total > MEMORY_BUDGET && REGIONS.size() > 1 && it.hasNext()) {
                Region victim = it.next();
                synchronized (victim) {
                    victim.save();
                    victim.evicted = true;
                }
                total -= victim.bytes;
                it.remove();
            }
        }
    }

    private static final class Region {
        final Path file;
        CompoundTag chunks = new CompoundTag();
        /** archived entries (restored / replaced placeholders): never deleted */
        ListTag restored = new ListTag();
        boolean dirty;
        boolean evicted;
        /** the file could not be read: never overwrite it */
        boolean readFailed;
        long bytes;

        Region(Path file) {
            this.file = file;
        }

        long load() {
            if (!Files.isRegularFile(this.file)) return 0;
            try {
                CompoundTag t = NbtIo.readCompressed(this.file.toFile());
                this.chunks = t.getCompound("Chunks");
                this.restored = t.getList("Restored", Tag.TAG_COMPOUND);
                this.bytes += 96L * this.restored.size();
            } catch (IOException e) {
                RTMCore.LOGGER.error("[RTM world conversion] cannot read placeholder data {} (kept; new data goes to a separate file)", this.file, e);
                this.readFailed = true;
            }
            for (String k : this.chunks.getAllKeys()) this.bytes += size(this.chunks.getCompound(k));
            return this.bytes;
        }

        CompoundTag chunk(int cx, int cz) {
            String k = cx + "," + cz;
            return this.chunks.contains(k, Tag.TAG_COMPOUND) ? this.chunks.getCompound(k) : null;
        }

        void put(int cx, int cz, CompoundTag data) {
            String k = cx + "," + cz;
            long before = this.chunks.contains(k) ? size(this.chunks.getCompound(k)) : 0;
            if (data == null) {
                if (!this.chunks.contains(k)) return;
                this.chunks.remove(k);
            } else {
                this.chunks.put(k, data);
            }
            this.dirty = true;
            this.bytes += (data == null ? 0 : size(data)) - before;
        }

        void save() {
            if (!this.dirty) return;
            this.dirty = false;
            try {
                Files.createDirectories(this.file.getParent());
                if (this.chunks.isEmpty() && this.restored.isEmpty()) {
                    if (!this.readFailed) Files.deleteIfExists(this.file);
                    return;
                }
                CompoundTag t = new CompoundTag();
                t.putInt("Version", 1);
                t.put("Chunks", this.chunks);
                if (!this.restored.isEmpty()) t.put("Restored", this.restored);
                Path tmp = this.file.resolveSibling(this.file.getFileName() + ".tmp");
                NbtIo.writeCompressed(t, tmp.toFile());
                Files.move(tmp, this.readFailed ? this.file.resolveSibling(this.file.getFileName() + ".after-read-error") : this.file,
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException e) {
                this.dirty = true;
                RTMCore.LOGGER.error("[RTM world conversion] cannot write placeholder data {}", this.file, e);
            }
        }

        private static long size(CompoundTag c) {
            long n = 64;
            ListTag secs = c.getList("Sections", Tag.TAG_COMPOUND);
            for (int i = 0; i < secs.size(); i++) {
                Tag b = secs.getCompound(i).get("Blocks");
                if (b instanceof ByteArrayTag a) n += a.size();
                else if (b instanceof IntArrayTag a) n += 4L * a.size();
                else n += 4L * secs.getCompound(i).getIntArray("Packed").length + 32;
            }
            return n;
        }
    }
}
