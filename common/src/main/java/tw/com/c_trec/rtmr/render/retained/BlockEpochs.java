package tw.com.c_trec.rtmr.render.retained;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;

/**
 * port (perf, retained renderer P1): a counter per chunk section of the client level, raised by every block change
 * within one block of it (LevelRenderer#blockChanged). Part of the signature of block entity kinds whose drawing reads
 * the blocks next to them (a pipe connecting to its neighbours, a sign hidden under a block, a signal's base block):
 * any block change there runs their call again at once instead of waiting for the recheck. Render thread only.
 */
@Environment(EnvType.CLIENT)
public final class BlockEpochs {
    private BlockEpochs() {
    }

    private static final Long2IntOpenHashMap MAP = new Long2IntOpenHashMap();

    /** a block changed at {@code p} (client level) */
    public static void changed(BlockPos p) {
        if (MAP.size() > 65536) MAP.clear(); // every counter back to 0: every signature changes once
        int x0 = (p.getX() - 1) >> 4, x1 = (p.getX() + 1) >> 4;
        int y0 = (p.getY() - 1) >> 4, y1 = (p.getY() + 1) >> 4;
        int z0 = (p.getZ() - 1) >> 4, z1 = (p.getZ() + 1) >> 4;
        for (int x = x0; x <= x1; ++x) {
            for (int y = y0; y <= y1; ++y) {
                for (int z = z0; z <= z1; ++z) MAP.addTo(SectionPos.asLong(x, y, z), 1);
            }
        }
    }

    /** the counter of the section of {@code p}: changes when a block within one block of the section changed */
    public static int at(BlockPos p) {
        return MAP.get(SectionPos.asLong(p.getX() >> 4, p.getY() >> 4, p.getZ() >> 4));
    }

    /** level left */
    public static void clear() {
        MAP.clear();
    }
}
