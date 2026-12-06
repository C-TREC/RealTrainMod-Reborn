package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.render.gpu.GpuQueries;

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
        LegacyGL.flushBatch(); // the timestamp after the batched draws issued before it
        int[] q = QUERIES[slot];
        if (q == null) {
            q = QUERIES[slot] = new int[64];
            GpuQueries.create(q);
        }
        int n = USED[slot];
        if (n == q.length) {
            int[] more = new int[q.length * 2];
            System.arraycopy(q, 0, more, 0, q.length);
            int[] fresh = new int[q.length];
            GpuQueries.create(fresh);
            System.arraycopy(fresh, 0, more, q.length, fresh.length);
            q = QUERIES[slot] = more;
        }
        GpuQueries.timestamp(q[n]);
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

    /**
     * LegacyGL work done outside any section that belongs to the sections (batched draws drawn after the section that
     * recorded them ended, RenderPerf.crossbatch): counted into the section CPU time of the frame; [12] of SUB as well
     */
    public static void outsideSection(long nanos) {
        if (!ON || !inFrame || depth != 0) return;
        frameCpu += nanos;
        SUB[12] += nanos;
    }

    /** block entity render calls per class while ON: [0] total ns, [1] ns inside the renderer's render(), [2] calls */
    private static final java.util.Map<Class<?>, long[]> BY_CLASS = new java.util.HashMap<>();

    /** outermost PartsRenderer#callScript calls while ON: nesting depth, [0] ns, [1] ns of the GL state snapshot, [2] calls */
    public static int scriptDepth;
    private static final long[] SCRIPT = new long[3];

    public static void script(long total, long snapshot) {
        if (!inFrame) return;
        SCRIPT[0] += total;
        SCRIPT[1] += snapshot;
        SCRIPT[2]++;
    }

    public static void byClass(Class<?> c, long total, long inner) {
        byClass(c, total, inner, 0.0D);
    }

    /** {@link #byClass}; [3] the largest distance (blocks, from the camera to the block) of a call */
    public static void byClass(Class<?> c, long total, long inner, double distSq) {
        if (!inFrame) return;
        long[] a = BY_CLASS.computeIfAbsent(c, k -> new long[4]);
        a[0] += total;
        a[1] += inner;
        a[2]++;
        a[3] = Math.max(a[3], (long) Math.sqrt(distSq));
    }

    /** sub-section CPU times (ns) and counts accumulated by callers while ON (rail: 0 ballast, 1 static list, 2 dynamic script, 3 cores); logged every 2000 frames */
    public static final long[] SUB = new long[13];
    private static int subFrames;
    /**
     * port (perf, T1): legacy draws under an Iris shader pack (LegacyGL#drawIris), ns / counts: 0 prep (texture, vertex
     * array, lightmap attribute, uniform values), 1 fast path uniforms (modelview, inverse, normal matrix ...), 2 full
     * apply, 3 draw submit + restore, 4 fast draws, 5 full applies, 6 draws that took the carried program, 7 draws,
     * 8 carried programs ended by GL outside the legacy layer (LegacyGL#onExternalGl)
     */
    public static final long[] IRIS = new long[9];

    /** {@link #IRIS} per frame over {@code frames} frames, then cleared */
    public static String irisStats(double frames) {
        double n = Math.max(1.0D, frames);
        long[] a = IRIS;
        String s = String.format(java.util.Locale.ROOT, "iris draws=%.1f fast=%.1f full=%.1f carried=%.1f carryEnds=%.1f ms prep=%.3f uniforms=%.3f apply=%.3f submit=%.3f us/draw=%.2f",
                a[7] / n, a[4] / n, a[5] / n, a[6] / n, a[8] / n, a[0] / 1e6 / n, a[1] / 1e6 / n, a[2] / 1e6 / n, a[3] / 1e6 / n,
                a[7] == 0 ? 0.0D : (a[0] + a[1] + a[2] + a[3]) / 1e3 / a[7]);
        java.util.Arrays.fill(a, 0L);
        return s;
    }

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
            sb.append(" draws=").append(LegacyMeshArena.rangeDraws / subFrames).append(" glCalls=").append(LegacyMeshArena.rangeCalls / subFrames)
                    .append(" batchCalls=").append(LegacyGL.BATCH_CALLS / subFrames).append(" callLists=").append(LegacyGL.CALL_LISTS / subFrames)
                    .append(" fullApplies=").append(LegacyGL.FULL_APPLIES / subFrames).append(" lightApplies=").append(LegacyGL.LIGHT_APPLIES / subFrames)
                    .append(" modelLists=").append(ModelListCache.REPLAYED / subFrames).append(" compiled ").append(ModelListCache.COMPILED);
            ModelListCache.REPLAYED = 0;
            LegacyGL.FULL_APPLIES = 0;
            LegacyGL.LIGHT_APPLIES = 0;
            LegacyMeshArena.rangeDraws = 0;
            LegacyMeshArena.rangeCalls = 0;
            LegacyGL.BATCH_CALLS = 0;
            LegacyGL.CALL_LISTS = 0;
            subFrames = 0;
            sb.append(" | batch ").append(LegacyGL.batchStatus());
            sb.append(" | ").append(irisStats(2000));
            jp.ngt.ngtlib.io.NGTLog.debug(sb.toString());
            StringBuilder bc = new StringBuilder("[renderprofile] block entities per frame (ms total / ms in render() / count):");
            BY_CLASS.entrySet().stream().sorted((p, q) -> Long.compare(q.getValue()[0], p.getValue()[0])).limit(12).forEach(e -> bc.append(String.format(java.util.Locale.ROOT, " %s=%.3f/%.3f/%d",
                    e.getKey().getSimpleName(), e.getValue()[0] / 1e6 / 2000, e.getValue()[1] / 1e6 / 2000, e.getValue()[2] / 2000)));
            BY_CLASS.clear();
            bc.append(String.format(java.util.Locale.ROOT, " | scripts %.3f ms (snapshot %.3f ms) / %d calls", SCRIPT[0] / 1e6 / 2000, SCRIPT[1] / 1e6 / 2000, SCRIPT[2] / 2000));
            SCRIPT[0] = SCRIPT[1] = SCRIPT[2] = 0L;
            jp.ngt.ngtlib.io.NGTLog.debug(bc.toString());
        }
    }

    private static void collect(int s) {
        if (!PENDING[s]) return;
        PENDING[s] = false;
        int[] q = QUERIES[s];
        int n = USED[s];
        if (n < 2) return;
        long first = GpuQueries.result(q[0]);
        long last = GpuQueries.result(q[n - 1]);
        long sections = 0L;
        for (int i = 1; i + 1 <= n - 2; i += 2) {
            sections += GpuQueries.result(q[i + 1]) - GpuQueries.result(q[i]);
        }
        gpuSectionNanos += sections;
        gpuFrameNanos += last - first;
        gpuFrames++;
    }
}
