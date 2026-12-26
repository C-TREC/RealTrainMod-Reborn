package tw.com.c_trec.rtmr.compat.legacy;

import com.mojang.serialization.Dynamic;
import jp.ngt.rtm.RTMCore;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.BlockStateData;
import net.minecraft.util.datafix.fixes.ItemIdFix;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Pre-flattening (1.7.10 / 1.12.2) block id + metadata &lt;-&gt; 1.20.4 BlockState, built from the vanilla datafixer
 * tables ({@link BlockStateData} then the BLOCK_STATE fixes up to the current data version), i.e. the exact
 * conversion vanilla applies when it upgrades an old world. Used by the script compat layer (getBlock /
 * getBlockMetadata / setBlock / Blocks.*) and later by the world converter.
 */
public final class LegacyBlocks {
    /** a pre-flattening block: what scripts get from Blocks.xxx and getBlock(), so {@code ==} keeps working */
    public static final class LegacyBlock {
        public final int id;
        public final String name;

        LegacyBlock(int id, String name) {
            this.id = id;
            this.name = name;
        }

        /** state for metadata, as Block.getStateFromMeta / setBlock(..., meta) */
        public BlockState getState(int meta) {
            return toState(this.id, meta);
        }

        public BlockState getDefaultState() {
            return toState(this.id, 0);
        }

        /** the 1.20.4 block of metadata 0 (for APIs that need a real Block) */
        public Block getBlock() {
            return this.getDefaultState().getBlock();
        }

        @Override
        public String toString() {
            return "Block{minecraft:" + this.name + "}";
        }
    }

    /** data version the flattening table (BlockStateData) is expressed in */
    private static final int FLATTENING_VERSION = 1451;

    private static final LegacyBlock[] BY_ID = new LegacyBlock[4096];
    private static final BlockState[] FORWARD = new BlockState[4096 * 16];
    private static final Map<BlockState, Integer> REVERSE = new HashMap<>();
    private static final Map<Block, java.util.List<Integer>> CANDIDATES = new HashMap<>();
    private static final Map<BlockState, Integer> FUZZY = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<String, LegacyBlock> BY_NAME = new HashMap<>();
    private static final Map<String, LegacyBlock> BY_FIELD = new HashMap<>();
    private static boolean initialized;

    private LegacyBlocks() {
    }

    public static synchronized void init() {
        if (initialized) return;
        initialized = true;
        long t = System.currentTimeMillis();
        int target = SharedConstants.getCurrentVersion().getDataVersion().getVersion();
        int states = 0;
        for (int id = 0; id < 256; id++) {
            for (int meta = 0; meta < 16; meta++) {
                int key = id << 4 | meta;
                BlockState s;
                try {
                    s = upgrade(BlockStateData.getTag(key), target);
                } catch (RuntimeException e) {
                    RTMCore.LOGGER.debug("legacy block {}:{} skipped: {}", id, meta, e.toString());
                    s = null;
                }
                if (s == null) continue;
                FORWARD[key] = s;
                REVERSE.putIfAbsent(s, key);
                CANDIDATES.computeIfAbsent(s.getBlock(), k -> new java.util.ArrayList<>()).add(key);
                states++;
            }
            String item = ItemIdFix.getItem(id);
            if (id == 0 || (item != null && !item.equals("minecraft:air"))) {
                String name = id == 0 ? "air" : strip(item);
                LegacyBlock b = new LegacyBlock(id, name);
                BY_ID[id] = b;
                BY_NAME.putIfAbsent(name, b);
            }
        }
        // names of blocks without a block item (lit_furnace, standing_sign, ...) via the vanilla name upgrade
        java.util.List<String> unresolved = new java.util.ArrayList<>();
        for (String[] f : LegacyVanillaFields.BLOCKS) {
            String name = !f[1].isEmpty() ? f[1] : MCP_1122_RENAMES.getOrDefault(f[2], f[2].toLowerCase(Locale.ROOT));
            LegacyBlock b = BY_NAME.get(name);
            if (b == null && name.equals("skull")) b = named(144, name); // flattened by tile entity data, no 1:1 name
            if (b == null && name.equals("cache")) continue; // 1.12 Blocks.CACHE is a Set, not a block
            if (b == null) b = resolveByUpgrade(name);
            if (b == null) {
                unresolved.add(name);
                continue;
            }
            BY_FIELD.put(f[0], b);
            if (!f[1].isEmpty()) BY_FIELD.put(f[1], b);
            if (!f[2].isEmpty()) BY_FIELD.put(f[2], b);
        }
        // its field name above is not its registry name, which old worlds have
        BY_NAME.putIfAbsent("slime", BY_ID[165]);
        RTMCore.LOGGER.info("Legacy block table: {} states, {} named blocks, {} Blocks fields (unresolved: {}) in {} ms",
                states, BY_NAME.size(), BY_FIELD.size(), unresolved, System.currentTimeMillis() - t);
    }

    /** 1.12.2 MCP field names whose registry name differs (1.7.10 MCP names already equal registry names) */
    private static final Map<String, String> MCP_1122_RENAMES = Map.of(
            "OAK_FENCE", "fence", "OAK_FENCE_GATE", "fence_gate", "OAK_DOOR", "wooden_door");

