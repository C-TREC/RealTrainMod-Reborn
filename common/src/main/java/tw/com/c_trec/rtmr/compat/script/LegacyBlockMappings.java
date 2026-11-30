package tw.com.c_trec.rtmr.compat.script;

import tw.com.c_trec.rtmr.compat.legacy.LegacyBlocks;
import tw.com.c_trec.rtmr.compat.legacy.LegacyVanillaFields;
import tw.com.c_trec.rtmr.compat.legacy.LegacyBlocks.LegacyBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import static tw.com.c_trec.rtmr.compat.script.LegacyMembers.method;
import static tw.com.c_trec.rtmr.compat.script.LegacyMembers.staticField;
import static tw.com.c_trec.rtmr.compat.script.LegacyMembers.staticMethod;

/**
 * Pre-flattening block API for pack scripts: Blocks.xxx, getBlock/getBlockMetadata/setBlock (1.7.10),
 * IBlockState.getBlock / Block.getMetaFromState / getStateFromMeta (1.12.2), Block.getIdFromBlock.
 * Blocks are represented by {@link LegacyBlock} so {@code world.getBlock(..) == Blocks.stained_glass} keeps
 * working although 1.20.4 split such blocks per colour. See {@link LegacyBlocks}.
 */
final class LegacyBlockMappings {
    private LegacyBlockMappings() {
    }

    private static int i(Object o) {
        return LegacyMembers.toInt32(o);
    }

    private static BlockPos pos(Object[] a) {
        return new BlockPos(i(a[0]), i(a[1]), i(a[2]));
    }

    /** a block argument from a script: LegacyBlock (Blocks.xxx) or a real 1.20.4 Block */
    static BlockState stateOf(Object block, int meta) {
        if (block instanceof LegacyBlock lb) return lb.getState(meta);
        if (block instanceof Block b) {
            LegacyBlock lb = LegacyBlocks.blockOf(b.defaultBlockState());
            return lb != null ? lb.getState(meta) : b.defaultBlockState();
        }
        return Blocks.AIR.defaultBlockState();
    }

    static void register() {
        // net.minecraft.init.Blocks.<srg | 1.7.10 name | 1.12.2 NAME>
        for (String[] f : LegacyVanillaFields.BLOCKS) {
            String srg = f[0];
            String[] names = java.util.Arrays.stream(f).filter(s -> !s.isEmpty()).toArray(String[]::new);
            staticField(Blocks.class, () -> LegacyBlocks.byField(srg), names);
        }

        // 1.7.10 World
        method(Level.class, (w, a) -> LegacyBlocks.legacyBlockOrModern(w.getBlockState(pos(a))), "func_147439_a", "getBlock");
        method(Level.class, (w, a) -> LegacyBlocks.metaOf(w.getBlockState(pos(a))), "func_72805_g", "getBlockMetadata");
        // setBlock(x, y, z, block[, meta, flags]) -> boolean
        method(Level.class, (w, a) -> w.setBlock(pos(a), stateOf(a[3], a.length > 4 ? i(a[4]) : 0), a.length > 5 ? i(a[5]) : 3),
                "func_147465_d", "func_147449_b", "setBlock");
        method(Level.class, (w, a) -> {
            BlockPos p = pos(a);
            LegacyBlock lb = LegacyBlocks.blockOf(w.getBlockState(p));
            return lb != null && w.setBlock(p, lb.getState(i(a[3])), a.length > 4 ? i(a[4]) : 3);
        }, "func_72921_c", "setBlockMetadataWithNotify");
        method(Level.class, (w, a) -> w.setBlock(pos(a), Blocks.AIR.defaultBlockState(), 3), "func_147468_f", "setBlockToAir");
        method(Level.class, (w, a) -> w.isEmptyBlock(a.length == 1 ? (BlockPos) a[0] : pos(a)), "func_147437_c", "isAirBlock"); // 1.7.10 (x, y, z), 1.12 (pos)
        // 1.12.2 World.setBlockState(pos, state[, flags])
        method(Level.class, (w, a) -> w.setBlock((BlockPos) a[0], (BlockState) a[1], a.length > 2 ? i(a[2]) : 3), "func_180501_a", "func_175656_a", "setBlockState");
        method(Level.class, (w, a) -> w.setBlock((BlockPos) a[0], Blocks.AIR.defaultBlockState(), 3), "func_175698_g", "setBlockToAir");

        // 1.12.2 IBlockState.getBlock()
        method(BlockState.class, (s, a) -> LegacyBlocks.legacyBlockOrModern(s), "func_177230_c", "getBlock");

        // LegacyBlock instance methods (Block in 1.12.2)
        method(LegacyBlock.class, (b, a) -> b.getDefaultState(), "func_176223_P", "getDefaultState");
        method(LegacyBlock.class, (b, a) -> b.getState(i(a[0])), "func_176203_a", "getStateFromMeta");
        method(LegacyBlock.class, (b, a) -> LegacyBlocks.metaOf((BlockState) a[0]), "func_176201_c", "getMetaFromState");
        method(LegacyBlock.class, (b, a) -> "tile." + b.name, "func_149739_a", "getUnlocalizedName");

        // static Block helpers
        staticMethod(Block.class, a -> a[0] instanceof LegacyBlock lb ? lb.id
                : idOf(a[0]), "func_149682_b", "getIdFromBlock");
        staticMethod(Block.class, a -> blockById(i(a[0])), "func_149729_e", "getBlockById");
        staticMethod(Block.class, a -> LegacyBlocks.byName(String.valueOf(a[0])), "func_149684_b", "getBlockFromName");
        // 1.12 Block.getStateId(state) = getIdFromBlock(block) + (getMetaFromState(state) << 12) (SuperRailBuilderX
        // keeps the metadata of a promoted rail base with it: (getStateId(state) >>> 12) & 15) and its inverse
        staticMethod(Block.class, a -> stateId((BlockState) a[0]), "func_176210_f", "getStateId");
        staticMethod(Block.class, a -> stateById(i(a[0])), "func_176220_d", "getStateById");
    }

