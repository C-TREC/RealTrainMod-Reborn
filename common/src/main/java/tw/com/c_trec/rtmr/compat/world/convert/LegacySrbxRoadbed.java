package tw.com.c_trec.rtmr.compat.world.convert;

import dev.architectury.event.events.common.LifecycleEvent;
import dev.architectury.event.events.common.TickEvent;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.rail.TileEntityLargeRailBase;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.saveddata.SavedData;
import tw.com.c_trec.rtmr.compat.legacy.ForgeTileData;
import tw.com.c_trec.rtmr.platform.event.ServerChunkEvents;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * SuperRailBuilderX roadbed ownership of worlds from 1.7.10 KaizPatchX (user decision 2026-11-30: SRBX stays on its
 * AppleExtended route in RTMR).
 * <p>
 * SRBX's KaizPatchX route ({@code SRBXKaizRoadbedData.js}, the same in v0.4.0 and v1.1.0) kept the per-tile data in
 * world data {@code data/SRBXRoadbedOwnership_<dimension>.dat} (a MapGenStructureData: {@code data.Features} =
 * {"x,y,z": {stamp, data}}; stamp "core:x,y,z" / "section:&lt;group id&gt;" / "base:&lt;start point&gt;", a record counts only
 * while the tile there still has that stamp). Its AppleExtended route keeps the same {@code data} compound in the tile
 * entity's Forge {@code getTileData} (ForgeData): {@code SRBXEndpointRoadbedLoan} on rail bases (chains through
 * {@code previous}), {@code SRBXPromotedRoadbed} on cores (chains through {@code nextPromotion}), with the same keys
 * ("core:x,y,z" / "section:&lt;id&gt;", which the conversion keeps). So each record is copied into the ForgeData of the
 * converted tile entity at its position, after two translations inside promotion records: the 1.7.10 numeric block
 * id of the promoted rail base becomes the id RTMR's scripts see ({@code getIdFromBlock}), and the tile snapshot
 * ({@code writeToNBT} + {@code SRBXRoadbedData}) becomes a converted tile entity NBT with that data as ForgeData, as
 * the AppleExtended route's snapshot has it.
 * <p>
 * When: on the server, as the chunks with records load (after the chunk conversion; the same for a world converted by
 * an earlier RTMR, whose chunks are already 1.20 ones), at most once per record: the positions done (migrated, empty,
 * or stale: no tile there / another stamp) are kept in {@code data/rtmr_srbx_roadbed.dat}. Data the tile entity already
 * has (SRBX wrote it on the AppleExtended route) is never replaced. The SRBX file is only read, never changed or deleted.
 */
public final class LegacySrbxRoadbed {
    private LegacySrbxRoadbed() {
    }

    public static final String FILE_PREFIX = "SRBXRoadbedOwnership_";
    static final String DONE_NAME = "rtmr_srbx_roadbed";

    /** one record of the SRBX file */
    record Rec(BlockPos pos, String stamp, CompoundTag data) {
    }

    /** dimension -> chunk -> records not done yet (this server) */
    private static final Map<ResourceKey<Level>, Map<Long, List<Rec>>> PENDING = new HashMap<>();
    private static final Deque<Object[]> QUEUE = new ArrayDeque<>();
    private static volatile boolean active;
    private static Path root;
    private static LegacyWorld world;
    private static Done done;
    private static final Map<String, int[]> STATS = new TreeMap<>();

    static void init() {
        LifecycleEvent.SERVER_BEFORE_START.register(server -> prepare(LegacyWorldConversion.root(server)));
        LifecycleEvent.SERVER_STOPPED.register(server -> {
            if (active) summary();
            synchronized (PENDING) {
                PENDING.clear();
                QUEUE.clear();
            }
            active = false;
            done = null;
        });
        ServerChunkEvents.CHUNK_LOAD.register((level, chunk) -> {
            if (!active) return;
            synchronized (PENDING) {
                Map<Long, List<Rec>> m = PENDING.get(level.dimension());
                if (m != null && m.containsKey(chunk.getPos().toLong())) QUEUE.add(new Object[]{level.dimension(), chunk.getPos()});
            }
        });
        TickEvent.SERVER_POST.register(LegacySrbxRoadbed::tick);
    }

