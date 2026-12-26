package tw.com.c_trec.rtmr.compat.world.convert;

import com.mojang.serialization.Codec;
import jp.ngt.rtm.RTMCore;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.PalettedContainer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Converts the RTM content of pre-1.13 (1.7.10 / 1.12.2 Forge) chunks and player data around vanilla's own upgrade.
 * <ol>
 * <li>{@link #preChunk}, before vanilla's fixers: every block whose numeric id is not a vanilla block in the world's
 * Forge id table is replaced by air (vanilla would read it with the vanilla table: modded ids below 256 would become
 * wrong vanilla blocks, the others air); a vanilla block the table gives another id gets vanilla's own
 * ({@link LegacyVanillaIds}). RTM blocks, their tile entities and RTM entities are taken out and converted
 * here; UpToDate blocks become vanilla ones (LegacyModContent), every other mod's block / tile entity / entity becomes a
 * placeholder keeping its original data (counted, logged once per id; nothing is deleted). Item stacks left to
 * vanilla get RTM / modded ids by name (see {@link LegacyNbt#preFixStack}).</li>
 * <li>Vanilla upgrades everything vanilla, unchanged.</li>
 * <li>{@link #postChunk}: the RTM block states are written into the new palettes, RTM tile entities and entities are
 * added to the upgraded chunk.</li>
 * </ol>
 * Content without a 1.20.4 equivalent becomes an inert placeholder that keeps the original data (see
 * {@link LegacyPlaceholders}).
 */
public final class LegacyConverter {
    /** placeholder block entity / entity / item tag key holding the original data */
    public static final String PLACEHOLDER_KEY = "Legacy";
    public static final String PLACEHOLDER_KEY_NAME = "Name";
    /** set by {@link LegacyNbt#preFixStack} when a stack waits for {@link #postStacks} (per converting thread) */
    static final ThreadLocal<boolean[]> POST_STACKS = ThreadLocal.withInitial(() -> new boolean[1]);

    private static final Codec<PalettedContainer<BlockState>> BLOCK_STATE_CODEC = PalettedContainer.codecRW(
            Block.BLOCK_STATE_REGISTRY, BlockState.CODEC, PalettedContainer.Strategy.SECTION_STATES, Blocks.AIR.defaultBlockState());

    private LegacyConverter() {
    }

    /** RTM content taken out of a chunk before vanilla's upgrade */
    public static final class Pending {
        final LegacyWorld world;
        final int version;
        /** section Y -> (index, BlockState to set | Block to swap in keeping vanilla's properties) */
        final Map<Integer, List<Object[]>> blocks = new HashMap<>();
        final List<CompoundTag> blockEntities = new ArrayList<>();
        final List<CompoundTag> entities = new ArrayList<>();
        /** section Y -> indices of mapped blocks that need vanilla's neighbour shape update (UpgradeData) */
        final Map<Integer, List<Integer>> shapeUpdates = new HashMap<>();
        /** position -> 1.20.4 block entity id of other mods' tile entities upgraded as a vanilla stand-in */
        final Map<Long, String> tileRenames = new HashMap<>();
        /** item stacks that wait for vanilla's fixes ({@link #postStacks}) */
        boolean postStacks;
        /** bullet tile position -> {old id, meta} of the block there (tiles inside this chunk, before it was cleared) */
        final Map<Long, int[]> bulletTiles = new HashMap<>();

        Pending(LegacyWorld world, int version) {
            this.world = world;
            this.version = version;
        }

        boolean isEmpty() {
            return this.blocks.isEmpty() && this.blockEntities.isEmpty() && this.entities.isEmpty() && this.tileRenames.isEmpty()
                    && !this.postStacks;
        }
    }

    // ================================================================== chunks

    /** @return null when the chunk is not a pre-1.13 chunk of this world */
    public static Pending preChunk(LegacyWorld w, CompoundTag tag) {
        return preChunk(w, tag, net.minecraft.world.level.Level.OVERWORLD);
    }

    /** @return null when the chunk is not a pre-1.13 chunk of this world */
    public static Pending preChunk(LegacyWorld w, CompoundTag tag, net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension) {
        int version = NbtUtils.getDataVersion(tag, -1);
        if (version >= LegacyWorld.FLATTENING_DATA_VERSION || !tag.contains("Level", Tag.TAG_COMPOUND)) return null;
        w.markStarted();
        CompoundTag level = tag.getCompound("Level");
        boolean k = w.is1710();
        Pending p = new Pending(w, version);
        int cx = level.getInt("xPos"), cz = level.getInt("zPos");

        // ---- bullets: the old block at their tile (metadata for the landing block), read before the blocks are cleared
        ListTag ents0 = level.getList("Entities", Tag.TAG_COMPOUND);
        for (int i = 0; i < ents0.size(); i++) {
            CompoundTag e = ents0.getCompound(i);
            if (!isBullet(e.getString("id"), k)) continue;
            int x = e.getShort("xTile"), y = e.getShort("yTile"), z = e.getShort("zTile");
            if (x >> 4 != cx || z >> 4 != cz) continue;
            int[] raw = rawBlock(level.getList("Sections", Tag.TAG_COMPOUND), x, y, z);
            if (raw != null) p.bulletTiles.put(BlockPos.asLong(x, y, z), raw);
        }

        // ---- blocks
        Map<Long, int[]> rtmBlocks = new HashMap<>(); // pos -> {section Y, index, id, meta}
        Map<String, long[]> mapped = new HashMap<>();
        Map<String, long[]> placeholders = new HashMap<>();
        java.util.Set<Long> mappedPos = new java.util.HashSet<>();
        java.util.Set<Long> placeholderPos = new java.util.HashSet<>();
        LegacyPlaceholderStore.ChunkBuilder store = null;
        ListTag sections = level.getList("Sections", Tag.TAG_COMPOUND);
        for (int si = 0; si < sections.size(); si++) {
            CompoundTag s = sections.getCompound(si);
            byte[] blocks = s.getByteArray("Blocks");
            if (blocks.length != 4096) continue;
            byte[] add = s.contains("Add", Tag.TAG_BYTE_ARRAY) ? s.getByteArray("Add") : null;
            if (add != null && add.length != 2048) add = null;
            byte[] data = s.getByteArray("Data");
            if (data.length != 2048) data = null;
            int sy = s.getByte("Y");
            boolean changed = false;
            for (int i = 0; i < 4096; i++) {
                int id = (blocks[i] & 255) | (add != null ? nibble(add, i) << 8 : 0);
                if (id == 0) continue;
                int kind = w.blockKind(id);
                if (kind == LegacyWorld.VANILLA) continue;
                int meta = data != null ? nibble(data, i) : 0;
                blocks[i] = 0;
                if (add != null) setNibble(add, i, 0);
                if (data != null) setNibble(data, i, 0);
                changed = true;
                if (kind == LegacyWorld.RTM) {
                    int x = cx * 16 + (i & 15), y = sy * 16 + (i >> 8), z = cz * 16 + ((i >> 4) & 15);
                    rtmBlocks.put(BlockPos.asLong(x, y, z), new int[]{sy, i, id, meta});
                    continue;
                }
                // another mod's block: the UpToDate table (LegacyModContent), else a placeholder keeping the original data
                LegacyModContent.Target t = w.mappedTarget(id, meta);
                String n = w.blockName(id);
                // an id the table does not name: the world's own rule (rtm_legacy_numeric_ids.json), else a placeholder
                if (t == null && n == null) t = w.numericTarget(id, meta, dimension);
                if (t != null) {
                    if (t.legacyId > 0) {
                        // a vanilla block with the same metadata layout: vanilla's own upgrade (door halves, shapes)
                        blocks[i] = (byte) t.legacyId;
                        if (data == null) {
                            data = new byte[2048];
                            s.putByteArray("Data", data);
                        }
                        setNibble(data, i, t.legacyMeta >= 0 ? t.legacyMeta : meta);
                        if (t.swap != null) p.blocks.computeIfAbsent(sy, x -> new ArrayList<>()).add(new Object[]{i, t.swap});
                    } else {
                        p.blocks.computeIfAbsent(sy, x -> new ArrayList<>()).add(new Object[]{i, t.state});
                        if (t.shapeUpdate) p.shapeUpdates.computeIfAbsent(sy, x -> new ArrayList<>()).add(i);
                    }
                    if (n != null && LegacyModContent.hasTileEntity(n)) mappedPos.add(BlockPos.asLong(cx * 16 + (i & 15), sy * 16 + (i >> 8), cz * 16 + ((i >> 4) & 15)));
                    mapped.computeIfAbsent((n == null ? "#" + id : n) + ":" + meta, x -> new long[1])[0]++;
                } else {
                    // kept: a plain placeholder block, the original data per region beside the world
                    String key = n == null ? "#" + id : n;
                    if (store == null) store = new LegacyPlaceholderStore.ChunkBuilder();
                    store.add(sy, i, key, meta);
                    p.blocks.computeIfAbsent(sy, x -> new ArrayList<>()).add(new Object[]{i,
                            (n == null ? LegacyPlaceholders.OTHER_AIR : LegacyPlaceholders.OTHER_BLOCK).defaultBlockState()});
                    placeholderPos.add(BlockPos.asLong(cx * 16 + (i & 15), sy * 16 + (i >> 8), cz * 16 + ((i >> 4) & 15)));
                    placeholders.computeIfAbsent(key + ":" + meta, x -> new long[1])[0]++;
                }
            }
            if (changed) {
                s.putByteArray("Blocks", blocks);
                if (add != null) s.putByteArray("Add", add);
                if (data != null) s.putByteArray("Data", data);
            }
        }

        mapped.forEach((n, c) -> w.stats.add("mapped block " + n, c[0]));
        placeholders.forEach((n, c) -> w.stats.add("placeholder block " + n, c[0]));

        // ---- tile entities
        Map<Long, CompoundTag> rtmTiles = new HashMap<>();
        ListTag tiles = level.getList("TileEntities", Tag.TAG_COMPOUND);
        for (int i = tiles.size() - 1; i >= 0; i--) {
            CompoundTag te = tiles.getCompound(i);
            String id = te.getString("id");
            String key = LegacyIds.rtmTileKey(id, k);
            if (key != null) {
                tiles.remove(i);
                rtmTiles.put(BlockPos.asLong(te.getInt("x"), te.getInt("y"), te.getInt("z")), te);
            } else if (!LegacyIds.VANILLA_TE_IDS.contains(id)) {
                long pos = BlockPos.asLong(te.getInt("x"), te.getInt("y"), te.getInt("z"));
                String[] rename = LegacyModContent.tileEntity(id, k);
                if (rename != null && mappedPos.contains(pos)) {
                    // a mapped block's tile entity: upgraded by vanilla as its stand-in, then given its 1.20.4 id
                    te.putString("id", rename[0]);
                    p.tileRenames.put(pos, rename[1]);
                    w.stats.inc("mapped tile entity " + id);
                    continue;
                }
                tiles.remove(i);
                if (placeholderPos.contains(pos)) {
                    store.tileEntity(te); // original NBT, kept with the placeholder
                    w.stats.inc("placeholder tile entity " + id);
                } else {
                    w.stats.inc("dropped tile entity " + id);
                }
            }
        }
        LegacyPlaceholderStore.put(w.root, dimension, cx, cz, store, w.source.name);

        // ---- RTM blocks + their tile entities
        for (Map.Entry<Long, int[]> e : rtmBlocks.entrySet()) {
            int[] b = e.getValue();
            String raw = w.blockName(b[2]);
            CompoundTag te = rtmTiles.remove(e.getKey());
            String portName = LegacyIds.blockName(raw, k);
            if (LegacyIds.DROP.equals(portName)) {
                w.stats.inc("dropped block " + raw);
                continue;
            }
            if (portName == null) {
                placeholderBlock(p, b, e.getKey(), raw, te, w);
                continue;
            }
            BlockState state = LegacyIds.blockState(portName, raw, b[3], k);
            p.blocks.computeIfAbsent(b[0], x -> new ArrayList<>()).add(new Object[]{b[1], state});
            w.stats.inc("block " + portName);
            if (te != null) {
                String key = LegacyIds.rtmTileKey(te.getString("id"), k);
                try {
                    CompoundTag c = LegacyNbt.tileEntity(te, key, raw, b[3], w, version);
                    p.blockEntities.add(c);
                    w.stats.inc("te " + c.getString("id"));
                } catch (RuntimeException ex) {
                    RTMCore.LOGGER.error("[RTM world conversion] tile entity {} at {}: {}", te.getString("id"), BlockPos.of(e.getKey()), ex.toString());
                    w.stats.inc("failed tile entity " + te.getString("id"));
                }
            }
        }
        for (CompoundTag te : rtmTiles.values()) w.stats.inc("dropped tile entity without its block " + te.getString("id"));

        // ---- entities
        ListTag ents = level.getList("Entities", Tag.TAG_COMPOUND);
        for (int i = ents.size() - 1; i >= 0; i--) {
            CompoundTag e = ents.getCompound(i);
            String id = e.getString("id");
            if (LegacyIds.isRtmEntity(id, k)) {
                ents.remove(i);
                rtmEntity(p, e, ents, w);
            } else if (k ? id.contains(".") : !id.startsWith("minecraft:")) {
                // another mod's entity: an inert placeholder entity keeping the original NBT (riders included), which
                // LegacyMappings / registered restorers can turn into an entity later. No other mod's content is
                // deleted by the conversion
                ents.remove(i);
                try {
                    p.entities.add(LegacyNbt.placeholderEntity(e, w));
                    w.stats.inc("placeholder entity " + id);
                } catch (RuntimeException ex) {
                    RTMCore.LOGGER.error("[RTM world conversion] entity {}: {}", id, ex.toString());
                    w.stats.inc("failed entity " + id);
                }
            } else {
                detachRtm(p, e, ents, w);
            }
        }

        LegacyVanillaIds.translate(tiles, w);
        LegacyVanillaIds.translate(ents, w);

        // ---- item stacks left to vanilla
        POST_STACKS.get()[0] = false;
        walkStacks(tiles, w, version);
        walkStacks(ents, w, version);
        p.postStacks = POST_STACKS.get()[0];
        return p;
    }

    private static void placeholderBlock(Pending p, int[] b, long pos, String raw, CompoundTag te, LegacyWorld w) {
        p.blocks.computeIfAbsent(b[0], x -> new ArrayList<>()).add(new Object[]{b[1], LegacyPlaceholders.BLOCK.defaultBlockState()});
        CompoundTag t = new CompoundTag();
        BlockPos bp = BlockPos.of(pos);
        t.putString("id", RTMCore.MODID + ":legacy_placeholder");
        t.putInt("x", bp.getX());
        t.putInt("y", bp.getY());
        t.putInt("z", bp.getZ());
        CompoundTag legacy = new CompoundTag();
        legacy.putString(PLACEHOLDER_KEY_NAME, raw);
        legacy.putInt("Meta", b[3]);
        legacy.putString("Source", w.source.name);
        if (te != null) legacy.put("TileEntity", te);
        t.put(PLACEHOLDER_KEY, legacy);
        p.blockEntities.add(t);
        w.stats.inc("placeholder block " + raw);
    }

    /** an RTM entity: converted / placeholder / dropped; its non-RTM riders or mounts go back to vanilla */
    private static void rtmEntity(Pending p, CompoundTag e, ListTag topLevel, LegacyWorld w) {
        boolean k = w.is1710();
        String id = e.getString("id");
        // 1.12: passengers nested in the mount; 1.7.10: the mount nested in the rider ("Riding")
        ListTag passengers = e.getList("Passengers", Tag.TAG_COMPOUND);
        for (int i = 0; i < passengers.size(); i++) {
            CompoundTag r = passengers.getCompound(i);
            if (LegacyIds.isRtmEntity(r.getString("id"), k)) rtmEntity(p, r, topLevel, w);
            else {
                topLevel.add(r);
                w.stats.inc("unmounted rider " + r.getString("id"));
            }
        }
        if (e.contains("Riding", Tag.TAG_COMPOUND)) {
            CompoundTag m = e.getCompound("Riding");
            if (LegacyIds.isRtmEntity(m.getString("id"), k)) rtmEntity(p, m, topLevel, w);
            else topLevel.add(m);
        }
        String target;
        if (k && (id.equals("RTM.RTM.E.Train") || id.equals("RTM.E.Train"))) {
            String model = e.contains("trainName") ? e.getString("trainName") : e.getString("ModelName");
            target = LegacyNbt.trainEntityId(model);
        } else {
            target = LegacyIds.entityId(id, k);
        }
        if (LegacyIds.DROP.equals(target)) {
            w.stats.inc("dropped entity " + id);
            return;
        }
        try {
            if (target == null) {
                p.entities.add(LegacyNbt.placeholderEntity(e, w));
                w.stats.inc("placeholder entity " + id);
            } else {
                CompoundTag c = LegacyNbt.entity(e, target, w, p.version);
                if (target.equals("rtm:bullet")) bulletLanding(c, p.bulletTiles, w);
                p.entities.add(c);
                w.stats.inc("entity " + target);
            }
        } catch (RuntimeException ex) {
            RTMCore.LOGGER.error("[RTM world conversion] entity {}: {}", id, ex.toString());
            w.stats.inc("failed entity " + id);
        }
    }

    /** a vanilla entity riding / carrying RTM entities: the RTM ones are taken out (converted on their own) */
    private static void detachRtm(Pending p, CompoundTag e, ListTag topLevel, LegacyWorld w) {
        boolean k = w.is1710();
        if (e.contains("Riding", Tag.TAG_COMPOUND)) {
            CompoundTag m = e.getCompound("Riding");
            if (LegacyIds.isRtmEntity(m.getString("id"), k)) {
                e.remove("Riding");
                rtmEntity(p, m, topLevel, w);
                w.stats.inc("unmounted rider " + e.getString("id"));
            } else {
                detachRtm(p, m, topLevel, w);
            }
        }
        if (e.contains("Passengers", Tag.TAG_LIST)) {
            ListTag l = e.getList("Passengers", Tag.TAG_COMPOUND);
            for (int i = l.size() - 1; i >= 0; i--) {
                CompoundTag r = l.getCompound(i);
                if (LegacyIds.isRtmEntity(r.getString("id"), k)) {
                    l.remove(i);
                    rtmEntity(p, r, topLevel, w);
                } else {
                    detachRtm(p, r, topLevel, w);
                }
            }
        }
    }

    /** item stacks ({id, Count:byte}) anywhere below {@code t}: RTM / modded ids prepared for vanilla's item fixes */
    static void walkStacks(Tag t, LegacyWorld w, int version) {
        if (t instanceof CompoundTag c) {
            if (c.contains("id") && c.getTagType("Count") == Tag.TAG_BYTE
                    && (c.get("id") instanceof NumericTag || c.getTagType("id") == Tag.TAG_STRING)) {
                LegacyNbt.preFixStack(c, w, version);
            }
            for (String key : c.getAllKeys()) {
                Tag v = c.get(key);
                if (v instanceof CompoundTag || v instanceof ListTag) walkStacks(v, w, version);
            }
        } else if (t instanceof ListTag l) {
            if (l.getElementType() != Tag.TAG_COMPOUND && l.getElementType() != Tag.TAG_LIST) return;
            for (Tag v : l) walkStacks(v, w, version);
        }
    }

    /** after vanilla's upgrade: RTM blocks into the new palettes, RTM tile entities / entities into the chunk */
    public static void postChunk(Pending p, CompoundTag tag) {
        if (p.isEmpty()) return;
        ListTag sections = tag.getList("sections", Tag.TAG_COMPOUND);
        for (Map.Entry<Integer, List<Object[]>> e : p.blocks.entrySet()) {
            int sy = e.getKey();
            CompoundTag section = null;
            for (int i = 0; i < sections.size(); i++) {
                if (sections.getCompound(i).getByte("Y") == sy) section = sections.getCompound(i);
            }
            if (section == null) {
                section = new CompoundTag();
                section.putByte("Y", (byte) sy);
                sections.add(section);
            }
            PalettedContainer<BlockState> states = section.contains("block_states", Tag.TAG_COMPOUND)
                    ? BLOCK_STATE_CODEC.parse(NbtOps.INSTANCE, section.getCompound("block_states")).result().orElse(null)
                    : null;
            if (states == null) {
                states = new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY, Blocks.AIR.defaultBlockState(), PalettedContainer.Strategy.SECTION_STATES);
            }
            for (Object[] b : e.getValue()) {
                int i = (Integer) b[0];
                int x = i & 15, y = (i >> 8) & 15, z = (i >> 4) & 15;
                BlockState s;
                if (b[1] instanceof Block swap) {
                    // vanilla upgraded a stand-in vanilla block here: the real block with the properties vanilla gave it
                    BlockState v = states.get(x, y, z);
                    s = v.isAir() ? swap.defaultBlockState() : swap.withPropertiesOf(v);
                } else {
                    s = (BlockState) b[1];
                }
                states.getAndSetUnchecked(x, y, z, s);
            }
            section.put("block_states", BLOCK_STATE_CODEC.encodeStart(NbtOps.INSTANCE, states).getOrThrow(false, RTMCore.LOGGER::error));
        }
        tag.put("sections", sections);
        if (!p.shapeUpdates.isEmpty()) {
            // neighbour-dependent shapes (stairs, fences, walls) are recomputed on load, as vanilla does for its own
            // upgraded blocks; indices per section index (section Y - lowest section)
            CompoundTag upgrade = tag.getCompound("UpgradeData");
            CompoundTag indices = upgrade.getCompound("Indices");
            int minSection = tag.contains("yPos", Tag.TAG_ANY_NUMERIC) ? tag.getInt("yPos") : 0;
            for (Map.Entry<Integer, List<Integer>> e : p.shapeUpdates.entrySet()) {
                String key = Integer.toString(e.getKey() - minSection);
                int[] old = indices.getIntArray(key);
                int[] n = java.util.Arrays.copyOf(old, old.length + e.getValue().size());
                for (int i = 0; i < e.getValue().size(); i++) n[old.length + i] = e.getValue().get(i);
                indices.putIntArray(key, n);
            }
            upgrade.put("Indices", indices);
            tag.put("UpgradeData", upgrade);
        }
        if (!p.tileRenames.isEmpty()) {
            ListTag list = tag.getList("block_entities", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag be = list.getCompound(i);
                String id = p.tileRenames.get(BlockPos.asLong(be.getInt("x"), be.getInt("y"), be.getInt("z")));
                if (id != null) be.putString("id", id);
            }
        }
        if (!p.blockEntities.isEmpty()) {
            ListTag list = tag.getList("block_entities", Tag.TAG_COMPOUND);
            list.addAll(p.blockEntities);
            tag.put("block_entities", list);
        }
        if (!p.entities.isEmpty()) {
            ListTag list = tag.getList("entities", Tag.TAG_COMPOUND);
            list.addAll(p.entities);
            tag.put("entities", list);
        }
        if (p.postStacks) {
            postStacks(tag.get("block_entities"), p.world.stats);
            postStacks(tag.get("entities"), p.world.stats);
        }
    }

    // ================================================================== item stacks after vanilla's fixes

    /**
     * After vanilla's fixes: placeholder item stacks of other-mod items whose 1.20.4 id vanilla's item fixes would have
     * changed ({@code Legacy.MappedId}, see {@link LegacyNbt#preFixStack}) become that item.
     */
    public static void postStacks(Tag t) {
        postStacks(t, null);
    }

    static void postStacks(Tag t, ConversionStats stats) {
        if (t instanceof CompoundTag c) {
            if (c.getTagType("id") == Tag.TAG_STRING && c.getString("id").equals(RTMCore.MODID + ":legacy_placeholder")
                    && c.contains("tag", Tag.TAG_COMPOUND)) {
                CompoundTag m = mappedStack(c.getCompound("tag"), c.getByte("Count"));
                if (m != null) {
                    if (c.contains("Slot")) m.put("Slot", c.get("Slot").copy());
                    for (String k : new java.util.ArrayList<>(c.getAllKeys())) c.remove(k);
                    for (String k : m.getAllKeys()) c.put(k, m.get(k));
                    if (stats != null) stats.inc("mapped item after vanilla's fixes " + m.getString("id"));
                    return;
                }
            }
            for (String key : c.getAllKeys()) {
                Tag v = c.get(key);
                if (v instanceof CompoundTag || v instanceof ListTag) postStacks(v, stats);
            }
        } else if (t instanceof ListTag l) {
            if (l.getElementType() != Tag.TAG_COMPOUND && l.getElementType() != Tag.TAG_LIST) return;
            for (Tag v : l) postStacks(v, stats);
        }
    }

    /** the 1.20.4 item stack ({id, Count, tag?}) of a placeholder item tag with {@code Legacy.MappedId}, or null */
    public static CompoundTag mappedStack(CompoundTag itemTag, int count) {
        CompoundTag legacy = itemTag.getCompound(PLACEHOLDER_KEY);
        String id = legacy.getString("MappedId");
        if (id.isEmpty() || net.minecraft.resources.ResourceLocation.tryParse(id) == null
                || !net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(new net.minecraft.resources.ResourceLocation(id))) {
            return null;
        }
        CompoundTag out = new CompoundTag();
        out.putString("id", id);
        out.putByte("Count", (byte) Math.max(1, count));
        if (legacy.contains("Tag", Tag.TAG_COMPOUND) && !legacy.getCompound("Tag").isEmpty()) out.put("tag", legacy.getCompound("Tag").copy());
        return out;
    }

    // ================================================================== players

    /**
     * set on old player data once converted: 1.20.1 keeps the level.dat Player tag of the singleplayer host raw (fixed
     * only when a host loads it) and a dedicated server saves it back unchanged, old data version included - without the
     * mark it would be converted again (to the same) at every start and counted in the world totals
     */
    private static final String PLAYER_DONE = "RTMRLegacyConverted";

    /** player data (playerdata/*.dat, level.dat Player) before vanilla's player fixes */
    public static void prePlayer(LegacyWorld w, CompoundTag player) {
        int version = NbtUtils.getDataVersion(player, -1);
        if (version >= LegacyWorld.FLATTENING_DATA_VERSION || player.isEmpty() || player.getBoolean(PLAYER_DONE)) return;
        w.markStarted();
        boolean k = w.is1710();
        // riding an RTM vehicle: the vehicle stays in its chunk (1.12 also saved it here: dropped, the player stands)
        if (player.contains("RootVehicle", Tag.TAG_COMPOUND)
                && LegacyIds.isRtmEntity(player.getCompound("RootVehicle").getCompound("Entity").getString("id"), k)) {
            player.remove("RootVehicle");
            w.stats.inc("unmounted player");
        }
        if (player.contains("Riding", Tag.TAG_COMPOUND) && LegacyIds.isRtmEntity(player.getCompound("Riding").getString("id"), k)) {
            player.remove("Riding");
            w.stats.inc("unmounted player");
        }
        walkStacks(player, w, version);
        w.stats.inc("player");
        player.putBoolean(PLAYER_DONE, true);
    }

    // ================================================================== bullets

    static boolean isBullet(String id, boolean is1710) {
        return LegacyIds.isRtmEntity(id, is1710) && "rtm:bullet".equals(LegacyIds.entityId(id, is1710));
    }

    /** {id, meta} of the old block at (x, y, z) in a pre-1.13 chunk's sections, null when its section is missing */
    private static int[] rawBlock(ListTag sections, int x, int y, int z) {
        for (int si = 0; si < sections.size(); si++) {
            CompoundTag s = sections.getCompound(si);
            if (s.getByte("Y") != y >> 4) continue;
            byte[] blocks = s.getByteArray("Blocks");
            if (blocks.length != 4096) return null;
            int i = (y & 15) << 8 | (z & 15) << 4 | (x & 15);
            byte[] add = s.getByteArray("Add");
            byte[] data = s.getByteArray("Data");
            int id = (blocks[i] & 255) | (add.length == 2048 ? nibble(add, i) << 8 : 0);
            return new int[]{id, data.length == 2048 ? nibble(data, i) : 0};
        }
        return null;
    }

    /**
     * The landing block of a converted bullet: 1.7.10 / 1.12 saved it as the low byte of its numeric id in the world's
     * Forge table (inTile) and read it back with that table, so modded blocks below id 256 (RTM rails...) were valid
     * landing blocks. It becomes the 1.20.4 block the conversion puts there ({@code inTileName}, read first by
     * EntityBullet); the metadata comes from the block at the bullet's tile when that is the same block.
     */
    static void bulletLanding(CompoundTag bullet, Map<Long, int[]> tiles, LegacyWorld w) {
        int id = bullet.getByte("inTile") & 255;
        int[] raw = tiles.get(BlockPos.asLong(bullet.getShort("xTile"), bullet.getShort("yTile"), bullet.getShort("zTile")));
        int meta = raw != null && raw[0] == id ? raw[1] : 0;
        BlockState s = convertedState(w, id, meta);
        tw.com.c_trec.rtmr.compat.legacy.LegacyBlocks.LegacyBlock legacy = tw.com.c_trec.rtmr.compat.legacy.LegacyBlocks.blockOf(s);
        bullet.putByte("inTile", (byte) (legacy != null ? legacy.id : 0));
        bullet.putString("inTileName", net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString());
        bullet.remove("inData"); // KaizPatchX only (landing metadata), not read by 1.12 / the port
        w.stats.inc("bullet landing block " + net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()));
    }

    /** the 1.20.4 state the conversion gives an old block id + metadata (the same rules as the chunk conversion) */
    static BlockState convertedState(LegacyWorld w, int id, int meta) {
        if (id == 0) return Blocks.AIR.defaultBlockState();
        String n = w.blockName(id);
        if (n == null) return LegacyPlaceholders.OTHER_AIR.defaultBlockState(); // unnamed id: air in the old game
        boolean k = w.is1710();
        switch (w.blockKind(id)) {
            case LegacyWorld.VANILLA:
                return tw.com.c_trec.rtmr.compat.legacy.LegacyBlocks.toState(id, meta);
            case LegacyWorld.RTM: {
                String portName = LegacyIds.blockName(n, k);
                if (LegacyIds.DROP.equals(portName)) return Blocks.AIR.defaultBlockState();
                return portName == null ? LegacyPlaceholders.BLOCK.defaultBlockState() : LegacyIds.blockState(portName, n, meta, k);
            }
            default: {
                LegacyModContent.Target t = w.mappedTarget(id, meta);
                if (t != null) return t.resolve(meta);
                return LegacyPlaceholders.OTHER_BLOCK.defaultBlockState();
            }
        }
    }

    // ================================================================== nibbles

    private static int nibble(byte[] a, int i) {
        return (a[i >> 1] >> ((i & 1) << 2)) & 15;
    }

    private static void setNibble(byte[] a, int i, int v) {
        int shift = (i & 1) << 2;
        a[i >> 1] = (byte) ((a[i >> 1] & ~(15 << shift)) | ((v & 15) << shift));
    }
}
