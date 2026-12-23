package tw.com.c_trec.rtmr.chunk;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import java.util.Comparator;

/**
 * Whether a block can be read without waiting for its chunk. On a server, Level#hasChunkAt / isLoaded / hasChunk are
 * already true while a chunk with a ticket is still loading, and a block read there makes the server thread wait until
 * the chunk has loaded (seconds while trains keep many chunks queued). This is 1.12 World#isBlockLoaded: the chunk is
 * loaded now. Server thread only: off it, ServerChunkCache#getChunkNow returns null.
 */
public final class LoadedChunks {
    private LoadedChunks() {
    }

    /** the chunk of block (x, z) is loaded; always true on a client, where reads never wait */
    public static boolean has(Level level, int x, int z) {
        return level == null || level.isClientSide || level.getChunkSource().getChunkNow(x >> 4, z >> 4) != null;
    }

    /** the chunks of every block within {@code r} blocks of (x, z) are loaded (redstone reads reach up to 2 blocks) */
    public static boolean around(Level level, int x, int z, int r) {
        return has(level, x - r, z - r) && has(level, x + r, z - r) && has(level, x - r, z + r) && has(level, x + r, z + r);
    }

    /** keeps a requested chunk loaded (FULL, not ticking) for 5 seconds; refreshed while it is requested again */
    private static final TicketType<ChunkPos> REQUEST = TicketType.create("rtmr_read", Comparator.comparingLong(ChunkPos::toLong), 100);

    /**
     * {@link #has} that, when false, has the chunk loaded off the server thread: 1.12 loaded it at the read, so the
     * value read once it has loaded is the same, a few ticks later
     */
    public static boolean request(Level level, int x, int z) {
        if (has(level, x, z)) {
            return true;
        }
        if (level instanceof ServerLevel server) {
            ChunkPos pos = new ChunkPos(x >> 4, z >> 4);
            server.getChunkSource().addRegionTicket(REQUEST, pos, 0, pos);
        }
        return false;
    }

    /** {@link #around} requesting the chunks not loaded */
    public static boolean requestAround(Level level, int x, int z, int r) {
        return request(level, x - r, z - r) & request(level, x + r, z - r) & request(level, x - r, z + r) & request(level, x + r, z + r);
    }
}