    /** 1.7.10 dimension numbers of the SRBX files -> 1.20 levels */
    static ResourceKey<Level> dimension(int id) {
        return switch (id) {
            case 0 -> Level.OVERWORLD;
            case -1 -> Level.NETHER;
            case 1 -> Level.END;
            default -> null;
        };
    }

    /** reads the SRBX files of the world (read only); nothing is active when there are none */
    static void prepare(Path worldRoot) {
        synchronized (PENDING) {
            PENDING.clear();
            QUEUE.clear();
        }
        STATS.clear();
        active = false;
        done = null;
        root = worldRoot;
        world = LegacyWorld.forRoot(worldRoot);
        // dev: -Drtm.srbxroadbed.off=true behaves like an RTMR without this migration (test of worlds converted before it)
        if (Boolean.getBoolean("rtm.srbxroadbed.off")) return;
        Path data = worldRoot.resolve("data");
        if (!Files.isDirectory(data)) return;
        List<Path> files = new ArrayList<>();
        try (var s = Files.list(data)) {
            s.filter(p -> p.getFileName().toString().startsWith(FILE_PREFIX) && p.getFileName().toString().endsWith(".dat")).forEach(files::add);
        } catch (IOException e) {
            return;
        }
        for (Path f : files) {
            String n = f.getFileName().toString();
            int dim;
            try {
                dim = Integer.parseInt(n.substring(FILE_PREFIX.length(), n.length() - 4));
            } catch (NumberFormatException e) {
                continue;
            }
            ResourceKey<Level> key = dimension(dim);
            try {
                CompoundTag features = NbtIo.readCompressed(f.toFile()).getCompound("data").getCompound("Features");
                if (key == null) {
                    RTMCore.LOGGER.warn("[RTM world conversion] SuperRailBuilderX roadbed: {} ({} records): dimension {} has no 1.20 level, not migrated", n, features.size(), dim);
                    continue;
                }
                Map<Long, List<Rec>> m = new HashMap<>();
                for (String pos : features.getAllKeys()) {
                    BlockPos p = parsePos(pos);
                    CompoundTag r = features.getCompound(pos);
                    if (p == null) continue;
                    m.computeIfAbsent(ChunkPos.asLong(p.getX() >> 4, p.getZ() >> 4), k -> new ArrayList<>())
                            .add(new Rec(p, r.getString("stamp"), r.getCompound("data")));
                }
                synchronized (PENDING) {
                    PENDING.put(key, m);
                }
                active = true;
                RTMCore.LOGGER.info("[RTM world conversion] SuperRailBuilderX roadbed: {} has {} records for {}; migrated into the rail tile entities as their chunks load",
                        n, features.size(), key.location());
            } catch (IOException | RuntimeException e) {
                RTMCore.LOGGER.error("[RTM world conversion] SuperRailBuilderX roadbed: {} unreadable, not migrated", f, e);
            }
        }
    }

