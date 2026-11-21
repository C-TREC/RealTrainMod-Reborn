package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Display lists of {@link LegacyGL} as recorded ops, and what is done with them when a list is compiled
 * (glEndList):
 * <ul>
 *   <li>{@link #reduce} ({@link RenderPerf#compactlists}): state sets that provably change nothing are dropped. The state
 *       at list entry is unknown, so only a set whose value an earlier op of the same list already gave (with nothing
 *       in between that could have changed it: popAttrib without a matching pushAttrib, a nested glCallList, a texture
 *       supplier ...) goes; ops that change nothing at all (glEnable(GL_COLOR_MATERIAL) ...) go too.</li>
 *   <li>{@link #merge} ({@link RenderPerf#merge}): consecutive QUADS / TRIANGLES draws of the same mode and vertex
 *       flags, drawn with the same modelview (between them at most push ... pop pairs that restore it), are one arena
 *       mesh drawn where the first one was: the same vertices, primitives and order with the same uniforms, so the
 *       picture is the same. With {@link RenderPerf#mergebake} (off by default) draws separated by list-local modelview
 *       ops are merged too, a later draw's vertices baked into the frame of the first with the transform between the
 *       two; only when it maps the stored (byte) normals exactly - translation, uniform scale, axis permutation /
 *       mirroring - so lighting uses the same normals, but positions are rounded differently from the GPU's matrix
 *       product (a few edge / depth-tie pixels differ). Anything else between two draws (state change, texture bind,
 *       glNormal, texture / projection matrix ops, nested glCallList, static mesh draws, point light / lightmap
 *       texgen, attrib push / pop) ends a merge. push ... pop pairs left with only matrix ops inside are then dropped
 *       (the list's effect on the stacks is the same). Raw GL calls a script makes between two draws while a list is
 *       compiled are not recorded (they run at compile time), so they never were between the draws at replay.</li>
 *   <li>{@link Program}: the ops as op-code / operand arrays, replayed by {@link LegacyGL#run} (no lambda per op).</li>
 * </ul>
 * Matrix ops of a list apply to the stack of the matrix mode current when it is called. A baked merge across matrix
 * ops made while the list has not set the mode itself assumes GL_MODELVIEW; such a list keeps a fallback program (the unmerged
 * ops drawing the parts of the merged mesh, each with its own transform undone) used when it is called in another mode.
 * Render thread only.
 */
@Environment(EnvType.CLIENT)
final class ListCompiler {
    private ListCompiler() {
    }

    // ---------------------------------------------------------------- op codes

    static final int MATRIX_MODE = 1, PUSH = 2, POP = 3, IDENTITY = 4, TRANSLATE = 5, ROTATE = 6, SCALE = 7, MULT = 8,
            LOAD = 9, ORTHO = 10, COLOR = 11, NORMAL = 12, CAP = 13, TEXPARAM = 14, BLEND_FUNC = 15, ALPHA_FUNC = 16,
            DEPTH_MASK = 17, DEPTH_FUNC = 18, POLY_OFFSET = 19, COLOR_MASK = 20, LIGHTMAP_ENABLED = 21,
            LIGHTMAP_STATE = 22, POINT_LIGHT = 23, TEXGEN = 24, TEXGEN_TABLE = 25, TEXGEN_PLANE = 26, BIND_TEX = 27,
            BIND_TEX_SUPPLIER = 28, PUSH_ATTRIB = 29, POP_ATTRIB = 30, CALL_LIST = 31, DRAW = 32, STATIC_DRAW = 33,
            SUB_DRAW = 34;

    /**
     * One recorded call. Operands in the order the replay reads them: {@link #i} ints, {@link #f} floats, {@link #o}
     * objects. DRAW: i = {flags, has normal}, f = last normal or null, o = {mesh (GpuMesh, or Pending until the list
     * ends)}. SUB_DRAW: like DRAW, o = {mesh, transform to undo (Matrix4f) or null}.
     */
    static final class Rec {
        final int code;
        final int[] i;
        final float[] f;
        final Object[] o;

        Rec(int code, int[] i, float[] f, Object[] o) {
            this.code = code;
            this.i = i;
            this.f = f;
            this.o = o;
        }

        static Rec of(int code) {
            return new Rec(code, null, null, null);
        }

        static Rec i(int code, int... i) {
            return new Rec(code, i, null, null);
        }

        static Rec f(int code, float... f) {
            return new Rec(code, null, f, null);
        }

        static Rec draw(Object mesh, int flags, float[] normal) {
            return new Rec(DRAW, new int[]{flags, normal != null ? 1 : 0}, normal, new Object[]{mesh});
        }

        int a() {
            return this.i[0];
        }

        boolean isDraw() {
            return this.code == DRAW;
        }
    }

    // ---------------------------------------------------------------- recorded geometry waiting for the end of the list

    /** vertex bytes of draws recorded while a list is compiled (merged / uploaded when it ends) */
    static final class Pending {
        final int offset, count;
        final VertexFormat.Mode mode;
        /** uploaded on its own (also when it is part of no merge) */
        GpuMesh single;

        Pending(int offset, int count, VertexFormat.Mode mode) {
            this.offset = offset;
            this.count = count;
            this.mode = mode;
        }
    }

    /** CPU copy of the vertices of the pending draws of one list compile */
    static final class Store {
        byte[] data = new byte[0];
        int size;

        Pending add(ByteBuffer vertices, int count, VertexFormat.Mode mode) {
            int len = vertices.remaining();
            if (this.size + len > this.data.length) {
                this.data = java.util.Arrays.copyOf(this.data, Math.max(this.size + len, Math.max(4096, this.data.length * 2)));
            }
            vertices.get(vertices.position(), this.data, this.size, len);
            Pending p = new Pending(this.size, count, mode);
            this.size += len;
            return p;
        }
    }

    /** NEW_ENTITY layout (LegacyMeshArena / legacy_gl) */
    static final int STRIDE = 36, NORMAL_OFFSET = 32;
    /** vertices of one merged mesh at most (keeps frustum culling of merged meshes useful) */
    private static final int MERGE_MAX = Math.min(1 << 18, LegacyMeshArena.MAX_VERTICES);

    static boolean mergeable(VertexFormat.Mode mode, int count) {
        return (mode == VertexFormat.Mode.QUADS || mode == VertexFormat.Mode.TRIANGLES) && count <= MERGE_MAX;
    }

    // ---------------------------------------------------------------- statistics

    static long lists, recordedOps, keptOps, recordedDraws, keptDraws, mergedMeshes, fallbacks;

    static String stats() {
        return lists + " lists compiled, ops " + recordedOps + " -> " + keptOps + ", draws " + recordedDraws + " -> " + keptDraws
                + " (" + mergedMeshes + " merged meshes, " + fallbacks + " lists with a fallback)"
                + (ListVerifier.ON ? "; verified " + ListVerifier.verified + ", mismatches " + ListVerifier.mismatches : "");
    }

    // ---------------------------------------------------------------- redundant state sets

    private static final int K_COLOR_RG = 1, K_COLOR_BA = 2, K_BLEND = 3, K_ALPHA = 4, K_DEPTH_MASK = 5, K_DEPTH_FUNC = 6,
            K_POLY_OFFSET = 7, K_COLOR_MASK = 8, K_LIGHTMAP_TEX = 9, K_LIGHT_UV = 10, K_LIGHT_GEN = 11, K_TEXTURE = 12,
            K_NORMAL_XY = 13, K_NORMAL_Z = 14, K_MATRIX_MODE = 15, K_CAP = 0x10000000;

    private static long pair(int a, int b) {
        return ((long) a << 32) | (b & 0xFFFFFFFFL);
    }

    private static long pair(float a, float b) {
        return pair(Float.floatToRawIntBits(a), Float.floatToRawIntBits(b));
    }

    /** glEnable / glDisable LegacyGL#setCapability records but that change nothing (implied by the shader) */
    private static boolean noOpCap(int cap) {
        return cap == GL11.GL_COLOR_MATERIAL || cap == GL11.GL_NORMALIZE || cap == 0x803A /* GL_RESCALE_NORMAL */ || cap == GL11.GL_FOG;
    }

    /** state values that op sets (key, value, key, value ...), null if it is not a plain state set */
    private static long[] sets(Rec r) {
        return switch (r.code) {
            case COLOR -> new long[]{K_COLOR_RG, pair(r.f[0], r.f[1]), K_COLOR_BA, pair(r.f[2], r.f[3])};
            case NORMAL -> new long[]{K_NORMAL_XY, pair(r.f[0], r.f[1]), K_NORMAL_Z, Float.floatToRawIntBits(r.f[2])};
            case CAP -> new long[]{K_CAP | r.i[0], r.i[1]};
            case BLEND_FUNC -> new long[]{K_BLEND, pair(r.i[0], r.i[1])};
            case ALPHA_FUNC -> new long[]{K_ALPHA, pair(r.i[0], Float.floatToRawIntBits(r.f[0]))};
            case DEPTH_MASK -> new long[]{K_DEPTH_MASK, r.i[0]};
            case DEPTH_FUNC -> new long[]{K_DEPTH_FUNC, r.i[0]};
            case POLY_OFFSET -> new long[]{K_POLY_OFFSET, pair(r.f[0], r.f[1])};
            case COLOR_MASK -> new long[]{K_COLOR_MASK, r.i[0]};
            case LIGHTMAP_ENABLED -> new long[]{K_LIGHTMAP_TEX, r.i[0]};
            // LegacyGL#lightmapState keeps (int) u, (int) v
            case LIGHTMAP_STATE -> new long[]{K_LIGHT_UV, pair((int) r.f[0], (int) r.f[1])};
            case TEXGEN -> new long[]{K_LIGHT_GEN, r.i[0]};
            case BIND_TEX -> new long[]{K_TEXTURE, r.i[0]};
            case MATRIX_MODE -> new long[]{K_MATRIX_MODE, r.i[0]};
            default -> null;
        };
    }

    /**
     * {@code ops} without the state sets that set what the state already is at that point (as far as the list itself
     * shows) and without ops that change nothing
     */
    static List<Rec> reduce(List<Rec> ops) {
        List<Rec> out = new ArrayList<>(ops.size());
        Map<Long, Long> known = new HashMap<>();
        Deque<Map<Long, Long>> attribs = new ArrayDeque<>();
        for (Rec r : ops) {
            if (r.code == CAP && noOpCap(r.i[0])) continue;
            long[] kv = sets(r);
            if (kv != null) {
                boolean redundant = true;
                for (int k = 0; k < kv.length && redundant; k += 2) {
                    Long v = known.get(kv[k]);
                    redundant = v != null && v == kv[k + 1];
                }
                if (redundant) continue;
                for (int k = 0; k < kv.length; k += 2) known.put(kv[k], kv[k + 1]);
                out.add(r);
                continue;
            }
            switch (r.code) {
                case TEXGEN_TABLE -> known.put((long) K_LIGHT_GEN, 1L); // turns the texgen on
                case BIND_TEX_SUPPLIER -> known.remove((long) K_TEXTURE); // evaluated at replay
                case DRAW -> {
                    if (r.f != null) {
                        known.put((long) K_NORMAL_XY, pair(r.f[0], r.f[1]));
                        known.put((long) K_NORMAL_Z, (long) Float.floatToRawIntBits(r.f[2]));
                    }
                }
                case STATIC_DRAW -> {
                    // sets the normal unless the static mesh was closed by then
                    known.remove((long) K_NORMAL_XY);
                    known.remove((long) K_NORMAL_Z);
                }
                case PUSH_ATTRIB -> attribs.push(new HashMap<>(known));
                case POP_ATTRIB -> {
                    // the texture binding is not restored (LegacyGL#popAttrib), the matrix mode is no attrib state
                    Long tex = known.get((long) K_TEXTURE), mode = known.get((long) K_MATRIX_MODE);
                    known = attribs.isEmpty() ? new HashMap<>() : attribs.pop();
                    known.remove((long) K_TEXTURE);
                    known.remove((long) K_MATRIX_MODE);
                    if (tex != null) known.put((long) K_TEXTURE, tex);
                    if (mode != null) known.put((long) K_MATRIX_MODE, mode);
                }
                case CALL_LIST -> {
                    // anything: state, matrix mode, attrib pushes / pops of its own
                    known.clear();
                    int n = attribs.size();
                    attribs.clear();
                    for (int k = 0; k < n; ++k) attribs.push(new HashMap<>());
                }
                default -> {
                    // matrix ops, texParameter, point lights, texgen planes: no tracked state
                }
            }
            out.add(r);
        }
        return dropDeadStores(out);
    }

    /**
     * {@code ops} without the state sets whose values are set again before anything reads them (e.g. a lightmap
     * coordinate per rail segment before the one draw of the rail). Readers: draws (everything but the current normal),
     * matrix ops (the matrix mode), and - conservatively everything - attrib push / pop, nested lists, texParameter,
     * point lights, lightmap texgen, texture suppliers, and the end of the list.
     */
    static List<Rec> dropDeadStores(List<Rec> ops) {
        java.util.Set<Long> dead = new java.util.HashSet<>(); // overwritten later with no read in between
        boolean[] keep = new boolean[ops.size()];
        int dropped = 0;
        for (int k = ops.size() - 1; k >= 0; --k) {
            Rec r = ops.get(k);
            keep[k] = true;
            long[] kv = sets(r);
            if (kv != null) {
                boolean allDead = true;
                for (int j = 0; j < kv.length && allDead; j += 2) allDead = dead.contains(kv[j]);
                if (allDead) {
                    keep[k] = false;
                    dropped++;
                } else {
                    for (int j = 0; j < kv.length; j += 2) dead.add(kv[j]);
                }
                continue;
            }
            switch (r.code) {
                case DRAW, SUB_DRAW -> {
                    // reads the state, then (with a normal) sets the current normal
                    boolean nDead = r.f != null || (dead.contains((long) K_NORMAL_XY) && dead.contains((long) K_NORMAL_Z));
                    dead.clear();
                    if (nDead) {
                        dead.add((long) K_NORMAL_XY);
                        dead.add((long) K_NORMAL_Z);
                    }
                }
                case STATIC_DRAW -> {
                    boolean nDead = dead.contains((long) K_NORMAL_XY) && dead.contains((long) K_NORMAL_Z);
                    dead.clear();
                    if (nDead) {
                        dead.add((long) K_NORMAL_XY);
                        dead.add((long) K_NORMAL_Z);
                    }
                }
                case PUSH, POP, IDENTITY, TRANSLATE, ROTATE, SCALE, MULT, LOAD, ORTHO -> dead.remove((long) K_MATRIX_MODE);
                default -> dead.clear();
            }
        }
        if (dropped == 0) return ops;
        List<Rec> out = new ArrayList<>(ops.size() - dropped);
        for (int k = 0; k < keep.length; ++k) if (keep[k]) out.add(ops.get(k));
        return out;
    }

    // ---------------------------------------------------------------- merging

    private static boolean isMatrixOp(int code) {
        return code == PUSH || code == POP || code == IDENTITY || code == TRANSLATE || code == ROTATE || code == SCALE
                || code == MULT || code == LOAD || code == ORTHO;
    }

    private static final class Member {
        final int index;
        final Pending pending;
        /** list-local transform from this draw's frame to the first draw's, null = identity */
        final Matrix4f bake;
        /** per output axis: source axis << 1 | negated (normals) */
        final int[] perm;
        int first;

        Member(int index, Pending pending, Matrix4f bake, int[] perm) {
            this.index = index;
            this.pending = pending;
            this.bake = bake;
            this.perm = perm;
        }
    }

    private static final class Group {
        final int frame, version;
        final Matrix4f base;
        final VertexFormat.Mode mode;
        final int flags;
        final List<Member> members = new ArrayList<>();
        int vertices;
        /** spans matrix ops made while the list has not set the matrix mode (assumed GL_MODELVIEW) */
        boolean assumesModelview;
        float[] lastNormal;
        GpuMesh mesh;
        GpuMesh[] parts;

        Group(int frame, int version, Matrix4f base, VertexFormat.Mode mode, int flags) {
            this.frame = frame;
            this.version = version;
            this.base = base;
            this.mode = mode;
            this.flags = flags;
        }
    }

    /** modelview tracking of {@link #merge}: matrix mode not set by the list (assumed modelview), modelview, other / unknown */
    private static final int M_ASSUMED = 0, M_MODELVIEW = 1, M_OTHER = 2;

    /** result of {@link #merge} */
    static final class Merged {
        List<Rec> ops;
        /** unmerged ops drawing the parts of the merged meshes, for a call in another matrix mode; null if not needed */
        List<Rec> fallback;
    }

    /**
     * Merges the pending draws of {@code ops} (see the class comment) and uploads the meshes: merged meshes and every
     * other pending draw on its own ({@link Pending#single}, reused if already there). New meshes are added to
     * {@code owned}. {@code merge} false: no merging, only the uploads.
     */
    static Merged merge(List<Rec> ops, Store store, List<GpuMesh> owned, boolean merge, boolean subRanges) {
        Map<Integer, Group> groupOf = new HashMap<>();
        if (merge) findGroups(ops, groupOf);
        // upload the merged meshes
        java.util.Set<Group> groups = new java.util.LinkedHashSet<>(groupOf.values());
        for (Group g : groups) {
            if (!uploadGroup(g, store, subRanges)) {
                for (Member m : g.members) groupOf.remove(m.index);
                continue;
            }
            owned.add(g.mesh);
            mergedMeshes++;
        }
        // everything else on its own
        for (int k = 0; k < ops.size(); ++k) {
            Rec r = ops.get(k);
            if (r.isDraw() && r.o[0] instanceof Pending p && !groupOf.containsKey(k) && p.single == null) {
                p.single = upload(store, List.of(new Member(k, p, null, null)), p.count, p.mode);
                owned.add(p.single);
            }
        }
        Merged result = new Merged();
        List<Rec> out = new ArrayList<>(ops.size());
        boolean fallback = false;
        for (int k = 0; k < ops.size(); ++k) {
            Rec r = ops.get(k);
            if (r.isDraw() && r.o[0] instanceof Pending p) {
                Group g = groupOf.get(k);
                if (g == null) {
                    out.add(Rec.draw(p.single, r.i[0], r.f));
                } else if (g.members.get(0).index == k) {
                    out.add(Rec.draw(g.mesh, g.flags, g.lastNormal));
                    fallback |= g.assumesModelview;
                }
                continue;
            }
            out.add(r);
        }
        result.ops = merge ? dropDeadMatrixOps(out) : out;
        if (fallback) {
            List<Rec> fb = new ArrayList<>(ops.size());
            for (int k = 0; k < ops.size(); ++k) {
                Rec r = ops.get(k);
                if (r.isDraw() && r.o[0] instanceof Pending p) {
                    Group g = groupOf.get(k);
                    if (g == null) {
                        fb.add(Rec.draw(p.single, r.i[0], r.f));
                    } else if (g.parts == null) {
                        // merged across nothing that depends on the matrix mode: as in the merged program
                        if (g.members.get(0).index == k) fb.add(Rec.draw(g.mesh, g.flags, g.lastNormal));
                    } else {
                        int m = 0;
                        while (g.members.get(m).index != k) m++;
                        Member mem = g.members.get(m);
                        Matrix4f undo = mem.bake == null ? null : new Matrix4f(mem.bake).invert();
                        fb.add(new Rec(SUB_DRAW, new int[]{r.i[0], r.f != null ? 1 : 0}, r.f, new Object[]{g.parts[m], undo}));
                    }
                    continue;
                }
                fb.add(r);
            }
            result.fallback = fb;
            fallbacks++;
        }
        return result;
    }

    private static void findGroups(List<Rec> ops, Map<Integer, Group> groupOf) {
        int mode = M_ASSUMED;
        // the tracked modelview: frame (unknown base matrix: list entry, a load, an unmatched pop ...), the list-local
        // transform from that base, and a version that changes with every change of that transform
        int frame = 0, nextFrame = 1, version = 0, nextVersion = 1;
        Matrix4f local = new Matrix4f();
        Deque<Object[]> stack = new ArrayDeque<>(); // {Integer frame, Matrix4f local, Integer version}
        Group g = null;
        boolean assumed = false; // matrix ops in M_ASSUMED since the last member of g
        for (int k = 0; k < ops.size(); ++k) {
            Rec r = ops.get(k);
            int code = r.code;
            if (isMatrixOp(code)) {
                if (mode == M_OTHER) {
                    g = null; // texture / projection matrix (read by draws) or unknown stack
                    continue;
                }
                if (mode == M_ASSUMED) assumed = true;
                switch (code) {
                    case PUSH -> stack.push(new Object[]{frame, new Matrix4f(local), version});
                    case POP -> {
                        if (stack.isEmpty()) {
                            // pops a matrix pushed before the list was called (or nothing): unknown
                            frame = nextFrame++;
                            local.identity();
                            version = nextVersion++;
                        } else {
                            Object[] e = stack.pop();
                            frame = (Integer) e[0];
                            local.set((Matrix4f) e[1]);
                            version = (Integer) e[2];
                        }
                    }
                    case IDENTITY, LOAD -> {
                        frame = nextFrame++;
                        local.identity();
                        version = nextVersion++;
                    }
                    // the same joml operations as LegacyGL#translate / rotate / scale / multMatrix / ortho
                    case TRANSLATE -> {
                        local.translate(r.f[0], r.f[1], r.f[2]);
                        version = nextVersion++;
                    }
                    case ROTATE -> {
                        float x = r.f[1], y = r.f[2], z = r.f[3];
                        float len = (float) Math.sqrt(x * x + y * y + z * z);
                        if (len != 0.0F) {
                            local.rotate((float) Math.toRadians(r.f[0]), x / len, y / len, z / len);
                            version = nextVersion++;
                        }
                    }
                    case SCALE -> {
                        local.scale(r.f[0], r.f[1], r.f[2]);
                        version = nextVersion++;
                    }
                    case MULT -> {
                        local.mul((Matrix4f) r.o[0]);
                        version = nextVersion++;
                    }
                    case ORTHO -> {
                        local.ortho(r.f[0], r.f[1], r.f[2], r.f[3], r.f[4], r.f[5]);
                        version = nextVersion++;
                    }
                    default -> {
                    }
                }
                continue;
            }
            if (code == DRAW && r.o[0] instanceof Pending p && mode != M_OTHER) {
                int flags = r.i[0];
                if (g != null && g.frame == frame && g.mode == p.mode && g.flags == flags && g.vertices + p.count <= MERGE_MAX) {
                    // the same modelview as the first draw (no matrix op changed it in between): vertices as they are
                    Matrix4f bake = version == g.version ? null : new Matrix4f(g.base).invert().mul(local);
                    int[] perm = bake == null || !RenderPerf.mergebake ? null : normalPermutation(bake);
                    if (bake == null || perm != null) {
                        g.members.add(new Member(k, p, bake, perm));
                        g.vertices += p.count;
                        g.assumesModelview |= assumed && bake != null;
                        if (r.f != null) g.lastNormal = r.f;
                        groupOf.put(k, g);
                        assumed = false;
                        continue;
                    }
                }
                g = new Group(frame, version, new Matrix4f(local), p.mode, flags);
                g.members.add(new Member(k, p, null, null));
                g.vertices = p.count;
                g.lastNormal = r.f;
                groupOf.put(k, g);
                assumed = false;
                continue;
            }
            // anything else ends a merge
            g = null;
            if (code == MATRIX_MODE) {
                if (mode == M_ASSUMED) {
                    // what was tracked as the modelview might have been another stack
                    frame = nextFrame++;
                    local.identity();
                    version = nextVersion++;
                    for (Object[] e : stack) e[0] = nextFrame++;
                }
                mode = r.i[0] == GL11.GL_MODELVIEW ? M_MODELVIEW : M_OTHER;
            } else if (code == CALL_LIST) {
                // any matrix op, push / pop, mode change
                frame = nextFrame++;
                local.identity();
                version = nextVersion++;
                for (Object[] e : stack) e[0] = nextFrame++;
                mode = M_OTHER;
            }
        }
        // groups of one draw are no merge
        groupOf.values().removeIf(x -> x.members.size() < 2);
    }

    /**
     * For an affine transform whose linear part is s * P (s > 0, P a signed permutation, up to rounding): per output
     * axis the source axis << 1 | negated, so that byte normals map exactly (the shaders normalize, s does not matter).
     * Null for anything else.
     */
    static int[] normalPermutation(Matrix4f m) {
        if (!(Float.isFinite(m.m30()) && Float.isFinite(m.m31()) && Float.isFinite(m.m32()))) return null;
        if (Math.abs(m.m03()) > 1.0E-6F || Math.abs(m.m13()) > 1.0E-6F || Math.abs(m.m23()) > 1.0E-6F || Math.abs(m.m33() - 1.0F) > 1.0E-6F) {
            return null;
        }
        // row i of the linear part: output i = m[i][0] x + m[i][1] y + m[i][2] z (joml: m<col><row>)
        float[][] rows = {{m.m00(), m.m10(), m.m20()}, {m.m01(), m.m11(), m.m21()}, {m.m02(), m.m12(), m.m22()}};
        int[] perm = new int[3];
        int used = 0;
        float s = -1.0F;
        for (int i = 0; i < 3; ++i) {
            int j = 0;
            for (int c = 1; c < 3; ++c) if (Math.abs(rows[i][c]) > Math.abs(rows[i][j])) j = c;
            float v = rows[i][j], a = Math.abs(v);
            if (!(a > 1.0E-6F) || !Float.isFinite(a)) return null;
            if (s < 0.0F) s = a;
            else if (Math.abs(a - s) > 1.0E-5F * s) return null;
            for (int c = 0; c < 3; ++c) if (c != j && Math.abs(rows[i][c]) > 1.0E-5F * s) return null;
            if ((used & (1 << j)) != 0) return null;
            used |= 1 << j;
            perm[i] = j << 1 | (v < 0.0F ? 1 : 0);
        }
        return perm;
    }

    /** uploads the merged mesh of {@code g}; false if it cannot be used (then its draws are uploaded on their own) */
    private static boolean uploadGroup(Group g, Store store, boolean subRanges) {
        if (g.assumesModelview && !subRanges) return false;
        g.mesh = upload(store, g.members, g.vertices, g.mode);
        if (g.assumesModelview) {
            g.parts = new GpuMesh[g.members.size()];
            for (int m = 0; m < g.parts.length; ++m) {
                Member mem = g.members.get(m);
                g.parts[m] = g.mesh.sub(mem.first, mem.pending.count);
                if (ListVerifier.ON && g.parts[m] != null) {
                    byte[] all = ListVerifier.DATA.get(g.mesh);
                    ListVerifier.DATA.put(g.parts[m], java.util.Arrays.copyOfRange(all, mem.first * STRIDE, (mem.first + mem.pending.count) * STRIDE));
                }
                if (g.parts[m] == null) {
                    g.mesh.close();
                    g.mesh = null;
                    return false;
                }
            }
        }
        return true;
    }

    /** the vertices of {@code members} (baked) as one arena mesh; sets {@link Member#first} */
    private static GpuMesh upload(Store store, List<Member> members, int vertices, VertexFormat.Mode mode) {
        ByteBuffer buf = MemoryUtil.memAlloc(vertices * STRIDE).order(ByteOrder.nativeOrder());
        try {
            ByteBuffer src = ByteBuffer.wrap(store.data).order(ByteOrder.nativeOrder());
            int v = 0;
            org.joml.Vector3f p = new org.joml.Vector3f();
            for (Member m : members) {
                m.first = v;
                int base = v * STRIDE;
                buf.put(base, store.data, m.pending.offset, m.pending.count * STRIDE);
                if (m.bake != null) {
                    for (int i = 0; i < m.pending.count; ++i) {
                        int s = m.pending.offset + i * STRIDE, d = base + i * STRIDE;
                        m.bake.transformPosition(p.set(src.getFloat(s), src.getFloat(s + 4), src.getFloat(s + 8)));
                        buf.putFloat(d, p.x).putFloat(d + 4, p.y).putFloat(d + 8, p.z);
                        for (int a = 0; a < 3; ++a) {
                            byte n = store.data[s + NORMAL_OFFSET + (m.perm[a] >> 1)];
                            buf.put(d + NORMAL_OFFSET + a, (m.perm[a] & 1) != 0 ? (byte) -n : n);
                        }
                    }
                }
                v += m.pending.count;
            }
            buf.limit(vertices * STRIDE);
            GpuMesh mesh = LegacyMeshArena.uploadRaw(buf, vertices, mode);
            if (ListVerifier.ON) {
                byte[] copy = new byte[vertices * STRIDE];
                buf.get(0, copy);
                ListVerifier.DATA.put(mesh, copy);
            }
            return mesh;
        } finally {
            MemoryUtil.memFree(buf);
        }
    }

    /** {@code push (matrix ops) pop} on one stack with nothing reading the matrices in between changes nothing */
    static List<Rec> dropDeadMatrixOps(List<Rec> ops) {
        List<Rec> cur = ops;
        while (true) {
            List<Rec> out = new ArrayList<>(cur.size());
            boolean changed = false;
            int k = 0;
            while (k < cur.size()) {
                Rec r = cur.get(k);
                if (r.code == PUSH) {
                    int e = k + 1;
                    while (e < cur.size() && isMatrixOp(cur.get(e).code) && cur.get(e).code != PUSH && cur.get(e).code != POP) e++;
                    if (e < cur.size() && cur.get(e).code == POP) {
                        k = e + 1;
                        changed = true;
                        continue;
                    }
                }
                out.add(r);
                k++;
            }
            if (!changed) return out;
            cur = out;
        }
    }

    // ---------------------------------------------------------------- compact form

    /** a list as op codes and operands, replayed by {@link LegacyGL#run} */
    static final class Program {
        final int[] code;
        final float[] f;
        final Object[] o;
        final int ops, draws;

        private Program(int[] code, float[] f, Object[] o, int ops, int draws) {
            this.code = code;
            this.f = f;
            this.o = o;
            this.ops = ops;
            this.draws = draws;
        }

        static Program of(List<Rec> ops) {
            int ni = 0, nf = 0, no = 0, draws = 0;
            for (Rec r : ops) {
                ni += 1 + (r.i != null ? r.i.length : 0);
                nf += r.f != null ? r.f.length : 0;
                no += r.o != null ? r.o.length : 0;
                if (r.code == DRAW || r.code == SUB_DRAW || r.code == STATIC_DRAW) draws++;
            }
            int[] code = new int[ni];
            float[] f = new float[nf];
            Object[] o = new Object[no];
            int ci = 0, fi = 0, oi = 0;
            for (Rec r : ops) {
                code[ci++] = r.code;
                if (r.i != null) for (int v : r.i) code[ci++] = v;
                if (r.f != null) for (float v : r.f) f[fi++] = v;
                if (r.o != null) for (Object v : r.o) o[oi++] = v;
            }
            return new Program(code, f, o, ops.size(), draws);
        }
    }
}
