package tw.com.c_trec.rtmr.compat.dh;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import jp.ngt.ngtlib.renderer.GLHelper;
import jp.ngt.ngtlib.renderer.NGTObjectRenderer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.MinecraftForgeClient;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * The shape of an RTM model as boxes, for the far view: the block entity is drawn as it is drawn in the world, in full
 * light, from above, from the south and from the east (orthographic, colour and depth) over a window around its block.
 * A cell of {@code 1 / R} block is filled where all three pictures show something there and nothing in front of it
 * (a visual hull carved by the depths); its colour is that of the picture that sees it. Cells of about the same colour
 * are merged into boxes. Client, render thread.
 */
@Environment(EnvType.CLIENT)
public final class FarModelCapture {
    /** a box of a model, in blocks relative to its block position; colour ARGB */
    public record Box(float x0, float y0, float z0, float x1, float y1, float z1, int argb) {
    }

    /** the window around the block (blocks): x and z from -SIDE to SIDE + 1, y from BELOW to ABOVE */
    private static final int SIDE = 8, BELOW = 4, ABOVE = 28;
    private static final int MAX_BOXES = 256;
    private static RenderTarget target;
    private static DynamicTexture white;

    private FarModelCapture() {
    }

    /** draws the model in world coordinates, render pass 0 or 1, inside a legacy GL section set up for it */
    public interface Drawer {
        void draw(int pass);
    }

    /** the boxes of {@code te}'s model, empty when it draws nothing in the window; relative to its block */
    public static List<Box> capture(BlockEntity te) {
        BlockPos pos = te.getBlockPos();
        Drawer d = pass -> NGTObjectRenderer.INSTANCE.renderTileEntityByRenderer(te, pos.getX(), pos.getY(), pos.getZ(), 0.0F, pass);
        return capture(d, pos.getX(), pos.getY(), pos.getZ(), SIDE, BELOW, ABOVE, 4);
    }

    /**
     * the boxes of what {@code d} draws in the window of {@code side} blocks around x0, z0 (from x0 - side to x0 + side
     * + 1) and from y0 - below to y0 + above, at {@code r} cells per block (fewer when that gives too many boxes);
     * relative to x0, y0, z0
     */
    public static List<Box> capture(Drawer d, int ox, int oy, int oz, int side, int below, int above, int r) {
        List<Box> boxes = capture(d, ox, oy, oz, side, below, above, r, true);
        while (boxes.size() > MAX_BOXES && r > 1) {
            r /= 2;
            boxes = capture(d, ox, oy, oz, side, below, above, r, true);
        }
        return boxes;
    }