    static BlockPos parsePos(String s) {
        String[] a = s.split(",");
        if (a.length != 3) return null;
        try {
            return new BlockPos(Integer.parseInt(a[0].trim()), Integer.parseInt(a[1].trim()), Integer.parseInt(a[2].trim()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static void tick(MinecraftServer server) {
        if (!active) return;
        if (done == null) {
            done = tw.com.c_trec.rtmr.ngtlib.world.SavedDataFactory.computeIfAbsent(server.overworld().getDataStorage(),
                    new tw.com.c_trec.rtmr.ngtlib.world.SavedDataFactory<>(Done::new, Done::load, null), DONE_NAME);
            // records done in an earlier session are not looked at again; then the chunks loaded before (spawn chunks)
            synchronized (PENDING) {
                int skipped = 0;
                for (Map.Entry<ResourceKey<Level>, Map<Long, List<Rec>>> e : PENDING.entrySet()) {
                    String dim = e.getKey().location().toString();
                    for (List<Rec> l : e.getValue().values()) {
                        int n = l.size();
                        l.removeIf(r -> done.isDone(dim, r.pos));
                        skipped += n - l.size();
                    }
                    e.getValue().values().removeIf(List::isEmpty);
                }
                if (skipped > 0) count("already done", skipped);
                for (Map.Entry<ResourceKey<Level>, Map<Long, List<Rec>>> e : PENDING.entrySet()) {
                    ServerLevel level = server.getLevel(e.getKey());
                    if (level == null) continue;
                    for (long c : e.getValue().keySet()) {
                        ChunkPos cp = new ChunkPos(c);
                        if (level.hasChunk(cp.x, cp.z)) QUEUE.add(new Object[]{e.getKey(), cp});
                    }
                }
            }
        }
        long end = System.nanoTime() + 10_000_000L;
        while (System.nanoTime() < end) {
            Object[] job;
            List<Rec> recs;
            synchronized (PENDING) {
                job = QUEUE.poll();
                if (job == null) break;
                @SuppressWarnings("unchecked")
                ResourceKey<Level> key = (ResourceKey<Level>) job[0];
                Map<Long, List<Rec>> m = PENDING.get(key);
                recs = m == null ? null : m.remove(((ChunkPos) job[1]).toLong());
            }
            @SuppressWarnings("unchecked")
            ServerLevel level = server.getLevel((ResourceKey<Level>) job[0]);
            if (recs == null || level == null) continue;
            for (Rec r : recs) {
                try {
                    migrate(level, r);
                } catch (RuntimeException ex) {
                    count("failed");
                    RTMCore.LOGGER.error("[RTM world conversion] SuperRailBuilderX roadbed at {}: {}", r.pos, ex.toString());
                }
            }
        }
    }

    /** the KaizPatchX route's stamp of a tile entity (SRBXKaizRoadbedData#stamp) on the converted tile entity */
    static String stamp(BlockEntity be) {
        if (be instanceof jp.apple.appleextended.rail.TileEntityLargeRailSectionCore s && s.getRailGroupId() != null) {
            return "section:" + s.getRailGroupId();
        }
        if (be instanceof TileEntityLargeRailCore) {
            BlockPos p = be.getBlockPos();
            return "core:" + p.getX() + "," + p.getY() + "," + p.getZ();
        }
        if (be instanceof TileEntityLargeRailBase b) {
            int[] sp = b.getStartPoint();
            return "base:" + sp[0] + "," + sp[1] + "," + sp[2];
        }
        return null;
    }

    static void migrate(ServerLevel level, Rec r) {
        String dim = level.dimension().location().toString();
        if (done.isDone(dim, r.pos)) {
            count("already done");
            return;
        }
        BlockEntity be = level.getBlockEntity(r.pos);
        String now = be == null ? null : stamp(be);
        if (r.data.isEmpty()) {
            count("empty");
        } else if (now == null || !now.equals(r.stamp)) {
            // SRBX's KaizPatchX route itself ignored a record whose tile changed (its get() compares the stamp)
            count("stale (no rail there / other owner)");
            RTMCore.LOGGER.info("[RTM world conversion] SuperRailBuilderX roadbed at {}: record of {} skipped, the tile there is {}", r.pos, r.stamp, now);
        } else {
            CompoundTag fd = ForgeTileData.get(be);
            int put = 0;
            for (String k : r.data.getAllKeys()) {
                if (fd.contains(k)) {
                    count("kept (tile entity has newer data)");
                    continue;
                }
                fd.put(k, convertTag(k, r.data.get(k).copy()));
                put++;
            }
            if (put > 0) {
                be.setChanged();
                count("migrated " + (be instanceof TileEntityLargeRailCore ? "core" : "base") + " records");
            }
        }
        done.mark(dim, r.pos);
    }

    /** a tag of the KaizPatchX route's data as the AppleExtended route writes it */
    static Tag convertTag(String key, Tag t) {
        if ("SRBXPromotedRoadbed".equals(key) && t instanceof CompoundTag c) {
            for (CompoundTag rec = c; rec != null; rec = rec.contains("nextPromotion", Tag.TAG_COMPOUND) ? rec.getCompound("nextPromotion") : null) {
                convertPromotion(rec);
            }
        }
        return t;
    }

    /** one promotion record (SRBXRoadbedOwnership#capturePromotion): block id and tile snapshot */
    static void convertPromotion(CompoundTag rec) {
        if (rec.contains("block", Tag.TAG_ANY_NUMERIC)) {
            int id = rec.getInt("block");
            Block b = convertedBlock(id);
            if (b != null) {
                rec.putInt("block", tw.com.c_trec.rtmr.compat.legacy.LegacyBlocks.scriptBlockId(b));
            } else {
                count("promotion block id unknown (kept)");
            }
        }
        if (rec.contains("tile", Tag.TAG_COMPOUND)) {
            rec.put("tile", convertSnapshot(rec.getCompound("tile")));
        }
    }

    /** the 1.7.10 numeric block id of the SRBX world -> the converted block, null when unknown */
    static Block convertedBlock(int id) {
        if (world == null || !world.isLegacy()) return null;
        String old = world.blockName(id);
        if (old == null) return null;
        String name = LegacyIds.blockName(old, world.is1710());
        if (name == null || name.equals(LegacyIds.DROP)) return null;
        Block b = BuiltInRegistries.BLOCK.get(new ResourceLocation(name));
        return b == Blocks.AIR ? null : b;
    }

    /**
     * the KaizPatchX route's tile snapshot (1.7.10 writeToNBT + "SRBXRoadbedData") -> a converted tile entity NBT with
     * that data as ForgeData (the AppleExtended route's snapshot is writeToNBT, ForgeData included)
     */
    static CompoundTag convertSnapshot(CompoundTag snap) {
        CompoundTag t = snap.copy();
        CompoundTag data = t.contains("SRBXRoadbedData", Tag.TAG_COMPOUND) ? t.getCompound("SRBXRoadbedData") : null;
        t.remove("SRBXRoadbedData");
        String key = world != null && world.isLegacy() ? LegacyIds.rtmTileKey(t.getString("id"), world.is1710()) : null;
        if (key != null) {
            t = LegacyNbt.tileEntity(t, key, null, 0, world, 99);
        }
        if (data != null && !data.isEmpty()) {
            CompoundTag fd = t.getCompound("ForgeData");
            for (String k : data.getAllKeys()) {
                if (!fd.contains(k)) fd.put(k, convertTag(k, data.get(k).copy()));
            }
            t.put("ForgeData", fd);
        }
        return t;
    }

    private static void count(String what) {
        count(what, 1);
    }

    private static void count(String what, int n) {
        synchronized (STATS) {
            STATS.computeIfAbsent(what, k -> new int[1])[0] += n;
        }
    }

    /** counts of this server run (dev check / log) */
    public static Map<String, Integer> stats() {
        Map<String, Integer> m = new TreeMap<>();
        synchronized (STATS) {
            STATS.forEach((k, v) -> m.put(k, v[0]));
        }
        return m;
    }

    /** records not looked at yet (their chunks did not load) */
    public static int pending() {
        int n = 0;
        synchronized (PENDING) {
            for (Map<Long, List<Rec>> m : PENDING.values()) for (List<Rec> l : m.values()) n += l.size();
        }
        return n;
    }

    private static void summary() {
        Map<String, Integer> s = stats();
        if (!s.isEmpty() || pending() > 0) {
            RTMCore.LOGGER.info("[RTM world conversion] SuperRailBuilderX roadbed this session: {}, {} records in chunks not loaded yet", s, pending());
        }
    }

    /** the positions done, per dimension (data/rtmr_srbx_roadbed.dat) */
    static final class Done extends SavedData {
        private final Map<String, it.unimi.dsi.fastutil.longs.LongOpenHashSet> done = new HashMap<>();

        static Done load(CompoundTag tag) {
            Done d = new Done();
            for (String k : tag.getAllKeys()) {
                d.done.put(k, new it.unimi.dsi.fastutil.longs.LongOpenHashSet(tag.getLongArray(k)));
            }
            return d;
        }

        boolean isDone(String dim, BlockPos p) {
            var s = this.done.get(dim);
            return s != null && s.contains(p.asLong());
        }

        void mark(String dim, BlockPos p) {
            if (this.done.computeIfAbsent(dim, k -> new it.unimi.dsi.fastutil.longs.LongOpenHashSet()).add(p.asLong())) this.setDirty();
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            this.done.forEach((k, v) -> tag.put(k, new LongArrayTag(v.toLongArray())));
            return tag;
        }
    }
}
