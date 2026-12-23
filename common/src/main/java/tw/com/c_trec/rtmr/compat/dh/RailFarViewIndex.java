package tw.com.c_trec.rtmr.compat.dh;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;
import tw.com.c_trec.rtmr.ngtlib.world.SavedDataFactory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The rail blocks of a server level for the far view, saved with the level ({@code data/rtm_farview_rails.dat}): the
 * ballast block and whether it is thin, per rail block. Distant Horizons often builds the far view of chunks whose rail
 * cores are not loaded (from the save, or far from any player); the index tells it then what {@link RailFarViewBlocks}
 * tells it for loaded cores. Kept up to date as rail cores join the level. Written on the server thread, read by DH's.
 */
public final class RailFarViewIndex extends SavedData {
    private static final String NAME = "rtm_farview_rails";

    /** the rail blocks of a chunk: positions (sorted) and per position the ballast (palette index) and the thin bit */
    private record ChunkRails(long[] pos, int[] info) {
    }

    private final Map<Long, ChunkRails> chunks = new ConcurrentHashMap<>();
    private final List<Block> palette = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final Map<Block, Integer> paletteIndex = new ConcurrentHashMap<>();

    private RailFarViewIndex() {
    }

    /** the index of each server level, loaded on the server thread (DH's threads only read this) */
    private static final Map<ServerLevel, RailFarViewIndex> LOADED = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** server thread: the index of {@code level}, loaded from the save when it is first needed */
    public static RailFarViewIndex of(ServerLevel level) {
        RailFarViewIndex idx = LOADED.get(level);
        if (idx == null) {
            idx = SavedDataFactory.computeIfAbsent(level.getDataStorage(), new SavedDataFactory<>(RailFarViewIndex::new, RailFarViewIndex::load, null), NAME);
            LOADED.put(level, idx);
        }
        return idx;
    }

    /** any thread: the index of {@code level} if the server thread loaded it */
    @Nullable
    public static RailFarViewIndex loaded(ServerLevel level) {
        return LOADED.get(level);
    }

    /** server thread, now and then: the indexes of all levels loaded (DH may build any level's far view) */
    public static void loadAll(net.minecraft.server.MinecraftServer server) {
        for (ServerLevel l : server.getAllLevels()) of(l);
    }

    /** the far view of the rail block at x, y, z as last recorded, null when the index has none */
    @Nullable
    public RailFarViewBlocks.FarBlock get(int x, int y, int z) {
        ChunkRails c = this.chunks.get(ChunkPos.asLong(x >> 4, z >> 4));
        if (c == null) return null;
        int i = Arrays.binarySearch(c.pos, BlockPos.asLong(x, y, z));
        if (i < 0) return null;
        int info = c.info[i];
        Block b = (info >> 1) < this.palette.size() ? this.palette.get(info >> 1) : Blocks.GRAVEL;
        return new RailFarViewBlocks.FarBlock(b.defaultBlockState(), (info & 1) != 0);
    }

    /** server thread: the rail blocks of a core as they are now (replacing what the index had at those positions) */
    void put(long[] blocks, RailFarViewBlocks.FarBlock fb) {
        int pi = this.paletteIndex.computeIfAbsent(fb.ballast().getBlock(), b -> {
            this.palette.add(b);
            return this.palette.size() - 1;
        });
        int info = pi << 1 | (fb.thin() ? 1 : 0);
        Map<Long, List<Long>> byChunk = new java.util.HashMap<>();
        for (long p : blocks) byChunk.computeIfAbsent(ChunkPos.asLong(BlockPos.getX(p) >> 4, BlockPos.getZ(p) >> 4), c -> new ArrayList<>()).add(p);
        boolean changed = false;
        for (Map.Entry<Long, List<Long>> e : byChunk.entrySet()) {
            ChunkRails old = this.chunks.get(e.getKey());
            java.util.TreeMap<Long, Integer> m = new java.util.TreeMap<>();
            if (old != null) for (int i = 0; i < old.pos.length; ++i) m.put(old.pos[i], old.info[i]);
            for (long p : e.getValue()) {
                Integer prev = m.put(p, info);
                if (prev == null || prev != info) changed = true;
            }
            long[] pos = new long[m.size()];
            int[] inf = new int[m.size()];
            int i = 0;
            for (Map.Entry<Long, Integer> x : m.entrySet()) {
                pos[i] = x.getKey();
                inf[i++] = x.getValue();
            }
            this.chunks.put(e.getKey(), new ChunkRails(pos, inf));
        }
        if (changed) this.setDirty();
    }

    private static RailFarViewIndex load(CompoundTag nbt) {
        RailFarViewIndex idx = new RailFarViewIndex();
        ListTag pal = nbt.getList("Palette", Tag.TAG_STRING);
        for (int i = 0; i < pal.size(); ++i) {
            ResourceLocation id = ResourceLocation.tryParse(pal.getString(i));
            Block b = id == null ? Blocks.GRAVEL : BuiltInRegistries.BLOCK.get(id);
            idx.palette.add(b);
            idx.paletteIndex.putIfAbsent(b, i);
        }
        CompoundTag chunks = nbt.getCompound("Chunks");
        for (String k : chunks.getAllKeys()) {
            CompoundTag c = chunks.getCompound(k);
            long[] pos = c.getLongArray("Pos");
            int[] info = c.getIntArray("Info");
            if (pos.length != info.length) continue;
            try {
                idx.chunks.put(Long.parseLong(k), new ChunkRails(pos, info));
            } catch (NumberFormatException ignored) {
                // not a chunk key this index wrote: the entry is dropped, its rails go in again as their cores join the level
            }
        }
        return idx;
    }

    @Override
    public CompoundTag save(CompoundTag nbt) {
        ListTag pal = new ListTag();
        for (Block b : this.palette) pal.add(StringTag.valueOf(BuiltInRegistries.BLOCK.getKey(b).toString()));
        nbt.put("Palette", pal);
        CompoundTag chunks = new CompoundTag();
        for (Map.Entry<Long, ChunkRails> e : this.chunks.entrySet()) {
            CompoundTag c = new CompoundTag();
            c.putLongArray("Pos", e.getValue().pos);
            c.putIntArray("Info", e.getValue().info);
            chunks.put(Long.toString(e.getKey()), c);
        }
        nbt.put("Chunks", chunks);
        return nbt;
    }
}