    /** a 1.13 block name run through the remaining BLOCK_STATE fixes (wall_sign -> oak_wall_sign, ...) */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static String currentName(String flattenedName) {
        CompoundTag t = new CompoundTag();
        t.putString("Name", flattenedName);
        Dynamic<Tag> d = DataFixers.getDataFixer().update(References.BLOCK_STATE, new Dynamic<>(NbtOps.INSTANCE, t),
                FLATTENING_VERSION, SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        return d.getValue() instanceof CompoundTag c ? c.getString("Name") : flattenedName;
    }

    private static LegacyBlock named(int id, String name) {
        LegacyBlock b = BY_ID[id] != null ? BY_ID[id] : new LegacyBlock(id, name);
        BY_ID[id] = b;
        BY_NAME.putIfAbsent(name, b);
        return b;
    }

    private static LegacyBlock resolveByUpgrade(String oldName) {
        String newName = currentName(BlockStateData.upgradeBlock("minecraft:" + oldName));
        for (int id = 1; id < 256; id++) {
            BlockState s = FORWARD[id << 4];
            if (s == null || BY_ID[id] != null) continue;
            if (BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString().equals(newName)) {
                LegacyBlock b = new LegacyBlock(id, oldName);
                BY_ID[id] = b;
                BY_NAME.put(oldName, b);
                return b;
            }
        }
        return null;
    }

    private static String strip(String s) {
        return s.startsWith("minecraft:") ? s.substring(10) : s;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static BlockState upgrade(Dynamic<?> flattened, int target) {
        if (flattened == null) return null;
        Dynamic<Tag> nbt = (Dynamic<Tag>) (Dynamic) flattened.convert(NbtOps.INSTANCE);
        Dynamic<Tag> current = DataFixers.getDataFixer().update(References.BLOCK_STATE, nbt, FLATTENING_VERSION, target);
        if (!(current.getValue() instanceof CompoundTag tag)) return null;
        String name = tag.getString("Name");
        // the flattening table marks ids that never existed with placeholder names (%%FILTER_ME%%)
        if (name.isEmpty() || net.minecraft.resources.ResourceLocation.tryParse(name) == null) return null;
        if (!BuiltInRegistries.BLOCK.containsKey(new net.minecraft.resources.ResourceLocation(name))) return null;
        return NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), tag);
    }

    // ---------------------------------------------------------------- lookups

    public static LegacyBlock byId(int id) {
        init();
        return id >= 0 && id < BY_ID.length ? BY_ID[id] : null;
    }

    public static LegacyBlock byName(String name) {
        init();
        return BY_NAME.get(strip(name));
    }

    /** SRG or MCP field name of net.minecraft.init.Blocks */
    public static LegacyBlock byField(String field) {
        init();
        return BY_FIELD.get(field);
    }

    public static BlockState toState(int id, int meta) {
        init();
        BlockState s = (id >= 0 && id < 256) ? FORWARD[id << 4 | (meta & 15)] : null;
        if (s == null && id >= 0 && id < 256) s = FORWARD[id << 4]; // unknown meta: vanilla falls back to meta 0
        return s != null ? s : Blocks.AIR.defaultBlockState();
    }

    /** the legacy block a 1.20.4 state came from, or null for blocks that did not exist before the flattening */
    public static LegacyBlock blockOf(BlockState state) {
        init();
        Integer key = REVERSE.get(state);
        if (key == null) key = fuzzy(state);
        return key != null ? BY_ID[key >> 4] : null;
    }

    /** legacy metadata of a 1.20.4 state (0 when unknown, like 1.12 for blocks without meta) */
    public static int metaOf(BlockState state) {
        init();
        Integer key = REVERSE.get(state);
        if (key == null) key = fuzzy(state);
        return key != null ? key & 15 : 0;
    }

    /**
     * States the old game could not express exactly (stair shape, waterlogged, connections...): pick the legacy
     * state of the same block that agrees on the most properties; lowest key on ties (= lowest meta).
     */
    private static Integer fuzzy(BlockState state) {
        java.util.List<Integer> keys = CANDIDATES.get(state.getBlock());
        if (keys == null) return null;
        return FUZZY.computeIfAbsent(state, s -> {
            int best = keys.get(0), bestScore = -1;
            for (int k : keys) {
                BlockState c = FORWARD[k];
                int score = 0;
                for (net.minecraft.world.level.block.state.properties.Property<?> p : s.getProperties()) {
                    if (c.getValue(p).equals(s.getValue(p))) score++;
                }
                if (score > bestScore) {
                    bestScore = score;
                    best = k;
                }
            }
            return best;
        });
    }

    /** what scripts compare against Blocks.xxx: the legacy block when one exists, else the 1.20.4 block */
    public static Object legacyBlockOrModern(BlockState state) {
        LegacyBlock b = blockOf(state);
        return b != null ? b : state.getBlock();
    }

    /** ids of blocks without a pre-flattening id start here (see {@link #scriptBlockId}) */
    public static final int MODERN_ID_BASE = 256;

    /**
     * the numeric block id pack scripts see ({@code Block.getIdFromBlock}): the pre-flattening id when the block has
     * one, else 256 + the block registry id (below 4096 like a 1.12 id; -1 when beyond)
     */
    public static int scriptBlockId(Block block) {
        LegacyBlock lb = blockOf(block.defaultBlockState());
        if (lb != null) return lb.id;
        int id = MODERN_ID_BASE + BuiltInRegistries.BLOCK.getId(block);
        return id < 4096 ? id : -1;
    }
}