    private static List<Box> capture(Drawer dr, int ox, int oy, int oz, int SIDE, int BELOW, int ABOVE, int r, boolean unused) {
        int w = (2 * SIDE + 1) * r, h = (BELOW + ABOVE) * r; // cells along x / z, along y
        BlockPos p = new BlockPos(ox, oy, oz);
        float x0 = p.getX() - SIDE, x1 = p.getX() + SIDE + 1, y0 = p.getY() - BELOW, y1 = p.getY() + ABOVE, z0 = p.getZ() - SIDE, z1 = p.getZ() + SIDE + 1;
        // top: x right, north up; depth below y1
        View top = draw(dr, new Matrix4f().rotateX((float) (Math.PI / 2.0D)).translate(-x0, -y1, -z0), w, w, new Matrix4f().setOrtho(0, 2 * SIDE + 1, -(2 * SIDE + 1), 0, 0.0F, BELOW + ABOVE));
        // south: x right, up; depth north of z1
        View south = draw(dr, new Matrix4f().translate(-x0, -y0, -z1), w, h, new Matrix4f().setOrtho(0, 2 * SIDE + 1, 0, BELOW + ABOVE, 0.0F, 2 * SIDE + 1));
        // east: south (z1) on the left, up; depth west of x1
        View east = draw(dr, new Matrix4f().rotateY((float) (-Math.PI / 2.0D)).translate(-x1, -y0, -z1), w, h, new Matrix4f().setOrtho(0, 2 * SIDE + 1, 0, BELOW + ABOVE, 0.0F, 2 * SIDE + 1));
        float cell = 1.0F / r;
        int[] colour = new int[w * h * w]; // 0: empty; index (i * h + j) * w + k for x i, y j, z k
        boolean any = false;
        for (int i = 0; i < w; ++i) {
            for (int k = 0; k < w; ++k) {
                int tp = k * w + i; // top picture: column i, row k (north first)
                if (top.colour[tp] == 0) continue;
                float ySurf = y1 - top.depth[tp] * (BELOW + ABOVE);
                for (int j = 0; j < h; ++j) {
                    float y = y0 + (j + 0.5F) * cell;
                    if (y > ySurf + cell) continue;
                    int sp = (h - 1 - j) * w + i; // south picture: column i, row from the top
                    if (south.colour[sp] == 0) continue;
                    float z = z0 + (k + 0.5F) * cell, zSurf = z1 - south.depth[sp] * (2 * SIDE + 1);
                    if (z > zSurf + cell) continue;
                    int ep = (h - 1 - j) * w + (w - 1 - k); // east picture: column from z1, row from the top
                    if (east.colour[ep] == 0) continue;
                    float x = x0 + (i + 0.5F) * cell, xSurf = x1 - east.depth[ep] * (2 * SIDE + 1);
                    if (x > xSurf + cell) continue;
                    // the colour of the picture that sees this cell (top first), else the top's
                    int c = y >= ySurf - cell ? top.colour[tp] : z >= zSurf - cell ? south.colour[sp] : x >= xSurf - cell ? east.colour[ep] : top.colour[tp];
                    colour[(i * h + j) * w + k] = c | 0xFF000000;
                    any = true;
                }
            }
        }
        List<Box> boxes = new ArrayList<>();
        if (!any) return boxes;
        merge(colour, w, h, cell, x0 - p.getX(), y0 - p.getY(), z0 - p.getZ(), boxes);
        return boxes;
    }

