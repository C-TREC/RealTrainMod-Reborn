package tw.com.c_trec.rtmr.ngtlib.sound;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/**
 * two client sound states the RTM sound code checks.
 * <ul>
 * <li>Restarts of the sound engine. A resource reload restarts it (SoundEngine#reload, see SoundEngineReloadMixin) and
 * every playing sound is dropped without being stopped. The vehicle sound updaters and the block entity sound players
 * keep their sound objects and only start a sound again when theirs is gone or stopped, so the running sounds of the
 * trains would stay silent after a reload (1.7.10 / 1.12 the same). They compare {@link #generation()} and play their
 * sounds again after a restart.</li>
 * <li>Stalls of the client. While the client thread stands still (a resource reload, opening a heavy screen), the one-shot
 * sounds due meanwhile pile up (sound packets from the server, the rail joints the catching-up trains pass) and would
 * all start together when it goes on. One-shot RTM sounds are dropped from a tick that comes more than
 * {@link #STALL_NANOS} after the previous one until the ticks are paced normally again (the catch-up ticks of the
 * same frame included); looping sounds are left alone.</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class SoundEngineState {
    private static final long STALL_NANOS = 1_000_000_000L;
    /** ticks closer than this belong to the catch-up after a stall (normal ticks are 50 ms apart) */
    private static final long CATCH_UP_NANOS = 25_000_000L;

    private static volatile int generation;
    private static long lastTick;
    private static boolean afterStall;

    private SoundEngineState() {
    }

    /** the sound engine restarted (all its sounds dropped) */
    public static void onEngineRestarted() {
        ++generation;
    }

    /** changes whenever the sound engine restarted */
    public static int generation() {
        return generation;
    }

    /** client tick start */
    public static void onClientTick() {
        long now = System.nanoTime();
        if (lastTick != 0L) {
            long gap = now - lastTick;
            if (gap > STALL_NANOS) {
                afterStall = true;
            } else if (gap >= CATCH_UP_NANOS) {
                afterStall = false;
            }
        }
        lastTick = now;
    }

    /** @return true: drop this one-shot sound, its time passed while the client stood still */
    public static boolean dropsOneShot() {
        return afterStall;
    }
}
