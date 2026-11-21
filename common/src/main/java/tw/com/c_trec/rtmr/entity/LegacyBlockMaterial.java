package tw.com.c_trec.rtmr.entity;

import jp.ngt.rtm.entity.EntityBullet;

import jp.ngt.ngtlib.block.BlockContainerCustom;
import jp.ngt.ngtlib.block.BlockCustom;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyMaterial;
import tw.com.c_trec.rtmr.compat.legacy.LegacyBlocks;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Map;

/**
 * port: 1.12 {@code IBlockState#getMaterial()} for the materials EntityBullet tests (1.20 blocks have no material).
 * <ul>
 * <li>NGT / RTM blocks: their 1.12 {@link LegacyMaterial};</li>
 * <li>vanilla blocks that existed in 1.12: the material of the 1.12 block ({@link LegacyBlocks#blockOf}), table
 * below (the 1.12 Block constructors);</li>
 * <li>blocks that did not exist in 1.12: a guess from the 1.20 block tags.</li>
 * </ul>
 */
public enum LegacyBlockMaterial {
    OTHER, LEAVES, PLANTS, VINE, CIRCUITS, CARPET, GLASS, REDSTONE_LIGHT, CORAL, SNOW, CRAFTED_SNOW, CACTUS, CAKE, WOOD, ICE, PACKED_ICE;

    private static final Map<String, LegacyBlockMaterial> VANILLA = new HashMap<>();

    private static void put(LegacyBlockMaterial m, String... names) {
        for (String s : names) {
            VANILLA.put(s, m);
        }
    }

    static {
        put(LEAVES, "leaves", "leaves2");
        put(PLANTS, "sapling", "yellow_flower", "red_flower", "brown_mushroom", "red_mushroom", "wheat", "reeds", "pumpkin_stem",
                "melon_stem", "waterlily", "nether_wart", "cocoa", "carrots", "potatoes", "beetroots", "chorus_plant", "chorus_flower");
        put(VINE, "vine", "tallgrass", "deadbush", "double_plant");
        put(CIRCUITS, "redstone_wire", "torch", "redstone_torch", "unlit_redstone_torch", "lever", "stone_button", "wooden_button",
                "unpowered_repeater", "powered_repeater", "unpowered_comparator", "powered_comparator", "rail", "golden_rail",
                "detector_rail", "activator_rail", "tripwire_hook", "tripwire", "flower_pot", "skull", "ladder", "end_rod");
        put(CARPET, "carpet");
        put(GLASS, "glass", "stained_glass", "glass_pane", "stained_glass_pane", "glowstone", "sea_lantern", "beacon");
        put(REDSTONE_LIGHT, "redstone_lamp", "lit_redstone_lamp");
        put(SNOW, "snow_layer");
        put(CRAFTED_SNOW, "snow");
        put(CACTUS, "cactus");
        put(CAKE, "cake");
        put(ICE, "ice", "frosted_ice");
        put(PACKED_ICE, "packed_ice");
        put(WOOD, "planks", "log", "log2", "wooden_slab", "double_wooden_slab", "oak_stairs", "spruce_stairs", "birch_stairs",
                "jungle_stairs", "acacia_stairs", "dark_oak_stairs", "fence", "spruce_fence", "birch_fence", "jungle_fence",
                "dark_oak_fence", "acacia_fence", "fence_gate", "spruce_fence_gate", "birch_fence_gate", "jungle_fence_gate",
                "dark_oak_fence_gate", "acacia_fence_gate", "wooden_door", "spruce_door", "birch_door", "jungle_door", "acacia_door",
                "dark_oak_door", "trapdoor", "wooden_pressure_plate", "chest", "trapped_chest", "crafting_table", "bookshelf",
                "jukebox", "noteblock", "standing_sign", "wall_sign", "standing_banner", "wall_banner", "brown_mushroom_block",
                "red_mushroom_block", "daylight_detector", "daylight_detector_inverted");
    }

    public static LegacyBlockMaterial of(BlockState state) {
        Block block = state.getBlock();
        LegacyMaterial lm = null;
        if (block instanceof BlockCustom) {
            lm = ((BlockCustom) block).getLegacyMaterial();
        } else if (block instanceof BlockContainerCustom) {
            lm = ((BlockContainerCustom) block).getLegacyMaterial();
        }
        if (lm != null) {
            if (lm == LegacyMaterial.GLASS) return GLASS;
            if (lm == LegacyMaterial.PLANTS) return PLANTS;
            if (lm == LegacyMaterial.CIRCUITS) return CIRCUITS;
            return OTHER;
        }

        LegacyBlocks.LegacyBlock legacy = LegacyBlocks.blockOf(state);
        if (legacy != null) {
            return VANILLA.getOrDefault(legacy.name, OTHER);
        }

        // not in 1.12: guess from the tags
        if (state.is(BlockTags.LEAVES)) return LEAVES;
        if (state.is(BlockTags.WOOL_CARPETS)) return CARPET;
        if (state.is(BlockTags.IMPERMEABLE)) return GLASS;
        if (state.is(BlockTags.ICE)) return ICE;
        if (state.is(BlockTags.FLOWERS) || state.is(BlockTags.SAPLINGS) || state.is(BlockTags.CROPS)) return PLANTS;
        if (state.is(BlockTags.LOGS) || state.is(BlockTags.PLANKS) || state.is(BlockTags.WOODEN_STAIRS) || state.is(BlockTags.WOODEN_SLABS)
                || state.is(BlockTags.WOODEN_FENCES) || state.is(BlockTags.FENCE_GATES) || state.is(BlockTags.WOODEN_DOORS)
                || state.is(BlockTags.WOODEN_TRAPDOORS) || state.is(BlockTags.SIGNS)) return WOOD;
        return OTHER;
    }
}
