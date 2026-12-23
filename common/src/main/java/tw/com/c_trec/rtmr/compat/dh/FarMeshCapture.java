package tw.com.c_trec.rtmr.compat.dh;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import jp.ngt.ngtlib.renderer.GLHelper;
import jp.ngt.ngtlib.renderer.NGTObjectRenderer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.system.MemoryUtil;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.MinecraftForgeClient;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The triangles of an RTM model for the far view: its renderer is run as in the world (both render passes) while
 * LegacyGL hands every draw to this instead of drawing it ({@link LegacyGL#farTap}). Each triangle keeps its corners
 * (relative to the model's block) and one colour: the texture under it (sampled at its corners and centre) times the
 * current colour and its vertex colours. Triangles the alpha test or blending would leave (nearly) invisible are left
 * out; glass becomes a darkened opaque colour. Render thread.
 */
@Environment(EnvType.CLIENT)
public final class FarMeshCapture {
    /** a model above this many triangles is cut off there */
    private static final int MAX_TRIANGLES = 400_000;
    /** pixels of the textures read in this capture (GL id -> {w, h, argb...}) */
    private static final Map<Integer, int[]> TEXTURES = new HashMap<>();

    private FarMeshCapture() {
    }

    /** the triangles of {@code te}'s model, relative to its block */
    public static FarMesh capture(BlockEntity te) {
        return capture(pass -> NGTObjectRenderer.INSTANCE.renderTileEntityByRenderer(te, 0.0D, 0.0D, 0.0D, 0.0F, pass), new Matrix4f());
    }

    /** the triangles {@code d} draws (pass 0 and 1) with the legacy modelview starting at {@code start} */
    public static FarMesh capture(FarModelCapture.Drawer d, Matrix4f start) {
        Sink sink = new Sink();
        LegacyGL.FarTap old = LegacyGL.farTap;
        try {
            for (int pass = 0; pass < 2; ++pass) {
                LegacyGL.begin(start, false);
                LegacyGL.farTap = sink;
                try {
                    MinecraftForgeClient.setRenderPass(pass);
                    tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11.glEnable(GL11.GL_TEXTURE_2D);
                    tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11.glEnable(GL11.GL_ALPHA_TEST);
                    tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11.glDisable(GL11.GL_BLEND);
                    GLHelper.disableLighting();
                    tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                    d.draw(pass);
                } finally {
                    LegacyGL.farTap = old;
                    MinecraftForgeClient.setRenderPass(-1);
                    LegacyGL.end();
                    LegacyGL.restoreVanillaState();
                }
            }
        } finally {
            TEXTURES.clear();
        }
        return sink.mesh();
    }

    private static final class Sink implements LegacyGL.FarTap {
        private float[] xyz = new float[9 * 256];
        private int[] rgb = new int[256];
        private int n;
        private final Vector4f p = new Vector4f();
        private final Vector3f t = new Vector3f();
        private final float[] cx = new float[4], cy = new float[4], cz = new float[4], cu = new float[4], cv = new float[4];
        private final int[] cc = new int[4];

        FarMesh mesh() {
            return this.n == 0 ? FarMesh.EMPTY : new FarMesh(java.util.Arrays.copyOf(this.xyz, this.n * 9), java.util.Arrays.copyOf(this.rgb, this.n));
        }

        @Override
        public void draw(ByteBuffer v, VertexFormat f, VertexFormat.Mode m, int count, Matrix4f mv, Matrix4f texMat, int texture,
                         boolean textured, float[] rgba, boolean vertexColour, boolean blend, boolean alphaTest) {
            int pos = -1, col = -1, uv = -1, off = 0;
            List<VertexFormatElement> el = f.getElements();
            for (VertexFormatElement e : el) {
                if (e == DefaultVertexFormat.ELEMENT_POSITION && pos < 0) pos = off;
                else if (e == DefaultVertexFormat.ELEMENT_COLOR && col < 0) col = off;
                else if (e == DefaultVertexFormat.ELEMENT_UV0 && uv < 0) uv = off;
                off += e.getByteSize();
            }
            if (pos < 0) return;
            int stride = f.getVertexSize();
            int[] tex = textured && uv >= 0 && texture > 0 ? texture(texture) : null;
            boolean texId = texMat.equals(new Matrix4f());
            long base = MemoryUtil.memAddress(v);
            int prim;
            switch (m) {
                case TRIANGLES -> prim = 3;
                case QUADS -> prim = 4;
                case TRIANGLE_STRIP, TRIANGLE_FAN -> prim = 0;
                default -> {
                    return; // lines, points
                }
            }
            if (prim != 0) {
                for (int i = 0; i + prim <= count; i += prim) {
                    for (int k = 0; k < prim; ++k) this.corner(k, base + (long) (i + k) * stride, pos, col, uv, mv, texMat, texId);
                    this.tri(0, 1, 2, tex, rgba, blend, alphaTest);
                    if (prim == 4) this.tri(0, 2, 3, tex, rgba, blend, alphaTest);
                }
            } else {
                for (int i = 2; i < count; ++i) {
                    int a = m == VertexFormat.Mode.TRIANGLE_FAN ? 0 : i - 2, b = i - 1, c = i;
                    if (m == VertexFormat.Mode.TRIANGLE_STRIP && (i & 1) == 1) {
                        int s = a;
                        a = b;
                        b = s;
                    }
                    this.corner(0, base + (long) a * stride, pos, col, uv, mv, texMat, texId);
                    this.corner(1, base + (long) b * stride, pos, col, uv, mv, texMat, texId);
                    this.corner(2, base + (long) c * stride, pos, col, uv, mv, texMat, texId);
                    this.tri(0, 1, 2, tex, rgba, blend, alphaTest);
                }
            }
        }

        private void corner(int k, long at, int pos, int col, int uv, Matrix4f mv, Matrix4f texMat, boolean texId) {
            this.p.set(MemoryUtil.memGetFloat(at + pos), MemoryUtil.memGetFloat(at + pos + 4), MemoryUtil.memGetFloat(at + pos + 8), 1.0F);
            mv.transform(this.p);
            this.cx[k] = this.p.x;
            this.cy[k] = this.p.y;
            this.cz[k] = this.p.z;
            this.cc[k] = col < 0 ? -1 : (MemoryUtil.memGetByte(at + col + 3) & 0xFF) << 24 | (MemoryUtil.memGetByte(at + col) & 0xFF) << 16
                    | (MemoryUtil.memGetByte(at + col + 1) & 0xFF) << 8 | (MemoryUtil.memGetByte(at + col + 2) & 0xFF);
            if (uv >= 0) {
                float u = MemoryUtil.memGetFloat(at + uv), w = MemoryUtil.memGetFloat(at + uv + 4);
                if (!texId) {
                    texMat.transformPosition(this.t.set(u, w, 0.0F));
                    u = this.t.x;
                    w = this.t.y;
                }
                this.cu[k] = u;
                this.cv[k] = w;
            }
        }

        private void tri(int a, int b, int c, int[] tex, float[] rgba, boolean blend, boolean alphaTest) {
            // degenerate (zero area): nothing to see
            float ux = this.cx[b] - this.cx[a], uy = this.cy[b] - this.cy[a], uz = this.cz[b] - this.cz[a];
            float vx = this.cx[c] - this.cx[a], vy = this.cy[c] - this.cy[a], vz = this.cz[c] - this.cz[a];
            float nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
            if (nx * nx + ny * ny + nz * nz < 1.0E-12F) return;
            float r = 0, g = 0, bl = 0, al = 0;
            int samples = 0;
            for (int s = 0; s < 4; ++s) {
                // the three corners pulled a little inwards, and the centre
                float wa = s == 0 ? 0.70F : s == 3 ? 1.0F / 3.0F : 0.15F;
                float wb = s == 1 ? 0.70F : s == 3 ? 1.0F / 3.0F : 0.15F;
                float wc = 1.0F - wa - wb;
                int vc = mix(this.cc[a], this.cc[b], this.cc[c], wa, wb, wc);
                float sr = ((vc >> 16) & 0xFF) / 255.0F, sg = ((vc >> 8) & 0xFF) / 255.0F, sb = (vc & 0xFF) / 255.0F, sa = (vc >>> 24) / 255.0F;
                if (tex != null) {
                    int px = sample(tex, this.cu[a] * wa + this.cu[b] * wb + this.cu[c] * wc, this.cv[a] * wa + this.cv[b] * wb + this.cv[c] * wc);
                    sr *= ((px >> 16) & 0xFF) / 255.0F;
                    sg *= ((px >> 8) & 0xFF) / 255.0F;
                    sb *= (px & 0xFF) / 255.0F;
                    sa *= (px >>> 24) / 255.0F;
                }
                sa *= rgba[3];
                if (alphaTest && !blend && sa <= 0.1F) continue; // cut out here
                r += sr * rgba[0];
                g += sg * rgba[1];
                bl += sb * rgba[2];
                al += sa;
                samples++;
            }
            if (samples < 2) return; // mostly cut out
            r /= samples;
            g /= samples;
            bl /= samples;
            al /= samples;
            if (blend) {
                if (al < 0.08F) return; // (nearly) invisible
                float k = 0.35F + 0.65F * Math.min(1.0F, al); // glass: darker, opaque
                r *= k;
                g *= k;
                bl *= k;
            }
            if (this.n >= MAX_TRIANGLES) return;
            if (this.n == this.rgb.length) {
                this.rgb = java.util.Arrays.copyOf(this.rgb, this.n * 2);
                this.xyz = java.util.Arrays.copyOf(this.xyz, this.n * 18);
            }
            int o = this.n * 9;
            this.xyz[o] = this.cx[a];
            this.xyz[o + 1] = this.cy[a];
            this.xyz[o + 2] = this.cz[a];
            this.xyz[o + 3] = this.cx[b];
            this.xyz[o + 4] = this.cy[b];
            this.xyz[o + 5] = this.cz[b];
            this.xyz[o + 6] = this.cx[c];
            this.xyz[o + 7] = this.cy[c];
            this.xyz[o + 8] = this.cz[c];
            this.rgb[this.n++] = clamp(r) << 16 | clamp(g) << 8 | clamp(bl);
        }
    }

    private static int clamp(float c) {
        return Math.max(0, Math.min(255, Math.round(c * 255.0F)));
    }

    private static int mix(int a, int b, int c, float wa, float wb, float wc) {
        if (a == b && b == c) return a;
        int out = 0;
        for (int sh = 0; sh < 32; sh += 8) {
            float v = ((a >>> sh) & 0xFF) * wa + ((b >>> sh) & 0xFF) * wb + ((c >>> sh) & 0xFF) * wc;
            out |= Math.max(0, Math.min(255, Math.round(v))) << sh;
        }
        return out;
    }

    /** nearest pixel, repeating */
    private static int sample(int[] tex, float u, float v) {
        int w = tex[0], h = tex[1];
        int x = Math.floorMod((int) Math.floor(u * w), w), y = Math.floorMod((int) Math.floor(v * h), h);
        return tex[2 + y * w + x];
    }

    /** the pixels of GL texture {@code id} (level 0, ARGB), {1, 1, white} when it cannot be read */
    private static int[] texture(int id) {
        int[] t = TEXTURES.get(id);
        if (t != null) return t;
        int prev = GlStateManager._getInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            GlStateManager._bindTexture(id);
            int w = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
            int h = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
            if (w <= 0 || h <= 0 || (long) w * h > 4096L * 4096L) {
                t = new int[]{1, 1, -1};
            } else {
                ByteBuffer b = MemoryUtil.memAlloc(w * h * 4);
                try {
                    GlStateManager._pixelStore(GL11.GL_PACK_ALIGNMENT, 1);
                    GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, b);
                    t = new int[2 + w * h];
                    t[0] = w;
                    t[1] = h;
                    for (int i = 0; i < w * h; ++i) {
                        t[2 + i] = (b.get(i * 4 + 3) & 0xFF) << 24 | (b.get(i * 4) & 0xFF) << 16 | (b.get(i * 4 + 1) & 0xFF) << 8 | (b.get(i * 4 + 2) & 0xFF);
                    }
                } finally {
                    MemoryUtil.memFree(b);
                }
            }
        } finally {
            GlStateManager._bindTexture(prev);
        }
        TEXTURES.put(id, t);
        return t;
    }
}