    /** greedy merge of cells of about the same colour (top 4 bits of each channel) into boxes */
    private static void merge(int[] c, int w, int h, float cell, float ox, float oy, float oz, List<Box> out) {
        boolean[] used = new boolean[c.length];
        for (int i = 0; i < w; ++i) {
            for (int j = 0; j < h; ++j) {
                for (int k = 0; k < w; ++k) {
                    int idx = (i * h + j) * w + k;
                    if (c[idx] == 0 || used[idx]) continue;
                    int key = c[idx] & 0xF0F0F0;
                    int k1 = k;
                    while (k1 + 1 < w && same(c, used, (i * h + j) * w + k1 + 1, key)) k1++;
                    int j1 = j;
                    grow:
                    while (j1 + 1 < h) {
                        for (int kk = k; kk <= k1; ++kk) if (!same(c, used, (i * h + j1 + 1) * w + kk, key)) break grow;
                        j1++;
                    }
                    int i1 = i;
                    growX:
                    while (i1 + 1 < w) {
                        for (int jj = j; jj <= j1; ++jj) for (int kk = k; kk <= k1; ++kk) if (!same(c, used, ((i1 + 1) * h + jj) * w + kk, key)) break growX;
                        i1++;
                    }
                    long r = 0, g = 0, b = 0, n = 0;
                    for (int ii = i; ii <= i1; ++ii) for (int jj = j; jj <= j1; ++jj) for (int kk = k; kk <= k1; ++kk) {
                        int id = (ii * h + jj) * w + kk;
                        used[id] = true;
                        int v = c[id];
                        r += (v >> 16) & 0xFF;
                        g += (v >> 8) & 0xFF;
                        b += v & 0xFF;
                        n++;
                    }
                    int argb = 0xFF000000 | (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
                    out.add(new Box(ox + i * cell, oy + j * cell, oz + k * cell, ox + (i1 + 1) * cell, oy + (j1 + 1) * cell, oz + (k1 + 1) * cell, argb));
                }
            }
        }
    }

    private static boolean same(int[] c, boolean[] used, int idx, int key) {
        return c[idx] != 0 && !used[idx] && (c[idx] & 0xF0F0F0) == key;
    }

    /** a picture: colour (ARGB, 0 where nothing was drawn) and depth (0..1 of the projection's depth range), row 0 = top */
    private record View(int[] colour, float[] depth) {
    }

    private static View draw(Drawer dr, Matrix4f view, int pw, int ph, Matrix4f proj) {
        Minecraft mc = Minecraft.getInstance();
        if (target == null) {
            target = new TextureTarget(pw, ph, true, Minecraft.ON_OSX);
        } else if (target.width != pw || target.height != ph) {
            target.resize(pw, ph, Minecraft.ON_OSX);
        }
        if (white == null) {
            NativeImage im = new NativeImage(16, 16, false);
            im.fillRect(0, 0, 16, 16, 0xFFFFFFFF);
            white = new DynamicTexture(im);
        }
        target.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
        target.clear(Minecraft.ON_OSX);
        target.bindWrite(true);
        Matrix4f oldProj = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting oldSort = RenderSystem.getVertexSorting();
        float fogStart = RenderSystem.getShaderFogStart(), fogEnd = RenderSystem.getShaderFogEnd();
        RenderSystem.setProjectionMatrix(proj, VertexSorting.ORTHOGRAPHIC_Z);
        RenderSystem.setShaderFogStart(Float.MAX_VALUE);
        RenderSystem.setShaderFogEnd(Float.MAX_VALUE);
        LegacyGL.setLightmapOverride(white.getId());
        try {
            for (int pass = 0; pass < 2; ++pass) {
                LegacyGL.begin(view, false);
                try {
                    MinecraftForgeClient.setRenderPass(pass);
                    GL11.glEnable(GL11.GL_TEXTURE_2D);
                    GL11.glEnable(GL11.GL_DEPTH_TEST);
                    GL11.glEnable(GL11.GL_ALPHA_TEST);
                    GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
                    GL11.glDisable(GL11.GL_BLEND);
                    GL11.glDepthMask(true);
                    GLHelper.disableLighting();
                    LegacyGL.setLightmapEnabled(true);
                    GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                    dr.draw(pass);
                } finally {
                    MinecraftForgeClient.setRenderPass(-1);
                    LegacyGL.end();
                    LegacyGL.restoreVanillaState();
                }
            }
        } finally {
            LegacyGL.setLightmapOverride(-1);
            RenderSystem.setProjectionMatrix(oldProj, oldSort);
            RenderSystem.setShaderFogStart(fogStart);
            RenderSystem.setShaderFogEnd(fogEnd);
        }
        target.bindWrite(false);
        ByteBuffer rgba = BufferUtils.createByteBuffer(pw * ph * 4);
        FloatBuffer depth = BufferUtils.createFloatBuffer(pw * ph);
        GlStateManager._pixelStore(org.lwjgl.opengl.GL11.GL_PACK_ALIGNMENT, 1);
        org.lwjgl.opengl.GL11.glReadPixels(0, 0, pw, ph, org.lwjgl.opengl.GL11.GL_RGBA, org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE, rgba);
        org.lwjgl.opengl.GL11.glReadPixels(0, 0, pw, ph, org.lwjgl.opengl.GL11.GL_DEPTH_COMPONENT, org.lwjgl.opengl.GL11.GL_FLOAT, depth);
        mc.getMainRenderTarget().bindWrite(true);
        int[] colour = new int[pw * ph];
        float[] d = new float[pw * ph];
        for (int y = 0; y < ph; ++y) {
            int row = ph - 1 - y; // GL rows start at the bottom
            for (int x = 0; x < pw; ++x) {
                int s = (y * pw + x);
                int a = rgba.get(s * 4 + 3) & 0xFF;
                if (a < 128) continue;
                colour[row * pw + x] = (rgba.get(s * 4) & 0xFF) << 16 | (rgba.get(s * 4 + 1) & 0xFF) << 8 | (rgba.get(s * 4 + 2) & 0xFF) | 0xFF000000;
                d[row * pw + x] = depth.get(s);
            }
        }
        return new View(colour, d);
    }
}
