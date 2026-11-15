package jp.ngt.rtm.compat.world.convert;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.compat.legacy.LegacyBlocks;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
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
 * data: long[]}, statistics: <the complete statistics C&B saves, LegacyCnbStatistics>}}}}
 * (C&amp;B's VersionedStorageEngine wraps the LZ4 storage handler's tag in {@code {version, data}}; 0.0.20-alpha left that
 * wrapper out, C&amp;B read an empty storage and turned every restored block into air: {@link #redoChunk}). 0.0.20.1
 * wrote the statistics without {@code column_statistics} / {@code collision_data}: C&amp;B recalculated them, but its first
 * update packet carried an unfilled collision map and clients collided with a full block ({@link LegacyCnbStatistics});
 * blocks it restored are checked again as their chunks load ({@link #checkStatistics}). A block of one state is set as that
 * plain block, an empty one as air (what C&amp;B does when a player chisels).
 * <p>
 * Items ({@link LegacyRestore#registerItemRestorer}): chiseled block items (old {@code BlockEntityTag}) and bits
 * become {@code chiselsandbits:chiseled_block} / {@code block_bit}; chisels, the wooden wrench and the tape measure
 * their 1.20.4 items. Bit bags (their contents), prints, the bit saw, bit tanks and Retro text tools stay placeholders.
 * <p>
 * Limits: C&amp;B 1.20.4 has 1/16 bits only (server option {@code bit-size} must be the default): Retro fine bits
 * (1/32..1/128) become the most common fine bit of each 1/16 cell. Bits whose old block has no 1.20.4 equivalent
 * become {@link #FALLBACK} (logged, counted in the conversion record).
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
    static final String RESTORED_REASON = "chiselsandbits v3";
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
        if (!FabricLoader.getInstance().isModLoaded(MODID)) return;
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
        LegacyRestore.registerBlockRestorer(names, LegacyChiselsAndBits::restoreBlock);
        LegacyRestore.registerItemRestorer(LegacyChiselsAndBits::restoreItem);
        ServerLifecycleEvents.SERVER_STARTING.register(s -> server = s);
        ServerLifecycleEvents.SERVER_STARTED.register(LegacyChiselsAndBits::scanBroken);
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> logUnknownSummary());
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            server = null;
            redo = null;
            UNKNOWN.clear();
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
        BlockPos pos = e.pos();
        // archived with this version's reason first ("restored: chiselsandbits v2"); the placeholder's onRemove then
        // finds nothing left to archive
        LegacyPlaceholderStore.markRestored(level, pos, RESTORED_REASON);
        return place(level, pos, c);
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
        // C&B sends its update packet twice after loading a block entity (when the storage is synced in, and after its
        // post-load step); on a client already showing the chunk the second one replaces the palette while the first
        // one's model is still being built off-thread (C&B's "Failed to update model data ... Index 0 out of bounds"),
        // and a model built from that half-replaced storage is cached for that content (the block vanishes when its
        // chunk is shown again). Marked initialized, C&B sends only the second, complete one (what a client gets for
        // C&B's own blocks: their packets reach it with the chunk).
        markInitialized(be);
        level.setBlockEntity(be);
        return true;
    }

    private static volatile java.lang.reflect.Field initializedField;
    private static volatile boolean initializedFieldMissing;

    /** C&amp;B {@code ChiseledBlockEntity.isInitialized = true} (skips the extra update on its first sync); best effort */
    private static void markInitialized(BlockEntity be) {
        if (initializedFieldMissing) return;
        try {
            java.lang.reflect.Field f = initializedField;
            if (f == null) {
                f = be.getClass().getDeclaredField("isInitialized");
                f.setAccessible(true);
                initializedField = f;
            }
            if (f.getDeclaringClass().isInstance(be)) f.setBoolean(be, true);
        } catch (ReflectiveOperationException | RuntimeException ex) {
            initializedFieldMissing = true;
            RTMCore.LOGGER.debug("[RTM legacy] Chisels & Bits block entity without isInitialized: {}", ex.toString());
        }
    }

    /** the converted content: a single plain state, or the C&B block entity NBT (without id / position) */
    record Converted(BlockState single, CompoundTag blockEntity, CompoundTag itemData, int unknown) {
    }

    /**
     * Converts an old chiseled tile entity / item {@code BlockEntityTag} ({@code X} or {@code v} blob). Null when it
     * holds no blob or the blob cannot be read (logged; the placeholder stays).
     */
    static Converted convert(CompoundTag te, LegacyWorld w, String source) {
        LegacyCnbBlob blob;
        try {
            if (te.contains("X", Tag.TAG_BYTE_ARRAY) && te.getByteArray("X").length > 0) {
                blob = LegacyCnbBlob.decode(te.getByteArray("X"));
            } else if (te.contains("v", Tag.TAG_BYTE_ARRAY) && te.getByteArray("v").length > 0) {
                blob = LegacyCnbBlob.decodeLegacyShorts(te.getByteArray("v"));
            } else {
                return null;
            }
        } catch (IOException | RuntimeException ex) {
            if (WARNED.add("blob " + ex)) RTMCore.LOGGER.warn("[RTM legacy] unreadable Chisels & Bits data: {}", ex.toString());
            return null;
        }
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
            for (int i = 0; i < unknownKey.length; i++) {
                if (!unknownKey[i] || perKey[i] == 0) continue;
                String d = describe(blob.palette.get(i), w, is1710);
                long[] v = UNKNOWN.computeIfAbsent(d, k -> new long[2]);
                synchronized (v) {
                    v[0] += perKey[i];
                    v[1]++;
                }
                if (w != null) w.stats.add("chisels&bits bits without a 1.20.4 block (-> stone): " + d, perKey[i]);
                if (WARNED.add("unknown " + d)) {
                    RTMCore.LOGGER.warn("[RTM legacy] Chisels & Bits bits of {} have no 1.20.4 block: they become {} (summary at server stop)", d, FALLBACK);
                }
            }
        }
        if (used == 1) {
            BlockState only = counts[0] > 0 ? Blocks.AIR.defaultBlockState() : palette.get(primary);
            return new Converted(only, null, itemData(palette, cells, counts, primary), unknown);
        }

        // ---- C&B 1.20.4 storage (palette order kept; unused entries are dropped by C&B on load)
        CompoundTag storage = new CompoundTag();
        ListTag pal = new ListTag();
        for (BlockState s : palette) pal.add(info(s));
        storage.put("palette", pal);
        storage.put("data", new LongArrayTag(LegacyCnbBlob.packModern(cells, palette.size())));

        // the complete statistics C&B itself saves (LegacyCnbStatistics): C&B loads the block like one of its own, no
        // recalculation, and its first update packet already carries the collision bits
        CompoundTag stats = LegacyCnbStatistics.build(palette, modernOrder(cells), LegacyChiselsAndBits::info);

        CompoundTag inner = new CompoundTag();
        inner.put("chiseledData", storage);
        inner.put("statistics", stats);
        return new Converted(null, versioned(compressed(inner)), itemData(palette, cells, counts, primary), unknown);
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
    private static CompoundTag itemData(List<BlockState> palette, int[] cells, int[] counts, int primary) {
        CompoundTag storage = new CompoundTag();
        ListTag pal = new ListTag();
        for (BlockState s : palette) pal.add(info(s));
        storage.put("palette", pal);
        storage.put("data", new LongArrayTag(LegacyCnbBlob.packModern(cells, palette.size())));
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

    /** 1.20.4 state of an old palette key, null when there is none (air is AIR) */
    static BlockState state(Object key, LegacyWorld w, boolean is1710, String source) {
        if (LegacyCnbBlob.isAir(key)) return Blocks.AIR.defaultBlockState();
        if (key instanceof Integer sid) {
            int id = is1710 ? sid & 0xFFFF : sid & 0xFFF;
            int meta = is1710 ? sid >>> 16 & 15 : sid >>> 12 & 15;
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
    private static BlockState vanillaByProperties(String name, Map<String, String> props) {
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
            if (conv == null) return null;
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
            int id = is1710 ? sid & 0xFFFF : sid & 0xFFF;
            int meta = is1710 ? sid >>> 16 & 15 : sid >>> 12 & 15;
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
        RTMCore.LOGGER.warn("[RTM legacy] Chisels & Bits bits whose old block has no 1.20.4 block (they became {}): {} old blocks{}{}",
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
            int[] n = {0, 0};
            try {
                LegacyPlaceholderStore.visitArchived(root, (dim, a) -> {
                    boolean broken = isBroken(a), check = !broken && needsStatisticsCheck(a);
                    if (!broken && !check) return;
                    m.computeIfAbsent(dim, k -> ConcurrentHashMap.newKeySet()).add(ChunkPos.asLong(a.getInt("X") >> 4, a.getInt("Z") >> 4));
                    n[broken ? 0 : 1]++;
                });
            } catch (IOException | RuntimeException ex) {
                RTMCore.LOGGER.error("[RTM legacy] reading the placeholder archives for Chisels & Bits blocks to restore again failed", ex);
            }
            s.execute(() -> {
                if (server != s) return;
                redo = m;
                if (n[0] + n[1] == 0) return;
                int chunks = m.values().stream().mapToInt(Set::size).sum();
                if (n[0] > 0) RTMCore.LOGGER.warn("[RTM legacy] {} Chisels & Bits blocks that RTM 0.0.20-alpha restored with wrong data (C&B emptied them): "
                        + "they are restored again from the archived originals as their chunks load, or all at once with "
                        + "/rtm legacy redo chiselsandbits (only where the block is still air / the broken block)", n[0]);
                if (n[1] > 0) RTMCore.LOGGER.info("[RTM legacy] {} Chisels & Bits blocks that RTM 0.0.20.1-alpha restored: their statistics "
                        + "(collision, light) are checked once as their chunks load and completed where C&B did not save its own", n[1]);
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
                }
                continue;
            }
            BlockPos pos = new BlockPos(a.getInt("X"), a.getInt("Y"), a.getInt("Z"));
            String result;
            Converted c = convert(a.getCompound("TileEntity"), w, a.getString("Source"));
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
            long[] data = inner.getCompound("chiseledData").getLongArray("data");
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

    /** the storage handler's NBT ({chiseledData, statistics}) of a C&amp;B block entity tag, null when it has none */
    private static CompoundTag readStorage(CompoundTag be) throws IOException, ReflectiveOperationException {
        CompoundTag d = be.contains("version", Tag.TAG_ANY_NUMERIC) ? be.getCompound("data") : be;
        if (d.contains("compressed") && !d.getBoolean("compressed")) return d.getCompound("data");
        if (!d.contains("data", Tag.TAG_BYTE_ARRAY)) return null;
        // lz4-java comes with C&B (what it reads its own data with)
        Object in = Class.forName("net.jpountz.lz4.LZ4FrameInputStream").getConstructor(java.io.InputStream.class)
                .newInstance(new java.io.ByteArrayInputStream(d.getByteArray("data")));
        try (java.io.DataInputStream din = new java.io.DataInputStream((java.io.InputStream) in)) {
            return NbtIo.read(din, net.minecraft.nbt.NbtAccounter.unlimitedHeap());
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
     * rewritten yet: the same data wrapped (nothing lost); null for anything else. Checked wherever placeholder items are
     * ({@link LegacyRestore#restoreStack}).
     */
    static ItemStack fixBrokenItem(ItemStack stack) {
        if (!enabled || !stack.hasTag() || !stack.getTag().contains("chiseledData", Tag.TAG_COMPOUND)) return null;
        if (!CHISELED_ITEM.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()))) return null;
        CompoundTag d = stack.getTag().getCompound("chiseledData");
        if (d.contains("version") || !d.contains("compressed") || !d.contains("data", Tag.TAG_BYTE_ARRAY)) return null;
        ItemStack r = stack.copy();
        r.getTag().put("chiseledData", versioned(d.copy()));
        return r;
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
