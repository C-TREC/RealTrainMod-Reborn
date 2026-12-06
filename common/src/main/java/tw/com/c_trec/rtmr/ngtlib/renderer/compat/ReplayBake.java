package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;
import tw.com.c_trec.rtmr.render.gpu.GpuBuffers;
import tw.com.c_trec.rtmr.render.gpu.GpuDraw;
import tw.com.c_trec.rtmr.render.gpu.GpuVertexArrays;

import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * port (perf, user decision 2026-12-02, RenderPerf.replaybake): a replayed record ({@link LegacyDrawRecorder}) draws each
 * run of consecutive draws that share state, texture matrix, mesh flags, vertex format, primitive mode and modelview
 * from one mesh: the recorded meshes' vertices read back once and put one after the other, unchanged, drawn under the
 * modelview a replay gives the run's first draw. Every vertex is drawn with the matrix and the data it had, so a baked
 * replay draws the same pixels at the same depth as the recorded draws (a light pass over the normal pass stays on it).
 * Under an Iris shader pack the run is one Iris draw instead of one per recorded draw (uniform uploads and a draw call
 * each), without one it is one batched draw.
 * <p>
 * A bake belongs to one record; the record that replaces an equal one takes it over
 * ({@link LegacyDrawRecorder#supersede}), any other replacement frees it, and a record dropped without that is freed
 * once collected. Render thread only.
 */
@Environment(EnvType.CLIENT)
final class ReplayBake {
    private ReplayBake() {
    }

    /** statistics */
    static long BAKES, BAKE_NANOS, BAKED_RUN_DRAWS, BAKE_SKIPPED;
    /** bytes of vertices held by bakes now */
    static long bytes;
    /** at most this many bytes of baked vertices (video memory) */
    static final long MAX_BYTES = Long.getLong("rtm.perf.replaybake.maxMB", 256L) << 20;
    /**
     * the limit under a shader pack: Iris' extended vertex format takes about twice the bytes per vertex, so the same
     * geometry gets twice the bytes (retained renderer P2, stress bench 2026-12-05: 301 MB with every region made)
     */
    static final long MAX_BYTES_IRIS = Long.getLong("rtm.perf.replaybake.irisMaxMB", (MAX_BYTES >> 20) * 2L) << 20;

    /** the limit of baked vertices now (shader pack or not) */
    static long maxBytes() {
        return LegacyGL.shaderPackPasses() ? MAX_BYTES_IRIS : MAX_BYTES;
    }
    /** bake time allowed per level pass (ms) */
    private static final long PASS_BUDGET_NANOS = (long) (Double.parseDouble(System.getProperty("rtm.perf.replaybake.budgetMs", "2.0")) * 1.0E6D);
    /** a record is baked from its second replay on (the first ones of a short-lived record are not worth it) */
    static final int MIN_REPLAYS = 2;
    private static long passSpent;

    /** what a baked replay draws: per op either a recorded draw ({@code orig >= 0}) or a baked run */
    static final class Baked {
        int ops;
        /** the draws baked from (the arrays of the record that was baked; records never change them after their end) */
        int srcN;
        GpuMesh[] srcMesh;
        int[] srcFlags;
        LegacyGL.State[] srcSt;
        Matrix4f[] srcTex;
        int[] orig;
        /**
         * the first recorded draw of each op (LegacyDrawRecorder.Record#lightSplit; a baked run is drawn under its modelview)
         * and the end of its draws
         */
        int[] first;
        int[] end;
        GpuMesh[] mesh;
        LegacyGL.State[] st;
        Matrix4f[] tex;
        int[] flags;
        long bytes;
        boolean closed;
        Ref owner;
        /** level pass time ({@link #passNanos}) it was last drawn at: bakes unused the longest go first when the budget is full */
        long lastUsed = passNanos;

        boolean live() {
            if (this.closed) return false;
            for (int k = 0; k < this.ops; ++k) {
                if (this.orig[k] < 0 && !this.mesh[k].live()) return false;
            }
            return true;
        }

        void close() {
            if (this.closed) return;
            this.closed = true;
            for (int k = 0; k < this.ops; ++k) {
                if (this.orig[k] < 0) this.mesh[k].close();
            }
            ReplayBake.bytes -= this.bytes;
        }
    }

    private static final ReferenceQueue<LegacyDrawRecorder.Record> QUEUE = new ReferenceQueue<>();
    private static final Set<Ref> REFS = new HashSet<>();

    static final class Ref extends WeakReference<LegacyDrawRecorder.Record> {
        final Baked baked;

        Ref(LegacyDrawRecorder.Record r, Baked b) {
            super(r, QUEUE);
            this.baked = b;
        }
    }

    static void own(LegacyDrawRecorder.Record r, Baked b) {
        if (b.owner != null) REFS.remove(b.owner);
        b.owner = new Ref(r, b);
        REFS.add(b.owner);
    }

    static void free(Baked b) {
        if (b == null) return;
        if (b.owner != null) REFS.remove(b.owner);
        b.owner = null;
        b.close();
    }

    /** start of a level pass: new bake budget, bakes of collected records freed */
    static void beginPass() {
        passSpent = 0L;
        passNanos = System.nanoTime();
        Ref r;
        while ((r = (Ref) QUEUE.poll()) != null) {
            REFS.remove(r);
            if (r.baked.owner == r) r.baked.close();
        }
    }

    /** every bake freed (mesh format change: their meshes have the old format) */
    static void freeAll() {
        for (Ref r : new ArrayList<>(REFS)) free(r.baked);
    }

    static boolean mayBake() {
        return passSpent < PASS_BUDGET_NANOS && makeRoom(0L);
    }

    /** time of the current level pass */
    static long passNanos = System.nanoTime();
    /** a bake not drawn for this long may be freed for a new one when the budget is full */
    private static final long EVICT_NANOS = Long.getLong("rtm.perf.replaybake.evictMs", 2000L) * 1_000_000L;
    static long EVICTED, EVICTED_BYTES;

    /**
     * room for {@code need} more bytes (0: below the limit at all), made by freeing the bakes drawn least recently (not in
     * the last {@link #EVICT_NANOS}: what is out of view, a record left over from another mode) - without that every bake
     * stays as long as its record, objects out of view hold the budget and nothing in view is baked any more. The record of
     * a freed bake may bake again once it is replayed again. False: not enough unused bakes.
     */
    static boolean makeRoom(long need) {
        long max = maxBytes();
        if (need <= 0L ? bytes < max : bytes + need <= max) return true;
        // one search per level pass that found nothing to free (the budget stays full while everything in it is in use)
        if (emptyPass == passNanos) return false;
        // record bakes and region meshes (RegionBake: a freed one is found not live by its SectionStore, which makes the
        // region again once it is in view)
        List<Object> old = new ArrayList<>();
        for (Ref r : REFS) {
            Baked b = r.baked;
            if (!b.closed && passNanos - b.lastUsed >= EVICT_NANOS) old.add(b);
        }
        for (RegionBake.Mesh m : RegionBake.LIVE) {
            if (!m.closed && passNanos - m.lastUsed >= EVICT_NANOS) old.add(m);
        }
        old.sort(java.util.Comparator.comparingLong(o -> o instanceof Baked b ? b.lastUsed : ((RegionBake.Mesh) o).lastUsed));
        // down to 7/8 of the limit (not one bake per request) when room is made at all
        long target = Math.min(max - Math.max(need, 0L), max - (max >> 3));
        for (Object o : old) {
            if (bytes <= target) break;
            if (o instanceof Baked b) {
                evict(b);
            } else {
                RegionBake.Mesh m = (RegionBake.Mesh) o;
                EVICTED++;
                EVICTED_BYTES += m.bytes;
                RegionBake.free(m);
            }
        }
        boolean ok = need <= 0L ? bytes < max : bytes + need <= max;
        if (!ok) emptyPass = passNanos;
        return ok;
    }

    private static long emptyPass = Long.MIN_VALUE;

    private static void evict(Baked b) {
        LegacyDrawRecorder.Record r = b.owner == null ? null : b.owner.get();
        EVICTED++;
        EVICTED_BYTES += b.bytes;
        free(b);
        if (r != null && r.baked == b) {
            r.baked = null;
            r.bakeTried = false;
            r.replays = 0;
        }
    }

    // ---------------------------------------------------------------- vertex layout

    /** offsets of position (3 floats), normal (3 bytes), Iris tangent (4 bytes, -1 = none) and the vertex size */
    private static final Map<VertexFormat, int[]> LAYOUTS = new IdentityHashMap<>();

    static int[] layout(VertexFormat f) {
        int[] l = LAYOUTS.get(f);
        if (l != null) return l;
        List<VertexFormatElement> el = f.getElements();
        List<String> names = f.getElementAttributeNames();
        int pos = -1, nrm = -1, tan = -1, off = 0;
        for (int i = 0; i < el.size(); ++i) {
            VertexFormatElement e = el.get(i);
            String n = names.get(i);
            if (e == DefaultVertexFormat.ELEMENT_POSITION && pos < 0) pos = off;
            else if (e == DefaultVertexFormat.ELEMENT_NORMAL && nrm < 0) nrm = off;
            else if ("at_tangent".equals(n) && e.getType() == VertexFormatElement.Type.BYTE && e.getCount() == 4) tan = off;
            else if ("at_midBlock".equals(n)) {
                pos = -1; // block-relative data (terrain formats): not bakeable
                break;
            }
            off += e.getByteSize();
        }
        l = pos == 0 && nrm >= 0 ? new int[]{pos, nrm, tan, f.getVertexSize()} : new int[]{-1, -1, -1, f.getVertexSize()};
        LAYOUTS.put(f, l);
        return l;
    }

    // ---------------------------------------------------------------- bake

    private static boolean bakeable(GpuMesh m) {
        VertexFormat f = m.bakeFormat();
        return f != null && layout(f)[0] == 0 && m.bakeCount() > 0;
    }

    /**
     * draw {@code j} of {@code r} is made under the very modelview of draw {@code i} (the same floats and JOML properties):
     * drawn in one run under that matrix, its vertices give the same eye-space positions bit for bit
     */
    static boolean sameModelview(LegacyDrawRecorder.Record r, int i, int j) {
        return r.props[i] == r.props[j] && java.util.Arrays.equals(r.mv, i * 16, i * 16 + 16, r.mv, j * 16, j * 16 + 16);
    }

    /**
     * the bake of {@code r}, or null when no run of two or more draws can be baked (the record is then replayed as
     * recorded). Inside a legacy section, before the replay draws anything.
     * <p>
     * port (fix, 0.3.6, reported on 0.3.5): a run only takes draws made under the same modelview as its first one, and
     * its vertices are the recorded ones unchanged, drawn under the matrix a replay gives that first draw. Before, a run
     * of draws under different modelviews was moved into one frame on the CPU: the positions came out rounded
     * differently from the same mesh drawn on its own, so a light pass (texture "Light", drawn over the normal pass at
     * the same depth) whose draws fell into other runs than the normal pass' flickered against it (E231-0 doors, moved
     * by glTranslatef in both passes). Now a baked replay draws every pixel at the depth the unbaked one does.
     */
    static Baked bake(LegacyDrawRecorder.Record r, int n, GpuMesh[] mesh, int[] flags, LegacyGL.State[] st, Matrix4f[] tex) {
        long t0 = System.nanoTime();
        try {
            // plan: runs [i, j) of bakeable draws with the same inputs and the same modelview
            int[] runStart = new int[n], runEnd = new int[n];
            int runs = 0, ops = 0;
            long total = 0L;
            boolean any = false;
            for (int i = 0; i < n; ) {
                int j = i + 1;
                if (bakeable(mesh[i])) {
                    VertexFormat f = mesh[i].bakeFormat();
                    VertexFormat.Mode mode = mesh[i].bakeMode();
                    while (j < n && j != r.lightSplit && st[j] == st[j - 1] && tex[j] == tex[j - 1] && flags[j] == flags[i]
                            && mesh[j].bakeFormat() == f && mesh[j].bakeMode() == mode && bakeable(mesh[j]) && sameModelview(r, i, j)) {
                        ++j;
                    }
                }
                // a run of big meshes (a rail core): a copy for a draw or two fewer is not worth its video memory
                if (j - i >= 2 && !RegionBake.worthMerging(mesh, i, j)) j = i + 1;
                runStart[runs] = i;
                runEnd[runs] = j;
                ++runs;
                if (j - i >= 2) {
                    any = true;
                    for (int k = i; k < j; ++k) total += (long) mesh[k].bakeCount() * mesh[k].bakeFormat().getVertexSize();
                }
                ops++;
                i = j;
            }
            if (!any || !makeRoom(total)) {
                BAKE_SKIPPED++;
                return null;
            }
            LegacyGL.flushBatch(); // arena growth (new runs) rebinds the chunk's vertex array
            Baked b = new Baked();
            b.ops = ops;
            b.orig = new int[ops];
            b.first = new int[ops];
            b.end = new int[ops];
            b.mesh = new GpuMesh[ops];
            b.st = new LegacyGL.State[ops];
            b.tex = new Matrix4f[ops];
            b.flags = new int[ops];
            Map<GpuMesh, ByteBuffer> read = new IdentityHashMap<>();
            try {
                for (int k = 0; k < runs; ++k) {
                    int i = runStart[k], j = runEnd[k];
                    b.first[k] = i;
                    b.end[k] = j;
                    b.st[k] = st[i];
                    b.tex[k] = tex[i];
                    b.flags[k] = flags[i];
                    if (j - i < 2) {
                        b.orig[k] = i;
                        b.mesh[k] = mesh[i];
                        continue;
                    }
                    GpuMesh baked = bakeRun(i, j, mesh, read);
                    if (baked == null) {
                        // cannot upload: free what was made, replay as recorded
                        for (int q = 0; q < k; ++q) if (b.orig[q] < 0) b.mesh[q].close();
                        BAKE_SKIPPED++;
                        return null;
                    }
                    b.orig[k] = -1;
                    b.mesh[k] = baked;
                    BAKED_RUN_DRAWS += j - i;
                    for (int q = i; q < j; ++q) b.bytes += (long) mesh[q].bakeCount() * mesh[q].bakeFormat().getVertexSize();
                }
            } finally {
                for (ByteBuffer buf : read.values()) MemoryUtil.memFree(buf);
            }
            bytes += b.bytes;
            b.srcN = n;
            b.srcMesh = mesh;
            b.srcFlags = flags;
            b.srcSt = st;
            b.srcTex = tex;
            own(r, b);
            BAKES++;
            return b;
        } finally {
            long dt = System.nanoTime() - t0;
            passSpent += dt;
            BAKE_NANOS += dt;
        }
    }

    /** one mesh of the draws {@code i .. j-1} (same format and mode): their vertices one after the other, unchanged */
    private static GpuMesh bakeRun(int i, int j, GpuMesh[] mesh, Map<GpuMesh, ByteBuffer> read) {
        VertexFormat f = mesh[i].bakeFormat();
        VertexFormat.Mode mode = mesh[i].bakeMode();
        int stride = f.getVertexSize();
        int total = 0;
        for (int k = i; k < j; ++k) total += mesh[k].bakeCount();
        ByteBuffer out = MemoryUtil.memAlloc(total * stride);
        try {
            int o = 0;
            for (int k = i; k < j; ++k) {
                GpuMesh gm = mesh[k];
                ByteBuffer src = read.get(gm);
                if (src == null) {
                    src = MemoryUtil.memAlloc(gm.bakeCount() * stride);
                    GpuMesh.copyVertices(gm, src);
                    read.put(gm, src);
                }
                int cnt = gm.bakeCount();
                MemoryUtil.memCopy(MemoryUtil.memAddress(src), MemoryUtil.memAddress(out) + (long) o * stride, (long) cnt * stride);
                o += cnt;
            }
            out.position(0).limit(total * stride);
            if (f == DefaultVertexFormat.NEW_ENTITY && RenderPerf.arena && total <= LegacyMeshArena.MAX_VERTICES) {
                return LegacyMeshArena.uploadRaw(out, total, mode);
            }
            return new OwnVb(f, mode, out, total);
        } finally {
            MemoryUtil.memFree(out);
        }
    }

    // ---------------------------------------------------------------- own vertex buffer (other formats, large runs)

    /** a baked run in its own vertex array / buffer, any vertex format (Iris' extended one) */
    static final class OwnVb implements GpuMesh {
        private final int vao, vbo, count, indexCount;
        private final VertexFormat.Mode mode;
        private final float[] bounds;
        private boolean closed;

        OwnVb(VertexFormat format, VertexFormat.Mode mode, ByteBuffer data, int count) {
            this.mode = mode;
            this.count = count;
            this.indexCount = mode == VertexFormat.Mode.QUADS ? count / 4 * 6 : count;
            this.bounds = GpuMesh.boundsOf(data, count, format.getVertexSize());
            BufferUploader.invalidate();
            this.vao = GpuVertexArrays.create();
            this.vbo = GpuBuffers.create();
            GpuVertexArrays.bind(this.vao);
            GpuBuffers.bindVertex(this.vbo);
            GpuBuffers.uploadVertex(data, GpuBuffers.Usage.STATIC);
            format.setupBufferState();
            if (mode == VertexFormat.Mode.QUADS) RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS).bind(this.indexCount);
        }

        @Override
        public void bind() {
            BufferUploader.invalidate();
            GpuVertexArrays.bind(this.vao);
        }

        @Override
        public void draw() {
            if (this.mode == VertexFormat.Mode.QUADS) {
                RenderSystem.AutoStorageIndexBuffer seq = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
                if (!seq.hasStorage(this.indexCount)) seq.bind(this.indexCount);
                GpuDraw.elements(VertexFormat.Mode.QUADS, this.indexCount, seq.type(), 0L); // QUADS: indexed triangles
            } else {
                GpuDraw.arrays(this.mode, 0, this.count);
            }
        }

        @Override
        public void close() {
            if (this.closed) return;
            this.closed = true;
            GpuBuffers.delete(this.vbo);
            GpuVertexArrays.delete(this.vao);
        }

        @Override
        public boolean live() {
            return !this.closed;
        }

        @Override
        public float[] bounds() {
            return this.bounds;
        }
    }
}
