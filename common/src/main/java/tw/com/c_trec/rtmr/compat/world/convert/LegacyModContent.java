package tw.com.c_trec.rtmr.compat.world.convert;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Dynamic;
import jp.ngt.rtm.RTMCore;
import tw.com.c_trec.rtmr.compat.legacy.LegacyBlocks;
import net.minecraft.SharedConstants;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Known blocks / items of other mods in old worlds -> 1.20.4 content, applied by the world conversion before its
 * fallback (other mods' content becomes a placeholder that keeps the original data, see
 * {@link LegacyPlaceholderStore}, or is removed for mods listed by {@link #remove}: chisel, asphaltmod). Keys are the registry names as the world's Forge id table has them
 * ({@code "uptodate:stone"}) plus the block metadata / item damage; {@link #ANY} matches every value not listed
 * separately.
 * <p>
 * Block targets:
 * <ul>
 * <li>{@code minecraft:granite}, {@code minecraft:oak_wood[axis=x]}: a 1.20.4 block state (command syntax), written
 * after vanilla's upgrade. Stairs / fences / walls / panes / gates are queued for vanilla's neighbour shape update.</li>
 * <li>{@code #194}, {@code #43:8}: a pre-1.13 vanilla block id (with the block's own metadata, or a fixed one) that is
 * written into the old chunk and upgraded by vanilla itself (door halves, stair shapes, fence connections ...).</li>
 * <li>{@code #53>minecraft:granite_stairs}: the same, then the block is swapped for another 1.20.4 block keeping the
 * properties vanilla gave it (for blocks that use a vanilla block's metadata layout but did not exist in 1.12).</li>
 * </ul>
 * Item targets are 1.20.4 item ids, or {@code @block} = the item of the block this name / damage maps to.
 * Tile entities: {@link #blockEntity} renames another mod's tile entity to a vanilla one vanilla upgrades (contents),
 * then to its 1.20.4 id. Data only: registry ids by name, no reflection.
 */
public final class LegacyModContent {
    public static final int ANY = -1;

    /** legacy name -> meta (or ANY) -> target string */
    private static final Map<String, Map<Integer, String>> BLOCKS = new HashMap<>();
    /** legacy name -> damage (or ANY) -> 1.20.4 item id or "@block" */
    private static final Map<String, Map<Integer, String>> ITEMS = new HashMap<>();
    /** legacy tile entity id -> {1.7.10 vanilla stand-in id, 1.12 vanilla stand-in id, 1.20.4 block entity id} */
    private static final Map<String, String[]> TILES = new HashMap<>();
    /** mods (namespace) or single names whose unmapped blocks / items are removed instead of kept as placeholders */
    private static final java.util.Set<String> REMOVED = new java.util.HashSet<>();
    private static final java.util.Set<String> TILE_BLOCKS = new java.util.HashSet<>();
    private static final Map<String, Target> PARSED = new ConcurrentHashMap<>();
    private static final Target INVALID = new Target(null, -1, -1, null);

    private LegacyModContent() {
    }

    /** one parsed block target */
    public static final class Target {
        /** 1.20.4 state written after vanilla's upgrade, or null for a vanilla stand-in */
        public final BlockState state;
        /** pre-1.13 vanilla block id left to vanilla's upgrade (-1: none) */
        public final int legacyId;
        /** its metadata, -1 = the block's own */
        public final int legacyMeta;
        /** block swapped in after vanilla's upgrade (properties kept), or null */
        public final Block swap;
        /** direct state that needs vanilla's neighbour shape update (connections, stair shape) */
        public final boolean shapeUpdate;

        Target(BlockState state, int legacyId, int legacyMeta, Block swap) {
            this.state = state;
            this.legacyId = legacyId;
            this.legacyMeta = legacyMeta;
            this.swap = swap;
            this.shapeUpdate = state != null && needsShapeUpdate(state.getBlock());
        }

        /** the 1.20.4 state this target gives for a block of metadata {@code meta} (vanilla stand-ins without neighbours) */
        public BlockState resolve(int meta) {
            if (this.state != null) return this.state;
            BlockState s = LegacyBlocks.toState(this.legacyId, this.legacyMeta >= 0 ? this.legacyMeta : meta);
            return this.swap != null ? this.swap.withPropertiesOf(s) : s;
        }
    }

    static boolean needsShapeUpdate(Block b) {
        return b instanceof StairBlock || b instanceof CrossCollisionBlock || b instanceof WallBlock || b instanceof FenceGateBlock;
    }

    // ================================================================== table

    private static void register() {
        upToDate();
        // too many blocks to keep as placeholders (tc: 40 million chisel blocks, zz: 20 million asphalt; user decision
        // 2026-11-11): removed like before. Every other mod not mapped here becomes a placeholder.
        remove("chisel");
        remove("asphaltmod");
        loadFile(dev.architectury.platform.Platform.getConfigFolder().resolve(FILE_NAME));
    }

    /** vanilla wool / dye order (UpToDate ColorUtil.metaToString: 0 white ... 15 black) */
    private static final String[] COLORS = {"white", "orange", "magenta", "light_blue", "yellow", "lime", "pink", "gray",
            "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black"};
    /** 1.7.10 BlockRotatedPillar: meta & 12 = 0 Y, 4 X, 8 Z, 12 bark on all sides */
    private static final String[] AXES = {"y", "x", "z", "y"};

    /**
     * UpToDateMod 2.4.1 for 1.7.10 (yuma140902, modid {@code uptodate}). Metadata as its own code reads it (javap of
     * UpToDateMod-mc1.7.10-2.4.1.jar): most of its stairs / doors / gates / trapdoors / buttons / plates / slabs /
     * walls / fences extend the vanilla 1.7.10 classes and keep the vanilla metadata layout, so they go through the
     * matching vanilla block and vanilla's own upgrade.
     */
    private static void upToDate() {
        final String u = "uptodate:";
        // BlockStone: icon = meta % 7 (0 stone, 1 granite, 2 polished granite, 3 diorite, 4 polished, 5 andesite, 6 polished)
        String[] stone = {"stone", "granite", "polished_granite", "diorite", "polished_diorite", "andesite", "polished_andesite"};
        for (int m = 0; m < 16; m++) both(u + "stone", m, "minecraft:" + stone[m % 7]);
        both(u + "smooth_stone", ANY, "minecraft:smooth_stone");
        // BlockDeepslate extends BlockRotatedPillar
        for (int m = 0; m < 16; m++) both(u + "deepslate", m, "minecraft:deepslate[axis=" + AXES[(m >> 2) & 3] + "]");
        both(u + "cobbled_deepslate", ANY, "minecraft:cobbled_deepslate");
        // BlockDeepslateBricks (registered as "deepslate_bticks"): meta % 4 = bricks, cracked, tiles, cracked tiles
        String[] bricks = {"deepslate_bricks", "cracked_deepslate_bricks", "deepslate_tiles", "cracked_deepslate_tiles"};
        for (int m = 0; m < 16; m++) both(u + "deepslate_bticks", m, "minecraft:" + bricks[m % 4]);
        // BlockDeepslatePolished: meta % 2 = polished, chiseled
        for (int m = 0; m < 16; m++) both(u + "polished_deepslate", m, m % 2 == 0 ? "minecraft:polished_deepslate" : "minecraft:chiseled_deepslate");
        for (String ore : new String[]{"iron", "gold", "diamond", "emerald", "coal", "lapis"}) {
            both(u + "deepslate_" + ore + "_ore", ANY, "minecraft:deepslate_" + ore + "_ore");
        }
        both(u + "deepslate_redstone_ore", ANY, "minecraft:deepslate_redstone_ore[lit=false]");
        both(u + "deepslate_redstone_ore_lit", ANY, "minecraft:deepslate_redstone_ore[lit=true]");

        // BlockFullWood: meta clamped to 0..5 = oak, spruce, birch, jungle, acacia, dark oak (bark on all sides)
        String[] woods = {"oak", "spruce", "birch", "jungle", "acacia", "dark_oak"};
        for (int m = 0; m < 16; m++) both(u + "wood", m, "minecraft:" + woods[Math.min(m, 5)] + "_wood[axis=y]");
        for (String w : woods) {
            // BlockGenericStrippedLog extends BlockRotatedPillar; meta 12 (all bark) = stripped wood
            for (int m = 0; m < 16; m++) {
                int k = (m >> 2) & 3;
                both(u + "stripped_log_" + w, m, k == 3 ? "minecraft:stripped_" + w + "_wood[axis=y]"
                        : "minecraft:stripped_" + w + "_log[axis=" + AXES[k] + "]");
            }
        }
        // 1.12 vanilla ids of the 1.8 wood variants (same metadata layout as UpToDate's BlockDoor / BlockFence /
        // BlockFenceGate subclasses); vanilla joins door halves and connects fences
        String[] w12 = {"spruce", "birch", "jungle", "dark_oak", "acacia"};
        int[] fence = {188, 189, 190, 191, 192}, gate = {183, 184, 185, 186, 187}, door = {193, 194, 195, 197, 196};
        for (int i = 0; i < 5; i++) {
            both(u + "fence_" + w12[i], ANY, "#" + fence[i] + ":0");
            both(u + "fence_gate_" + w12[i], ANY, "#" + gate[i]);
            block(u + "door_" + w12[i], ANY, "#" + door[i]);
            // BlockGenericTrapDoor extends BlockTrapDoor (GenericTrapdoorState writes the vanilla layout)
            both(u + "trap_door_" + w12[i], ANY, "#96>minecraft:" + w12[i] + "_trapdoor");
            both(u + "button_" + w12[i], ANY, "#143>minecraft:" + w12[i] + "_button");
            both(u + "pressure_plate_" + w12[i], ANY, "#72>minecraft:" + w12[i] + "_pressure_plate");
        }
        both(u + "trap_door_iron", ANY, "#167");
        item(u + "itemDoorAcacia", ANY, "minecraft:acacia_door");
        item(u + "itemDoorBirch", ANY, "minecraft:birch_door");
        item(u + "itemDoorDarkOak", ANY, "minecraft:dark_oak_door");
        item(u + "itemDoorJungle", ANY, "minecraft:jungle_door");
        item(u + "itemDoorSpruce", ANY, "minecraft:spruce_door");

        both(u + "coarse_dirt", ANY, "minecraft:coarse_dirt");
        both(u + "prismarine_block", ANY, "minecraft:prismarine");
        both(u + "prismarine_brick", ANY, "minecraft:prismarine_bricks");
        both(u + "dark_prismarine_block", ANY, "minecraft:dark_prismarine");
        both(u + "sea_lantern", ANY, "minecraft:sea_lantern");
        for (int m = 0; m < 16; m++) both(u + "sponge", m, m % 2 == 0 ? "minecraft:sponge" : "minecraft:wet_sponge");
        both(u + "red_nether_bricks", ANY, "minecraft:red_nether_bricks");
        both(u + "nether_wart_block", ANY, "minecraft:nether_wart_block");
        both(u + "magma_block", ANY, "minecraft:magma_block");
        both(u + "smooth_quartz", ANY, "minecraft:smooth_quartz");
        both(u + "end_stone_bricks", ANY, "minecraft:end_stone_bricks");
        both(u + "purpur_block", ANY, "minecraft:purpur_block");
        for (int m = 0; m < 16; m++) {
            both(u + "purpur_pillar", m, "minecraft:purpur_pillar[axis=" + AXES[(m >> 2) & 3] + "]");
            both(u + "bone_block", m, "minecraft:bone_block[axis=" + AXES[(m >> 2) & 3] + "]");
        }
        both(u + "smooth_sandstone", ANY, "minecraft:smooth_sandstone");
        // BlockRedSandStone: 3 smooth (top texture on all sides), 1 chiseled, 2 cut, others plain
        String[] red = {"red_sandstone", "chiseled_red_sandstone", "cut_red_sandstone", "smooth_red_sandstone"};
        for (int m = 0; m < 16; m++) both(u + "red_sandstone", m, "minecraft:" + (m < 4 ? red[m] : red[0]));
        both(u + "grass_path", ANY, "minecraft:dirt_path");
        // BlockSweetBerryBush: age = meta & 3; the item is sweet_berries
        for (int m = 0; m < 16; m++) block(u + "sweet_berry_bush", m, "minecraft:sweet_berry_bush[age=" + (m & 3) + "]");
        // BlockLantern#onBlockPlaced: 1 = hanging below a block, 0 = standing
        for (int m = 0; m < 16; m++) both(u + "lantern", m, "minecraft:lantern[hanging=" + ((m & 1) == 1) + "]");
        // BlockBarrel: VanillaPistonStyleOrientationState = BlockPistonBase.determineOrientation (0 down, 1 up, 2 north,
        // 3 south, 4 west, 5 east), the opening faces that way; its tile entity "uptodate.barrel" keeps 27 Items
        String[] piston = {"down", "up", "north", "south", "west", "east", "up", "up"};
        for (int m = 0; m < 16; m++) both(u + "barrel", m, "minecraft:barrel[facing=" + piston[m & 7] + ",open=false]");
        blockEntity("uptodate:barrel", "uptodate.barrel", "Chest", "minecraft:chest", "minecraft:barrel");
        // BlockGlazedTerracotta (one block per colour): meta = player's horizontal direction (0 south, 1 west, 2 north,
        // 3 east) when placed; vanilla faces the opposite way
        String[] glazed = {"north", "east", "south", "west"};
        for (int c = 0; c < 16; c++) {
            for (int m = 0; m < 16; m++) {
                both(u + "glazed_terracotta_" + COLORS[c], m, "minecraft:" + COLORS[c] + "_glazed_terracotta[facing=" + glazed[m & 3] + "]");
            }
            both(u + "concrete", c, "minecraft:" + COLORS[c] + "_concrete");
            both(u + "concrete_powder", c, "minecraft:" + COLORS[c] + "_concrete_powder");
        }
        // BlockNewFlower: meta % 2 = cornflower, lily of the valley
        for (int m = 0; m < 16; m++) both(u + "flower", m, m % 2 == 0 ? "minecraft:cornflower" : "minecraft:lily_of_the_valley");
        both(u + "wither_rose", ANY, "minecraft:wither_rose");
        // BlockUnlimitedPot extends BlockFlowerPot (vanilla FlowerPot tile entity): vanilla's pot upgrade
        both(u + "unlimited_pot", ANY, "#140");

        // BlockGenericStairs extends BlockStairs (vanilla layout): through oak stairs, then the real block
        String[][] stairs = {{"stone", "stone"}, {"granite", "granite"}, {"diorite", "diorite"}, {"andesite", "andesite"},
                {"polished_granite", "polished_granite"}, {"polished_diorite", "polished_diorite"},
                {"polished_andesite", "polished_andesite"}, {"cobbled_deepslate", "cobbled_deepslate"},
                {"polished_deepslate", "polished_deepslate"}, {"deepslate_bricks", "deepslate_brick"},
                {"deepslate_tiles", "deepslate_tile"}, {"red_nether_bricks", "red_nether_brick"},
                {"smooth_quartz", "smooth_quartz"}, {"prismarine", "prismarine"}, {"prismarine_bricks", "prismarine_brick"},
                {"dark_prismarine", "dark_prismarine"}, {"smooth_sandstone", "smooth_sandstone"},
                {"smooth_red_sandstone", "smooth_red_sandstone"}, {"end_stone_bricks", "end_stone_brick"},
                {"mossy_stone_bricks", "mossy_stone_brick"}, {"mossy_cobblestone", "mossy_cobblestone"}};
        for (String[] s : stairs) both(u + "stairs_" + s[0], ANY, "#53>minecraft:" + s[1] + "_stairs");
        both(u + "stairs_purpur", ANY, "#203");
        both(u + "stairs_red_sandstone", ANY, "#180");

        // BlockGenericSlab extends BlockSlab: meta & 8 = top; the double slab is its own block "double_slab_*"
        String[][] slabs = {{"stone", "stone"}, {"granite", "granite"}, {"diorite", "diorite"}, {"andesite", "andesite"},
                {"polished_granite", "polished_granite"}, {"polished_diorite", "polished_diorite"},
                {"polished_andesite", "polished_andesite"}, {"cobbled_deepslate", "cobbled_deepslate"},
                {"polished_deepslate", "polished_deepslate"}, {"deepslate_bricks", "deepslate_brick"},
                {"deepslate_tiles", "deepslate_tile"}, {"red_nether_bricks", "red_nether_brick"},
                {"smooth_quartz", "smooth_quartz"}, {"end_stone_bricks", "end_stone_brick"},
                {"mossy_stone_bricks", "mossy_stone_brick"}, {"mossy_cobblestone", "mossy_cobblestone"},
                {"cut_sandstone", "cut_sandstone"}, {"smooth_sandstone", "smooth_sandstone"},
                {"red_sandstone", "red_sandstone"}, {"cut_red_sandstone", "cut_red_sandstone"},
                {"smooth_red_sandstone", "smooth_red_sandstone"}, {"purpur", "purpur"}, {"prismarine", "prismarine"},
                {"prismarine_bricks", "prismarine_brick"}, {"dark_prismairne", "dark_prismarine"}};
        for (String[] s : slabs) {
            for (int m = 0; m < 16; m++) {
                both(u + "slab_" + s[0], m, "minecraft:" + s[1] + "_slab[type=" + ((m & 8) != 0 ? "top" : "bottom") + "]");
            }
            both(u + "double_slab_" + s[0], ANY, "minecraft:" + s[1] + "_slab[type=double]");
        }

        // BlockGenericWall extends BlockWall (metadata unused): through the cobblestone wall (connections), then the
        // real block. 1.20.4 has no prismarine brick / dark prismarine wall: prismarine brick wall -> prismarine_wall
        // (closest look, user decision 2026-11-11); dark prismarine wall (unused in the user's worlds) stays a placeholder.
        String[][] walls = {{"bricks", "brick"}, {"stone_bricks", "stone_brick"}, {"mossy_stone_bricks", "mossy_stone_brick"},
                {"cobbled_deepslate", "cobbled_deepslate"}, {"polished_deepslate", "polished_deepslate"},
                {"deepslate_bricks", "deepslate_brick"}, {"deepslate_tiles", "deepslate_tile"}, {"sandstone", "sandstone"},
                {"red_sandstone", "red_sandstone"}, {"nether_bricks", "nether_brick"}, {"red_nether_bricks", "red_nether_brick"},
                {"end_stone_bricks", "end_stone_brick"}, {"andesite", "andesite"}, {"diorite", "diorite"},
                {"granite", "granite"}, {"prismarine", "prismarine"}, {"prismarine_brick", "prismarine"}};
        for (String[] s : walls) both(u + "wall_" + s[0], ANY, "#139:0>minecraft:" + s[1] + "_wall");

        // items
        item(u + "prismarine_crystals", ANY, "minecraft:prismarine_crystals");
        item(u + "prismarine_shard", ANY, "minecraft:prismarine_shard");
        item(u + "iron_nugget", ANY, "minecraft:iron_nugget");
        item(u + "raw_mutton", ANY, "minecraft:mutton");
        item(u + "cooked_mutton", ANY, "minecraft:cooked_mutton");
        item(u + "sweet_berries", ANY, "minecraft:sweet_berries");
        item(u + "sweet_berry_bush", ANY, "minecraft:sweet_berries");
        item(u + "armor_stand", ANY, "minecraft:armor_stand");
        for (String w : new String[]{"acacia", "birch", "dark_oak", "jungle", "spruce"}) item(u + "item_boat_" + w, ANY, "minecraft:" + w + "_boat");
        // ItemPlainDye: 0 blue, 1 white, 2 black, 3 brown
        String[] dyes = {"blue", "white", "black", "brown"};
        for (int d = 0; d < 4; d++) item(u + "dye", d, "minecraft:" + dyes[d] + "_dye");
        // ItemSuspiciousStew: damage = the flower (effect); 1.20.4 keeps the effect in a tag (not converted)
        item(u + "suspicious_stew", ANY, "minecraft:suspicious_stew");
    }

    private static void both(String name, int meta, String state) {
        block(name, meta, state);
        item(name, meta, "@block");
    }

    // ================================================================== file

    /** optional extra entries (server / instance config), same meaning as the table */
    public static final String FILE_NAME = "rtm_legacy_mod_content.txt";

    /**
     * Lines {@code block <legacy name> <meta|*> <target>}, {@code item <legacy name> <damage|*> <1.20.4 item id>} and
     * {@code remove / keep <namespace or name>} (unmapped content removed / kept as placeholders); a line starting with {@code #}, or {@code " #"} followed by a non-digit, is a comment.
     */
    static void loadFile(java.nio.file.Path file) {
        if (!java.nio.file.Files.isRegularFile(file)) return;
        int n = 0;
        try {
            for (String line : java.nio.file.Files.readAllLines(file, java.nio.charset.StandardCharsets.UTF_8)) {
                String l = line.trim();
                if (l.startsWith("#")) continue;
                int hash = l.indexOf(" #");
                if (hash >= 0 && !l.substring(hash + 2).matches("\\d.*")) l = l.substring(0, hash).trim();
                if (l.isEmpty()) continue;
                String[] p = l.split("\\s+", 4);
                if (p.length == 2 && (p[0].equals("remove") || p[0].equals("keep"))) {
                    if (p[0].equals("remove")) remove(p[1]);
                    else REMOVED.remove(p[1]);
                    n++;
                    continue;
                }
                if (p.length != 4 || !(p[0].equals("block") || p[0].equals("item"))) {
                    RTMCore.LOGGER.error("[RTM world conversion] {}: cannot read line '{}'", file.getFileName(), line);
                    continue;
                }
                int meta = p[2].equals("*") ? ANY : Integer.parseInt(p[2]);
                if (p[0].equals("block")) block(p[1], meta, p[3]);
                else item(p[1], meta, p[3]);
                n++;
            }
        } catch (java.io.IOException | NumberFormatException e) {
            RTMCore.LOGGER.error("[RTM world conversion] cannot read {}", file, e);
        }
        RTMCore.LOGGER.info("[RTM world conversion] {} other-mod mappings from {}", n, file);
    }

    // ================================================================== API

    /** {@code meta} = 0..15 or {@link #ANY} */
    public static void block(String legacyName, int meta, String target) {
        BLOCKS.computeIfAbsent(legacyName, k -> new HashMap<>()).put(meta, target);
    }

    /** {@code damage} = item damage or {@link #ANY} */
    public static void item(String legacyName, int damage, String itemId) {
        ITEMS.computeIfAbsent(legacyName, k -> new HashMap<>()).put(damage, itemId);
    }

    /**
     * Unmapped blocks / items of a mod ({@code "chisel"}) or of one registry name ({@code "chisel:marble"}) are removed
     * (air / no item) instead of being kept as placeholders.
     */
    public static void remove(String namespaceOrName) {
        REMOVED.add(namespaceOrName);
    }

    /** whether an unmapped block / item of this registry name is removed rather than kept as a placeholder */
    public static boolean isRemoved(String legacyName) {
        if (legacyName == null) return false;
        if (REMOVED.contains(legacyName)) return true;
        int c = legacyName.indexOf(':');
        return c > 0 && REMOVED.contains(legacyName.substring(0, c));
    }

    /**
     * Another mod's tile entity that belongs to a mapped block: renamed to a vanilla tile entity (1.7.10 / 1.12 id)
     * so that vanilla upgrades its contents, then given its 1.20.4 block entity id.
     */
    public static void blockEntity(String legacyBlock, String legacyId, String vanilla1710, String vanilla1122, String target) {
        TILES.put(legacyId, new String[]{vanilla1710, vanilla1122, target});
        TILE_BLOCKS.add(legacyBlock);
    }

    /** whether a mapped block of this name may carry a tile entity listed by {@link #blockEntity} */
    static boolean hasTileEntity(String legacyBlock) {
        return TILE_BLOCKS.contains(legacyBlock);
    }

    /** whether the table has any block entry for this name (fast path for the per-block loop) */
    static boolean hasBlock(String legacyName) {
        return legacyName != null && BLOCKS.containsKey(legacyName);
    }

    /** every block name / meta key of the table (dev checks) */
    static Map<String, Map<Integer, String>> blockTable() {
        return BLOCKS;
    }

    /** the target of an other-mod block, or null when it is not mapped (or the target does not parse) */
    public static Target blockTarget(String legacyName, int meta) {
        Map<Integer, String> m = BLOCKS.get(legacyName);
        if (m == null) return null;
        String s = m.getOrDefault(meta, m.get(ANY));
        if (s == null) return null;
        Target t = PARSED.computeIfAbsent(s, LegacyModContent::parse);
        return t == INVALID ? null : t;
    }

    /** the 1.20.4 state of an other-mod block without its neighbours, or null when it is not mapped */
    public static BlockState blockState(String legacyName, int meta) {
        Target t = blockTarget(legacyName, meta);
        return t == null ? null : t.resolve(meta);
    }

    /** {vanilla stand-in id for this source, 1.20.4 id} of a mapped other-mod tile entity, or null */
    static String[] tileEntity(String legacyId, boolean is1710) {
        String[] t = TILES.get(legacyId);
        return t == null ? null : new String[]{is1710 ? t[0] : t[1], t[2]};
    }

    /** the 1.20.4 item id of an other-mod item, or null when it is not mapped / not registered */
    public static String itemId(String legacyName, int damage) {
        Map<Integer, String> m = ITEMS.get(legacyName);
        if (m == null) return null;
        String s = m.getOrDefault(damage, m.get(ANY));
        if (s == null) return null;
        if (s.equals("@block")) {
            BlockState st = blockState(legacyName, damage);
            Item it = st == null ? Items.AIR : st.getBlock().asItem();
            return it == Items.AIR ? null : BuiltInRegistries.ITEM.getKey(it).toString();
        }
        ResourceLocation rl = ResourceLocation.tryParse(s);
        return rl != null && BuiltInRegistries.ITEM.containsKey(rl) ? rl.toString() : null;
    }

    private static final Map<Long, Boolean> STABLE = new ConcurrentHashMap<>();

    /**
     * Whether an item id written into an old item stack comes out of vanilla's item fixes (from {@code version}) unchanged.
     * Not always: 1.14 renamed {@code stone_slab} (now plain stone) to {@code smooth_stone_slab}, the flattening turned
     * {@code stone_stairs} into cobblestone stairs. Such stacks are converted after vanilla's fixes instead.
     */
    static boolean survivesVanillaFixes(String itemId, int version) {
        long key = ((long) itemId.hashCode() << 32) ^ (version & 0xffffffffL);
        return STABLE.computeIfAbsent(key, k -> {
            CompoundTag in = new CompoundTag();
            in.putString("id", itemId);
            in.putByte("Count", (byte) 1);
            Tag out = DataFixers.getDataFixer().update(References.ITEM_STACK, new Dynamic<>(NbtOps.INSTANCE, (Tag) in),
                    version, SharedConstants.getCurrentVersion().getDataVersion().getVersion()).getValue();
            return out instanceof CompoundTag c && itemId.equals(c.getString("id"));
        });
    }

    private static Target parse(String s) {
        try {
            if (s.startsWith("#")) {
                int gt = s.indexOf('>');
                String id = gt >= 0 ? s.substring(1, gt) : s.substring(1);
                int colon = id.indexOf(':');
                int legacyId = Integer.parseInt(colon >= 0 ? id.substring(0, colon) : id);
                int legacyMeta = colon >= 0 ? Integer.parseInt(id.substring(colon + 1)) : -1;
                Block swap = null;
                if (gt >= 0) {
                    ResourceLocation rl = new ResourceLocation(s.substring(gt + 1));
                    if (!BuiltInRegistries.BLOCK.containsKey(rl)) throw new IllegalArgumentException("unknown block " + rl);
                    swap = BuiltInRegistries.BLOCK.get(rl);
                }
                if (legacyId <= 0 || legacyId > 255 || legacyMeta > 15) throw new IllegalArgumentException("vanilla id / meta out of range");
                return new Target(null, legacyId, legacyMeta, swap);
            }
            return new Target(BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), s, false).blockState(), -1, -1, null);
        } catch (CommandSyntaxException | RuntimeException e) {
            RTMCore.LOGGER.error("[RTM world conversion] other-mod block table: invalid target '{}': {}", s, e.getMessage());
            return INVALID;
        }
    }

    // last: the table uses the static fields above
    static {
        register();
    }
}