    /**
     * ids of blocks without a pre-flattening id (RTM's own blocks, other mods, blocks added after 1.12): 256 + the
     * block registry id, below 4096 like a 1.12 block id (getStateId keeps the metadata above bit 12). 1.12 gave such
     * blocks their registry id too; the number differs from the old world's (it was per world, these are per game:
     * stable while the mod set stays).
     */
    private static final int MODERN_ID_BASE = LegacyBlocks.MODERN_ID_BASE;

    private static int modernId(Block b) {
        int id = MODERN_ID_BASE + net.minecraft.core.registries.BuiltInRegistries.BLOCK.getId(b);
        return id < 4096 ? id : -1;
    }

    /** 1.12 getBlockById: a pre-flattening id -> LegacyBlock, an id of {@link #modernId} -> that block, else null */
    private static Object blockById(int id) {
        if (id >= MODERN_ID_BASE && id < 4096) {
            // a defaulted registry: an unused id gives air, as 1.12 Block.REGISTRY#getObjectById
            return net.minecraft.core.registries.BuiltInRegistries.BLOCK.byId(id - MODERN_ID_BASE);
        }
        return LegacyBlocks.byId(id);
    }

    private static int stateId(BlockState state) {
        LegacyBlock lb = LegacyBlocks.blockOf(state);
        if (lb != null) return lb.id + (LegacyBlocks.metaOf(state) << 12);
        return modernId(state.getBlock()) + (jp.ngt.ngtlib.block.BlockUtil.getMetadata(state) << 12);
    }

    private static BlockState stateById(int stateId) {
        int id = stateId & 4095, meta = (stateId >>> 12) & 15;
        if (id >= MODERN_ID_BASE) {
            Object b = blockById(id);
            return b instanceof Block block ? jp.ngt.ngtlib.block.BlockUtil.getStateFromMeta(block, meta) : Blocks.AIR.defaultBlockState();
        }
        return LegacyBlocks.toState(id, meta);
    }

    private static int idOf(Object block) {
        if (block instanceof Block b) {
            LegacyBlock lb = LegacyBlocks.blockOf(b.defaultBlockState());
            return lb != null ? lb.id : modernId(b);
        }
        return -1;
    }
}
