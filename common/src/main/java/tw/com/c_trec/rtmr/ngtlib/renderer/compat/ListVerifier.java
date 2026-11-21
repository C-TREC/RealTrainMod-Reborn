package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.ListCompiler.Rec;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Dev check of {@link ListCompiler} ({@code -Drtm.perf.verifylists=true}): every compiled list is replayed on a
 * simulated fixed-function state twice - the ops as recorded and the program built from them - from the same
 * arbitrary entry state (matrices, attrib stack, matrix mode GL_MODELVIEW, and again GL_TEXTURE), with nested
 * glCallLists replaced by the same arbitrary state / matrix / mode changes in both. The two must give the same
 * stream of drawn vertices (eye-space position and normal within rounding, every other attribute byte, with the
 * render state and texture / projection matrix they are drawn with) and the same state and matrices afterwards.
 * Mismatches are logged and counted ({@link ListCompiler#stats}).
 */
@Environment(EnvType.CLIENT)
final class ListVerifier {
    private ListVerifier() {
    }

    static final boolean ON = Boolean.getBoolean("rtm.perf.verifylists");

    /** CPU copy of the vertices of meshes ListCompiler uploaded (only while ON, until the list is verified) */
    static final Map<GpuMesh, byte[]> DATA = new IdentityHashMap<>();
    static long verified, mismatches;
    private static int logged;

    static void verify(int id, List<Rec> recorded, ListCompiler.Store store, List<Rec> program, List<Rec> fallback) {
        try {
            for (int mode : new int[]{GL11.GL_MODELVIEW, GL11.GL_TEXTURE}) {
                List<Rec> prog = mode != GL11.GL_MODELVIEW && fallback != null ? fallback : program;
                Sim a = new Sim(store, mode), b = new Sim(store, mode);
                a.run(recorded);
                b.run(prog);
                String diff = a.compare(b);
                verified++;
                if (diff != null) {
                    mismatches++;
                    if (logged++ < 30) {
                        log("list " + id + " (entry mode " + mode + ", " + recorded.size()
                                + " ops -> " + prog.size() + "): " + diff);
                    }
                }
            }
        } finally {
            DATA.clear();
        }
    }

    private static void log(String s) {
        org.slf4j.LoggerFactory.getLogger("RTM").warn("[verifylists] MISMATCH {}", s);
    }

    /** a drawn vertex */
    private record V(String state, float[] eye, float[] normal, byte[] rest) {
    }

    private static final class Sim {
        final ListCompiler.Store store;
        float r = 0.3F, g = 0.6F, b = 0.9F, a = 0.7F;
        final Map<Integer, Boolean> caps = new java.util.HashMap<>();
        int blendSrc = 1, blendDst = 2, alphaFunc = 3, depthFunc = 4, colorMask = 15, lightU = 17, lightV = 33;
        float alphaRef = 0.25F, offF = 0.5F, offU = 0.75F;
        boolean depthMask = true, lightmapTex = true, lightGen;
        Object texture = "entry";
        float nx = 0.1F, ny = 0.2F, nz = 0.9F;
        String genAndLights = "";
        int matrixMode;
        final Deque<Matrix4f> mv = new ArrayDeque<>(), tex = new ArrayDeque<>(), proj = new ArrayDeque<>();
        final Deque<Object[]> attribs = new ArrayDeque<>();
        final List<V> out = new ArrayList<>();
        final List<String> opaque = new ArrayList<>();
        int calls;

        Sim(ListCompiler.Store store, int mode) {
            this.store = store;
            this.matrixMode = mode;
            this.mv.push(new Matrix4f().translate(1, 2, 3));
            this.mv.push(new Matrix4f().translate(-3, 1, 7).rotate(0.3F, 0, 1, 0));
            this.mv.push(new Matrix4f().translate(5, -2, -9).rotate(0.7F, 0.6F, 0.8F, 0).scale(1.5F));
            this.tex.push(new Matrix4f());
            this.tex.push(new Matrix4f().translate(0.25F, 0.5F, 0));
            this.proj.push(new Matrix4f().perspective(1.2F, 1.5F, 0.05F, 500F));
            this.caps.put(GL11.GL_LIGHTING, true);
            this.caps.put(GL11.GL_BLEND, false);
            for (int k = 0; k < 2; ++k) this.attribs.push(this.saveAttrib());
            this.attribs.peek()[0] = new float[]{0.11F, 0.22F, 0.33F, 0.44F};
        }

        Deque<Matrix4f> cur() {
            return this.matrixMode == GL11.GL_TEXTURE ? this.tex : this.matrixMode == GL11.GL_PROJECTION ? this.proj : this.mv;
        }

        Object[] saveAttrib() {
            return new Object[]{new float[]{this.r, this.g, this.b, this.a}, new java.util.HashMap<>(this.caps),
                    new int[]{this.blendSrc, this.blendDst, this.alphaFunc, this.depthFunc, this.colorMask, this.lightU, this.lightV},
                    new float[]{this.alphaRef, this.offF, this.offU, this.nx, this.ny, this.nz},
                    new boolean[]{this.depthMask, this.lightmapTex, this.lightGen}, this.genAndLights};
        }

        @SuppressWarnings("unchecked")
        void loadAttrib(Object[] s) {
            float[] c = (float[]) s[0];
            this.r = c[0]; this.g = c[1]; this.b = c[2]; this.a = c[3];
            this.caps.clear();
            this.caps.putAll((Map<Integer, Boolean>) s[1]);
            int[] i = (int[]) s[2];
            this.blendSrc = i[0]; this.blendDst = i[1]; this.alphaFunc = i[2]; this.depthFunc = i[3]; this.colorMask = i[4];
            this.lightU = i[5]; this.lightV = i[6];
            float[] f = (float[]) s[3];
            this.alphaRef = f[0]; this.offF = f[1]; this.offU = f[2]; this.nx = f[3]; this.ny = f[4]; this.nz = f[5];
            boolean[] z = (boolean[]) s[4];
            this.depthMask = z[0]; this.lightmapTex = z[1]; this.lightGen = z[2];
            this.genAndLights = (String) s[5];
        }

        /** what a draw reads besides the modelview (and the vertices) */
        String drawState(int flags) {
            return flags + "|" + this.r + "," + this.g + "," + this.b + "," + this.a + "|" + new java.util.TreeMap<>(this.caps) + "|"
                    + this.blendSrc + "," + this.blendDst + "," + this.alphaFunc + "," + this.alphaRef + "," + this.depthFunc + ","
                    + this.depthMask + "," + this.offF + "," + this.offU + "," + this.colorMask + "," + this.lightmapTex + ","
                    + this.lightU + "," + this.lightV + "," + this.lightGen + "|" + this.texture + "|" + this.genAndLights + "|"
                    + this.tex.peek() + "|" + this.proj.peek() + "|" + this.proj.size();
        }

        void run(List<Rec> ops) {
            for (Rec op : ops) step(op);
        }

        void step(Rec op) {
            int[] i = op.i;
            float[] f = op.f;
            Object[] o = op.o;
            switch (op.code) {
                case ListCompiler.MATRIX_MODE -> this.matrixMode = i[0];
                case ListCompiler.PUSH -> cur().push(new Matrix4f(cur().peek()));
                case ListCompiler.POP -> {
                    if (cur().size() > 1) cur().pop();
                }
                case ListCompiler.IDENTITY -> cur().peek().identity();
                case ListCompiler.TRANSLATE -> cur().peek().translate(f[0], f[1], f[2]);
                case ListCompiler.ROTATE -> {
                    float len = (float) Math.sqrt(f[1] * f[1] + f[2] * f[2] + f[3] * f[3]);
                    if (len != 0.0F) cur().peek().rotate((float) Math.toRadians(f[0]), f[1] / len, f[2] / len, f[3] / len);
                }
                case ListCompiler.SCALE -> cur().peek().scale(f[0], f[1], f[2]);
                case ListCompiler.MULT -> cur().peek().mul((Matrix4f) o[0]);
                case ListCompiler.LOAD -> cur().peek().set((Matrix4f) o[0]);
                case ListCompiler.ORTHO -> cur().peek().ortho(f[0], f[1], f[2], f[3], f[4], f[5]);
                case ListCompiler.COLOR -> {
                    this.r = f[0]; this.g = f[1]; this.b = f[2]; this.a = f[3];
                }
                case ListCompiler.NORMAL -> {
                    this.nx = f[0]; this.ny = f[1]; this.nz = f[2];
                }
                case ListCompiler.CAP -> {
                    int cap = i[0];
                    if (cap != GL11.GL_COLOR_MATERIAL && cap != GL11.GL_NORMALIZE && cap != 0x803A && cap != GL11.GL_FOG) this.caps.put(cap, i[1] != 0);
                }
                case ListCompiler.TEXPARAM -> this.opaque.add("texparam " + i[0] + " " + i[1] + " " + i[2] + " tex " + this.texture + " at " + this.out.size());
                case ListCompiler.BLEND_FUNC -> {
                    this.blendSrc = i[0]; this.blendDst = i[1];
                }
                case ListCompiler.ALPHA_FUNC -> {
                    this.alphaFunc = i[0]; this.alphaRef = f[0];
                }
                case ListCompiler.DEPTH_MASK -> this.depthMask = i[0] != 0;
                case ListCompiler.DEPTH_FUNC -> this.depthFunc = i[0];
                case ListCompiler.POLY_OFFSET -> {
                    this.offF = f[0]; this.offU = f[1];
                }
                case ListCompiler.COLOR_MASK -> this.colorMask = i[0];
                case ListCompiler.LIGHTMAP_ENABLED -> this.lightmapTex = i[0] != 0;
                case ListCompiler.LIGHTMAP_STATE -> {
                    this.lightU = (int) f[0]; this.lightV = (int) f[1];
                }
                case ListCompiler.POINT_LIGHT -> this.genAndLights += "pl" + i[0] + this.mv.peek().transform(new Vector4f(f[0], f[1], f[2], 1)) + java.util.Arrays.toString(f);
                case ListCompiler.TEXGEN -> this.lightGen = i[0] != 0;
                case ListCompiler.TEXGEN_TABLE -> {
                    this.genAndLights += "tt" + java.util.Arrays.toString(f) + new Matrix4f(this.mv.peek()).invert().transpose()
                            + java.util.Arrays.toString((float[]) o[0]) + java.util.Arrays.toString((float[]) o[1]) + i[0];
                    this.lightGen = true;
                }
                case ListCompiler.TEXGEN_PLANE -> this.genAndLights += "tp" + i[0] + java.util.Arrays.toString(f) + new Matrix4f(this.mv.peek()).invert().transpose();
                case ListCompiler.BIND_TEX -> this.texture = i[0];
                case ListCompiler.BIND_TEX_SUPPLIER -> this.texture = o[0];
                case ListCompiler.PUSH_ATTRIB -> this.attribs.push(this.saveAttrib());
                case ListCompiler.POP_ATTRIB -> {
                    if (!this.attribs.isEmpty()) loadAttrib(this.attribs.pop()); // the texture binding stays
                }
                case ListCompiler.CALL_LIST -> {
                    // the same arbitrary changes in both runs
                    int c = this.calls++;
                    this.opaque.add("call " + i[0] + " at " + this.out.size() + " " + drawState(0) + " " + this.mv.peek());
                    cur().peek().translate(c + 1, -c, 2).rotate(0.1F * (c + 1), 0, 0, 1);
                    if (c % 2 == 0) cur().push(new Matrix4f(cur().peek()).scale(2.0F));
                    if (c % 3 == 0) this.attribs.push(this.saveAttrib());
                    if (c % 2 == 1) this.matrixMode = this.matrixMode == GL11.GL_MODELVIEW ? GL11.GL_TEXTURE : GL11.GL_MODELVIEW;
                    this.r += 0.01F;
                    this.texture = "call" + c;
                    this.caps.put(GL11.GL_BLEND, c % 2 == 0);
                    this.nx = c;
                }
                case ListCompiler.DRAW -> {
                    drawn(o[0], i[0], this.mv.peek());
                    if (f != null) {
                        this.nx = f[0]; this.ny = f[1]; this.nz = f[2];
                    }
                }
                case ListCompiler.SUB_DRAW -> {
                    Matrix4f m = new Matrix4f(this.mv.peek());
                    if (o[1] != null) m.mul((Matrix4f) o[1]);
                    drawn(o[0], i[0], m);
                    if (f != null) {
                        this.nx = f[0]; this.ny = f[1]; this.nz = f[2];
                    }
                }
                case ListCompiler.STATIC_DRAW -> {
                    this.opaque.add("static " + System.identityHashCode(o[0]) + " at " + this.out.size() + " " + drawState(0) + " " + this.mv.peek());
                    this.nx = Float.NaN; // unknown (depends on whether it is closed)
                }
                default -> throw new IllegalStateException("op " + op.code);
            }
        }

        void drawn(Object mesh, int flags, Matrix4f mvTop) {
            byte[] data;
            int off, count;
            if (mesh instanceof ListCompiler.Pending p) {
                data = this.store.data;
                off = p.offset;
                count = p.count;
            } else if (mesh instanceof GpuMesh gm && DATA.containsKey(gm)) {
                data = DATA.get(gm);
                off = 0;
                count = data.length / ListCompiler.STRIDE;
            } else {
                this.opaque.add("mesh " + System.identityHashCode(mesh) + " at " + this.out.size() + " " + drawState(flags) + " " + mvTop);
                return;
            }
            String st = drawState(flags);
            ByteBuffer bb = ByteBuffer.wrap(data).order(ByteOrder.nativeOrder());
            Matrix3f nm = mvTop.normal(new Matrix3f());
            for (int k = 0; k < count; ++k) {
                int s = off + k * ListCompiler.STRIDE;
                Vector4f p = mvTop.transform(new Vector4f(bb.getFloat(s), bb.getFloat(s + 4), bb.getFloat(s + 8), 1.0F));
                Vector3f n = nm.transform(new Vector3f(data[s + 32], data[s + 33], data[s + 34]));
                if (n.lengthSquared() > 0) n.normalize();
                byte[] rest = java.util.Arrays.copyOfRange(data, s + 12, s + 32);
                this.out.add(new V(st, new float[]{p.x, p.y, p.z}, new float[]{n.x, n.y, n.z}, rest));
            }
        }

        /** null if {@code o} drew and left the same as this, else the first difference */
        String compare(Sim o) {
            if (this.out.size() != o.out.size()) return "vertex count " + this.out.size() + " vs " + o.out.size();
            for (int k = 0; k < this.out.size(); ++k) {
                V x = this.out.get(k), y = o.out.get(k);
                if (!x.state.equals(y.state)) return "vertex " + k + " state\n  " + x.state + "\n  " + y.state;
                if (!java.util.Arrays.equals(x.rest, y.rest)) return "vertex " + k + " attributes";
                for (int c = 0; c < 3; ++c) {
                    if (Math.abs(x.eye[c] - y.eye[c]) > 1.0E-4F * (1.0F + Math.abs(x.eye[c]))) {
                        return "vertex " + k + " position " + java.util.Arrays.toString(x.eye) + " vs " + java.util.Arrays.toString(y.eye);
                    }
                    if (Math.abs(x.normal[c] - y.normal[c]) > 1.0E-4F) {
                        return "vertex " + k + " normal " + java.util.Arrays.toString(x.normal) + " vs " + java.util.Arrays.toString(y.normal);
                    }
                }
            }
            if (!this.opaque.equals(o.opaque)) return "other draws / calls " + this.opaque + " vs " + o.opaque;
            String s1 = drawState(0) + this.matrixMode + "|" + this.nx + "," + this.ny + "," + this.nz + "|" + stacks(),
                    s2 = o.drawState(0) + o.matrixMode + "|" + o.nx + "," + o.ny + "," + o.nz + "|" + o.stacks();
            if (!s1.equals(s2)) return "state after the list\n  " + s1 + "\n  " + s2;
            if (this.attribs.size() != o.attribs.size()) return "attrib stack depth";
            return null;
        }

        String stacks() {
            return this.mv.toString() + this.tex + this.proj;
        }
    }
}
