package tw.com.c_trec.rtmr.compat.script;

import net.minecraft.world.level.block.Block;
import tw.com.c_trec.rtmr.compat.legacy.LegacyBlocks;
import tw.com.c_trec.rtmr.compat.legacy.LegacyBlocks.LegacyBlock;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * {@code x instanceof SomeClass} in pack scripts where the 1.12 answer is not the 1.20 class check (both runtimes:
 * the Nashorn {@code ScriptRuntime.INSTANCEOF} mixin and sai's {@code SaiCompat.LegacyJavaClass#hasInstance}):
 * <ul>
 * <li>a {@link LegacyBlock} (what scripts get from {@code Blocks.xxx}, {@code getBlock()}: a 1.12 block) is tested
 * as its 1.20 block, so {@code Blocks.oak_stairs instanceof BlockStairs} holds as in 1.12;</li>
 * <li>a 1.12 class whose instances are spread over a 1.20 class shared with other blocks is a marker class with its
 * own test: {@link BlockLog} (1.12 {@code BlockLog} = the blocks {@code log} / {@code log2}; 1.20 logs are
 * {@code RotatedPillarBlock} like hay, quartz / purpur pillars and bone blocks, which 1.12 did not count).</li>
 * </ul>
 */
public final class LegacyInstanceof {
    private static final Map<Class<?>, Predicate<Object>> MARKERS = new ConcurrentHashMap<>();

    /** stand-in of 1.12 {@code net.minecraft.block.BlockLog} (never instantiated; see {@link LegacyInstanceof}) */
    public static final class BlockLog {
        private BlockLog() {
        }
    }

    static {
        MARKERS.put(BlockLog.class, o -> legacyName(o, "log", "log2"));
    }

    private LegacyInstanceof() {
    }

    /** classes this class answers for (sai wraps them in its legacy class wrapper) */
    public static boolean handles(Class<?> target) {
        return MARKERS.containsKey(target) || blockType(target);
    }

    /** the 1.12 answer of {@code obj instanceof target}, or null for the plain Java class check */
    public static Boolean test(Class<?> target, Object obj) {
        Predicate<Object> marker = MARKERS.get(target);
        if (marker != null) {
            return marker.test(obj);
        }
        // a block class, or an interface of blocks (ITileEntityProvider = EntityBlock ...)
        if (obj instanceof LegacyBlock lb && !target.isInstance(obj) && blockType(target)) {
            return target.isInstance(lb.getBlock());
        }
        return null;
    }

    /** a block class, or a Minecraft interface (EntityBlock = 1.12 ITileEntityProvider ...) */
    private static boolean blockType(Class<?> target) {
        return Block.class.isAssignableFrom(target) || (target.isInterface() && target.getName().startsWith("net.minecraft."));
    }

    /** a block (LegacyBlock or 1.20 block) whose pre-flattening block is one of the names */
    private static boolean legacyName(Object o, String... names) {
        LegacyBlock lb = o instanceof LegacyBlock l ? l : o instanceof Block b ? LegacyBlocks.blockOf(b.defaultBlockState()) : null;
        if (lb == null) return false;
        for (String n : names) {
            if (n.equals(lb.name)) return true;
        }
        return false;
    }
}
