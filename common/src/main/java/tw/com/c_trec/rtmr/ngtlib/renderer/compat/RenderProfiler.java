package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL33C;

/**
 * Measurement only (-Drtm.renderprofile=true, used by the high-poly benchmark): CPU time and GPU time (GL timestamp
 * queries) of the RTM legacy render sections per frame, and the GPU time of the whole level pass. Inert (no GL calls,
 * no timing) unless enabled. Render thread only.
 */
@Environment(EnvType.CLIENT)
public final class RenderProfiler {
    public static final boolean ON = Boolean.getBoolean("rtm.renderprofile");
    /** GPU timestamps around every section (off: CPU only; thousands of rail cores = thousands of queries per frame) */
    private static final boolean GPU_SECTIONS = !"false".equals(System.getProperty("rtm.renderprofile.gpu"));

    private RenderProfiler() {
    }

    private static int depth;
    private static long sectionStart;
    private static long frameCpu;

    /** totals over the completed frames since {@link #reset} */
    public static long cpuSectionNanos, gpuSectionNanos, gpuFrameNanos;
    public static int cpuFrames, gpuFrames;

    private static final int RING = 6;
    private static final int[][] QUERIES = new int[RING][];
    private static final int[] USED = new int[RING];
    private static final boolean[] PENDING = new boolean[RING];
    private static int slot;
    private static boolean inFrame;

    public static void reset() {
        cpuSectionNanos = gpuSectionNanos = gpuFrameNanos = 0L;
        cpuFrames = gpuFrames = 0;
    }

    private static void mark() {
        int[] q = QUERIES[slot];
        if (q == null) {
            q = QUERIES[slot] = new int[64];
            GL15C.glGenQueries(q);
        }
        int n = USED[slot];
        if (n == q.length) {
            int[] more = new int[q.length * 2];
            System.arraycopy(q, 0, more, 0, q.length);
            int[] fresh = new int[q.length];
            GL15C.glGenQueries(fresh);
            System.arraycopy(fresh, 0, more, q.length, fresh.length);
            q = QUERIES[slot] = more;
        }
        GL33C.glQueryCounter(q[n], GL33C.GL_TIMESTAMP);
        USED[slot] = n + 1;
    }

    public static void sectionBegin() {
        if (!ON || !inFrame) return;
        if (depth++ == 0) {
            sectionStart = System.nanoTime();
            if (GPU_SECTIONS) mark();
        }
    }

    public static void sectionEnd() {
        if (!ON || !inFrame || depth == 0) return;
        if (--depth == 0) {
            if (GPU_SECTIONS) mark();
            frameCpu += System.nanoTime() - sectionStart;
        }
    }

    /** sub-section CPU times (ns) and counts accumulated by callers while ON (rail: 0 ballast, 1 static list, 2 dynamic script, 3 cores); logged every 2000 frames */
    public static final long[] SUB = new long[8];
    private static int subFrames;

    /** WorldRenderEvents.START */
    public static void frameBegin() {
        if (!ON) return;
        // the oldest slot is reused: collect its results first (RING frames old, normally available)
        slot = (slot + 1) % RING;
        collect(slot);
        USED[slot] = 0;
        depth = 0;
        frameCpu = 0L;
        inFrame = true;
        mark();
    }

    /** WorldRenderEvents.END */
    public static void frameEnd() {
        if (!ON || !inFrame) return;
        if (depth > 0) {
            depth = 1;
            sectionEnd();
        }
        mark();
        inFrame = false;
        PENDING[slot] = true;
        cpuSectionNanos += frameCpu;
        cpuFrames++;
        if (++subFrames == 2000) {
            StringBuilder sb = new StringBuilder("[renderprofile] per frame:");
            for (int i = 0; i < SUB.length; ++i) {
                sb.append(' ').append(i).append('=').append(String.format(java.util.Locale.ROOT, "%.3f", SUB[i] / 1e6 / subFrames));
                SUB[i] = 0L;
            }
            sb.append(" draws=").append(LegacyMeshArena.rangeDraws / subFrames).append(" callLists=").append(LegacyGL.CALL_LISTS / subFrames);
            LegacyMeshArena.rangeDraws = 0;
            LegacyGL.CALL_LISTS = 0;
            subFrames = 0;
            jp.ngt.ngtlib.io.NGTLog.debug(sb.toString());
        }
    }

    private static void collect(int s) {
        if (!PENDING[s]) return;
        PENDING[s] = false;
        int[] q = QUERIES[s];
        int n = USED[s];
        if (n < 2) return;
        long first = GL33C.glGetQueryObjecti64(q[0], GL15C.GL_QUERY_RESULT);
        long last = GL33C.glGetQueryObjecti64(q[n - 1], GL15C.GL_QUERY_RESULT);
        long sections = 0L;
        for (int i = 1; i + 1 <= n - 2; i += 2) {
            sections += GL33C.glGetQueryObjecti64(q[i + 1], GL15C.GL_QUERY_RESULT) - GL33C.glGetQueryObjecti64(q[i], GL15C.GL_QUERY_RESULT);
        }
        gpuSectionNanos += sections;
        gpuFrameNanos += last - first;
        gpuFrames++;
    }
}
