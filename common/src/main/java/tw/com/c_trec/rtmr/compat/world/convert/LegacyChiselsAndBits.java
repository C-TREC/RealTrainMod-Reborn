package tw.com.c_trec.rtmr.compat.world.convert;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import jp.ngt.rtm.RTMCore;
import tw.com.c_trec.rtmr.compat.legacy.LegacyBlocks;
import dev.architectury.event.events.common.LifecycleEvent;
import dev.architectury.platform.Platform;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.BlockStateData;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Chisels &amp; Bits blocks of converted 1.12.2 (C&amp;B 14.x / 14.33.1-retro) and 1.7.10 (Chisels &amp; Bits: Retro)
 * worlds back to C&amp;B for Fabric 1.20.4 (1.4.157, mod id {@code chiselsandbits}), once that mod is installed.
 * <p>
 * The converter kept every chiseled block as an RTM placeholder with its original tile entity
 * ({@link LegacyPlaceholderStore}). This restorer ({@link LegacyRestore#registerBlockRestorer}) decodes the old voxel
 * blob ({@link LegacyCnbBlob}), maps every bit's old state (numeric id through the world's saved Forge id table, or the
 * cross-world name) to a 1.20.4 state with the same rules as the world conversion (vanilla datafixer table, RTM
 * blocks, {@link LegacyModContent}, json mappings), and writes C&amp;B 1.20.4's block entity NBT directly, so RTM needs no
 * C&amp;B classes: block {@code chiselsandbits:chiseled}, block entity {@code chiselsandbits:chiseled_block} =
 * {@code {version: 0, data: {compressed: 1b, data: LZ4 frame of NBT {chiseledData: {palette: [{state: "<BlockState json>"}...],
 * data: byte[]}, statistics: <the complete statistics C&B saves, LegacyCnbStatistics>}}}}
 * ({@code data} is the bit set's byte array, read by C&amp;B for 1.20.1 with {@code getByteArray}; RTMR up to 0.3.6
 * wrote C&amp;B 1.20.4's long array, which C&amp;B for 1.20.1 read as no bits: the blocks kept their statistics, so their
 * outline and collision, but showed nothing; they are restored again as their chunks load: {@link #checkBits})
 * (C&amp;B's VersionedStorageEngine wraps the LZ4 storage handler's tag in {@code {version, data}}; 0.0.20-alpha left that
 * wrapper out, C&amp;B read an empty storage and turned every restored block into air: {@link #redoChunk}). 0.0.20.1
 * wrote the statistics without {@code column_statistics} / {@code collision_data}: C&amp;B recalculated them, but its first
 * update packet carried an unfilled collision map and clients collided with a full block ({@link LegacyCnbStatistics});
 * blocks it restored are checked again as their chunks load ({@link #checkStatistics}). A block of one state is set as that
 * plain block, an empty one as air (what C&amp;B does when a player chisels).
 * <p>
 * Items ({@link LegacyRestore#registerItemRestorer}): chiseled block items (old {@code BlockEntityTag}) and bits
 * become {@code chiselsandbits:chiseled_block} / {@code block_bit}; chisels, the wooden wrench and the tape measure
 * their 1.20.4 items. Bit bags (their contents), prints, the bit saw and bit tanks stay placeholders; Retro text tools
 * and text templates too, unless the installed C&amp;B is Chisels &amp; Bits Retro for 1.20.1 ({@link #retroFine}), which
 * gets them back ({@link #restoreTextTemplate}: the template file is converted like the blocks).
 * <p>
 * Limits: C&amp;B has 1/16 bits only (server option {@code bit-size} must be the default): Retro fine bits
 * (1/32..1/128) become the most common fine bit of each 1/16 cell. With Chisels &amp; Bits Retro for 1.20.1 (detected at
 * run time, no compile dependency) they are kept as its fine cells ({@code retro_fine} in the storage, {@link #fineCells}).
 * Bits whose old block has no 1.20.4 equivalent become {@link #FALLBACK} (logged, counted in the conversion record).
 */
public final class LegacyChiselsAndBits {
    public static final String MODID = "chiselsandbits";
    static final ResourceLocation CHISELED_BLOCK = new ResourceLocation(MODID, "chiseled");
    static final String CHISELED_BLOCK_ENTITY = MODID + ":chiseled_block";
    static final ResourceLocation CHISELED_ITEM = new ResourceLocation(MODID, "chiseled_block");
    static final ResourceLocation BIT_ITEM = new ResourceLocation(MODID, "block_bit");
    /** state of bits whose old block has no 1.20.4 equivalent */
    static final BlockState FALLBACK = Blocks.STONE.defaultBlockState();
    /** C&amp;B 1.4.157's storage engine version (StorageEngineBuilder: minimal version 0, one LZ4 handler) */
    static final int STORAGE_VERSION = 0;
    /** archive reason ({@link LegacyPlaceholderStore} Restored list: "restored: " + this) of blocks this restorer restored */
    static final String RESTORED_REASON = "chiselsandbits v4";
    /**
     * archive reason of blocks RTMR up to 0.3.6 restored on 1.20.1: bits written as C&amp;B 1.20.4's long array, read by
     * C&amp;B for 1.20.1 as none (empty blocks that keep their statistics). Looked at once more ({@link #checkBits}),
     * {@link #BITS_KEY} = the result.
     */
    static final String RESTORED_V3_REASON = "restored: chiselsandbits v3";
    static final String BITS_KEY = "Bits";
    /**
     * archive reason of blocks 0.0.20.1-alpha restored (statistics without column_statistics / collision_data): their
     * block entities are checked once more ({@link #checkStatistics}), {@link #STATS_KEY} = the result
     */
    static final String RESTORED_V2_REASON = "restored: chiselsandbits v2";
    static final String STATS_KEY = "Stats";
    /**
     * archive reason the broken 0.0.20-alpha restorer left: it set the chiseled block before archiving, so the
     * placeholder's onRemove archived the entry with this reason. These are restored again ({@link #redoChunk}).
     */
    static final String BROKEN_REASON = "replaced by chiselsandbits:chiseled";
    /** archive key set on a broken entry once it was looked at again: what happened ("restored again", "skipped: ...") */
    static final String REDO_KEY = "Redo";

    /** old mod ids: 1.12.2 / old 1.7.10 builds, 1.7.10 Retro */
    private static final String[] NAMESPACES = {"chiselsandbits", "chiselsandbitsretro"};
    private static final String[] MATERIALS = {"wood", "rock", "iron", "cloth", "ice", "packedIce", "clay", "glass",
            "sand", "ground", "grass", "snow", "fluid", "leaves"};
    /** old item path -> 1.20.4 item path (no NBT to convert) */
    private static final Map<String, String> SIMPLE_ITEMS = Map.of(
            "chisel_stone", "chisel_stone", "chisel_iron", "chisel_iron", "chisel_gold", "chisel_gold",
            "chisel_diamond", "chisel_diamond", "wrench_wood", "wrench", "tape_measure", "measuring_tape");
    private static final Gson GSON = new Gson();
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();
    private static volatile MinecraftServer server;
    private static Boolean defaultBitSize;

    private LegacyChiselsAndBits() {
    }

    /** registers the restorers when C&amp;B is installed (LegacyWorldConversion.init) */
    static void init() {
        if (!Platform.isModLoaded(MODID)) return;
        List<String> names = new ArrayList<>();
        for (String ns : NAMESPACES) {
            for (String m : MATERIALS) {
                names.add(ns + ":chiseled_" + m);
                // 1.12 registry names are lower case, 1.7.10 keeps the case it was registered with
                if (!m.equals(m.toLowerCase(java.util.Locale.ROOT))) names.add(ns + ":chiseled_" + m.toLowerCase(java.util.Locale.ROOT));
            }
        }
        NAMES.addAll(names);
        enabled = true;
        LegacyRestore.registerBlockRestorer(names, new LegacyMappings.BlockRestorer() {
            @Override
            public boolean restore(ServerLevel level, LegacyPlaceholderStore.Entry entry) {
                return restoreBlock(level, entry);
            }

            @Override
            public boolean accepts(LegacyPlaceholderStore.Entry entry) {
                return !waitsForMod(entry);
            }
        });
        LegacyRestore.registerItemRestorer(LegacyChiselsAndBits::restoreItem);
        LifecycleEvent.SERVER_BEFORE_START.register(s -> server = s);
        LifecycleEvent.SERVER_STARTED.register(LegacyChiselsAndBits::scanBroken);
        LifecycleEvent.SERVER_STOPPING.register(s -> logUnknownSummary());
        LifecycleEvent.SERVER_STOPPED.register(s -> {
            server = null;
            redo = null;
            UNKNOWN.clear();
            TEXT_IDS.clear();
        });
        RTMCore.LOGGER.info("[RTM legacy] Chisels & Bits found: old chiseled blocks / bits of converted worlds are restored");
    }

    // ================================================================== blocks

    static boolean restoreBlock(ServerLevel level, LegacyPlaceholderStore.Entry e) {
        if (!BuiltInRegistries.BLOCK.containsKey(CHISELED_BLOCK) || !defaultBitSize()) return false;
        CompoundTag te = e.tileEntity();
        if (te == null) return false;
        LegacyWorld w = world(level.getServer());
        Converted c = convert(te, w, e.source());
        if (c == null) return false;
        if (c.waiting != null) {
            logWaiting(c);
            return false;
        }
        BlockPos pos = e.pos();
        // archived with this version's reason first ("restored: chiselsandbits v2"); the placeholder's onRemove then
        // finds nothing left to archive
        LegacyPlaceholderStore.markRestored(level, pos, RESTORED_REASON);
        return place(level, pos, c);
    }

    /**
     * offline check (scan / restore / retries): does the stored chiseled block have bits of a block that a mapping knows
     * but whose mod is not installed? Such a block is not restored yet ({@link Converted#waiting}).
     */
    static boolean waitsForMod(LegacyPlaceholderStore.Entry e) {
        CompoundTag te = e.tileEntity();
        if (te == null) return false;
        LegacyCnbBlob blob = blob(te);
        if (blob == null) return false;
        MinecraftServer s = server;
        LegacyWorld w = s != null ? world(s) : null;
        boolean is1710 = w != null ? w.is1710() : "1.7.10".equals(e.source());
        for (Object key : blob.palette) {
            if (state(key, w, is1710, e.source()) == null && waitingTarget(key, w, is1710, e.source()) != null) return true;
        }
        return false;
    }

    /** the old voxel data of a chiseled tile entity / item tag ({@code X} or {@code v}), null when there is none or it is unreadable */
    private static LegacyCnbBlob blob(CompoundTag te) {
        try {
            if (te.contains("X", Tag.TAG_BYTE_ARRAY) && te.getByteArray("X").length > 0) return LegacyCnbBlob.decode(te.getByteArray("X"));
            if (te.contains("v", Tag.TAG_BYTE_ARRAY) && te.getByteArray("v").length > 0) return LegacyCnbBlob.decodeLegacyShorts(te.getByteArray("v"));
            return null;
        } catch (IOException | RuntimeException ex) {
            if (WARNED.add("blob " + ex)) RTMCore.LOGGER.warn("[RTM legacy] unreadable Chisels & Bits data: {}", ex.toString());
            return null;
        }
    }

    /** sets the converted block (and its C&amp;B block entity) at {@code pos} */
    private static boolean place(ServerLevel level, BlockPos pos, Converted c) {
        if (c.single != null) {
            // one state everywhere: C&B 1.20.4 turns such a block into the plain block (air when empty)
            level.setBlock(pos, c.single, Block.UPDATE_CLIENTS);
            return true;
        }
        BlockState chiseled = BuiltInRegistries.BLOCK.get(CHISELED_BLOCK).defaultBlockState();
        CompoundTag nbt = c.blockEntity.copy();
        nbt.putString("id", CHISELED_BLOCK_ENTITY);
        nbt.putInt("x", pos.getX());
        nbt.putInt("y", pos.getY());
        nbt.putInt("z", pos.getZ());
        // C&B's own chunk-load path: the block entity is made from the tag without a level (ChiseledBlockEntity.load
        // then only queues the tag) and added to the level, whose setLevel deserializes it off-thread and recalculates
        // the statistics / saves it in its own form afterwards. Loading the tag into a live block entity (load +
        // setChanged) raced with that: C&B serialized its still empty storage and kept that.
        BlockEntity be = BlockEntity.loadStatic(pos, chiseled, nbt);
        if (be == null) {
            RTMCore.LOGGER.warn("[RTM legacy] Chisels & Bits block entity for {} could not be made", pos);
            return false;
        }
        // a broken chiseled block still there (redo): its block entity goes first
        if (level.getBlockState(pos).is(chiseled.getBlock())) level.removeBlockEntity(pos);
        level.setBlock(pos, chiseled, Block.UPDATE_CLIENTS);
        // clients learn about the chiseled block now, before C&B's data packet (sent from its async load): the chunk's
        // block-change broadcast comes only with the next level tick, and a C&B packet that reaches a client still
        // holding the placeholder there is dropped, leaving it an empty (invisible, collision-less) chiseled block
        ClientboundBlockUpdatePacket update = new ClientboundBlockUpdatePacket(pos, chiseled);
        for (ServerPlayer p : level.getChunkSource().chunkMap.getPlayers(new ChunkPos(pos), false)) p.connection.send(update);
        // Left as C&B's chunk load leaves it: C&B for 1.20.1 never sets isInitialized, so its update tag (the block-change
        // broadcast of the next tick) is the tag it was loaded from, complete while the storage is still being read
        // off-thread. RTMR up to 0.3.6 set isInitialized (for C&B 1.20.4, which sent two packets after loading); C&B for
        // 1.20.1 then sent its storage as it was at that moment, often still empty, and those blocks stayed invisible
        // on clients already showing the chunk until it was shown again.
        level.setBlockEntity(be);
        return true;
    }

    /**
     * the converted content: a single plain state, or the C&B block entity NBT (without id / position); or nothing yet
     * ({@code waiting}: the old block of some bits and the missing block a mapping turns it into)
     */
    record Converted(BlockState single, CompoundTag blockEntity, CompoundTag itemData, int unknown, String waiting) {
        Converted(BlockState single, CompoundTag blockEntity, CompoundTag itemData, int unknown) {
            this(single, blockEntity, itemData, unknown, null);
        }

        static Converted waiting(String what) {
            return new Converted(null, null, null, 0, what);
        }
    }

    private static final Set<String> WAITING_LOGGED = ConcurrentHashMap.newKeySet();

    /** logged once per old block: a chiseled block kept as a placeholder until the mod of some of its bits is installed */
    private static void logWaiting(Converted c) {
        if (WAITING_LOGGED.add(c.waiting)) {
            RTMCore.LOGGER.info("[RTM legacy] Chisels & Bits blocks with bits of {} stay placeholders until that block is installed", c.waiting);
        }
    }

    /**
     * Converts an old chiseled tile entity / item {@code BlockEntityTag} ({@code X} or {@code v} blob). Null when it
     * holds no blob or the blob cannot be read (logged; the placeholder stays).
     */
    static Converted convert(CompoundTag te, LegacyWorld w, String source) {
        LegacyCnbBlob blob = blob(te);
        if (blob == null) return null;
        boolean is1710 = w != null ? w.is1710() : "1.7.10".equals(source);
        if (w == null) {
            // numeric state ids mean nothing without the world's id table: keep the placeholder
            for (Object k : blob.palette) if (k instanceof Integer i && i != 0) return null;
        }
        // old palette -> 1.20.4 palette (air first, like C&B's own palette)
        List<BlockState> palette = new ArrayList<>();
        Map<BlockState, Integer> index = new HashMap<>();
        palette.add(Blocks.AIR.defaultBlockState());
        index.put(Blocks.AIR.defaultBlockState(), 0);
        int[] map = new int[blob.palette.size()];
        boolean[] unknownKey = new boolean[blob.palette.size()];
        for (int i = 0; i < map.length; i++) {
            BlockState s = state(blob.palette.get(i), w, is1710, source);
            if (s == null) {
                s = FALLBACK;
                unknownKey[i] = true;
            }
            map[i] = index.computeIfAbsent(s, k -> {
                palette.add(k);
                return palette.size() - 1;
            });
        }
        int[] cells = new int[LegacyCnbBlob.CELLS];
        int[] counts = new int[palette.size()];
        int unknown = 0;
        for (int c = 0; c < cells.length; c++) {
            int old = blob.cells[c];
            cells[c] = map[old];
            counts[cells[c]]++;
            if (unknownKey[old]) unknown++;
        }
        int primary = 0;
        int used = 0;
        for (int i = 0; i < counts.length; i++) {
            if (counts[i] > 0) used++;
            if (i > 0 && counts[i] > 0 && (primary == 0 || counts[i] > counts[primary])) primary = i;
        }
        if (unknown > 0) {
            // per old block: bits and blocks (logUnknownSummary), the old block named, warned once per old block
            int[] perKey = new int[unknownKey.length];
            for (int c = 0; c < cells.length; c++) if (unknownKey[blob.cells[c]]) perKey[blob.cells[c]]++;
            // bits of a block a mapping knows but whose mod is not installed (yet): the whole block waits for that mod
            // (stays a placeholder) instead of turning those bits into stone for good
            for (int i = 0; i < unknownKey.length; i++) {
                if (!unknownKey[i] || perKey[i] == 0) continue;
                String target = waitingTarget(blob.palette.get(i), w, is1710, source);
                if (target != null) return Converted.waiting(describe(blob.palette.get(i), w, is1710) + " -> " + target);
            }
            for (int i = 0; i < unknownKey.length; i++) {
                if (!unknownKey[i] || perKey[i] == 0) continue;
                String d = describe(blob.palette.get(i), w, is1710);
                long[] v = UNKNOWN.computeIfAbsent(d, k -> new long[2]);
                synchronized (v) {
                    v[0] += perKey[i];
                    v[1]++;
                }
                if (w != null) w.stats.add("chisels&bits bits without a 1.20.1 block (-> stone): " + d, perKey[i]);
                if (WARNED.add("unknown " + d)) {
                    RTMCore.LOGGER.warn("[RTM legacy] Chisels & Bits bits of {} have no 1.20.1 block: they become {} (summary at server stop)", d, FALLBACK);
                }
            }
        }
        // Retro fine bits (1/32..1/128) kept as they are when the C&B build has them (Chisels & Bits Retro for 1.20.1)
        CompoundTag fine = blob.fineCells > 0 && retroFine() ? fineCells(blob, map, palette, cells, counts) : null;
        if (fine != null) {
            used = 0;
            primary = 0;
            for (int i = 0; i < counts.length; i++) {
                if (counts[i] > 0) used++;
                if (i > 0 && counts[i] > 0 && (primary == 0 || counts[i] > counts[primary])) primary = i;
            }
        }
        if (used == 1 && fine == null) {
            BlockState only = counts[0] > 0 ? Blocks.AIR.defaultBlockState() : palette.get(primary);
            return new Converted(only, null, itemData(palette, cells, counts, primary, null), unknown);
        }

        // ---- C&B storage (palette order kept; unused entries are dropped by C&B on load; bits as C&B 1.20.1 saves them)
        CompoundTag storage = new CompoundTag();
        ListTag pal = new ListTag();
        for (BlockState s : palette) pal.add(info(s));
        storage.put("palette", pal);
        storage.put("data", new ByteArrayTag(LegacyCnbBlob.packModernBytes(cells, palette.size())));
        if (fine != null) storage.put(RETRO_FINE_KEY, fine);

        // the complete statistics C&B itself saves (LegacyCnbStatistics): C&B loads the block like one of its own, no
        // recalculation, and its first update packet already carries the collision bits
        CompoundTag stats = LegacyCnbStatistics.build(palette, modernOrder(cells), LegacyChiselsAndBits::info);

        CompoundTag inner = new CompoundTag();
        inner.put("chiseledData", storage);
        inner.put("statistics", stats);
        return new Converted(null, versioned(compressed(inner)), itemData(palette, cells, counts, primary, fine), unknown);
    }

    // ================================================================== Retro fine bits

    /** C&amp;B Retro for 1.20.1: storage tag of the fine cells ({@code FineCells.NBT_KEY}) */
    static final String RETRO_FINE_KEY = "retro_fine";
    private static Boolean retroFine;

    /**
     * Is the installed C&amp;B the Retro build with fine bits (Chisels &amp; Bits Retro for 1.20.1, 20.1.20-retro)? Looked
     * up at run time (no compile dependency); upstream C&amp;B gets the most common bit of every 1/16 cell.
     */
    static boolean retroFine() {
        Boolean b = retroFine;
        if (b != null) return b;
        try {
            Class.forName("mod.chiselsandbits.retro.fine.FineCells", false, LegacyChiselsAndBits.class.getClassLoader());
            b = true;
        } catch (ClassNotFoundException | LinkageError ex) {
            b = false;
        }
        if (b) RTMCore.LOGGER.info("[RTM legacy] Chisels & Bits Retro found: fine bits (1/32 - 1/128) and text templates of old worlds are kept");
        retroFine = b;
        return b;
    }

    /**
     * The fine cells as C&amp;B Retro for 1.20.1 saves them ({@code FineCells.serializeNBT}: {@code {sub: byte, palette:
     * [BlockInformation], cells: int[] (cell x * 256 + y * 16 + z), data: byte[] (s^3 palette indices per cell, bit
     * (lx * s + ly) * s + lz)}}). Its invariant: the 1/16 value of a split cell is its most common non-air bit, a cell
     * of one state is not split. {@code cells} / {@code counts} (1.12 cell order, new palette) are corrected to that.
     * Null when no cell stays split.
     */
    private static CompoundTag fineCells(LegacyCnbBlob blob, int[] map, List<BlockState> palette, int[] cells, int[] counts) {
        int s = blob.subdivision, s3 = s * s * s;
        int[][] modern = blob.modernFine(map);
        // fine palette: new palette indices -> fine palette byte (air first)
        int[] finePal = new int[palette.size()];
        java.util.Arrays.fill(finePal, -1);
        List<Integer> fineOrder = new ArrayList<>();
        finePal[0] = 0;
        fineOrder.add(0);
        List<Integer> index = new ArrayList<>();
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        int[] count = new int[palette.size()];
        for (int c = 0; c < LegacyCnbBlob.CELLS; c++) {
            int[] bits = modern[c];
            if (bits == null) continue;
            java.util.Arrays.fill(count, 0);
            for (int b : bits) count[b]++;
            int distinct = 0, main = 0;
            for (int i = 0; i < count.length; i++) {
                if (count[i] == 0) continue;
                distinct++;
                if (i != 0 && (main == 0 || count[i] > count[main])) main = i;
            }
            int x = c >> 8, y = c >> 4 & 15, z = c & 15, old = x | y << 4 | z << 8;
            int value = distinct == 1 ? bits[0] : main;
            counts[cells[old]]--;
            cells[old] = value;
            counts[value]++;
            if (distinct == 1) continue;
            index.add(c);
            for (int b : bits) {
                if (finePal[b] < 0) {
                    finePal[b] = fineOrder.size();
                    fineOrder.add(b);
                }
                data.write(finePal[b]);
            }
        }
        if (index.isEmpty()) return null;
        if (fineOrder.size() > 256) throw new IllegalStateException("more than 256 fine states");
        CompoundTag t = new CompoundTag();
        t.putByte("sub", (byte) s);
        ListTag pal = new ListTag();
        for (int p : fineOrder) pal.add(info(palette.get(p)));
        t.put("palette", pal);
        t.putIntArray("cells", index.stream().mapToInt(Integer::intValue).toArray());
        byte[] d = data.toByteArray();
        if (d.length != index.size() * s3) throw new IllegalStateException("fine data size");
        t.putByteArray("data", d);
        return t;
    }

    /** 1.12 cell order ({@code x | y << 4 | z << 8}) -&gt; C&amp;B 1.20.4 order ({@code x * 256 + y * 16 + z}) */
    static int[] modernOrder(int[] cells) {
        int[] m = new int[LegacyCnbBlob.CELLS];
        for (int x = 0; x < 16; x++) {
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) m[x * 256 + y * 16 + z] = cells[x | y << 4 | z << 8];
            }
        }
        return m;
    }

    /**
     * item stack form: {@code tag.chiseledData} of {@code chiselsandbits:chiseled_block} (statistics keys differ; the same
     * {@code {version, data}} wrapper: SingleBlockMultiStateItemStack reads it with a VersionedStorageEngine too)
     */
    private static CompoundTag itemData(List<BlockState> palette, int[] cells, int[] counts, int primary, CompoundTag fine) {
        CompoundTag storage = new CompoundTag();
        ListTag pal = new ListTag();
        for (BlockState s : palette) pal.add(info(s));
        storage.put("palette", pal);
        storage.put("data", new ByteArrayTag(LegacyCnbBlob.packModernBytes(cells, palette.size())));
        if (fine != null) storage.put(RETRO_FINE_KEY, fine);
        CompoundTag stats = new CompoundTag();
        stats.put("primaryState", info(palette.get(primary)));
        stats.put("blockStates", stateCounts(palette, counts));
        CompoundTag inner = new CompoundTag();
        inner.put("chiseledData", storage);
        inner.put("statistics", stats);
        return versioned(compressed(inner));
    }

    private static ListTag stateCounts(List<BlockState> palette, int[] counts) {
        ListTag list = new ListTag();
        for (int i = 1; i < palette.size(); i++) {
            if (counts[i] == 0) continue;
            CompoundTag t = new CompoundTag();
            t.put("block_information", info(palette.get(i)));
            t.putInt("count", counts[i]);
            list.add(t);
        }
        return list;
    }

    /** C&B {@code BlockInformation}: {@code {state: <BlockState.CODEC as compact json>}} (no variant) */
    static CompoundTag info(BlockState s) {
        JsonElement json = BlockState.CODEC.encodeStart(JsonOps.INSTANCE, s).result()
                .orElseThrow(() -> new IllegalStateException("cannot encode " + s));
        CompoundTag t = new CompoundTag();
        t.putString("state", GSON.toJson(json));
        return t;
    }

    /**
     * C&amp;B {@code VersionedStorageEngine.serializeNBTInto}: {@code {version: 0, data: <the storage handler's tag>}}.
     * Without it C&amp;B warns "did not contain a versioned storage data entry", reads {@code data} (the byte array of the
     * compressed tag) as an empty compound ("Received uncompressed data", "does not contain the required data ... NBT: {}"),
     * loads an empty block and turns it into air.
     */
    static CompoundTag versioned(CompoundTag handlerTag) {
        CompoundTag t = new CompoundTag();
        t.putInt("version", STORAGE_VERSION);
        t.put("data", handlerTag);
        return t;
    }

    /** C&B {@code LZ4DataCompressionUtils.compress}: {@code {compressed: 1b, data: <LZ4 frame of the NBT>}} */
    static CompoundTag compressed(CompoundTag inner) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            NbtIo.write(inner, out);
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
        CompoundTag t = new CompoundTag();
        t.putBoolean("compressed", true);
        t.putByteArray("data", LegacyCnbBlob.lz4Frame(bytes.toByteArray()));
        return t;
    }

    // ================================================================== bit states

    /** the block id and metadata of a numeric palette key */
    private record BitBlock(int id, int meta) {
        /** 1.12 numbers from 0x10000 up are those JustEnoughIDs gives to blocks with an id above 4095 */
        static BitBlock of(int stateId, boolean is1710) {
            if (is1710) return new BitBlock(stateId & 0xFFFF, stateId >>> 16 & 15);
            if ((stateId & 0xFFFF0000) != 0) return new BitBlock(stateId >>> 4, stateId & 15);
            return new BitBlock(stateId & 0xFFF, stateId >>> 12);
        }
    }

    /** 1.20.4 state of an old palette key, null when there is none (air is AIR) */
    static BlockState state(Object key, LegacyWorld w, boolean is1710, String source) {
        if (LegacyCnbBlob.isAir(key)) return Blocks.AIR.defaultBlockState();
        if (key instanceof Integer sid) {
            BitBlock b = BitBlock.of(sid, is1710);
            int id = b.id(), meta = b.meta();
            if (id == 0) return Blocks.AIR.defaultBlockState();
            if (w == null) return null; // numeric ids need the world's id table
            String name = w.blockName(id);
            if (name == null) return null;
            if (w.blockKind(id) == LegacyWorld.VANILLA && id < 256) return LegacyBlocks.toState(id, meta);
            return byName(name, meta, is1710, source);
        }
        if (key instanceof LegacyCnbBlob.Named n) {
            if (n.meta() >= 0) return byName(n.name(), n.meta(), is1710, source);
            if (n.name().startsWith("minecraft:")) {
                BlockState s = vanillaByProperties(n.name(), n.properties());
                if (s != null) return s;
            }
            return byName(n.name(), 0, is1710, source);
        }
        return null;
    }

    /** an old palette key without a 1.20.1 state ({@link #state} null) that a mapping converts once its mod is installed: that block, or null */
    static String waitingTarget(Object key, LegacyWorld w, boolean is1710, String source) {
        String name;
        int meta;
        if (key instanceof Integer sid) {
            BitBlock b = BitBlock.of(sid, is1710);
            meta = b.meta();
            name = w != null ? w.blockName(b.id()) : null;
        } else if (key instanceof LegacyCnbBlob.Named n) {
            name = n.name();
            meta = Math.max(n.meta(), 0);
        } else {
            return null;
        }
        if (name == null || name.startsWith("minecraft:") || LegacyIds.isRtmName(name)) return null;
        return LegacyMappings.waitingTarget(name, meta, source);
    }

    /** a block by its old registry name and metadata (the world converter's rules) */
    private static BlockState byName(String name, int meta, boolean is1710, String source) {
        if (name.equals("minecraft:air")) return Blocks.AIR.defaultBlockState();
        if (name.startsWith("minecraft:")) {
            LegacyBlocks.LegacyBlock b = LegacyBlocks.byName(name);
            return b != null ? LegacyBlocks.toState(b.id, meta) : null;
        }
        if (LegacyIds.isRtmName(name)) {
            String port = LegacyIds.blockName(name, is1710);
            if (port == null || LegacyIds.DROP.equals(port) || !BuiltInRegistries.BLOCK.containsKey(new ResourceLocation(port))) return null;
            BlockState s = LegacyIds.blockState(port, name, meta, is1710);
            return s.isAir() ? null : s;
        }
        LegacyModContent.Target t = LegacyModContent.blockTarget(name, meta);
        if (t != null) {
            BlockState s = t.resolve(meta);
            if (s != null && !s.isAir()) return s;
        }
        LegacyMappings.Mapping mp = LegacyMappings.find(LegacyMappings.Kind.BLOCK, name, meta, source, null);
        if (mp != null && BuiltInRegistries.BLOCK.containsKey(mp.target)) {
            BlockState s = LegacyMappings.blockState(mp, meta);
            if (s != null && !s.isAir()) return s;
        }
        return null;
    }

    private static final Map<String, BlockState> BY_PROPERTIES = new ConcurrentHashMap<>();

    /**
     * a vanilla 1.12 block state ({@code minecraft:stone} + {@code variant=granite}) through the vanilla flattening
     * table (the old state strings it lists), then the later datafixes; null when the table does not know it
     */
    static BlockState vanillaByProperties(String name, Map<String, String> props) {
        String key = name + props;
        BlockState cached = BY_PROPERTIES.get(key);
        if (cached != null) return cached.isAir() && !name.equals("minecraft:air") ? null : cached;
        CompoundTag old = new CompoundTag();
        old.putString("Name", name);
        if (!props.isEmpty()) {
            CompoundTag p = new CompoundTag();
            // the table's keys are sorted like the 1.12 state strings: insertion order does not matter for equals
            for (Map.Entry<String, String> e : new LinkedHashMap<>(props).entrySet()) p.putString(e.getKey(), e.getValue());
            old.put("Properties", p);
        }
        Dynamic<?> in = new Dynamic<>(NbtOps.INSTANCE, old);
        Dynamic<?> flat = BlockStateData.upgradeBlockStateTag(in);
        BlockState s = null;
        if (flat != in && flat.getValue() instanceof Tag) {
            @SuppressWarnings("unchecked")
            Dynamic<Tag> d = (Dynamic<Tag>) flat;
            Dynamic<Tag> now = DataFixers.getDataFixer().update(References.BLOCK_STATE, d, LegacyWorld.FLATTENING_DATA_VERSION,
                    SharedConstants.getCurrentVersion().getDataVersion().getVersion());
            if (now.getValue() instanceof CompoundTag c) {
                ResourceLocation rl = ResourceLocation.tryParse(c.getString("Name"));
                if (rl != null && BuiltInRegistries.BLOCK.containsKey(rl)) s = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), c);
            }
        }
        BY_PROPERTIES.put(key, s != null ? s : Blocks.AIR.defaultBlockState());
        return s;
    }

    // ================================================================== items

    /** placeholder item stacks of C&B items ({@code tag.Legacy = {Name, Meta, Source, Tag}}), null when not ours */
    static ItemStack restoreItem(ItemStack stack) {
        CompoundTag legacy = stack.getTag() != null ? stack.getTag().getCompound(LegacyConverter.PLACEHOLDER_KEY) : null;
        if (legacy == null) return null;
        String name = legacy.getString(LegacyConverter.PLACEHOLDER_KEY_NAME);
        int c = name.indexOf(':');
        if (c < 0) return null;
        String ns = name.substring(0, c).toLowerCase(java.util.Locale.ROOT), path = name.substring(c + 1);
        if (!ns.equals(NAMESPACES[0]) && !ns.equals(NAMESPACES[1])) return null;
        String source = legacy.getString("Source");
        CompoundTag tag = legacy.contains("Tag", Tag.TAG_COMPOUND) ? legacy.getCompound("Tag") : new CompoundTag();
        MinecraftServer s = server;
        LegacyWorld w = s != null ? world(s) : null;
        boolean is1710 = w != null ? w.is1710() : "1.7.10".equals(source);

        String simple = SIMPLE_ITEMS.get(path);
        if (simple != null) return stack(new ResourceLocation(MODID, simple), stack.getCount(), null);
        // Retro text tool / text templates: only C&B Retro for 1.20.1 has them (stack() is null without the item)
        if (path.equals("text_tool")) return retroFine() ? stack(TEXT_TOOL_ITEM, stack.getCount(), null) : null;
        if (path.equals("text_template")) return retroFine() && s != null ? restoreTextTemplate(s, tag, w, source, stack.getCount()) : null;
        if (path.equals("block_bit")) {
            if (!tag.contains("id", Tag.TAG_ANY_NUMERIC)) return null;
            BlockState st = state(tag.getInt("id"), w, is1710, source);
            if (st == null || st.isAir()) return null;
            CompoundTag t = new CompoundTag();
            t.put("block_information", info(st));
            return stack(BIT_ITEM, stack.getCount(), t);
        }
        if (path.toLowerCase(java.util.Locale.ROOT).startsWith("chiseled_")) {
            CompoundTag te = tag.contains("BlockEntityTag", Tag.TAG_COMPOUND) ? tag.getCompound("BlockEntityTag") : tag;
            Converted conv = convert(te, w, source);
            if (conv == null || conv.waiting != null) return null;
            if (conv.single != null) {
                if (conv.single.isAir()) return null;
                Item item = conv.single.getBlock().asItem();
                if (item != net.minecraft.world.item.Items.AIR) return new ItemStack(item, stack.getCount());
            }
            CompoundTag t = new CompoundTag();
            t.put("chiseledData", conv.itemData);
            return stack(CHISELED_ITEM, stack.getCount(), t);
        }
        return null;
    }

    // ================================================================== Retro text templates

    static final ResourceLocation TEXT_TOOL_ITEM = new ResourceLocation(MODID, "text_tool");
    static final ResourceLocation TEXT_TEMPLATE_ITEM = new ResourceLocation(MODID, "text_template");
    /** "CBTX"; old worlds formats 1 / 2 (blocks = old voxel blobs), C&amp;B Retro for 1.20.1 format 3 (blocks = storage NBT) */
    static final int TEXT_MAGIC = 0x43425458, TEXT_FORMAT = 3;
    /** old template folders in the world save: 1.12.2 Retro, 1.7.10 Retro; and the 1.20.1 one */
    private static final String[] OLD_TEXT_DIRS = {"chiselsandbits/text", "chiselsandbitsretro/text"};
    private static final String TEXT_DIR = "chiselsandbits/text";

    /**
     * An old text template item ({@code {id, sx, sy, sz, sub, engrave, label}}, the template itself in the world save as
     * {@code <dir>/<id>.cbtx}): the template is converted block by block like chiseled blocks (fine bits kept), saved in
     * C&amp;B Retro for 1.20.1's format under its new id and the item points at it. Null (placeholder stays) when the old
     * file is missing or unreadable, or some bits wait for their mod.
     */
    static ItemStack restoreTextTemplate(MinecraftServer s, CompoundTag tag, LegacyWorld w, String source, int count) {
        String oldId = tag.getString("id");
        if (!oldId.matches("[0-9a-f]{40}") || !BuiltInRegistries.ITEM.containsKey(TEXT_TEMPLATE_ITEM)) return null;
        Path root = s.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        try {
            String id = TEXT_IDS.get(oldId);
            if (id == null) {
                Path old = null;
                for (String d : OLD_TEXT_DIRS) {
                    Path f = root.resolve(d).resolve(oldId + ".cbtx");
                    if (Files.isRegularFile(f)) old = f;
                }
                if (old == null) {
                    if (WARNED.add("text " + oldId)) RTMCore.LOGGER.warn("[RTM legacy] Chisels & Bits text template {} is not in the world save: the item stays a placeholder", oldId);
                    return null;
                }
                byte[] converted = convertTextTemplate(Files.readAllBytes(old), w, source);
                if (converted == null) return null;
                id = sha1(converted);
                Path f = root.resolve(TEXT_DIR).resolve(id + ".cbtx");
                if (!Files.isRegularFile(f)) {
                    Files.createDirectories(f.getParent());
                    Files.write(f, converted);
                }
                TEXT_IDS.put(oldId, id);
                if (w != null) w.stats.inc("chisels&bits text templates converted");
            }
            CompoundTag t = new CompoundTag();
            for (String k : new String[]{"sx", "sy", "sz", "sub"}) t.putInt(k, tag.getInt(k));
            t.putString("id", id);
            t.putBoolean("engrave", tag.getBoolean("engrave"));
            t.putString("label", tag.getString("label"));
            return stack(TEXT_TEMPLATE_ITEM, count, t);
        } catch (IOException | RuntimeException ex) {
            if (WARNED.add("text " + ex)) RTMCore.LOGGER.warn("[RTM legacy] Chisels & Bits text template {} could not be converted: {}", oldId, ex.toString());
            return null;
        }
    }

    /** old template id -&gt; new template id, this server run */
    private static final Map<String, String> TEXT_IDS = new ConcurrentHashMap<>();

    /**
     * Old template file (format 1 / 2: int magic, byte format, short sx, sy, sz, byte sub, boolean engrave (format 2),
     * UTF label, per block int length + old voxel blob ({@code X} form)) to C&amp;B Retro for 1.20.1's (format 3, same
     * header, blocks = gzip NBT of the C&amp;B storage {palette, data, retro_fine}). Null when some bits wait for their mod.
     */
    static byte[] convertTextTemplate(byte[] data, LegacyWorld w, String source) throws IOException {
        java.io.DataInputStream in = new java.io.DataInputStream(new java.io.ByteArrayInputStream(data));
        if (in.readInt() != TEXT_MAGIC) throw new IOException("not a text template");
        int format = in.readByte();
        if (format < 1 || format > 2) throw new IOException("text template format " + format);
        int sx = in.readShort(), sy = in.readShort(), sz = in.readShort();
        int sub = in.readByte();
        boolean engrave = format >= 2 && in.readBoolean();
        String label = in.readUTF();
        if (sx < 1 || sy < 1 || sz < 1 || (long) sx * sy * sz > 4096) throw new IOException("text template size " + sx + "x" + sy + "x" + sz);
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        DataOutputStream o = new DataOutputStream(bo);
        o.writeInt(TEXT_MAGIC);
        o.writeByte(TEXT_FORMAT);
        o.writeShort(sx);
        o.writeShort(sy);
        o.writeShort(sz);
        o.writeByte(sub);
        o.writeBoolean(engrave);
        o.writeUTF(label);
        for (int i = 0; i < sx * sy * sz; i++) {
            int len = in.readInt();
            if (len < 0 || len > (1 << 20)) throw new IOException("text template block " + i + ": " + len + " bytes");
            byte[] blob = new byte[len];
            in.readFully(blob);
            CompoundTag storage = null;
            if (len > 0) {
                CompoundTag te = new CompoundTag();
                te.putByteArray("X", blob);
                Converted c = convert(te, w, source);
                if (c == null) throw new IOException("text template block " + i + " unreadable");
                if (c.waiting != null) {
                    logWaiting(c);
                    return null;
                }
                if (c.single == null || !c.single.isAir()) {
                    try {
                        CompoundTag inner = ownStorage(c.itemData);
                        if (inner == null) inner = readStorage(c.itemData);
                        storage = inner != null ? inner.getCompound("chiseledData") : null;
                    } catch (ReflectiveOperationException ex) {
                        throw new IOException(ex);
                    }
                    if (storage == null) throw new IOException("text template block " + i + " not converted");
                }
            }
            if (storage == null) {
                o.writeInt(0);
            } else {
                ByteArrayOutputStream nbt = new ByteArrayOutputStream();
                NbtIo.writeCompressed(storage, nbt);
                o.writeInt(nbt.size());
                nbt.writeTo(o);
            }
        }
        o.close();
        return bo.toByteArray();
    }

    private static String sha1(byte[] data) {
        try {
            StringBuilder sb = new StringBuilder();
            for (byte b : java.security.MessageDigest.getInstance("SHA-1").digest(data)) sb.append(String.format("%02x", b & 0xff));
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static ItemStack stack(ResourceLocation id, int count, CompoundTag tag) {
        if (!BuiltInRegistries.ITEM.containsKey(id)) return null;
        ItemStack r = new ItemStack(BuiltInRegistries.ITEM.get(id), count);
        if (tag != null) r.setTag(tag);
        return r;
    }

    // ================================================================== unknown bits

    /** old block (as {@link #describe}d) -> {bits, blocks} that became {@link #FALLBACK} since the server started */
    private static final Map<String, long[]> UNKNOWN = new ConcurrentHashMap<>();

    /** an old palette key for logs: {@code rojiuramod:tatami_double_old:4 (#17064)} (numeric keys with their id table name) */
    static String describe(Object key, LegacyWorld w, boolean is1710) {
        if (key instanceof Integer sid) {
            BitBlock b = BitBlock.of(sid, is1710);
            int id = b.id(), meta = b.meta();
            String name = w != null ? w.blockName(id) : null;
            return (name != null ? name : "id " + id) + ":" + meta + " (#" + sid + ")";
        }
        return String.valueOf(key);
    }

    /** the old blocks whose bits became stone (top 20 by bits), once per call when there are any */
    static void logUnknownSummary() {
        if (UNKNOWN.isEmpty()) return;
        List<Map.Entry<String, long[]>> l = new ArrayList<>(UNKNOWN.entrySet());
        l.sort((a, b) -> Long.compare(b.getValue()[0], a.getValue()[0]));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(20, l.size()); i++) {
            long[] v = l.get(i).getValue();
            sb.append("\n  ").append(v[0]).append(" bits in ").append(v[1]).append(" blocks: ").append(l.get(i).getKey());
        }
        RTMCore.LOGGER.warn("[RTM legacy] Chisels & Bits bits whose old block has no 1.20.1 block (they became {}): {} old blocks{}{}",
                FALLBACK, l.size(), l.size() > 20 ? ", top 20" : "", sb);
    }

    // ================================================================== redo (0.0.20-alpha restored blocks)

    /** the old chiseled block names this restorer handles */
    private static final Set<String> NAMES = ConcurrentHashMap.newKeySet();
    private static volatile boolean enabled;
    /** dimension -> chunks (ChunkPos.toLong) holding archived entries the broken restorer left; null until scanned */
    private static volatile Map<ResourceKey<Level>, Set<Long>> redo;
    private static int redoLogged;
    /** blocks restored again since the server started (redo command report) */
    static int redoneTotal;

    /** an archived store entry ({X, Y, Z, Name, Meta, Source, TileEntity, Reason, Time}) of a block 0.0.20-alpha emptied */
    static boolean isBroken(CompoundTag a) {
        return BROKEN_REASON.equals(a.getString("Reason")) && !a.contains(REDO_KEY) && NAMES.contains(a.getString("Name"))
                && a.contains("TileEntity", Tag.TAG_COMPOUND);
    }

    /** server started: the broken entries of the store's archives, read off the server thread (no chunk is loaded) */
    private static void scanBroken(MinecraftServer s) {
        redo = null;
        redoLogged = 0;
        Path root = s.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        if (!Files.isDirectory(root.resolve(LegacyPlaceholderStore.DIR))) {
            redo = new ConcurrentHashMap<>();
            return;
        }
        Thread t = new Thread(() -> {
            Map<ResourceKey<Level>, Set<Long>> m = new ConcurrentHashMap<>();
            int[] n = {0, 0, 0};
            try {
                LegacyPlaceholderStore.visitArchived(root, (dim, a) -> {
                    int kind = isBroken(a) ? 0 : needsStatisticsCheck(a) ? 1 : needsBitsCheck(a) ? 2 : -1;
                    if (kind < 0) return;
                    m.computeIfAbsent(dim, k -> ConcurrentHashMap.newKeySet()).add(ChunkPos.asLong(a.getInt("X") >> 4, a.getInt("Z") >> 4));
                    n[kind]++;
                });
            } catch (IOException | RuntimeException ex) {
                RTMCore.LOGGER.error("[RTM legacy] reading the placeholder archives for Chisels & Bits blocks to restore again failed", ex);
            }
            s.execute(() -> {
                if (server != s) return;
                redo = m;
                if (n[0] + n[1] + n[2] == 0) return;
                int chunks = m.values().stream().mapToInt(Set::size).sum();
                if (n[0] > 0) RTMCore.LOGGER.warn("[RTM legacy] {} Chisels & Bits blocks that RTM 0.0.20-alpha restored with wrong data (C&B emptied them): "
                        + "they are restored again from the archived originals as their chunks load, or all at once with "
                        + "/rtm legacy redo chiselsandbits (only where the block is still air / the broken block)", n[0]);
                if (n[1] > 0) RTMCore.LOGGER.info("[RTM legacy] {} Chisels & Bits blocks that RTM 0.0.20.1-alpha restored: their statistics "
                        + "(collision, light) are checked once as their chunks load and completed where C&B did not save its own", n[1]);
                if (n[2] > 0) RTMCore.LOGGER.warn("[RTM legacy] {} Chisels & Bits blocks that RTMR up to 0.3.6 restored with bits C&B for 1.20.1 "
                        + "could not read (outline only, no texture): they are restored again from the archived originals as their "
                        + "chunks load, or all at once with /rtm legacy redo chiselsandbits (only blocks that are still empty)", n[2]);
                RTMCore.LOGGER.info("[RTM legacy] Chisels & Bits blocks to look at again: {} chunks", chunks);
                for (ServerLevel level : s.getAllLevels()) {
                    for (ChunkPos cp : LegacyRestore.loadedChunks(level)) {
                        if (level.hasChunk(cp.x, cp.z)) redoChunk(level, cp);
                    }
                }
            });
        }, "RTM legacy C&B archive scan");
        t.setDaemon(true);
        t.start();
    }

    /** the chunks still to redo as {dimension, ChunkPos} ({@code /rtm legacy redo chiselsandbits}); null before the scan */
    static List<Object[]> redoChunks() {
        Map<ResourceKey<Level>, Set<Long>> m = redo;
        if (!enabled || m == null) return null;
        List<Object[]> out = new ArrayList<>();
        m.forEach((dim, set) -> {
            for (long l : set) out.add(new Object[]{dim, new ChunkPos(l)});
        });
        return out;
    }

    static boolean isEnabled() {
        return enabled;
    }

    /**
     * Restores again the blocks of a loaded chunk that the broken 0.0.20-alpha restorer set as chiseled blocks without the
     * version wrapper (C&amp;B loaded them empty and set air): from the archived original tile entity, only where the block
     * is still air or a chiseled block with that broken data (never over anything placed since), and only blocks that
     * become chiseled blocks (single-state blocks were set as plain blocks, correctly). The archived entry gets
     * {@code Redo} = the result, so each is looked at once. Returns the number restored.
     */
    static int redoChunk(ServerLevel level, ChunkPos cp) {
        Map<ResourceKey<Level>, Set<Long>> m = redo;
        if (m == null || m.isEmpty()) return 0;
        Set<Long> set = m.get(level.dimension());
        if (set == null || !set.remove(cp.toLong())) return 0;
        if (!BuiltInRegistries.BLOCK.containsKey(CHISELED_BLOCK) || !defaultBitSize()) return 0;
        Block chiseled = BuiltInRegistries.BLOCK.get(CHISELED_BLOCK);
        LegacyWorld w = world(level.getServer());
        int n = 0;
        for (CompoundTag a : LegacyPlaceholderStore.archived(level, cp)) {
            if (!isBroken(a)) {
                if (needsStatisticsCheck(a)) {
                    BlockPos pos = new BlockPos(a.getInt("X"), a.getInt("Y"), a.getInt("Z"));
                    String result = checkStatistics(level, pos);
                    LegacyPlaceholderStore.markArchived(level, pos, a.getString("Reason"), STATS_KEY, result);
                    if (w != null) w.stats.inc("chisels&bits 0.0.20.1-alpha blocks, statistics: " + (result.startsWith("skipped") ? "skipped" : result));
                } else if (needsBitsCheck(a)) {
                    BlockPos pos = new BlockPos(a.getInt("X"), a.getInt("Y"), a.getInt("Z"));
                    String result = checkBits(level, pos, a, w, chiseled);
                    // null: some bits wait for their mod; looked at again after the next start
                    if (result == null) continue;
                    LegacyPlaceholderStore.markArchived(level, pos, RESTORED_V3_REASON, BITS_KEY, result);
                    if (result.equals("restored again")) {
                        n++;
                        redoneTotal++;
                    }
                    if (w != null) w.stats.inc("chisels&bits blocks restored up to 0.3.6, bits: " + (result.startsWith("skipped") ? "skipped" : result));
                }
                continue;
            }
            BlockPos pos = new BlockPos(a.getInt("X"), a.getInt("Y"), a.getInt("Z"));
            String result;
            Converted c = convert(a.getCompound("TileEntity"), w, a.getString("Source"));
            if (c != null && c.waiting != null) {
                // some bits wait for their mod: left as it is (not marked), looked at again after the next start
                logWaiting(c);
                continue;
            }
            if (c == null) {
                result = "skipped: unreadable data";
            } else if (c.single != null) {
                result = "skipped: plain block (restored correctly before)";
            } else {
                BlockState now = level.getBlockState(pos);
                boolean broken = now.isAir() || now.is(chiseled) && brokenBlockEntity(level.getBlockEntity(pos));
                if (!broken) {
                    result = "skipped: changed since (" + BuiltInRegistries.BLOCK.getKey(now.getBlock()) + ")";
                } else if (place(level, pos, c)) {
                    result = "restored again";
                    n++;
                    redoneTotal++;
                } else {
                    result = "skipped: no block entity";
                }
            }
            LegacyPlaceholderStore.markArchived(level, pos, BROKEN_REASON, REDO_KEY, result);
            // restored again by this version: complete statistics, nothing to check later
            if (result.equals("restored again")) LegacyPlaceholderStore.markArchived(level, pos, BROKEN_REASON, STATS_KEY, "complete");
            if (w != null) w.stats.inc("chisels&bits 0.0.20-alpha blocks: " + (result.startsWith("skipped: changed") ? "skipped: changed since" : result));
        }
        if (n > 0 && redoLogged++ < 20) RTMCore.LOGGER.info("[RTM legacy] {} Chisels & Bits blocks restored again in chunk {}", n, cp);
        return n;
    }

    /** an archived entry of a block RTMR up to 0.3.6 restored (bits in C&amp;B 1.20.4's form) and not looked at since ({@link #checkBits}) */
    static boolean needsBitsCheck(CompoundTag a) {
        return RESTORED_V3_REASON.equals(a.getString("Reason")) && !a.contains(BITS_KEY) && NAMES.contains(a.getString("Name"))
                && a.contains("TileEntity", Tag.TAG_COMPOUND);
    }

    /**
     * A block RTMR up to 0.3.6 restored: where it is still a chiseled block without bits whose statistics count bits (what
     * C&amp;B for 1.20.1 made of the long array), it is restored again from the archived original. Anything else (a player
     * chiseled or replaced it since, single-state blocks set as plain blocks) stays. Returns the result for the archive
     * ({@code Bits}), null when some bits wait for their mod.
     */
    static String checkBits(ServerLevel level, BlockPos pos, CompoundTag a, LegacyWorld w, Block chiseled) {
        BlockState now = level.getBlockState(pos);
        if (!now.is(chiseled)) return "skipped: no chiseled block (" + BuiltInRegistries.BLOCK.getKey(now.getBlock()) + ")";
        String empty = emptyBits(level.getBlockEntity(pos));
        if (empty != null) return empty;
        Converted c = convert(a.getCompound("TileEntity"), w, a.getString("Source"));
        if (c != null && c.waiting != null) {
            logWaiting(c);
            return null;
        }
        if (c == null) return "skipped: unreadable data";
        if (c.single != null) return "skipped: plain block";
        return place(level, pos, c) ? "restored again" : "skipped: no block entity";
    }

    /**
     * null when the chiseled block entity has no bits C&amp;B can read while its statistics count some: still the long
     * array RTMR wrote (C&amp;B keeps the loaded tag until it saves its own) or C&amp;B's own save of that (no data, air
     * palette). Otherwise the result for the archive ("ok": it has bits).
     */
    private static String emptyBits(BlockEntity be) {
        if (be == null) return "skipped: no block entity";
        try {
            CompoundTag inner = readStorage(be.saveWithoutMetadata());
            if (inner == null) return "skipped: unreadable data";
            CompoundTag stored = inner.getCompound("chiseledData");
            if (inner.getCompound("statistics").getInt("blockCount") <= 0) return "ok";
            if (stored.contains("data", Tag.TAG_LONG_ARRAY)) return null;
            if (stored.getByteArray("data").length > 0) return "ok";
            ListTag pal = stored.getList("palette", Tag.TAG_COMPOUND);
            for (int i = 0; i < pal.size(); i++) {
                JsonElement json = com.google.gson.JsonParser.parseString(pal.getCompound(i).getString("state"));
                BlockState s = BlockState.CODEC.parse(JsonOps.INSTANCE, json).result().orElse(null);
                if (s == null || !s.isAir()) return "ok";
            }
            return null;
        } catch (IOException | RuntimeException | ReflectiveOperationException | LinkageError ex) {
            if (WARNED.add("bits " + ex)) RTMCore.LOGGER.warn("[RTM legacy] Chisels & Bits block entity could not be checked: {}", ex.toString());
            return "skipped: " + ex.getClass().getSimpleName();
        }
    }

    /**
     * an archived entry of a block 0.0.20.1-alpha restored (or restored again) with incomplete statistics and not checked
     * since ({@link #checkStatistics})
     */
    static boolean needsStatisticsCheck(CompoundTag a) {
        if (a.contains(STATS_KEY) || !NAMES.contains(a.getString("Name"))) return false;
        String reason = a.getString("Reason");
        return RESTORED_V2_REASON.equals(reason) || BROKEN_REASON.equals(reason) && "restored again".equals(a.getString(REDO_KEY));
    }

    /**
     * Checks the chiseled block entity at {@code pos} that 0.0.20.1-alpha restored: its saved statistics must be what C&amp;B
     * computes from its bits ({@link LegacyCnbStatistics}; C&amp;B normally saved its own after recalculating, also after a
     * player edited the block). Where they are not (still RTM's incomplete ones, or a stale save), the block entity is set
     * again with the same bits and complete statistics. Returns the result for the archive ({@code Stats}).
     */
    static String checkStatistics(ServerLevel level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null || !CHISELED_BLOCK_ENTITY.equals(String.valueOf(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType())))) {
            return "skipped: no chiseled block (" + BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()) + ")";
        }
        CompoundTag inner;
        List<BlockState> palette = new ArrayList<>();
        int[] cells;
        try {
            inner = readStorage(be.saveWithoutMetadata());
            if (inner == null) return "skipped: unreadable data";
            ListTag pal = inner.getCompound("chiseledData").getList("palette", Tag.TAG_COMPOUND);
            if (pal.isEmpty()) return "skipped: empty palette";
            for (int i = 0; i < pal.size(); i++) {
                JsonElement json = com.google.gson.JsonParser.parseString(pal.getCompound(i).getString("state"));
                BlockState s = BlockState.CODEC.parse(JsonOps.INSTANCE, json).result().orElse(null);
                if (s == null) return "skipped: unknown palette state";
                palette.add(s);
            }
            CompoundTag stored = inner.getCompound("chiseledData");
            long[] data = stored.contains("data", Tag.TAG_LONG_ARRAY) ? stored.getLongArray("data")
                    : LegacyCnbBlob.modernWords(stored.getByteArray("data"));
            cells = new int[LegacyCnbBlob.CELLS];
            for (int x = 0; x < 16; x++) {
                for (int y = 0; y < 16; y++) {
                    for (int z = 0; z < 16; z++) {
                        int v = LegacyCnbBlob.unpackModern(data, palette.size(), x, y, z);
                        if (v >= palette.size()) return "skipped: bit outside the palette";
                        cells[x * 256 + y * 16 + z] = v;
                    }
                }
            }
        } catch (IOException | RuntimeException | ReflectiveOperationException | LinkageError ex) {
            if (WARNED.add("stats " + ex)) RTMCore.LOGGER.warn("[RTM legacy] Chisels & Bits block at {} could not be checked: {}", pos, ex.toString());
            return "skipped: " + ex.getClass().getSimpleName();
        }
        CompoundTag want = LegacyCnbStatistics.build(palette, cells, LegacyChiselsAndBits::info);
        if (sameStatistics(inner.getCompound("statistics"), want)) return "ok";
        CompoundTag fixed = new CompoundTag();
        fixed.put("chiseledData", inner.getCompound("chiseledData"));
        fixed.put("statistics", want);
        return place(level, pos, new Converted(null, versioned(compressed(fixed)), null, 0)) ? "completed" : "skipped: no block entity";
    }

    /** the storage handler's NBT of item data this converter wrote (stored LZ4 blocks: no lz4-java needed), else null */
    private static CompoundTag ownStorage(CompoundTag itemData) throws IOException {
        CompoundTag d = itemData.getCompound("data");
        if (!d.contains("data", Tag.TAG_BYTE_ARRAY)) return null;
        byte[] raw = LegacyCnbBlob.lz4StoredData(d.getByteArray("data"));
        if (raw == null) return null;
        try (java.io.DataInputStream din = new java.io.DataInputStream(new java.io.ByteArrayInputStream(raw))) {
            return NbtIo.read(din, net.minecraft.nbt.NbtAccounter.UNLIMITED);
        }
    }

    /** the storage handler's NBT ({chiseledData, statistics}) of a C&amp;B block entity tag, null when it has none */
    private static CompoundTag readStorage(CompoundTag be) throws IOException, ReflectiveOperationException {
        CompoundTag d = be.contains("version", Tag.TAG_ANY_NUMERIC) ? be.getCompound("data") : be;
        if (d.contains("compressed") && !d.getBoolean("compressed")) return d.getCompound("data");
        if (!d.contains("data", Tag.TAG_BYTE_ARRAY)) return null;
        // lz4-java comes with C&B (what it reads its own data with)
        Object in = Class.forName("net.jpountz.lz4.LZ4FrameInputStream").getConstructor(java.io.InputStream.class)
                .newInstance(new java.io.ByteArrayInputStream(d.getByteArray("data")));
        try (java.io.DataInputStream din = new java.io.DataInputStream((java.io.InputStream) in)) {
            return NbtIo.read(din, net.minecraft.nbt.NbtAccounter.UNLIMITED);
        }
    }

    /** C&amp;B statistics equal to the computed ones (state counts in any order; the primary state C&amp;B picks again on load) */
    static boolean sameStatistics(CompoundTag saved, CompoundTag want) {
        for (String k : want.getAllKeys()) {
            if (k.equals("primary_block_information")) continue;
            if (!saved.contains(k)) return false;
            if (k.equals("blockStates")) {
                java.util.Set<String> a = new java.util.HashSet<>(), b = new java.util.HashSet<>();
                for (Tag t : saved.getList(k, Tag.TAG_COMPOUND)) a.add(t.toString());
                for (Tag t : want.getList(k, Tag.TAG_COMPOUND)) b.add(t.toString());
                if (!a.equals(b)) return false;
            } else if (!want.get(k).equals(saved.get(k))) {
                return false;
            }
        }
        return true;
    }

    /** a C&amp;B block entity still holding the broken 0.0.20-alpha NBT (C&amp;B keeps the loaded tag until it saves its own) */
    private static boolean brokenBlockEntity(BlockEntity be) {
        if (be == null) return true;
        CompoundTag t = be.saveWithoutMetadata();
        return !t.contains("version", Tag.TAG_ANY_NUMERIC) && t.contains("compressed");
    }

    /**
     * A chiseled block item that 0.0.20-alpha restored ({@code chiseledData} without the version wrapper) and C&amp;B has not
     * rewritten yet: the same data wrapped (nothing lost). One RTMR up to 0.3.6 restored (bits as C&amp;B 1.20.4's long
     * array, which C&amp;B for 1.20.1 reads as none): the same bits as the byte array it reads (items keep their tag, so
     * nothing is lost there either). Null for anything else. Checked wherever placeholder items are
     * ({@link LegacyRestore#restoreStack}).
     */
    static ItemStack fixBrokenItem(ItemStack stack) {
        if (!enabled || !stack.hasTag() || !stack.getTag().contains("chiseledData", Tag.TAG_COMPOUND)) return null;
        if (!CHISELED_ITEM.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()))) return null;
        CompoundTag d = stack.getTag().getCompound("chiseledData");
        if (d.contains("version", Tag.TAG_ANY_NUMERIC)) return fixLongArrayItem(stack, d);
        if (!d.contains("compressed") || !d.contains("data", Tag.TAG_BYTE_ARRAY)) return null;
        ItemStack r = stack.copy();
        r.getTag().put("chiseledData", versioned(d.copy()));
        return r;
    }

    private static ItemStack fixLongArrayItem(ItemStack stack, CompoundTag d) {
        try {
            CompoundTag inner = readStorage(d);
            if (inner == null) return null;
            CompoundTag stored = inner.getCompound("chiseledData");
            if (!stored.contains("data", Tag.TAG_LONG_ARRAY)) return null;
            stored.put("data", new ByteArrayTag(java.util.BitSet.valueOf(stored.getLongArray("data")).toByteArray()));
            ItemStack r = stack.copy();
            r.getTag().put("chiseledData", versioned(compressed(inner)));
            return r;
        } catch (IOException | RuntimeException | ReflectiveOperationException | LinkageError ex) {
            if (WARNED.add("item " + ex)) RTMCore.LOGGER.warn("[RTM legacy] Chisels & Bits item could not be checked: {}", ex.toString());
            return null;
        }
    }

    // ================================================================== helpers

    private static LegacyWorld world(MinecraftServer s) {
        LegacyWorld w = LegacyWorld.forRoot(s.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize());
        return w.isLegacy() ? w : null;
    }

    /**
     * C&amp;B's server option {@code style.bit-size} (default 1/16): the converted data is written for 16 bits per side,
     * other sizes would read it wrongly, so nothing is restored then.
     */
    private static boolean defaultBitSize() {
        Boolean b = defaultBitSize;
        if (b != null) return b;
        int side = 16;
        try {
            Class<?> c = Class.forName("mod.chiselsandbits.api.multistate.StateEntrySize");
            Object cur = c.getMethod("current").invoke(null);
            side = (Integer) c.getMethod("getBitsPerBlockSide").invoke(cur);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            RTMCore.LOGGER.debug("[RTM legacy] Chisels & Bits bit size unknown, assuming 1/16: {}", ex.toString());
        }
        b = side == 16;
        if (!b) RTMCore.LOGGER.warn("[RTM legacy] Chisels & Bits bit-size is 1/{} (not the default 1/16): old chiseled blocks are not restored", side);
        defaultBitSize = b;
        return b;
    }
}
