package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * port (perf, user decision 2026-12-05): the draws of several records ({@link LegacyDrawRecorder}) of block entities near
 * each other baked into one set of meshes, drawn with one draw per distinct state instead of one per record and draw
 * (tw.com.c_trec.rtmr.render.retained.SectionStore: insulators and their wires first). Under an Iris shader pack every draw is an Iris
 * program draw of its own (uniform uploads and a draw call each, main view and shadow map), which made a field of
 * insulators cost ~20 us each per pass.
 * <p>
 * The vertices of each recorded draw are put into the frame of the region origin (position by the draw's modelview
 * relative to the record's start, moved from the block offset of the record to the region origin; normal / Iris tangent
 * by its rotation, kept as they were when that is the identity), so a region draw under start * T(origin - camera) puts
 * them where the recorded draws did. The block entity's lightmap coordinates, a uniform of the recorded draws, become the
 * per-vertex lightmap coordinates of the baked ones (mesh flag 2, the same value per vertex: the same light as before).
 * Draws whose state differs only in those coordinates share a mesh. Only records whose draws all keep the same result in
 * any order qualify: opaque (no blending, depth writes on), no eye-space lighting (texgen, point lights), quads /
 * triangles, rigid modelviews, bakeable meshes ({@link #eligible}). Render thread only.
 */
@Environment(EnvType.CLIENT)
public final class RegionBake {
    private RegionBake() {
    }

    /** statistics */
    public static long BAKES, BAKE_NANOS, DRAWS, DRAWN_OPS;

    /** a baked region: per op a mesh drawn with its state / texture matrix / mesh flags */
    public static final class Mesh {
        int ops;
        GpuMesh[] mesh;
        LegacyGL.State[] st;
        Matrix4f[] tex;
        int[] flags;
        long bytes;
        /** level pass time it was last drawn at (ReplayBake#makeRoom frees the least recently drawn first) */
        long lastUsed = ReplayBake.passNanos;
        boolean closed;
        Object shader;
        int epoch;
        /** texture parameter calls of the members (TexParams; triples texture, pname, value), made before the draws */
        int[] texOps;

        /** draws per region draw */
        public int ops() {
            return this.ops;
        }

        void close() {
            if (this.closed) return;
            this.closed = true;
            // a draw of it may still be pending in the batch (drawn earlier in this pass)
            if (LegacyGL.Batch.count != 0) LegacyGL.flushBatch();
            for (int k = 0; k < this.ops; ++k) this.mesh[k].close();
            ReplayBake.bytes -= this.bytes;
        }
    }

    static final Set<Mesh> LIVE = java.util.Collections.newSetFromMap(new IdentityHashMap<>());

    /** every region mesh freed (mesh format change: they have the old format) */
    static void freeAll() {
        for (Mesh m : new ArrayList<>(LIVE)) m.close();
        LIVE.clear();
    }

    public static void free(Mesh m) {
        if (m == null) return;
        m.close();
        LIVE.remove(m);
    }

    /** the mesh can be drawn: not freed, made for the legacy shader and the record epoch of now, every part alive */
    public static boolean live(Mesh m) {
        if (m == null || m.closed || m.shader != LegacyGL.shader || m.epoch != LegacyDrawRecorder.epoch) return false;
        for (int k = 0; k < m.ops; ++k) {
            if (!m.mesh[k].live()) return false;
        }
        return true;
    }

    // ---------------------------------------------------------------- records


    /** {@code r} can be part of a region: see the class comment */
    /** the mode a mesh drawn with {@code mode} is merged as: quads stay quads, the triangle modes become triangles */
    private static VertexFormat.Mode merged(VertexFormat.Mode mode) {
        return mode == VertexFormat.Mode.QUADS ? VertexFormat.Mode.QUADS : VertexFormat.Mode.TRIANGLES;
    }

    /** vertices {@code n} vertices drawn with {@code mode} become in {@link #merged} form, 0 = cannot merge */
    private static int triangles(VertexFormat.Mode mode, int n) {
        if (mode == VertexFormat.Mode.QUADS || mode == VertexFormat.Mode.TRIANGLES) return n > 0 ? n : 0;
        if (mode == VertexFormat.Mode.TRIANGLE_STRIP || mode == VertexFormat.Mode.TRIANGLE_FAN) return n >= 3 ? (n - 2) * 3 : 0;
        return 0;
    }

    /**
     * the {@code n} vertices at {@code src} drawn with {@code mode} as separate primitives at {@code dst}
     * ({@link #triangles} vertices): strips and fans become the triangles GL draws of them, in the same order with the
     * same winding (strip triangle i = i, i+1, i+2 for even i and i+1, i, i+2 for odd i; fan triangle i = 0, i+1, i+2)
     */
    private static void expand(long src, long dst, VertexFormat.Mode mode, int n, int stride) {
        if (mode != VertexFormat.Mode.TRIANGLE_STRIP && mode != VertexFormat.Mode.TRIANGLE_FAN) {
            MemoryUtil.memCopy(src, dst, (long) n * stride);
            return;
        }
        boolean strip = mode == VertexFormat.Mode.TRIANGLE_STRIP;
        for (int i = 0; i < n - 2; ++i) {
            int a, b, c;
            if (strip) {
                a = (i & 1) == 0 ? i : i + 1;
                b = (i & 1) == 0 ? i + 1 : i;
                c = i + 2;
            } else {
                a = 0;
                b = i + 1;
                c = i + 2;
            }
            MemoryUtil.memCopy(src + (long) a * stride, dst, stride);
            MemoryUtil.memCopy(src + (long) b * stride, dst + stride, stride);
            MemoryUtil.memCopy(src + (long) c * stride, dst + 2L * stride, stride);
            dst += 3L * stride;
        }
    }

    public static boolean eligible(LegacyDrawRecorder.Record r) {
        return eligible(r, false);
    }

    /**
     * {@code ordered}: for a bake in drawing order ({@link #bake(LegacyDrawRecorder.Record[], int[], int, int, int, int, boolean)}),
     * which may hold blended draws without depth writes (pass 1 overlays): their order is kept
     */
    public static boolean eligible(LegacyDrawRecorder.Record r, boolean ordered) {
        if (r == null || r.n == 0 || r.shader != LegacyGL.shader || r.epochAt != LegacyDrawRecorder.epoch) return false;
        if (r.in.lightGen || r.in.pointLights != 0) return false;
        if (r.texOpN != 0 && !r.texHoist) return false;
        if (r.rel == null) LegacyDrawRecorder.relative(r);
        for (int i = 0; i < r.n; ++i) {
            LegacyGL.State s = r.st[i];
            if (s.lightGen || s.pointLights != 0 || (!ordered && (s.blend || !s.depthMask))) return false;
            GpuMesh m = r.mesh[i];
            if (!m.live()) return false;
            VertexFormat f = m.rawFormat();
            if (f == null || triangles(m.rawMode(), m.bakeCount()) <= 0) return false;
            if (ReplayBake.layout(f)[0] != 0 || uv2Offset(f) < 0 || !affine(r.rel, i * 16)) return false;
        }
        return worthMerging(r.mesh, 0, r.n);
    }

    /**
     * merging draws saves draw calls and costs a copy of their vertices in video memory: a record whose draws hold more
     * than this many vertices each on average (a rail core: one big mesh) gains next to nothing from it and is replayed
     * from its own meshes instead (no region, no bake of its own). Turnouts, insulators, signals: many small draws, merged
     */
    public static final int MAX_AVG_VERTICES = Integer.getInteger("rtm.perf.merge.maxAvgVertices", 2048);

    /** worth merging: the draws [from, to) of {@code mesh} hold at most {@link #MAX_AVG_VERTICES} vertices each on average */
    static boolean worthMerging(GpuMesh[] mesh, int from, int to) {
        long v = 0L;
        for (int i = from; i < to; ++i) v += mesh[i].bakeCount();
        return v <= (long) MAX_AVG_VERTICES * (to - from);
    }

    /** the lightmap coordinates the record was made with (packed as 1.20 packedLight: v << 16 | u) */
    public static int inLight(LegacyDrawRecorder.Record r) {
        return (r.in.lightV << 16) | (r.in.lightU & 0xFFFF);
    }

    /** the live state is the one {@code r} was made with (what a replay of it requires) */
    public static boolean inMatchesLive(LegacyDrawRecorder.Record r) {
        return LegacyDrawRecorder.cap == null && r.shader == LegacyGL.shader && r.epochAt == LegacyDrawRecorder.epoch
                && LegacyGL.state.sameExceptEye(r.in) && LegacyGL.TEXTURE.peek().equals(r.texIn);
    }

    /**
     * leaves the state as a replay of {@code r} would (its call is drawn by a region): the state after the call, the last
     * brightness, shade model and texture environment mode
     */
    /** the cached immediate geometry {@code r} drew (RawMeshCache) is in use, as when it is replayed */
    /**
     * {@code r}'s texture parameter calls agree with those in {@code union} ((texture << 32 | pname) -> value): added and
     * true; false = another value for one of them (not drawn in the same region), nothing added
     */
    public static boolean texOpsAgree(java.util.Map<Long, Integer> union, LegacyDrawRecorder.Record r) {
        int[] o = r.texOps;
        int m = r.texOpN * 4;
        for (int j = 0; j < m; j += 4) {
            Integer v = union.get(((long) o[j + 1] << 32) | (o[j + 2] & 0xFFFFFFFFL));
            if (v != null && v != o[j + 3]) return false;
        }
        for (int j = 0; j < m; j += 4) union.put(((long) o[j + 1] << 32) | (o[j + 2] & 0xFFFFFFFFL), o[j + 3]);
        return true;
    }

    private static int[] texOpUnion(LegacyDrawRecorder.Record[] recs, int n) {
        java.util.LinkedHashMap<Long, Integer> u = new java.util.LinkedHashMap<>();
        for (int k = 0; k < n; ++k) {
            if (recs[k].texOpN != 0) texOpsAgree(u, recs[k]);
        }
        if (u.isEmpty()) return null;
        int[] t = new int[u.size() * 3];
        int i = 0;
        for (java.util.Map.Entry<Long, Integer> e : u.entrySet()) {
            t[i++] = (int) (e.getKey() >>> 32);
            t[i++] = (int) (long) e.getKey();
            t[i++] = e.getValue();
        }
        return t;
    }

    /** statistics of the CPU vertex copies (GpuMesh#copyVertices): read back / used / kept from uploads / differing (verify) */
    /** bakes refused (video memory limit / upload failure), statistics */
    public static long NULL_BAKES;

    public static String cpuCopyStats() {
        return GpuMesh.CpuCopies.READS + "/" + GpuMesh.CpuCopies.HITS + "/" + GpuMesh.CpuCopies.KEPT + "/" + GpuMesh.CpuCopies.MISMATCH + " bakedMB=" + (ReplayBake.bytes >> 20) + "/" + (ReplayBake.maxBytes() >> 20) + " nullBakes=" + NULL_BAKES + " evicted=" + ReplayBake.EVICTED + "/" + (ReplayBake.EVICTED_BYTES >> 20) + "MB";
    }

    public static void keepAlive(LegacyDrawRecorder.Record r, long now) {
        if (r != null && r.raw != null) RawMeshCache.touch(r.raw, now);
    }

    /** the record whose out state the next legacy section starts from ({@link #applyOutLater}) */
    private static LegacyDrawRecorder.Record pendingOut;

    /**
     * port (perf, T4): {@link #applyOut} for a call that draws nothing and begins no section (covered by a region): the
     * state is only seen by the next legacy section, so the last of a run of such calls is applied when it begins
     * ({@link #applyPendingOut}, LegacyGL#begin) instead of every one of them now
     */
    public static void applyOutLater(LegacyDrawRecorder.Record r) {
        pendingOut = r;
    }

    /** LegacyGL#begin: the out state of the last call covered since the previous section */
    public static void applyPendingOut() {
        LegacyDrawRecorder.Record r = pendingOut;
        if (r != null) {
            pendingOut = null;
            applyOut(r);
        }
    }

    public static void applyOut(LegacyDrawRecorder.Record r) {
        LegacyGL.state.setExceptEye(r.out);
        LegacyDrawRecorder.lineWidthOut(r.out);
        OpenGlHelper.lastBrightnessX = r.lastBX;
        OpenGlHelper.lastBrightnessY = r.lastBY;
        GL11.shadeModel = r.shadeModel;
        GL11.texEnvMode = r.texEnvMode;
    }

    // ---------------------------------------------------------------- bake

    private static final Map<VertexFormat, Integer> UV2 = new IdentityHashMap<>();

    /** byte offset of the lightmap coordinates (UV2, two shorts) in a vertex of {@code f}, -1 = none */
    private static int uv2Offset(VertexFormat f) {
        Integer o = UV2.get(f);
        if (o != null) return o;
        int off = 0, found = -1;
        for (VertexFormatElement e : f.getElements()) {
            if (e == DefaultVertexFormat.ELEMENT_UV2) {
                found = off;
                break;
            }
            off += e.getByteSize();
        }
        UV2.put(f, found);
        return found;
    }

    private static final class Op {
        LegacyGL.State st;
        Matrix4f tex;
        int flags;
        VertexFormat f;
        VertexFormat.Mode mode;
        ByteBuffer buf;
        int count;
    }

    private static final double SAME_ROT_EPS = 1.0E-6D;

    /**
     * one mesh set of the records {@code recs[0 .. n-1]} ({@link #eligible}), each the record of the block entity at
     * {@code pos[3k .. 3k+2]}, with vertices relative to the region origin {@code ox, oy, oz} (block coordinates); null
     * when the meshes cannot be made (video memory limit, upload failure). Inside a legacy section.
     */
    public static Mesh bake(LegacyDrawRecorder.Record[] recs, int[] pos, int n, int ox, int oy, int oz) {
        return bake(recs, pos, n, ox, oy, oz, false);
    }

    /**
     * {@code ordered}: the draws stay in their order (record by record, each in its own order; a draw joins only the op
     * drawn right before it), for blended draws (pass 1 overlays); otherwise every draw joins the op of its state
     */
    public static Mesh bake(LegacyDrawRecorder.Record[] recs, int[] pos, int n, int ox, int oy, int oz, boolean ordered) {
        long t0 = System.nanoTime();
        List<Op> ops = new ArrayList<>();
        Map<GpuMesh, ByteBuffer> read = new IdentityHashMap<>();
        try {
            long total = 0L;
            for (int k = 0; k < n; ++k) {
                LegacyDrawRecorder.Record r = recs[k];
                for (int i = 0; i < r.n; ++i) total += (long) triangles(r.mesh[i].rawMode(), r.mesh[i].bakeCount()) * r.mesh[i].rawFormat().getVertexSize();
            }
            // the members' own bakes are freed once the region stands (SectionStore: dropBake): their bytes count as free,
            // else a full budget keeps every region from being made and the members' copies are never given back
            long freed = 0L;
            Map<ReplayBake.Baked, Boolean> seen = new IdentityHashMap<>();
            for (int k = 0; k < n; ++k) {
                ReplayBake.Baked b = recs[k].baked;
                if (b != null && !b.closed && seen.put(b, Boolean.TRUE) == null) freed += b.bytes;
            }
            if (ReplayBake.bytes + total - freed > ReplayBake.maxBytes()) {
                // bakes out of use freed first (out of view, left over from another mode); a member's own may be among them
                ReplayBake.makeRoom(total - freed);
                freed = 0L;
                seen.clear();
                for (int k = 0; k < n; ++k) {
                    ReplayBake.Baked b = recs[k].baked;
                    if (b != null && !b.closed && seen.put(b, Boolean.TRUE) == null) freed += b.bytes;
                }
                if (ReplayBake.bytes + total - freed > ReplayBake.maxBytes()) {
                    NULL_BAKES++;
                    return null;
                }
            }
            LegacyGL.endIrisCarryHere(); // reads back / uploads vertex buffers (see there)
            double[] m = new double[12];
            for (int k = 0; k < n; ++k) {
                LegacyDrawRecorder.Record r = recs[k];
                if (r.rel == null) LegacyDrawRecorder.relative(r);
                // the region origin in the frame of the record (camera-relative block offset of then, moved to the origin)
                double rx = r.x + (ox - pos[k * 3]), ry = r.y + (oy - pos[k * 3 + 1]), rz = r.z + (oz - pos[k * 3 + 2]);
                for (int i = 0; i < r.n; ++i) {
                    GpuMesh gm = r.mesh[i];
                    VertexFormat f = gm.rawFormat();
                    VertexFormat.Mode drawn = gm.rawMode();
                    VertexFormat.Mode mode = merged(drawn);
                    LegacyGL.State s = r.st[i];
                    int flags = r.flags[i] | 2;
                    Matrix4f tex = r.tex[i];
                    Op op = null;
                    for (int qi = ordered ? Math.max(0, ops.size() - 1) : 0; qi < ops.size(); ++qi) {
                        Op q = ops.get(qi);
                        if (q.flags == flags && q.f == f && q.mode == mode && q.tex.equals(tex) && sameExceptLight(q.st, s)) {
                            op = q;
                            break;
                        }
                    }
                    int stride = f.getVertexSize();
                    int raw = gm.bakeCount();
                    int cnt = triangles(drawn, raw);
                    if (op == null) {
                        op = new Op();
                        op.st = s.copy();
                        op.st.lightU = 240;
                        op.st.lightV = 240;
                        op.tex = tex;
                        op.flags = flags;
                        op.f = f;
                        op.mode = mode;
                        op.buf = MemoryUtil.memAlloc(Math.max(cnt, 1024) * stride);
                        ops.add(op);
                    }
                    if ((long) (op.count + cnt) * stride > op.buf.capacity()) {
                        op.buf = MemoryUtil.memRealloc(op.buf, Math.max(op.buf.capacity() * 2, (op.count + cnt) * stride));
                    }
                    ByteBuffer src = read.get(gm);
                    if (src == null) {
                        src = MemoryUtil.memAlloc(raw * stride);
                        GpuMesh.copyVertices(gm, src);
                        read.put(gm, src);
                    }
                    expand(MemoryUtil.memAddress(src), MemoryUtil.memAddress(op.buf) + (long) op.count * stride, drawn, raw, stride);
                    int o = i * 16;
                    boolean identity = true;
                    for (int c = 0; c < 3; ++c) {
                        for (int q = 0; q < 3; ++q) {
                            double v = r.rel[o + c * 4 + q];
                            m[c * 3 + q] = v;
                            if (Math.abs(v - (c == q ? 1.0D : 0.0D)) > SAME_ROT_EPS) identity = false;
                        }
                    }
                    m[9] = r.rel[o + 12] - rx;
                    m[10] = r.rel[o + 13] - ry;
                    m[11] = r.rel[o + 14] - rz;
                    transform(op.buf, op.count, cnt, stride, ReplayBake.layout(f), m, !identity);
                    if ((r.flags[i] & 2) == 0) {
                        // the uniform lightmap coordinates of the draw (LegacyGL#drawIris / legacy_gl.vsh) as vertex data
                        int u = s.lightmapTex ? s.lightU : 240, v = s.lightmapTex ? s.lightV : 240;
                        long a = MemoryUtil.memAddress(op.buf) + (long) op.count * stride + uv2Offset(f);
                        for (int q = 0; q < cnt; ++q, a += stride) {
                            MemoryUtil.memPutShort(a, (short) u);
                            MemoryUtil.memPutShort(a + 2, (short) v);
                        }
                    }
                    op.count += cnt;
                }
            }
            LegacyGL.flushBatch(); // arena growth rebinds the chunk's vertex array
            Mesh b = new Mesh();
            int no = ops.size();
            b.ops = no;
            b.mesh = new GpuMesh[no];
            b.st = new LegacyGL.State[no];
            b.tex = new Matrix4f[no];
            b.flags = new int[no];
            for (int k = 0; k < no; ++k) {
                Op op = ops.get(k);
                int stride = op.f.getVertexSize();
                op.buf.position(0).limit(op.count * stride);
                GpuMesh g = op.f == DefaultVertexFormat.NEW_ENTITY && RenderPerf.arena && op.count <= LegacyMeshArena.MAX_VERTICES
                        ? LegacyMeshArena.uploadRaw(op.buf, op.count, op.mode) : new ReplayBake.OwnVb(op.f, op.mode, op.buf, op.count);
                if (g == null) {
                    for (int q = 0; q < k; ++q) b.mesh[q].close();
                    return null;
                }
                b.mesh[k] = g;
                b.st[k] = op.st;
                b.tex[k] = op.tex;
                b.flags[k] = op.flags;
            }
            b.texOps = texOpUnion(recs, n);
            b.bytes = total;
            b.shader = LegacyGL.shader;
            b.epoch = LegacyDrawRecorder.epoch;
            ReplayBake.bytes += total;
            LIVE.add(b);
            BAKES++;
            return b;
        } finally {
            for (ByteBuffer buf : read.values()) MemoryUtil.memFree(buf);
            for (Op op : ops) MemoryUtil.memFree(op.buf);
            BAKE_NANOS += System.nanoTime() - t0;
        }
    }


    /** the draw's modelview relative to the start (16 at {@code o}) is affine and not degenerate */
    private static boolean affine(double[] m, int o) {
        if (m[o + 3] != 0.0D || m[o + 7] != 0.0D || m[o + 11] != 0.0D || m[o + 15] != 1.0D) return false;
        double a = m[o], b = m[o + 1], c = m[o + 2], d = m[o + 4], e = m[o + 5], f = m[o + 6], g = m[o + 8], h = m[o + 9], i = m[o + 10];
        double det = a * (e * i - f * h) - d * (b * i - c * h) + g * (b * f - c * e);
        return Math.abs(det) > 1.0E-12D;
    }

    /**
     * positions by {@code m} (3x3 column major then the translation); when {@code turn}, normals and Iris tangents by the
     * inverse transpose of the 3x3 (what the legacy / Iris normal matrix does with them), normalized: the shaders
     * normalize NormalMat * Normal, so the result is the one of the recorded draw (scaled wire sections included)
     */
    private static void transform(ByteBuffer b, int first, int count, int stride, int[] l, double[] m, boolean turn) {
        double m00 = m[0], m01 = m[1], m02 = m[2];
        double m10 = m[3], m11 = m[4], m12 = m[5];
        double m20 = m[6], m21 = m[7], m22 = m[8];
        double m30 = m[9], m31 = m[10], m32 = m[11];
        // inverse transpose = cofactor matrix / det (A = column major m, A[row][col] = m[col * 3 + row])
        double det = m00 * (m11 * m22 - m21 * m12) - m10 * (m01 * m22 - m21 * m02) + m20 * (m01 * m12 - m11 * m02);
        double inv = 1.0D / det;
        double n00 = (m11 * m22 - m21 * m12) * inv, n01 = -(m01 * m22 - m21 * m02) * inv, n02 = (m01 * m12 - m11 * m02) * inv;
        double n10 = -(m10 * m22 - m20 * m12) * inv, n11 = (m00 * m22 - m20 * m02) * inv, n12 = -(m00 * m12 - m10 * m02) * inv;
        double n20 = (m10 * m21 - m20 * m11) * inv, n21 = -(m00 * m21 - m20 * m01) * inv, n22 = (m00 * m11 - m10 * m01) * inv;
        long base = MemoryUtil.memAddress(b);
        int nrm = l[1], tan = l[2];
        for (int v = 0; v < count; ++v) {
            long a = base + (long) (first + v) * stride;
            double x = MemoryUtil.memGetFloat(a), y = MemoryUtil.memGetFloat(a + 4), z = MemoryUtil.memGetFloat(a + 8);
            MemoryUtil.memPutFloat(a, (float) (m00 * x + m10 * y + m20 * z + m30));
            MemoryUtil.memPutFloat(a + 4, (float) (m01 * x + m11 * y + m21 * z + m31));
            MemoryUtil.memPutFloat(a + 8, (float) (m02 * x + m12 * y + m22 * z + m32));
            if (turn) {
                turnBytes(a + nrm, n00, n01, n02, n10, n11, n12, n20, n21, n22);
                if (tan >= 0) turnBytes(a + tan, n00, n01, n02, n10, n11, n12, n20, n21, n22);
            }
        }
    }

    /** a signed byte vector (n_i = sum_j N[i][j] n_j, N[row][col] = n&lt;row&gt;&lt;col&gt;) turned and normalized in place */
    private static void turnBytes(long a, double n00, double n01, double n02, double n10, double n11, double n12,
                                  double n20, double n21, double n22) {
        double x = MemoryUtil.memGetByte(a) / 127.0D, y = MemoryUtil.memGetByte(a + 1) / 127.0D, z = MemoryUtil.memGetByte(a + 2) / 127.0D;
        double tx = n00 * x + n01 * y + n02 * z, ty = n10 * x + n11 * y + n12 * z, tz = n20 * x + n21 * y + n22 * z;
        double len = Math.sqrt(tx * tx + ty * ty + tz * tz);
        if (len < 1.0E-12D) return;
        MemoryUtil.memPutByte(a, pack(tx / len));
        MemoryUtil.memPutByte(a + 1, pack(ty / len));
        MemoryUtil.memPutByte(a + 2, pack(tz / len));
    }

    private static byte pack(double v) {
        return (byte) ((int) (Math.max(-1.0D, Math.min(1.0D, v)) * 127.0D) & 255);
    }
    /** every field the same except the lightmap coordinates */
    private static boolean sameExceptLight(LegacyGL.State a, LegacyGL.State b) {
        int u = b.lightU, v = b.lightV;
        b.lightU = a.lightU;
        b.lightV = a.lightV;
        try {
            return a.same(b);
        } finally {
            b.lightU = u;
            b.lightV = v;
        }
    }

    // ---------------------------------------------------------------- draw

    private static final Matrix4f TMP_START = new Matrix4f(), TMP_TEX = new Matrix4f();
    private static final Matrix4d TMP_D = new Matrix4d();
    private static final LegacyGL.State SAVED = new LegacyGL.State();

    /**
     * draws {@code m} with the region origin at {@code x, y, z} from the camera (block units), under the modelview of now
     * (the camera transform of a block entity section); everything it changes is put back. False = not drawn ({@link #live}
     * failed, or no plain legacy section to draw in).
     */
    public static boolean draw(Mesh m, double x, double y, double z) {
        if (!live(m) || LegacyDrawRecorder.cap != null || LegacyGL.beginDepth == 0 || LegacyGL.selectMode
                || LegacyGL.isRecording() || LegacyGL.customProjection() || LegacyGL.batchSuppress > 0) {
            return false;
        }
        m.lastUsed = ReplayBake.passNanos;
        Matrix4f top = LegacyGL.MODELVIEW.peek();
        Matrix4f texTop = LegacyGL.TEXTURE.peek();
        LegacyGL.State live = LegacyGL.state;
        TMP_START.set(top);
        TMP_TEX.set(texTop);
        SAVED.set(live);
        float lbx = OpenGlHelper.lastBrightnessX, lby = OpenGlHelper.lastBrightnessY;
        int shade = GL11.shadeModel, texEnv = GL11.texEnvMode;
        try {
            TMP_D.set(TMP_START).translate(x, y, z);
            int[] to = m.texOps;
            if (to != null) {
                for (int j = 0; j < to.length; j += 3) TexParams.apply(to[j], to[j + 1], to[j + 2]);
            }
            top.set(TMP_D);
            for (int k = 0; k < m.ops; ++k) {
                live.set(m.st[k]);
                texTop.set(m.tex[k]);
                LegacyGL.draw(m.mesh[k], m.flags[k]);
            }
        } finally {
            top.set(TMP_START);
            texTop.set(TMP_TEX);
            live.set(SAVED);
            OpenGlHelper.lastBrightnessX = lbx;
            OpenGlHelper.lastBrightnessY = lby;
            GL11.shadeModel = shade;
            GL11.texEnvMode = texEnv;
        }
        DRAWS++;
        DRAWN_OPS += m.ops;
        return true;
    }
}
