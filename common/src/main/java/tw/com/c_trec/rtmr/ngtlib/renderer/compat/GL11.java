package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.nio.ByteBuffer;
import java.nio.DoubleBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;

/**
 * Stand-in for LWJGL2's {@code org.lwjgl.opengl.GL11} as used by 1.7.10 / 1.12.2 code and add-on pack scripts.
 * Extends the real LWJGL3 class so every constant and every call this layer does not emulate still resolves;
 * fixed-function calls (matrices, current colour, enable bits, immediate mode, display lists) go to {@link LegacyGL}.
 * Method names/signatures follow LWJGL2 (e.g. {@code glGetFloat(int, FloatBuffer)}, {@code glMultMatrix}).
 * Scripts reach this class through the class alias {@code org.lwjgl.opengl.GL11}.
 */
@Environment(EnvType.CLIENT)
public class GL11 extends org.lwjgl.opengl.GL11 {
    protected GL11() {
    }

    // ---- matrices
    public static void glMatrixMode(int mode) { LegacyGL.matrixMode(mode); }
    public static void glPushMatrix() { LegacyGL.pushMatrix(); }
    public static void glPopMatrix() { LegacyGL.popMatrix(); }
    public static void glLoadIdentity() { LegacyGL.loadIdentity(); }
    public static void glTranslatef(float x, float y, float z) { LegacyGL.translate(x, y, z); }
    public static void glTranslated(double x, double y, double z) { LegacyGL.translate((float) x, (float) y, (float) z); }
    public static void glRotatef(float a, float x, float y, float z) { LegacyGL.rotate(a, x, y, z); }
    public static void glRotated(double a, double x, double y, double z) { LegacyGL.rotate((float) a, (float) x, (float) y, (float) z); }
    public static void glScalef(float x, float y, float z) { LegacyGL.scale(x, y, z); }
    public static void glScaled(double x, double y, double z) { LegacyGL.scale((float) x, (float) y, (float) z); }
    public static void glMultMatrix(FloatBuffer m) { LegacyGL.multMatrix(m); }
    public static void glMultMatrixf(FloatBuffer m) { LegacyGL.multMatrix(m); }
    public static void glLoadMatrix(FloatBuffer m) { LegacyGL.loadMatrix(m); }
    public static void glLoadMatrixf(FloatBuffer m) { LegacyGL.loadMatrix(m); }
    public static void glOrtho(double l, double r, double b, double t, double n, double f) { LegacyGL.ortho(l, r, b, t, n, f); }

    // ---- current colour
    public static void glColor3f(float r, float g, float b) { color(r, g, b, 1.0F); }
    public static void glColor4f(float r, float g, float b, float a) { color(r, g, b, a); }
    public static void glColor3d(double r, double g, double b) { color((float) r, (float) g, (float) b, 1.0F); }
    public static void glColor4d(double r, double g, double b, double a) { color((float) r, (float) g, (float) b, (float) a); }
    public static void glColor3ub(byte r, byte g, byte b) { color((r & 255) / 255.0F, (g & 255) / 255.0F, (b & 255) / 255.0F, 1.0F); }
    public static void glColor4ub(byte r, byte g, byte b, byte a) { color((r & 255) / 255.0F, (g & 255) / 255.0F, (b & 255) / 255.0F, (a & 255) / 255.0F); }

    // signed byte components: (2c + 1) / 255, as the GL 1.x spec maps GL_BYTE colours
    public static void glColor3b(byte r, byte g, byte b) { color(sb(r), sb(g), sb(b), 1.0F); }
    public static void glColor4b(byte r, byte g, byte b, byte a) { color(sb(r), sb(g), sb(b), sb(a)); }

    private static float sb(byte c) {
        return (2 * c + 1) / 255.0F;
    }

    private static void color(float r, float g, float b, float a) {
        if (mesh != null) {
            mesh.color((int) (r * 255), (int) (g * 255), (int) (b * 255), (int) (a * 255));
        } else {
            LegacyGL.color(r, g, b, a);
        }
    }

    // ---- capabilities / state
    // capabilities the layer does not draw: core-profile ones go to GL, fixed-function-only ones are only remembered
    // (GL would answer GL_INVALID_ENUM and change nothing), see LegacyGL#setOtherCapability
    public static void glEnable(int cap) {
        if (!LegacyGL.setCapability(cap, true)) LegacyGL.setOtherCapability(cap, true);
    }

    public static void glDisable(int cap) {
        if (!LegacyGL.setCapability(cap, false)) LegacyGL.setOtherCapability(cap, false);
    }

    public static boolean glIsEnabled(int cap) {
        return LegacyClientArrays.isClientArrayCap(cap) ? LegacyClientArrays.isClientState(cap) : LegacyGL.isEnabled(cap);
    }
    public static void glBlendFunc(int src, int dst) { LegacyGL.blendFunc(src, dst); }
    public static void glAlphaFunc(int func, float ref) { LegacyGL.alphaFunc(func, ref); }
    public static void glDepthMask(boolean flag) { LegacyGL.depthMask(flag); }
    public static void glDepthFunc(int func) { LegacyGL.depthFunc(func); }
    public static void glColorMask(boolean r, boolean g, boolean b, boolean a) { LegacyGL.colorMask(r, g, b, a); }
    public static void glPolygonOffset(float factor, float units) { LegacyGL.polygonOffset(factor, units); }

    /**
     * The face culling mode is part of the emulated state (port, perf): applied with each draw and part of the batch key
     * and of records, so the draws made with GL_FRONT (the outline of the aimed ActionParts) keep it when batched /
     * replayed and the GL_BACK draws that follow keep theirs.
     */
    public static void glCullFace(int mode) {
        LegacyGL.setCullFace(mode);
    }
    // smooth shading is always on in the shader; the mode is only kept for glGetInteger(GL_SHADE_MODEL)
    static int shadeModel = org.lwjgl.opengl.GL11.GL_SMOOTH; // port (perf): also read / put back by LegacyDrawRecorder
    public static void glShadeModel(int mode) { shadeModel = mode; }
    // GL_MODULATE is the only mode reproduced; the mode is only kept for glGetTexEnvi(GL_TEXTURE_ENV_MODE)
    static int texEnvMode = org.lwjgl.opengl.GL11.GL_MODULATE;
    public static void glTexEnvi(int target, int pname, int param) { if (pname == GL_TEXTURE_ENV_MODE) texEnvMode = param; }
    public static int glGetTexEnvi(int target, int pname) { return pname == GL_TEXTURE_ENV_MODE ? texEnvMode : 0; }
    public static void glTexParameteri(int target, int pname, int param) { LegacyGL.texParameter(target, pname, param); }
    public static void glTexEnvf(int target, int pname, float param) { }
    public static void glLineWidth(float width) { LegacyGL.setLineWidth(width); }
    public static void glPushAttrib(int mask) { LegacyGL.pushAttrib(); }
    public static void glPopAttrib() { LegacyGL.popAttrib(); }
    public static void glBindTexture(int target, int texture) { LegacyGL.bindTexture(texture); }

    // ---- texture names and pixel uploads (a screen a script draws itself into a texture of its own: SHM 05C02 cab CCTV,
    // passenger TV, LCD). Scripts see only the static methods declared here (Nashorn links no inherited static), so the
    // LWJGL3 ones are not reachable from them. The pixels go to the texture glBindTexture bound for the legacy draws
    // (LegacyGL keeps it, GL is not told). A call being recorded is marked to run every frame (LegacyDrawRecorder#pixelsWritten)
    public static int glGenTextures() {
        RenderSystem.assertOnRenderThreadOrInit();
        int id = com.mojang.blaze3d.platform.TextureUtil.generateTextureId();
        // a name becomes a texture object when it is first bound: until then GL refuses to set its parameters without
        // binding it (TexParams, direct state access) and the script's glTexParameteri before its first upload were
        // lost (minification filter left at its mipmap default: no mipmaps, the screen sampled black). Bound once on
        // unit 0 as a 2D texture, as 1.12 code binds it next (0 first: Mojang's cache may hold this name from a
        // texture deleted without telling it)
        int active = tw.com.c_trec.rtmr.render.gpu.GpuTextures.activeUnit();
        tw.com.c_trec.rtmr.render.gpu.GpuTextures.activeUnit(tw.com.c_trec.rtmr.render.gpu.GpuTextures.UNIT0);
        tw.com.c_trec.rtmr.render.gpu.GpuTextures.bind(0);
        tw.com.c_trec.rtmr.render.gpu.GpuTextures.bind(id);
        tw.com.c_trec.rtmr.render.gpu.GpuTextures.activeUnit(active);
        // a name GL gives again after a raw delete may still have parameters known for the old texture
        TexParams.forget();
        return id;
    }

    public static void glGenTextures(IntBuffer textures) {
        for (int i = textures.position(); i < textures.limit(); ++i) textures.put(i, glGenTextures());
    }

    public static void glDeleteTextures(int texture) {
        RenderSystem.assertOnRenderThreadOrInit();
        com.mojang.blaze3d.platform.TextureUtil.releaseTextureId(texture);
    }

    public static void glDeleteTextures(IntBuffer textures) {
        for (int i = textures.position(); i < textures.limit(); ++i) glDeleteTextures(textures.get(i));
    }

    public static boolean glIsTexture(int texture) { return org.lwjgl.opengl.GL11C.glIsTexture(texture); }

    // the unpack settings of the scripts' uploads, as 1.12 GL held them (GL defaults until a script sets one). GL itself
    // is not left there: 1.20 NativeImage#upload sets its own row length / skips (font glyphs: their place in the
    // sheet) and leaves them, so they are put to these right before each upload of a script
    private static int unpackRowLength, unpackSkipRows, unpackSkipPixels, unpackAlignment = 4;

    public static void glPixelStorei(int pname, int param) {
        RenderSystem.assertOnRenderThreadOrInit();
        switch (pname) {
            case GL_UNPACK_ROW_LENGTH -> unpackRowLength = param;
            case GL_UNPACK_SKIP_ROWS -> unpackSkipRows = param;
            case GL_UNPACK_SKIP_PIXELS -> unpackSkipPixels = param;
            case GL_UNPACK_ALIGNMENT -> unpackAlignment = param;
            default -> tw.com.c_trec.rtmr.render.gpu.GpuTextures.pixelStore(pname, param);
        }
    }

    public static void glTexImage2D(int target, int level, int internalFormat, int width, int height, int border, int format, int type, ByteBuffer pixels) {
        upload(width, height, format, type, pixels, 1, () -> org.lwjgl.opengl.GL11C.glTexImage2D(target, level, internalFormat, width, height, border, format, type, pixels));
    }

    public static void glTexImage2D(int target, int level, int internalFormat, int width, int height, int border, int format, int type, ShortBuffer pixels) {
        upload(width, height, format, type, pixels, 2, () -> org.lwjgl.opengl.GL11C.glTexImage2D(target, level, internalFormat, width, height, border, format, type, pixels));
    }

    public static void glTexImage2D(int target, int level, int internalFormat, int width, int height, int border, int format, int type, IntBuffer pixels) {
        upload(width, height, format, type, pixels, 4, () -> org.lwjgl.opengl.GL11C.glTexImage2D(target, level, internalFormat, width, height, border, format, type, pixels));
    }

    public static void glTexImage2D(int target, int level, int internalFormat, int width, int height, int border, int format, int type, FloatBuffer pixels) {
        upload(width, height, format, type, pixels, 4, () -> org.lwjgl.opengl.GL11C.glTexImage2D(target, level, internalFormat, width, height, border, format, type, pixels));
    }

    public static void glTexImage2D(int target, int level, int internalFormat, int width, int height, int border, int format, int type, DoubleBuffer pixels) {
        upload(width, height, format, type, pixels, 8, () -> org.lwjgl.opengl.GL11C.glTexImage2D(target, level, internalFormat, width, height, border, format, type, pixels));
    }

    /** LWJGL2: an offset into the bound pixel unpack buffer */
    public static void glTexImage2D(int target, int level, int internalFormat, int width, int height, int border, int format, int type, long pixels) {
        onBoundTexture(() -> org.lwjgl.opengl.GL11C.glTexImage2D(target, level, internalFormat, width, height, border, format, type, pixels));
    }

    public static void glTexSubImage2D(int target, int level, int x, int y, int width, int height, int format, int type, ByteBuffer pixels) {
        upload(width, height, format, type, pixels, 1, () -> org.lwjgl.opengl.GL11C.glTexSubImage2D(target, level, x, y, width, height, format, type, pixels));
    }

    public static void glTexSubImage2D(int target, int level, int x, int y, int width, int height, int format, int type, ShortBuffer pixels) {
        upload(width, height, format, type, pixels, 2, () -> org.lwjgl.opengl.GL11C.glTexSubImage2D(target, level, x, y, width, height, format, type, pixels));
    }

    public static void glTexSubImage2D(int target, int level, int x, int y, int width, int height, int format, int type, IntBuffer pixels) {
        upload(width, height, format, type, pixels, 4, () -> org.lwjgl.opengl.GL11C.glTexSubImage2D(target, level, x, y, width, height, format, type, pixels));
    }

    public static void glTexSubImage2D(int target, int level, int x, int y, int width, int height, int format, int type, FloatBuffer pixels) {
        upload(width, height, format, type, pixels, 4, () -> org.lwjgl.opengl.GL11C.glTexSubImage2D(target, level, x, y, width, height, format, type, pixels));
    }

    public static void glTexSubImage2D(int target, int level, int x, int y, int width, int height, int format, int type, DoubleBuffer pixels) {
        upload(width, height, format, type, pixels, 8, () -> org.lwjgl.opengl.GL11C.glTexSubImage2D(target, level, x, y, width, height, format, type, pixels));
    }

    /** LWJGL2: an offset into the bound pixel unpack buffer */
    public static void glTexSubImage2D(int target, int level, int x, int y, int width, int height, int format, int type, long pixels) {
        onBoundTexture(() -> org.lwjgl.opengl.GL11C.glTexSubImage2D(target, level, x, y, width, height, format, type, pixels));
    }

    /**
     * an upload from client memory (null: glTexImage2D allocating only). As LWJGL2 did, a buffer with fewer bytes left
     * than GL will read is refused with an IllegalArgumentException (the script sees it) instead of letting the driver
     * read past its end; any pixel unpack buffer bound (by a mod) is unbound around it, else GL takes the address
     * for an offset into that buffer
     */
    private static void upload(int width, int height, int format, int type, java.nio.Buffer pixels, int elementBytes, Runnable upload) {
        if (pixels != null) {
            long need = unpackBytes(width, height, format, type);
            long have = (long) pixels.remaining() * elementBytes;
            if (need > have) {
                throw new IllegalArgumentException("pixel buffer has " + have + " byte(s) left, the upload of " + width + " x " + height
                        + " reads " + need + " (format 0x" + Integer.toHexString(format) + ", type 0x" + Integer.toHexString(type)
                        + ", unpack row length " + unpackRowLength + ", skip rows " + unpackSkipRows + ", skip pixels " + unpackSkipPixels
                        + ", alignment " + unpackAlignment + ")");
            }
        }
        onBoundTexture(() -> {
            int pbo = pixels != null ? org.lwjgl.opengl.GL11C.glGetInteger(org.lwjgl.opengl.GL21C.GL_PIXEL_UNPACK_BUFFER_BINDING) : 0;
            if (pbo != 0) org.lwjgl.opengl.GL15C.glBindBuffer(org.lwjgl.opengl.GL21C.GL_PIXEL_UNPACK_BUFFER, 0);
            try {
                upload.run();
            } finally {
                if (pbo != 0) org.lwjgl.opengl.GL15C.glBindBuffer(org.lwjgl.opengl.GL21C.GL_PIXEL_UNPACK_BUFFER, pbo);
            }
        });
    }

    /** bytes GL reads for a width x height upload with the scripts' unpack settings; -1 = format / type not known here */
    private static long unpackBytes(int width, int height, int format, int type) {
        if (width <= 0 || height <= 0) return 0;
        int packed = switch (type) {
            case 0x8032, 0x8362 -> 1; // UNSIGNED_BYTE_3_3_2 (_REV)
            case 0x8363, 0x8364, 0x8033, 0x8365, 0x8034, 0x8366 -> 2; // 5_6_5, 4_4_4_4, 5_5_5_1 (_REV)
            case 0x8035, 0x8367, 0x8036, 0x8368 -> 4; // 8_8_8_8, 10_10_10_2 (_REV)
            default -> 0;
        };
        int size = packed > 0 ? packed : switch (type) {
            case GL_BYTE, GL_UNSIGNED_BYTE -> 1;
            case GL_SHORT, GL_UNSIGNED_SHORT, 0x140B -> 2; // HALF_FLOAT
            case GL_INT, GL_UNSIGNED_INT, GL_FLOAT -> 4;
            default -> 0;
        };
        int components = switch (format) {
            case 0x1900, 0x1901, 0x1902, 0x1903, 0x1904, 0x1905, 0x1906, 0x1909, 0x8D94 -> 1; // index, stencil, depth, R, G, B, A, luminance, red integer
            case 0x190A, 0x8227, 0x8228 -> 2; // luminance alpha, RG (integer)
            case 0x1907, 0x80E0 -> 3; // RGB, BGR
            case 0x1908, 0x80E1 -> 4; // RGBA, BGRA
            default -> 0;
        };
        if (size == 0 || components == 0) return -1;
        long pixelBytes = packed > 0 ? packed : (long) components * size;
        long row = (long) (unpackRowLength > 0 ? unpackRowLength : width) * pixelBytes;
        int align = unpackAlignment;
        if (size < align) row = (row + align - 1) / align * align;
        return (long) (unpackSkipRows + height - 1) * row + (long) (unpackSkipPixels + width) * pixelBytes;
    }

    /**
     * runs {@code upload} with the texture glBindTexture bound (else the shader texture, as LegacyGL#texParameter) bound in
     * GL on unit 0, the active unit put back, and the scripts' unpack settings in GL. Draws batched before it are drawn
     * first (they may sample the old pixels). Not into the placeholder of a pack texture still loading (shared by all of them).
     */
    private static void onBoundTexture(Runnable upload) {
        RenderSystem.assertOnRenderThreadOrInit();
        LegacyDrawRecorder.pixelsWritten();
        int tex = LegacyGL.boundTexture();
        if (tex < 0) tex = RenderSystem.getShaderTexture(0);
        if (tex <= 0 || tex == LegacyGL.placeholderTexture) return;
        LegacyGL.flushBatch();
        int active = tw.com.c_trec.rtmr.render.gpu.GpuTextures.activeUnit();
        tw.com.c_trec.rtmr.render.gpu.GpuTextures.activeUnit(tw.com.c_trec.rtmr.render.gpu.GpuTextures.UNIT0);
        tw.com.c_trec.rtmr.render.gpu.GpuTextures.bind(tex);
        tw.com.c_trec.rtmr.render.gpu.GpuTextures.pixelStore(GL_UNPACK_ROW_LENGTH, unpackRowLength);
        tw.com.c_trec.rtmr.render.gpu.GpuTextures.pixelStore(GL_UNPACK_SKIP_ROWS, unpackSkipRows);
        tw.com.c_trec.rtmr.render.gpu.GpuTextures.pixelStore(GL_UNPACK_SKIP_PIXELS, unpackSkipPixels);
        tw.com.c_trec.rtmr.render.gpu.GpuTextures.pixelStore(GL_UNPACK_ALIGNMENT, unpackAlignment);
        upload.run();
        tw.com.c_trec.rtmr.render.gpu.GpuTextures.activeUnit(active);
    }
    // GL_SELECT name stack: not in the core profile; picking is not emulated (GLHelper.finishMousePicking reports 0 hits)
    public static void glLoadName(int name) { LegacyGL.loadName(name); }
    public static void glPushName(int name) { LegacyGL.pushName(name); }
    public static void glPopName() { LegacyGL.popName(); }
    public static void glInitNames() { LegacyGL.initNames(); }
    public static int glGetError() { return GL_NO_ERROR; }

    public static int glGetInteger(int pname) {
        return switch (pname) {
            case GL_MATRIX_MODE -> LegacyGL.getMatrixMode();
            case GL_TEXTURE_BINDING_2D -> LegacyGL.boundTexture();
            // GL13.GL_ACTIVE_TEXTURE: the unit of GL13#glActiveTexture / OpenGlHelper#setActiveTexture (not switched in GL)
            case 0x84E0 -> GlStateManager.getActiveTexture();
            // fixed-function state (GL_INVALID_ENUM in the core profile): from the legacy state
            case GL_ALPHA_TEST_FUNC -> LegacyGL.alphaFuncGL();
            case GL_MODELVIEW_STACK_DEPTH -> LegacyGL.stackDepth(GL_MODELVIEW);
            case GL_PROJECTION_STACK_DEPTH -> LegacyGL.stackDepth(GL_PROJECTION);
            case GL_TEXTURE_STACK_DEPTH -> LegacyGL.stackDepth(GL_TEXTURE);
            case GL_ATTRIB_STACK_DEPTH -> LegacyGL.attribStackDepth();
            case GL_SHADE_MODEL -> shadeModel;
            case GL_CULL_FACE_MODE -> LegacyGL.cullFaceGL();
            // client arrays / buffer objects (LegacyClientArrays): emulated, not GL's
            case 0x8894, 0x8895 -> LegacyClientArrays.binding(pname == 0x8894 ? 0x8892 : 0x8893); // GL15 GL_(ELEMENT_)ARRAY_BUFFER_BINDING
            case 0x84E1 -> LegacyClientArrays.clientActiveTexture(); // GL13.GL_CLIENT_ACTIVE_TEXTURE
            case GL_CLIENT_ATTRIB_STACK_DEPTH -> LegacyClientArrays.clientAttribStackDepth();
            default -> tw.com.c_trec.rtmr.render.gpu.GpuState.getInteger(pname);
        };
    }

    /** LWJGL2 / LWJGL3 single-value form (scripts: glGetFloat(GL_ALPHA_TEST_REF)) */
    public static float glGetFloat(int pname) {
        if (pname == GL_ALPHA_TEST_REF) return LegacyGL.alphaRefGL();
        if (pname == GL_LINE_WIDTH) return LegacyGL.lineWidthGL();
        FloatBuffer out = org.lwjgl.BufferUtils.createFloatBuffer(16);
        glGetFloat(pname, out);
        return out.get(0);
    }

    public static void glGetInteger(int pname, IntBuffer out) {
        out.put(out.position(), glGetInteger(pname));
    }

    public static void glGetFloat(int pname, FloatBuffer out) {
        if (pname == GL_CURRENT_COLOR) {
            float[] c = LegacyGL.getColor();
            for (int i = 0; i < 4; i++) out.put(out.position() + i, c[i]);
        } else if (pname == GL_ALPHA_TEST_REF) {
            out.put(out.position(), LegacyGL.alphaRefGL());
        } else if (pname == GL_LINE_WIDTH) {
            out.put(out.position(), LegacyGL.lineWidthGL());
        } else if (pname == GL_CURRENT_TEXTURE_COORDS) {
            // fixed-function state (GL_INVALID_ENUM in the core profile, the buffer kept whatever it had): of the active
            // unit (GL13#glActiveTexture): the lightmap unit = the lightmap coordinates (1.12 OpenGlHelper#
            // setLightmapTextureCoords set them there), unit 0 = GL's initial (0, 0, 0, 1) outside glBegin
            boolean lightmap = GlStateManager.getActiveTexture() == OpenGlHelper.lightmapTexUnit;
            int p = out.position();
            out.put(p, lightmap ? OpenGlHelper.lastBrightnessX : 0.0F).put(p + 1, lightmap ? OpenGlHelper.lastBrightnessY : 0.0F)
                    .put(p + 2, 0.0F).put(p + 3, 1.0F);
        } else if (pname == GL_CURRENT_NORMAL) {
            // fixed-function state (GL_INVALID_ENUM in the core profile): the legacy layer's current normal
            float[] n = LegacyGL.getNormal();
            out.put(out.position(), n[0]).put(out.position() + 1, n[1]).put(out.position() + 2, n[2]);
        } else if (!LegacyGL.getMatrix(pname, out)) {
            tw.com.c_trec.rtmr.render.gpu.GpuState.getFloats(pname, out);
        }
    }

    /**
     * the write masks and the capabilities the layer keeps itself come from the legacy state (the GL state is only set
     * when the layer draws, so GL would answer what the last draw used, not what the script set); others from GL
     */
    public static boolean glGetBoolean(int pname) {
        return switch (pname) {
            case GL_DEPTH_WRITEMASK -> LegacyGL.depthMaskGL();
            case GL_COLOR_WRITEMASK -> LegacyGL.colorMaskGL(0); // the first value, as glGetBooleanv into one byte
            case GL_TEXTURE_2D, GL_LIGHTING, GL_BLEND, GL_CULL_FACE, GL_ALPHA_TEST, GL_DEPTH_TEST, GL_POLYGON_OFFSET_FILL,
                 GL_LIGHT0, GL_LIGHT1, GL_LIGHT4, GL_LIGHT5, GL_LIGHT6, GL_LIGHT7 -> LegacyGL.isEnabled(pname);
            default -> tw.com.c_trec.rtmr.render.gpu.GpuState.getBoolean(pname);
        };
    }

    /**
     * LWJGL2 {@code glGetBoolean(int, ByteBuffer)} (glGetBooleanv; SuperRailBuilderX's tool GUI reads
     * GL_COLOR_WRITEMASK with it every frame): the buffer needs at least 16 bytes remaining (LWJGL2 BufferChecks, else
     * IllegalArgumentException); the values (GL_TRUE 1 / GL_FALSE 0) are written from its position, which stays.
     * Same sources as {@link #glGetBoolean(int)}.
     */
    public static void glGetBoolean(int pname, java.nio.ByteBuffer params) {
        if (params.remaining() < 16) {
            throw new IllegalArgumentException("Number of remaining buffer elements is " + params.remaining() + ", must be at least 16");
        }
        int p = params.position();
        switch (pname) {
            case GL_COLOR_WRITEMASK -> {
                for (int i = 0; i < 4; i++) params.put(p + i, (byte) (LegacyGL.colorMaskGL(i) ? 1 : 0));
            }
            case GL_DEPTH_WRITEMASK, GL_TEXTURE_2D, GL_LIGHTING, GL_BLEND, GL_CULL_FACE, GL_ALPHA_TEST, GL_DEPTH_TEST,
                 GL_POLYGON_OFFSET_FILL, GL_LIGHT0, GL_LIGHT1, GL_LIGHT4, GL_LIGHT5, GL_LIGHT6, GL_LIGHT7 ->
                    params.put(p, (byte) (glGetBoolean(pname) ? 1 : 0));
            default -> tw.com.c_trec.rtmr.render.gpu.GpuState.getBooleans(pname, params);
        }
    }

    // ---- immediate mode
    private static LegacyGL.Mesh mesh;

    public static void glBegin(int mode) {
        mesh = LegacyGL.beginImmediate(mode); // ended by glEnd: drawn now
        // current lightmap coordinates for vertices before a lightmap change inside this glBegin (only used if one
        // happens, see immediateLightmap)
        mesh.currentLight(((int) OpenGlHelper.lastBrightnessY << 16) | ((int) OpenGlHelper.lastBrightnessX & 0xFFFF));
    }

    /**
     * glMultiTexCoord2f(lightmapTexUnit, ...) between glBegin and glEnd: in GL the lightmap coordinate is a per-vertex
     * attribute (the current value when glVertex is called). 1.12 / KaizPatchX rails set one brightness per rail
     * segment inside a single glBegin(GL_TRIANGLES) (RailPartsRenderer#tessellateParts); as a uniform only the last
     * segment's light was used for the whole rail.
     */
    static void immediateLightmap(int packed) {
        if (mesh != null) mesh.brightness(packed);
    }

    public static void glEnd() {
        if (mesh != null) {
            LegacyGL.Mesh m = mesh;
            mesh = null;
            m.end();
        }
    }

    public static void glVertex2f(float x, float y) { if (mesh != null) mesh.vertex(x, y, 0.0); }
    public static void glVertex3f(float x, float y, float z) { if (mesh != null) mesh.vertex(x, y, z); }
    public static void glVertex3d(double x, double y, double z) { if (mesh != null) mesh.vertex(x, y, z); }
    public static void glTexCoord2f(float u, float v) { if (mesh != null) mesh.tex(u, v); }
    public static void glTexCoord2d(double u, double v) { if (mesh != null) mesh.tex((float) u, (float) v); }
    public static void glTexCoord4f(float s, float t, float r, float q) { if (mesh != null) mesh.tex(s / q, t / q); }
    public static void glNormal3f(float x, float y, float z) {
        // inside glBegin a per-vertex value (the mesh makes its last one current at glEnd), outside the current normal
        if (mesh != null) mesh.normal(x, y, z);
        else LegacyGL.normal(x, y, z);
    }

    // ---- display lists
    public static int glGenLists(int range) { return LegacyGL.genLists(range); }
    public static boolean glIsList(int list) { return LegacyGL.isList(list); }
    public static void glNewList(int list, int mode) { LegacyGL.newList(list, mode); }
    public static void glEndList() { LegacyGL.endList(); }
    public static void glCallList(int list) { LegacyGL.callList(list); }
    public static void glDeleteLists(int list, int range) { LegacyGL.deleteLists(list, range); }

    // ---- client vertex arrays (LegacyClientArrays): LWJGL2 forms (size, stride, typed buffer), LWJGL3 forms
    // (size, type, stride, buffer) and the buffer-object offset forms; every overload of the real class is declared
    // here (the compatibility-profile functions behind them would abort the JVM in the core profile)
    public static void glEnableClientState(int cap) { LegacyClientArrays.clientState(cap, true); }
    public static void glDisableClientState(int cap) { LegacyClientArrays.clientState(cap, false); }
    public static void glPushClientAttrib(int mask) { LegacyClientArrays.pushClientAttrib(mask); }
    public static void glPopClientAttrib() { LegacyClientArrays.popClientAttrib(); }

    public static void glVertexPointer(int size, int stride, FloatBuffer p) { vp(size, GL_FLOAT, stride, p); }
    public static void glVertexPointer(int size, int stride, DoubleBuffer p) { vp(size, GL_DOUBLE, stride, p); }
    public static void glVertexPointer(int size, int stride, IntBuffer p) { vp(size, GL_INT, stride, p); }
    public static void glVertexPointer(int size, int stride, ShortBuffer p) { vp(size, GL_SHORT, stride, p); }
    public static void glVertexPointer(int size, int type, int stride, ByteBuffer p) { vp(size, type, stride, p); }
    public static void glVertexPointer(int size, int type, int stride, ShortBuffer p) { vp(size, type, stride, p); }
    public static void glVertexPointer(int size, int type, int stride, IntBuffer p) { vp(size, type, stride, p); }
    public static void glVertexPointer(int size, int type, int stride, FloatBuffer p) { vp(size, type, stride, p); }
    public static void glVertexPointer(int size, int type, int stride, long offset) {
        LegacyClientArrays.pointer(LegacyClientArrays.VERTEX, size, type, stride, offset);
    }

    private static void vp(int size, int type, int stride, java.nio.Buffer p) {
        LegacyClientArrays.pointer(LegacyClientArrays.VERTEX, size, type, stride, p);
    }

    public static void glNormalPointer(int stride, FloatBuffer p) { np(GL_FLOAT, stride, p); }
    public static void glNormalPointer(int stride, DoubleBuffer p) { np(GL_DOUBLE, stride, p); }
    public static void glNormalPointer(int stride, IntBuffer p) { np(GL_INT, stride, p); }
    public static void glNormalPointer(int stride, ByteBuffer p) { np(GL_BYTE, stride, p); }
    public static void glNormalPointer(int type, int stride, ByteBuffer p) { np(type, stride, p); }
    public static void glNormalPointer(int type, int stride, ShortBuffer p) { np(type, stride, p); }
    public static void glNormalPointer(int type, int stride, IntBuffer p) { np(type, stride, p); }
    public static void glNormalPointer(int type, int stride, FloatBuffer p) { np(type, stride, p); }
    public static void glNormalPointer(int type, int stride, long offset) {
        LegacyClientArrays.pointer(LegacyClientArrays.NORMAL, 3, type, stride, offset);
    }

    private static void np(int type, int stride, java.nio.Buffer p) {
        LegacyClientArrays.pointer(LegacyClientArrays.NORMAL, 3, type, stride, p);
    }

    public static void glTexCoordPointer(int size, int stride, FloatBuffer p) { tp(size, GL_FLOAT, stride, p); }
    public static void glTexCoordPointer(int size, int stride, DoubleBuffer p) { tp(size, GL_DOUBLE, stride, p); }
    public static void glTexCoordPointer(int size, int stride, IntBuffer p) { tp(size, GL_INT, stride, p); }
    public static void glTexCoordPointer(int size, int stride, ShortBuffer p) { tp(size, GL_SHORT, stride, p); }
    public static void glTexCoordPointer(int size, int type, int stride, ByteBuffer p) { tp(size, type, stride, p); }
    public static void glTexCoordPointer(int size, int type, int stride, ShortBuffer p) { tp(size, type, stride, p); }
    public static void glTexCoordPointer(int size, int type, int stride, IntBuffer p) { tp(size, type, stride, p); }
    public static void glTexCoordPointer(int size, int type, int stride, FloatBuffer p) { tp(size, type, stride, p); }
    public static void glTexCoordPointer(int size, int type, int stride, long offset) {
        LegacyClientArrays.pointer(LegacyClientArrays.TEXCOORD, size, type, stride, offset);
    }

    private static void tp(int size, int type, int stride, java.nio.Buffer p) {
        LegacyClientArrays.pointer(LegacyClientArrays.TEXCOORD, size, type, stride, p);
    }

    public static void glColorPointer(int size, int stride, FloatBuffer p) { cp(size, GL_FLOAT, stride, p); }
    public static void glColorPointer(int size, int stride, DoubleBuffer p) { cp(size, GL_DOUBLE, stride, p); }
    /** LWJGL2: {@code unsigned} picks GL_UNSIGNED_BYTE / GL_BYTE */
    public static void glColorPointer(int size, boolean unsigned, int stride, ByteBuffer p) { cp(size, unsigned ? GL_UNSIGNED_BYTE : GL_BYTE, stride, p); }
    public static void glColorPointer(int size, int type, int stride, ByteBuffer p) { cp(size, type, stride, p); }
    public static void glColorPointer(int size, int type, int stride, ShortBuffer p) { cp(size, type, stride, p); }
    public static void glColorPointer(int size, int type, int stride, IntBuffer p) { cp(size, type, stride, p); }
    public static void glColorPointer(int size, int type, int stride, FloatBuffer p) { cp(size, type, stride, p); }
    public static void glColorPointer(int size, int type, int stride, long offset) {
        LegacyClientArrays.pointer(LegacyClientArrays.COLOR, size, type, stride, offset);
    }

    private static void cp(int size, int type, int stride, java.nio.Buffer p) {
        LegacyClientArrays.pointer(LegacyClientArrays.COLOR, size, type, stride, p);
    }

    public static void glDrawArrays(int mode, int first, int count) { LegacyClientArrays.drawArrays(mode, first, count); }
    /** the remaining indices of the buffer (unsigned) */
    public static void glDrawElements(int mode, IntBuffer indices) { LegacyClientArrays.drawElements(mode, indices); }
    public static void glDrawElements(int mode, ShortBuffer indices) { LegacyClientArrays.drawElements(mode, indices); }
    public static void glDrawElements(int mode, ByteBuffer indices) { LegacyClientArrays.drawElements(mode, indices); }
    /** LWJGL3: the remaining bytes of {@code indices} as indices of {@code type} */
    public static void glDrawElements(int mode, int type, ByteBuffer indices) {
        int size = type == GL_UNSIGNED_INT ? 4 : type == GL_UNSIGNED_SHORT ? 2 : 1;
        LegacyClientArrays.drawElements(mode, indices.remaining() / size, type, indices);
    }
    /** LWJGL2: {@code count} indices of {@code type} from the buffer's position */
    public static void glDrawElements(int mode, int count, int type, ByteBuffer indices) { LegacyClientArrays.drawElements(mode, count, type, indices); }
    /** an offset into the buffer bound to GL_ELEMENT_ARRAY_BUFFER ({@link GL15}) */
    public static void glDrawElements(int mode, int count, int type, long offset) { LegacyClientArrays.drawElements(mode, count, type, offset); }

    // ---- constants
    // Nashorn (dynalink) exposes only the static members a class declares itself: without these, a script's
    // GL11.GL_TEXTURE_2D on this class (reached through the org.lwjgl.opengl.GL11 alias) was undefined, passed as 0
    // (glEnable(0) -> GL_INVALID_ENUM, glBlendFunc(0, 0), Tessellator mode 0 ...). Every LWJGL3 GL11 constant (own and
    // GL11C) redeclared with the same value; generated by tools/GenGL11Constants.java (regenerate when LWJGL changes).
    // BEGIN GENERATED GL11 CONSTANTS
    public static final int GL_2D = org.lwjgl.opengl.GL11.GL_2D;
    public static final int GL_2_BYTES = org.lwjgl.opengl.GL11.GL_2_BYTES;
    public static final int GL_3D = org.lwjgl.opengl.GL11.GL_3D;
    public static final int GL_3D_COLOR = org.lwjgl.opengl.GL11.GL_3D_COLOR;
    public static final int GL_3D_COLOR_TEXTURE = org.lwjgl.opengl.GL11.GL_3D_COLOR_TEXTURE;
    public static final int GL_3_BYTES = org.lwjgl.opengl.GL11.GL_3_BYTES;
    public static final int GL_4D_COLOR_TEXTURE = org.lwjgl.opengl.GL11.GL_4D_COLOR_TEXTURE;
    public static final int GL_4_BYTES = org.lwjgl.opengl.GL11.GL_4_BYTES;
    public static final int GL_ACCUM = org.lwjgl.opengl.GL11.GL_ACCUM;
    public static final int GL_ACCUM_ALPHA_BITS = org.lwjgl.opengl.GL11.GL_ACCUM_ALPHA_BITS;
    public static final int GL_ACCUM_BLUE_BITS = org.lwjgl.opengl.GL11.GL_ACCUM_BLUE_BITS;
    public static final int GL_ACCUM_BUFFER_BIT = org.lwjgl.opengl.GL11.GL_ACCUM_BUFFER_BIT;
    public static final int GL_ACCUM_CLEAR_VALUE = org.lwjgl.opengl.GL11.GL_ACCUM_CLEAR_VALUE;
    public static final int GL_ACCUM_GREEN_BITS = org.lwjgl.opengl.GL11.GL_ACCUM_GREEN_BITS;
    public static final int GL_ACCUM_RED_BITS = org.lwjgl.opengl.GL11.GL_ACCUM_RED_BITS;
    public static final int GL_ADD = org.lwjgl.opengl.GL11.GL_ADD;
    public static final int GL_ALL_ATTRIB_BITS = org.lwjgl.opengl.GL11.GL_ALL_ATTRIB_BITS;
    public static final int GL_ALPHA = org.lwjgl.opengl.GL11.GL_ALPHA;
    public static final int GL_ALPHA12 = org.lwjgl.opengl.GL11.GL_ALPHA12;
    public static final int GL_ALPHA16 = org.lwjgl.opengl.GL11.GL_ALPHA16;
    public static final int GL_ALPHA4 = org.lwjgl.opengl.GL11.GL_ALPHA4;
    public static final int GL_ALPHA8 = org.lwjgl.opengl.GL11.GL_ALPHA8;
    public static final int GL_ALPHA_BIAS = org.lwjgl.opengl.GL11.GL_ALPHA_BIAS;
    public static final int GL_ALPHA_BITS = org.lwjgl.opengl.GL11.GL_ALPHA_BITS;
    public static final int GL_ALPHA_SCALE = org.lwjgl.opengl.GL11.GL_ALPHA_SCALE;
    public static final int GL_ALPHA_TEST = org.lwjgl.opengl.GL11.GL_ALPHA_TEST;
    public static final int GL_ALPHA_TEST_FUNC = org.lwjgl.opengl.GL11.GL_ALPHA_TEST_FUNC;
    public static final int GL_ALPHA_TEST_REF = org.lwjgl.opengl.GL11.GL_ALPHA_TEST_REF;
    public static final int GL_ALWAYS = org.lwjgl.opengl.GL11.GL_ALWAYS;
    public static final int GL_AMBIENT = org.lwjgl.opengl.GL11.GL_AMBIENT;
    public static final int GL_AMBIENT_AND_DIFFUSE = org.lwjgl.opengl.GL11.GL_AMBIENT_AND_DIFFUSE;
    public static final int GL_AND = org.lwjgl.opengl.GL11.GL_AND;
    public static final int GL_AND_INVERTED = org.lwjgl.opengl.GL11.GL_AND_INVERTED;
    public static final int GL_AND_REVERSE = org.lwjgl.opengl.GL11.GL_AND_REVERSE;
    public static final int GL_ATTRIB_STACK_DEPTH = org.lwjgl.opengl.GL11.GL_ATTRIB_STACK_DEPTH;
    public static final int GL_AUTO_NORMAL = org.lwjgl.opengl.GL11.GL_AUTO_NORMAL;
    public static final int GL_AUX0 = org.lwjgl.opengl.GL11.GL_AUX0;
    public static final int GL_AUX1 = org.lwjgl.opengl.GL11.GL_AUX1;
    public static final int GL_AUX2 = org.lwjgl.opengl.GL11.GL_AUX2;
    public static final int GL_AUX3 = org.lwjgl.opengl.GL11.GL_AUX3;
    public static final int GL_AUX_BUFFERS = org.lwjgl.opengl.GL11.GL_AUX_BUFFERS;
    public static final int GL_BACK = org.lwjgl.opengl.GL11.GL_BACK;
    public static final int GL_BACK_LEFT = org.lwjgl.opengl.GL11.GL_BACK_LEFT;
    public static final int GL_BACK_RIGHT = org.lwjgl.opengl.GL11.GL_BACK_RIGHT;
    public static final int GL_BITMAP = org.lwjgl.opengl.GL11.GL_BITMAP;
    public static final int GL_BITMAP_TOKEN = org.lwjgl.opengl.GL11.GL_BITMAP_TOKEN;
    public static final int GL_BLEND = org.lwjgl.opengl.GL11.GL_BLEND;
    public static final int GL_BLEND_DST = org.lwjgl.opengl.GL11.GL_BLEND_DST;
    public static final int GL_BLEND_SRC = org.lwjgl.opengl.GL11.GL_BLEND_SRC;
    public static final int GL_BLUE = org.lwjgl.opengl.GL11.GL_BLUE;
    public static final int GL_BLUE_BIAS = org.lwjgl.opengl.GL11.GL_BLUE_BIAS;
    public static final int GL_BLUE_BITS = org.lwjgl.opengl.GL11.GL_BLUE_BITS;
    public static final int GL_BLUE_SCALE = org.lwjgl.opengl.GL11.GL_BLUE_SCALE;
    public static final int GL_BYTE = org.lwjgl.opengl.GL11.GL_BYTE;
    public static final int GL_C3F_V3F = org.lwjgl.opengl.GL11.GL_C3F_V3F;
    public static final int GL_C4F_N3F_V3F = org.lwjgl.opengl.GL11.GL_C4F_N3F_V3F;
    public static final int GL_C4UB_V2F = org.lwjgl.opengl.GL11.GL_C4UB_V2F;
    public static final int GL_C4UB_V3F = org.lwjgl.opengl.GL11.GL_C4UB_V3F;
    public static final int GL_CCW = org.lwjgl.opengl.GL11.GL_CCW;
    public static final int GL_CLAMP = org.lwjgl.opengl.GL11.GL_CLAMP;
    public static final int GL_CLEAR = org.lwjgl.opengl.GL11.GL_CLEAR;
    public static final int GL_CLIENT_ALL_ATTRIB_BITS = org.lwjgl.opengl.GL11.GL_CLIENT_ALL_ATTRIB_BITS;
    public static final int GL_CLIENT_ATTRIB_STACK_DEPTH = org.lwjgl.opengl.GL11.GL_CLIENT_ATTRIB_STACK_DEPTH;
    public static final int GL_CLIENT_PIXEL_STORE_BIT = org.lwjgl.opengl.GL11.GL_CLIENT_PIXEL_STORE_BIT;
    public static final int GL_CLIENT_VERTEX_ARRAY_BIT = org.lwjgl.opengl.GL11.GL_CLIENT_VERTEX_ARRAY_BIT;
    public static final int GL_CLIP_PLANE0 = org.lwjgl.opengl.GL11.GL_CLIP_PLANE0;
    public static final int GL_CLIP_PLANE1 = org.lwjgl.opengl.GL11.GL_CLIP_PLANE1;
    public static final int GL_CLIP_PLANE2 = org.lwjgl.opengl.GL11.GL_CLIP_PLANE2;
    public static final int GL_CLIP_PLANE3 = org.lwjgl.opengl.GL11.GL_CLIP_PLANE3;
    public static final int GL_CLIP_PLANE4 = org.lwjgl.opengl.GL11.GL_CLIP_PLANE4;
    public static final int GL_CLIP_PLANE5 = org.lwjgl.opengl.GL11.GL_CLIP_PLANE5;
    public static final int GL_COEFF = org.lwjgl.opengl.GL11.GL_COEFF;
    public static final int GL_COLOR = org.lwjgl.opengl.GL11.GL_COLOR;
    public static final int GL_COLOR_ARRAY = org.lwjgl.opengl.GL11.GL_COLOR_ARRAY;
    public static final int GL_COLOR_ARRAY_POINTER = org.lwjgl.opengl.GL11.GL_COLOR_ARRAY_POINTER;
    public static final int GL_COLOR_ARRAY_SIZE = org.lwjgl.opengl.GL11.GL_COLOR_ARRAY_SIZE;
    public static final int GL_COLOR_ARRAY_STRIDE = org.lwjgl.opengl.GL11.GL_COLOR_ARRAY_STRIDE;
    public static final int GL_COLOR_ARRAY_TYPE = org.lwjgl.opengl.GL11.GL_COLOR_ARRAY_TYPE;
    public static final int GL_COLOR_BUFFER_BIT = org.lwjgl.opengl.GL11.GL_COLOR_BUFFER_BIT;
    public static final int GL_COLOR_CLEAR_VALUE = org.lwjgl.opengl.GL11.GL_COLOR_CLEAR_VALUE;
    public static final int GL_COLOR_INDEX = org.lwjgl.opengl.GL11.GL_COLOR_INDEX;
    public static final int GL_COLOR_INDEXES = org.lwjgl.opengl.GL11.GL_COLOR_INDEXES;
    public static final int GL_COLOR_LOGIC_OP = org.lwjgl.opengl.GL11.GL_COLOR_LOGIC_OP;
    public static final int GL_COLOR_MATERIAL = org.lwjgl.opengl.GL11.GL_COLOR_MATERIAL;
    public static final int GL_COLOR_MATERIAL_FACE = org.lwjgl.opengl.GL11.GL_COLOR_MATERIAL_FACE;
    public static final int GL_COLOR_MATERIAL_PARAMETER = org.lwjgl.opengl.GL11.GL_COLOR_MATERIAL_PARAMETER;
    public static final int GL_COLOR_WRITEMASK = org.lwjgl.opengl.GL11.GL_COLOR_WRITEMASK;
    public static final int GL_COMPILE = org.lwjgl.opengl.GL11.GL_COMPILE;
    public static final int GL_COMPILE_AND_EXECUTE = org.lwjgl.opengl.GL11.GL_COMPILE_AND_EXECUTE;
    public static final int GL_CONSTANT_ATTENUATION = org.lwjgl.opengl.GL11.GL_CONSTANT_ATTENUATION;
    public static final int GL_COPY = org.lwjgl.opengl.GL11.GL_COPY;
    public static final int GL_COPY_INVERTED = org.lwjgl.opengl.GL11.GL_COPY_INVERTED;
    public static final int GL_COPY_PIXEL_TOKEN = org.lwjgl.opengl.GL11.GL_COPY_PIXEL_TOKEN;
    public static final int GL_CULL_FACE = org.lwjgl.opengl.GL11.GL_CULL_FACE;
    public static final int GL_CULL_FACE_MODE = org.lwjgl.opengl.GL11.GL_CULL_FACE_MODE;
    public static final int GL_CURRENT_BIT = org.lwjgl.opengl.GL11.GL_CURRENT_BIT;
    public static final int GL_CURRENT_COLOR = org.lwjgl.opengl.GL11.GL_CURRENT_COLOR;
    public static final int GL_CURRENT_INDEX = org.lwjgl.opengl.GL11.GL_CURRENT_INDEX;
    public static final int GL_CURRENT_NORMAL = org.lwjgl.opengl.GL11.GL_CURRENT_NORMAL;
    public static final int GL_CURRENT_RASTER_COLOR = org.lwjgl.opengl.GL11.GL_CURRENT_RASTER_COLOR;
    public static final int GL_CURRENT_RASTER_DISTANCE = org.lwjgl.opengl.GL11.GL_CURRENT_RASTER_DISTANCE;
    public static final int GL_CURRENT_RASTER_INDEX = org.lwjgl.opengl.GL11.GL_CURRENT_RASTER_INDEX;
    public static final int GL_CURRENT_RASTER_POSITION = org.lwjgl.opengl.GL11.GL_CURRENT_RASTER_POSITION;
    public static final int GL_CURRENT_RASTER_POSITION_VALID = org.lwjgl.opengl.GL11.GL_CURRENT_RASTER_POSITION_VALID;
    public static final int GL_CURRENT_RASTER_TEXTURE_COORDS = org.lwjgl.opengl.GL11.GL_CURRENT_RASTER_TEXTURE_COORDS;
    public static final int GL_CURRENT_TEXTURE_COORDS = org.lwjgl.opengl.GL11.GL_CURRENT_TEXTURE_COORDS;
    public static final int GL_CW = org.lwjgl.opengl.GL11.GL_CW;
    public static final int GL_DECAL = org.lwjgl.opengl.GL11.GL_DECAL;
    public static final int GL_DECR = org.lwjgl.opengl.GL11.GL_DECR;
    public static final int GL_DEPTH = org.lwjgl.opengl.GL11.GL_DEPTH;
    public static final int GL_DEPTH_BIAS = org.lwjgl.opengl.GL11.GL_DEPTH_BIAS;
    public static final int GL_DEPTH_BITS = org.lwjgl.opengl.GL11.GL_DEPTH_BITS;
    public static final int GL_DEPTH_BUFFER_BIT = org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT;
    public static final int GL_DEPTH_CLEAR_VALUE = org.lwjgl.opengl.GL11.GL_DEPTH_CLEAR_VALUE;
    public static final int GL_DEPTH_COMPONENT = org.lwjgl.opengl.GL11.GL_DEPTH_COMPONENT;
    public static final int GL_DEPTH_FUNC = org.lwjgl.opengl.GL11.GL_DEPTH_FUNC;
    public static final int GL_DEPTH_RANGE = org.lwjgl.opengl.GL11.GL_DEPTH_RANGE;
    public static final int GL_DEPTH_SCALE = org.lwjgl.opengl.GL11.GL_DEPTH_SCALE;
    public static final int GL_DEPTH_TEST = org.lwjgl.opengl.GL11.GL_DEPTH_TEST;
    public static final int GL_DEPTH_WRITEMASK = org.lwjgl.opengl.GL11.GL_DEPTH_WRITEMASK;
    public static final int GL_DIFFUSE = org.lwjgl.opengl.GL11.GL_DIFFUSE;
    public static final int GL_DITHER = org.lwjgl.opengl.GL11.GL_DITHER;
    public static final int GL_DOMAIN = org.lwjgl.opengl.GL11.GL_DOMAIN;
    public static final int GL_DONT_CARE = org.lwjgl.opengl.GL11.GL_DONT_CARE;
    public static final int GL_DOUBLE = org.lwjgl.opengl.GL11.GL_DOUBLE;
    public static final int GL_DOUBLEBUFFER = org.lwjgl.opengl.GL11.GL_DOUBLEBUFFER;
    public static final int GL_DRAW_BUFFER = org.lwjgl.opengl.GL11.GL_DRAW_BUFFER;
    public static final int GL_DRAW_PIXEL_TOKEN = org.lwjgl.opengl.GL11.GL_DRAW_PIXEL_TOKEN;
    public static final int GL_DST_ALPHA = org.lwjgl.opengl.GL11.GL_DST_ALPHA;
    public static final int GL_DST_COLOR = org.lwjgl.opengl.GL11.GL_DST_COLOR;
    public static final int GL_EDGE_FLAG = org.lwjgl.opengl.GL11.GL_EDGE_FLAG;
    public static final int GL_EDGE_FLAG_ARRAY = org.lwjgl.opengl.GL11.GL_EDGE_FLAG_ARRAY;
    public static final int GL_EDGE_FLAG_ARRAY_POINTER = org.lwjgl.opengl.GL11.GL_EDGE_FLAG_ARRAY_POINTER;
    public static final int GL_EDGE_FLAG_ARRAY_STRIDE = org.lwjgl.opengl.GL11.GL_EDGE_FLAG_ARRAY_STRIDE;
    public static final int GL_EMISSION = org.lwjgl.opengl.GL11.GL_EMISSION;
    public static final int GL_ENABLE_BIT = org.lwjgl.opengl.GL11.GL_ENABLE_BIT;
    public static final int GL_EQUAL = org.lwjgl.opengl.GL11.GL_EQUAL;
    public static final int GL_EQUIV = org.lwjgl.opengl.GL11.GL_EQUIV;
    public static final int GL_EVAL_BIT = org.lwjgl.opengl.GL11.GL_EVAL_BIT;
    public static final int GL_EXP = org.lwjgl.opengl.GL11.GL_EXP;
    public static final int GL_EXP2 = org.lwjgl.opengl.GL11.GL_EXP2;
    public static final int GL_EXTENSIONS = org.lwjgl.opengl.GL11.GL_EXTENSIONS;
    public static final int GL_EYE_LINEAR = org.lwjgl.opengl.GL11.GL_EYE_LINEAR;
    public static final int GL_EYE_PLANE = org.lwjgl.opengl.GL11.GL_EYE_PLANE;
    public static final int GL_FALSE = org.lwjgl.opengl.GL11.GL_FALSE;
    public static final int GL_FASTEST = org.lwjgl.opengl.GL11.GL_FASTEST;
    public static final int GL_FEEDBACK = org.lwjgl.opengl.GL11.GL_FEEDBACK;
    public static final int GL_FEEDBACK_BUFFER_POINTER = org.lwjgl.opengl.GL11.GL_FEEDBACK_BUFFER_POINTER;
    public static final int GL_FEEDBACK_BUFFER_SIZE = org.lwjgl.opengl.GL11.GL_FEEDBACK_BUFFER_SIZE;
    public static final int GL_FEEDBACK_BUFFER_TYPE = org.lwjgl.opengl.GL11.GL_FEEDBACK_BUFFER_TYPE;
    public static final int GL_FILL = org.lwjgl.opengl.GL11.GL_FILL;
    public static final int GL_FLAT = org.lwjgl.opengl.GL11.GL_FLAT;
    public static final int GL_FLOAT = org.lwjgl.opengl.GL11.GL_FLOAT;
    public static final int GL_FOG = org.lwjgl.opengl.GL11.GL_FOG;
    public static final int GL_FOG_BIT = org.lwjgl.opengl.GL11.GL_FOG_BIT;
    public static final int GL_FOG_COLOR = org.lwjgl.opengl.GL11.GL_FOG_COLOR;
    public static final int GL_FOG_DENSITY = org.lwjgl.opengl.GL11.GL_FOG_DENSITY;
    public static final int GL_FOG_END = org.lwjgl.opengl.GL11.GL_FOG_END;
    public static final int GL_FOG_HINT = org.lwjgl.opengl.GL11.GL_FOG_HINT;
    public static final int GL_FOG_INDEX = org.lwjgl.opengl.GL11.GL_FOG_INDEX;
    public static final int GL_FOG_MODE = org.lwjgl.opengl.GL11.GL_FOG_MODE;
    public static final int GL_FOG_START = org.lwjgl.opengl.GL11.GL_FOG_START;
    public static final int GL_FRONT = org.lwjgl.opengl.GL11.GL_FRONT;
    public static final int GL_FRONT_AND_BACK = org.lwjgl.opengl.GL11.GL_FRONT_AND_BACK;
    public static final int GL_FRONT_FACE = org.lwjgl.opengl.GL11.GL_FRONT_FACE;
    public static final int GL_FRONT_LEFT = org.lwjgl.opengl.GL11.GL_FRONT_LEFT;
    public static final int GL_FRONT_RIGHT = org.lwjgl.opengl.GL11.GL_FRONT_RIGHT;
    public static final int GL_GEQUAL = org.lwjgl.opengl.GL11.GL_GEQUAL;
    public static final int GL_GREATER = org.lwjgl.opengl.GL11.GL_GREATER;
    public static final int GL_GREEN = org.lwjgl.opengl.GL11.GL_GREEN;
    public static final int GL_GREEN_BIAS = org.lwjgl.opengl.GL11.GL_GREEN_BIAS;
    public static final int GL_GREEN_BITS = org.lwjgl.opengl.GL11.GL_GREEN_BITS;
    public static final int GL_GREEN_SCALE = org.lwjgl.opengl.GL11.GL_GREEN_SCALE;
    public static final int GL_HINT_BIT = org.lwjgl.opengl.GL11.GL_HINT_BIT;
    public static final int GL_INCR = org.lwjgl.opengl.GL11.GL_INCR;
    public static final int GL_INDEX_ARRAY = org.lwjgl.opengl.GL11.GL_INDEX_ARRAY;
    public static final int GL_INDEX_ARRAY_POINTER = org.lwjgl.opengl.GL11.GL_INDEX_ARRAY_POINTER;
    public static final int GL_INDEX_ARRAY_STRIDE = org.lwjgl.opengl.GL11.GL_INDEX_ARRAY_STRIDE;
    public static final int GL_INDEX_ARRAY_TYPE = org.lwjgl.opengl.GL11.GL_INDEX_ARRAY_TYPE;
    public static final int GL_INDEX_BITS = org.lwjgl.opengl.GL11.GL_INDEX_BITS;
    public static final int GL_INDEX_CLEAR_VALUE = org.lwjgl.opengl.GL11.GL_INDEX_CLEAR_VALUE;
    public static final int GL_INDEX_LOGIC_OP = org.lwjgl.opengl.GL11.GL_INDEX_LOGIC_OP;
    public static final int GL_INDEX_MODE = org.lwjgl.opengl.GL11.GL_INDEX_MODE;
    public static final int GL_INDEX_OFFSET = org.lwjgl.opengl.GL11.GL_INDEX_OFFSET;
    public static final int GL_INDEX_SHIFT = org.lwjgl.opengl.GL11.GL_INDEX_SHIFT;
    public static final int GL_INDEX_WRITEMASK = org.lwjgl.opengl.GL11.GL_INDEX_WRITEMASK;
    public static final int GL_INT = org.lwjgl.opengl.GL11.GL_INT;
    public static final int GL_INTENSITY = org.lwjgl.opengl.GL11.GL_INTENSITY;
    public static final int GL_INTENSITY12 = org.lwjgl.opengl.GL11.GL_INTENSITY12;
    public static final int GL_INTENSITY16 = org.lwjgl.opengl.GL11.GL_INTENSITY16;
    public static final int GL_INTENSITY4 = org.lwjgl.opengl.GL11.GL_INTENSITY4;
    public static final int GL_INTENSITY8 = org.lwjgl.opengl.GL11.GL_INTENSITY8;
    public static final int GL_INVALID_ENUM = org.lwjgl.opengl.GL11.GL_INVALID_ENUM;
    public static final int GL_INVALID_OPERATION = org.lwjgl.opengl.GL11.GL_INVALID_OPERATION;
    public static final int GL_INVALID_VALUE = org.lwjgl.opengl.GL11.GL_INVALID_VALUE;
    public static final int GL_INVERT = org.lwjgl.opengl.GL11.GL_INVERT;
    public static final int GL_KEEP = org.lwjgl.opengl.GL11.GL_KEEP;
    public static final int GL_LEFT = org.lwjgl.opengl.GL11.GL_LEFT;
    public static final int GL_LEQUAL = org.lwjgl.opengl.GL11.GL_LEQUAL;
    public static final int GL_LESS = org.lwjgl.opengl.GL11.GL_LESS;
    public static final int GL_LIGHT0 = org.lwjgl.opengl.GL11.GL_LIGHT0;
    public static final int GL_LIGHT1 = org.lwjgl.opengl.GL11.GL_LIGHT1;
    public static final int GL_LIGHT2 = org.lwjgl.opengl.GL11.GL_LIGHT2;
    public static final int GL_LIGHT3 = org.lwjgl.opengl.GL11.GL_LIGHT3;
    public static final int GL_LIGHT4 = org.lwjgl.opengl.GL11.GL_LIGHT4;
    public static final int GL_LIGHT5 = org.lwjgl.opengl.GL11.GL_LIGHT5;
    public static final int GL_LIGHT6 = org.lwjgl.opengl.GL11.GL_LIGHT6;
    public static final int GL_LIGHT7 = org.lwjgl.opengl.GL11.GL_LIGHT7;
    public static final int GL_LIGHTING = org.lwjgl.opengl.GL11.GL_LIGHTING;
    public static final int GL_LIGHTING_BIT = org.lwjgl.opengl.GL11.GL_LIGHTING_BIT;
    public static final int GL_LIGHT_MODEL_AMBIENT = org.lwjgl.opengl.GL11.GL_LIGHT_MODEL_AMBIENT;
    public static final int GL_LIGHT_MODEL_LOCAL_VIEWER = org.lwjgl.opengl.GL11.GL_LIGHT_MODEL_LOCAL_VIEWER;
    public static final int GL_LIGHT_MODEL_TWO_SIDE = org.lwjgl.opengl.GL11.GL_LIGHT_MODEL_TWO_SIDE;
    public static final int GL_LINE = org.lwjgl.opengl.GL11.GL_LINE;
    public static final int GL_LINEAR = org.lwjgl.opengl.GL11.GL_LINEAR;
    public static final int GL_LINEAR_ATTENUATION = org.lwjgl.opengl.GL11.GL_LINEAR_ATTENUATION;
    public static final int GL_LINEAR_MIPMAP_LINEAR = org.lwjgl.opengl.GL11.GL_LINEAR_MIPMAP_LINEAR;
    public static final int GL_LINEAR_MIPMAP_NEAREST = org.lwjgl.opengl.GL11.GL_LINEAR_MIPMAP_NEAREST;
    public static final int GL_LINES = org.lwjgl.opengl.GL11.GL_LINES;
    public static final int GL_LINE_BIT = org.lwjgl.opengl.GL11.GL_LINE_BIT;
    public static final int GL_LINE_LOOP = org.lwjgl.opengl.GL11.GL_LINE_LOOP;
    public static final int GL_LINE_RESET_TOKEN = org.lwjgl.opengl.GL11.GL_LINE_RESET_TOKEN;
    public static final int GL_LINE_SMOOTH = org.lwjgl.opengl.GL11.GL_LINE_SMOOTH;
    public static final int GL_LINE_SMOOTH_HINT = org.lwjgl.opengl.GL11.GL_LINE_SMOOTH_HINT;
    public static final int GL_LINE_STIPPLE = org.lwjgl.opengl.GL11.GL_LINE_STIPPLE;
    public static final int GL_LINE_STIPPLE_PATTERN = org.lwjgl.opengl.GL11.GL_LINE_STIPPLE_PATTERN;
    public static final int GL_LINE_STIPPLE_REPEAT = org.lwjgl.opengl.GL11.GL_LINE_STIPPLE_REPEAT;
    public static final int GL_LINE_STRIP = org.lwjgl.opengl.GL11.GL_LINE_STRIP;
    public static final int GL_LINE_TOKEN = org.lwjgl.opengl.GL11.GL_LINE_TOKEN;
    public static final int GL_LINE_WIDTH = org.lwjgl.opengl.GL11.GL_LINE_WIDTH;
    public static final int GL_LINE_WIDTH_GRANULARITY = org.lwjgl.opengl.GL11.GL_LINE_WIDTH_GRANULARITY;
    public static final int GL_LINE_WIDTH_RANGE = org.lwjgl.opengl.GL11.GL_LINE_WIDTH_RANGE;
    public static final int GL_LIST_BASE = org.lwjgl.opengl.GL11.GL_LIST_BASE;
    public static final int GL_LIST_BIT = org.lwjgl.opengl.GL11.GL_LIST_BIT;
    public static final int GL_LIST_INDEX = org.lwjgl.opengl.GL11.GL_LIST_INDEX;
    public static final int GL_LIST_MODE = org.lwjgl.opengl.GL11.GL_LIST_MODE;
    public static final int GL_LOAD = org.lwjgl.opengl.GL11.GL_LOAD;
    public static final int GL_LOGIC_OP = org.lwjgl.opengl.GL11.GL_LOGIC_OP;
    public static final int GL_LOGIC_OP_MODE = org.lwjgl.opengl.GL11.GL_LOGIC_OP_MODE;
    public static final int GL_LUMINANCE = org.lwjgl.opengl.GL11.GL_LUMINANCE;
    public static final int GL_LUMINANCE12 = org.lwjgl.opengl.GL11.GL_LUMINANCE12;
    public static final int GL_LUMINANCE12_ALPHA12 = org.lwjgl.opengl.GL11.GL_LUMINANCE12_ALPHA12;
    public static final int GL_LUMINANCE12_ALPHA4 = org.lwjgl.opengl.GL11.GL_LUMINANCE12_ALPHA4;
    public static final int GL_LUMINANCE16 = org.lwjgl.opengl.GL11.GL_LUMINANCE16;
    public static final int GL_LUMINANCE16_ALPHA16 = org.lwjgl.opengl.GL11.GL_LUMINANCE16_ALPHA16;
    public static final int GL_LUMINANCE4 = org.lwjgl.opengl.GL11.GL_LUMINANCE4;
    public static final int GL_LUMINANCE4_ALPHA4 = org.lwjgl.opengl.GL11.GL_LUMINANCE4_ALPHA4;
    public static final int GL_LUMINANCE6_ALPHA2 = org.lwjgl.opengl.GL11.GL_LUMINANCE6_ALPHA2;
    public static final int GL_LUMINANCE8 = org.lwjgl.opengl.GL11.GL_LUMINANCE8;
    public static final int GL_LUMINANCE8_ALPHA8 = org.lwjgl.opengl.GL11.GL_LUMINANCE8_ALPHA8;
    public static final int GL_LUMINANCE_ALPHA = org.lwjgl.opengl.GL11.GL_LUMINANCE_ALPHA;
    public static final int GL_MAP1_COLOR_4 = org.lwjgl.opengl.GL11.GL_MAP1_COLOR_4;
    public static final int GL_MAP1_GRID_DOMAIN = org.lwjgl.opengl.GL11.GL_MAP1_GRID_DOMAIN;
    public static final int GL_MAP1_GRID_SEGMENTS = org.lwjgl.opengl.GL11.GL_MAP1_GRID_SEGMENTS;
    public static final int GL_MAP1_INDEX = org.lwjgl.opengl.GL11.GL_MAP1_INDEX;
    public static final int GL_MAP1_NORMAL = org.lwjgl.opengl.GL11.GL_MAP1_NORMAL;
    public static final int GL_MAP1_TEXTURE_COORD_1 = org.lwjgl.opengl.GL11.GL_MAP1_TEXTURE_COORD_1;
    public static final int GL_MAP1_TEXTURE_COORD_2 = org.lwjgl.opengl.GL11.GL_MAP1_TEXTURE_COORD_2;
    public static final int GL_MAP1_TEXTURE_COORD_3 = org.lwjgl.opengl.GL11.GL_MAP1_TEXTURE_COORD_3;
    public static final int GL_MAP1_TEXTURE_COORD_4 = org.lwjgl.opengl.GL11.GL_MAP1_TEXTURE_COORD_4;
    public static final int GL_MAP1_VERTEX_3 = org.lwjgl.opengl.GL11.GL_MAP1_VERTEX_3;
    public static final int GL_MAP1_VERTEX_4 = org.lwjgl.opengl.GL11.GL_MAP1_VERTEX_4;
    public static final int GL_MAP2_COLOR_4 = org.lwjgl.opengl.GL11.GL_MAP2_COLOR_4;
    public static final int GL_MAP2_GRID_DOMAIN = org.lwjgl.opengl.GL11.GL_MAP2_GRID_DOMAIN;
    public static final int GL_MAP2_GRID_SEGMENTS = org.lwjgl.opengl.GL11.GL_MAP2_GRID_SEGMENTS;
    public static final int GL_MAP2_INDEX = org.lwjgl.opengl.GL11.GL_MAP2_INDEX;
    public static final int GL_MAP2_NORMAL = org.lwjgl.opengl.GL11.GL_MAP2_NORMAL;
    public static final int GL_MAP2_TEXTURE_COORD_1 = org.lwjgl.opengl.GL11.GL_MAP2_TEXTURE_COORD_1;
    public static final int GL_MAP2_TEXTURE_COORD_2 = org.lwjgl.opengl.GL11.GL_MAP2_TEXTURE_COORD_2;
    public static final int GL_MAP2_TEXTURE_COORD_3 = org.lwjgl.opengl.GL11.GL_MAP2_TEXTURE_COORD_3;
    public static final int GL_MAP2_TEXTURE_COORD_4 = org.lwjgl.opengl.GL11.GL_MAP2_TEXTURE_COORD_4;
    public static final int GL_MAP2_VERTEX_3 = org.lwjgl.opengl.GL11.GL_MAP2_VERTEX_3;
    public static final int GL_MAP2_VERTEX_4 = org.lwjgl.opengl.GL11.GL_MAP2_VERTEX_4;
    public static final int GL_MAP_COLOR = org.lwjgl.opengl.GL11.GL_MAP_COLOR;
    public static final int GL_MAP_STENCIL = org.lwjgl.opengl.GL11.GL_MAP_STENCIL;
    public static final int GL_MATRIX_MODE = org.lwjgl.opengl.GL11.GL_MATRIX_MODE;
    public static final int GL_MAX_ATTRIB_STACK_DEPTH = org.lwjgl.opengl.GL11.GL_MAX_ATTRIB_STACK_DEPTH;
    public static final int GL_MAX_CLIENT_ATTRIB_STACK_DEPTH = org.lwjgl.opengl.GL11.GL_MAX_CLIENT_ATTRIB_STACK_DEPTH;
    public static final int GL_MAX_CLIP_PLANES = org.lwjgl.opengl.GL11.GL_MAX_CLIP_PLANES;
    public static final int GL_MAX_EVAL_ORDER = org.lwjgl.opengl.GL11.GL_MAX_EVAL_ORDER;
    public static final int GL_MAX_LIGHTS = org.lwjgl.opengl.GL11.GL_MAX_LIGHTS;
    public static final int GL_MAX_LIST_NESTING = org.lwjgl.opengl.GL11.GL_MAX_LIST_NESTING;
    public static final int GL_MAX_MODELVIEW_STACK_DEPTH = org.lwjgl.opengl.GL11.GL_MAX_MODELVIEW_STACK_DEPTH;
    public static final int GL_MAX_NAME_STACK_DEPTH = org.lwjgl.opengl.GL11.GL_MAX_NAME_STACK_DEPTH;
    public static final int GL_MAX_PIXEL_MAP_TABLE = org.lwjgl.opengl.GL11.GL_MAX_PIXEL_MAP_TABLE;
    public static final int GL_MAX_PROJECTION_STACK_DEPTH = org.lwjgl.opengl.GL11.GL_MAX_PROJECTION_STACK_DEPTH;
    public static final int GL_MAX_TEXTURE_SIZE = org.lwjgl.opengl.GL11.GL_MAX_TEXTURE_SIZE;
    public static final int GL_MAX_TEXTURE_STACK_DEPTH = org.lwjgl.opengl.GL11.GL_MAX_TEXTURE_STACK_DEPTH;
    public static final int GL_MAX_VIEWPORT_DIMS = org.lwjgl.opengl.GL11.GL_MAX_VIEWPORT_DIMS;
    public static final int GL_MODELVIEW = org.lwjgl.opengl.GL11.GL_MODELVIEW;
    public static final int GL_MODELVIEW_MATRIX = org.lwjgl.opengl.GL11.GL_MODELVIEW_MATRIX;
    public static final int GL_MODELVIEW_STACK_DEPTH = org.lwjgl.opengl.GL11.GL_MODELVIEW_STACK_DEPTH;
    public static final int GL_MODULATE = org.lwjgl.opengl.GL11.GL_MODULATE;
    public static final int GL_MULT = org.lwjgl.opengl.GL11.GL_MULT;
    public static final int GL_N3F_V3F = org.lwjgl.opengl.GL11.GL_N3F_V3F;
    public static final int GL_NAME_STACK_DEPTH = org.lwjgl.opengl.GL11.GL_NAME_STACK_DEPTH;
    public static final int GL_NAND = org.lwjgl.opengl.GL11.GL_NAND;
    public static final int GL_NEAREST = org.lwjgl.opengl.GL11.GL_NEAREST;
    public static final int GL_NEAREST_MIPMAP_LINEAR = org.lwjgl.opengl.GL11.GL_NEAREST_MIPMAP_LINEAR;
    public static final int GL_NEAREST_MIPMAP_NEAREST = org.lwjgl.opengl.GL11.GL_NEAREST_MIPMAP_NEAREST;
    public static final int GL_NEVER = org.lwjgl.opengl.GL11.GL_NEVER;
    public static final int GL_NICEST = org.lwjgl.opengl.GL11.GL_NICEST;
    public static final int GL_NONE = org.lwjgl.opengl.GL11.GL_NONE;
    public static final int GL_NOOP = org.lwjgl.opengl.GL11.GL_NOOP;
    public static final int GL_NOR = org.lwjgl.opengl.GL11.GL_NOR;
    public static final int GL_NORMALIZE = org.lwjgl.opengl.GL11.GL_NORMALIZE;
    public static final int GL_NORMAL_ARRAY = org.lwjgl.opengl.GL11.GL_NORMAL_ARRAY;
    public static final int GL_NORMAL_ARRAY_POINTER = org.lwjgl.opengl.GL11.GL_NORMAL_ARRAY_POINTER;
    public static final int GL_NORMAL_ARRAY_STRIDE = org.lwjgl.opengl.GL11.GL_NORMAL_ARRAY_STRIDE;
    public static final int GL_NORMAL_ARRAY_TYPE = org.lwjgl.opengl.GL11.GL_NORMAL_ARRAY_TYPE;
    public static final int GL_NOTEQUAL = org.lwjgl.opengl.GL11.GL_NOTEQUAL;
    public static final int GL_NO_ERROR = org.lwjgl.opengl.GL11.GL_NO_ERROR;
    public static final int GL_OBJECT_LINEAR = org.lwjgl.opengl.GL11.GL_OBJECT_LINEAR;
    public static final int GL_OBJECT_PLANE = org.lwjgl.opengl.GL11.GL_OBJECT_PLANE;
    public static final int GL_ONE = org.lwjgl.opengl.GL11.GL_ONE;
    public static final int GL_ONE_MINUS_DST_ALPHA = org.lwjgl.opengl.GL11.GL_ONE_MINUS_DST_ALPHA;
    public static final int GL_ONE_MINUS_DST_COLOR = org.lwjgl.opengl.GL11.GL_ONE_MINUS_DST_COLOR;
    public static final int GL_ONE_MINUS_SRC_ALPHA = org.lwjgl.opengl.GL11.GL_ONE_MINUS_SRC_ALPHA;
    public static final int GL_ONE_MINUS_SRC_COLOR = org.lwjgl.opengl.GL11.GL_ONE_MINUS_SRC_COLOR;
    public static final int GL_OR = org.lwjgl.opengl.GL11.GL_OR;
    public static final int GL_ORDER = org.lwjgl.opengl.GL11.GL_ORDER;
    public static final int GL_OR_INVERTED = org.lwjgl.opengl.GL11.GL_OR_INVERTED;
    public static final int GL_OR_REVERSE = org.lwjgl.opengl.GL11.GL_OR_REVERSE;
    public static final int GL_OUT_OF_MEMORY = org.lwjgl.opengl.GL11.GL_OUT_OF_MEMORY;
    public static final int GL_PACK_ALIGNMENT = org.lwjgl.opengl.GL11.GL_PACK_ALIGNMENT;
    public static final int GL_PACK_LSB_FIRST = org.lwjgl.opengl.GL11.GL_PACK_LSB_FIRST;
    public static final int GL_PACK_ROW_LENGTH = org.lwjgl.opengl.GL11.GL_PACK_ROW_LENGTH;
    public static final int GL_PACK_SKIP_PIXELS = org.lwjgl.opengl.GL11.GL_PACK_SKIP_PIXELS;
    public static final int GL_PACK_SKIP_ROWS = org.lwjgl.opengl.GL11.GL_PACK_SKIP_ROWS;
    public static final int GL_PACK_SWAP_BYTES = org.lwjgl.opengl.GL11.GL_PACK_SWAP_BYTES;
    public static final int GL_PASS_THROUGH_TOKEN = org.lwjgl.opengl.GL11.GL_PASS_THROUGH_TOKEN;
    public static final int GL_PERSPECTIVE_CORRECTION_HINT = org.lwjgl.opengl.GL11.GL_PERSPECTIVE_CORRECTION_HINT;
    public static final int GL_PIXEL_MAP_A_TO_A = org.lwjgl.opengl.GL11.GL_PIXEL_MAP_A_TO_A;
    public static final int GL_PIXEL_MAP_A_TO_A_SIZE = org.lwjgl.opengl.GL11.GL_PIXEL_MAP_A_TO_A_SIZE;
    public static final int GL_PIXEL_MAP_B_TO_B = org.lwjgl.opengl.GL11.GL_PIXEL_MAP_B_TO_B;
    public static final int GL_PIXEL_MAP_B_TO_B_SIZE = org.lwjgl.opengl.GL11.GL_PIXEL_MAP_B_TO_B_SIZE;
    public static final int GL_PIXEL_MAP_G_TO_G = org.lwjgl.opengl.GL11.GL_PIXEL_MAP_G_TO_G;
    public static final int GL_PIXEL_MAP_G_TO_G_SIZE = org.lwjgl.opengl.GL11.GL_PIXEL_MAP_G_TO_G_SIZE;
    public static final int GL_PIXEL_MAP_I_TO_A = org.lwjgl.opengl.GL11.GL_PIXEL_MAP_I_TO_A;
    public static final int GL_PIXEL_MAP_I_TO_A_SIZE = org.lwjgl.opengl.GL11.GL_PIXEL_MAP_I_TO_A_SIZE;
    public static final int GL_PIXEL_MAP_I_TO_B = org.lwjgl.opengl.GL11.GL_PIXEL_MAP_I_TO_B;
    public static final int GL_PIXEL_MAP_I_TO_B_SIZE = org.lwjgl.opengl.GL11.GL_PIXEL_MAP_I_TO_B_SIZE;
    public static final int GL_PIXEL_MAP_I_TO_G = org.lwjgl.opengl.GL11.GL_PIXEL_MAP_I_TO_G;
    public static final int GL_PIXEL_MAP_I_TO_G_SIZE = org.lwjgl.opengl.GL11.GL_PIXEL_MAP_I_TO_G_SIZE;
    public static final int GL_PIXEL_MAP_I_TO_I = org.lwjgl.opengl.GL11.GL_PIXEL_MAP_I_TO_I;
    public static final int GL_PIXEL_MAP_I_TO_I_SIZE = org.lwjgl.opengl.GL11.GL_PIXEL_MAP_I_TO_I_SIZE;
    public static final int GL_PIXEL_MAP_I_TO_R = org.lwjgl.opengl.GL11.GL_PIXEL_MAP_I_TO_R;
    public static final int GL_PIXEL_MAP_I_TO_R_SIZE = org.lwjgl.opengl.GL11.GL_PIXEL_MAP_I_TO_R_SIZE;
    public static final int GL_PIXEL_MAP_R_TO_R = org.lwjgl.opengl.GL11.GL_PIXEL_MAP_R_TO_R;
    public static final int GL_PIXEL_MAP_R_TO_R_SIZE = org.lwjgl.opengl.GL11.GL_PIXEL_MAP_R_TO_R_SIZE;
    public static final int GL_PIXEL_MAP_S_TO_S = org.lwjgl.opengl.GL11.GL_PIXEL_MAP_S_TO_S;
    public static final int GL_PIXEL_MAP_S_TO_S_SIZE = org.lwjgl.opengl.GL11.GL_PIXEL_MAP_S_TO_S_SIZE;
    public static final int GL_PIXEL_MODE_BIT = org.lwjgl.opengl.GL11.GL_PIXEL_MODE_BIT;
    public static final int GL_POINT = org.lwjgl.opengl.GL11.GL_POINT;
    public static final int GL_POINTS = org.lwjgl.opengl.GL11.GL_POINTS;
    public static final int GL_POINT_BIT = org.lwjgl.opengl.GL11.GL_POINT_BIT;
    public static final int GL_POINT_SIZE = org.lwjgl.opengl.GL11.GL_POINT_SIZE;
    public static final int GL_POINT_SIZE_GRANULARITY = org.lwjgl.opengl.GL11.GL_POINT_SIZE_GRANULARITY;
    public static final int GL_POINT_SIZE_RANGE = org.lwjgl.opengl.GL11.GL_POINT_SIZE_RANGE;
    public static final int GL_POINT_SMOOTH = org.lwjgl.opengl.GL11.GL_POINT_SMOOTH;
    public static final int GL_POINT_SMOOTH_HINT = org.lwjgl.opengl.GL11.GL_POINT_SMOOTH_HINT;
    public static final int GL_POINT_TOKEN = org.lwjgl.opengl.GL11.GL_POINT_TOKEN;
    public static final int GL_POLYGON = org.lwjgl.opengl.GL11.GL_POLYGON;
    public static final int GL_POLYGON_BIT = org.lwjgl.opengl.GL11.GL_POLYGON_BIT;
    public static final int GL_POLYGON_MODE = org.lwjgl.opengl.GL11.GL_POLYGON_MODE;
    public static final int GL_POLYGON_OFFSET_FACTOR = org.lwjgl.opengl.GL11.GL_POLYGON_OFFSET_FACTOR;
    public static final int GL_POLYGON_OFFSET_FILL = org.lwjgl.opengl.GL11.GL_POLYGON_OFFSET_FILL;
    public static final int GL_POLYGON_OFFSET_LINE = org.lwjgl.opengl.GL11.GL_POLYGON_OFFSET_LINE;
    public static final int GL_POLYGON_OFFSET_POINT = org.lwjgl.opengl.GL11.GL_POLYGON_OFFSET_POINT;
    public static final int GL_POLYGON_OFFSET_UNITS = org.lwjgl.opengl.GL11.GL_POLYGON_OFFSET_UNITS;
    public static final int GL_POLYGON_SMOOTH = org.lwjgl.opengl.GL11.GL_POLYGON_SMOOTH;
    public static final int GL_POLYGON_SMOOTH_HINT = org.lwjgl.opengl.GL11.GL_POLYGON_SMOOTH_HINT;
    public static final int GL_POLYGON_STIPPLE = org.lwjgl.opengl.GL11.GL_POLYGON_STIPPLE;
    public static final int GL_POLYGON_STIPPLE_BIT = org.lwjgl.opengl.GL11.GL_POLYGON_STIPPLE_BIT;
    public static final int GL_POLYGON_TOKEN = org.lwjgl.opengl.GL11.GL_POLYGON_TOKEN;
    public static final int GL_POSITION = org.lwjgl.opengl.GL11.GL_POSITION;
    public static final int GL_PROJECTION = org.lwjgl.opengl.GL11.GL_PROJECTION;
    public static final int GL_PROJECTION_MATRIX = org.lwjgl.opengl.GL11.GL_PROJECTION_MATRIX;
    public static final int GL_PROJECTION_STACK_DEPTH = org.lwjgl.opengl.GL11.GL_PROJECTION_STACK_DEPTH;
    public static final int GL_PROXY_TEXTURE_1D = org.lwjgl.opengl.GL11.GL_PROXY_TEXTURE_1D;
    public static final int GL_PROXY_TEXTURE_2D = org.lwjgl.opengl.GL11.GL_PROXY_TEXTURE_2D;
    public static final int GL_Q = org.lwjgl.opengl.GL11.GL_Q;
    public static final int GL_QUADRATIC_ATTENUATION = org.lwjgl.opengl.GL11.GL_QUADRATIC_ATTENUATION;
    public static final int GL_QUADS = org.lwjgl.opengl.GL11.GL_QUADS;
    public static final int GL_QUAD_STRIP = org.lwjgl.opengl.GL11.GL_QUAD_STRIP;
    public static final int GL_R = org.lwjgl.opengl.GL11.GL_R;
    public static final int GL_R3_G3_B2 = org.lwjgl.opengl.GL11.GL_R3_G3_B2;
    public static final int GL_READ_BUFFER = org.lwjgl.opengl.GL11.GL_READ_BUFFER;
    public static final int GL_RED = org.lwjgl.opengl.GL11.GL_RED;
    public static final int GL_RED_BIAS = org.lwjgl.opengl.GL11.GL_RED_BIAS;
    public static final int GL_RED_BITS = org.lwjgl.opengl.GL11.GL_RED_BITS;
    public static final int GL_RED_SCALE = org.lwjgl.opengl.GL11.GL_RED_SCALE;
    public static final int GL_RENDER = org.lwjgl.opengl.GL11.GL_RENDER;
    public static final int GL_RENDERER = org.lwjgl.opengl.GL11.GL_RENDERER;
    public static final int GL_RENDER_MODE = org.lwjgl.opengl.GL11.GL_RENDER_MODE;
    public static final int GL_REPEAT = org.lwjgl.opengl.GL11.GL_REPEAT;
    public static final int GL_REPLACE = org.lwjgl.opengl.GL11.GL_REPLACE;
    public static final int GL_RETURN = org.lwjgl.opengl.GL11.GL_RETURN;
    public static final int GL_RGB = org.lwjgl.opengl.GL11.GL_RGB;
    public static final int GL_RGB10 = org.lwjgl.opengl.GL11.GL_RGB10;
    public static final int GL_RGB10_A2 = org.lwjgl.opengl.GL11.GL_RGB10_A2;
    public static final int GL_RGB12 = org.lwjgl.opengl.GL11.GL_RGB12;
    public static final int GL_RGB16 = org.lwjgl.opengl.GL11.GL_RGB16;
    public static final int GL_RGB4 = org.lwjgl.opengl.GL11.GL_RGB4;
    public static final int GL_RGB5 = org.lwjgl.opengl.GL11.GL_RGB5;
    public static final int GL_RGB5_A1 = org.lwjgl.opengl.GL11.GL_RGB5_A1;
    public static final int GL_RGB8 = org.lwjgl.opengl.GL11.GL_RGB8;
    public static final int GL_RGBA = org.lwjgl.opengl.GL11.GL_RGBA;
    public static final int GL_RGBA12 = org.lwjgl.opengl.GL11.GL_RGBA12;
    public static final int GL_RGBA16 = org.lwjgl.opengl.GL11.GL_RGBA16;
    public static final int GL_RGBA2 = org.lwjgl.opengl.GL11.GL_RGBA2;
    public static final int GL_RGBA4 = org.lwjgl.opengl.GL11.GL_RGBA4;
    public static final int GL_RGBA8 = org.lwjgl.opengl.GL11.GL_RGBA8;
    public static final int GL_RGBA_MODE = org.lwjgl.opengl.GL11.GL_RGBA_MODE;
    public static final int GL_RIGHT = org.lwjgl.opengl.GL11.GL_RIGHT;
    public static final int GL_S = org.lwjgl.opengl.GL11.GL_S;
    public static final int GL_SCISSOR_BIT = org.lwjgl.opengl.GL11.GL_SCISSOR_BIT;
    public static final int GL_SCISSOR_BOX = org.lwjgl.opengl.GL11.GL_SCISSOR_BOX;
    public static final int GL_SCISSOR_TEST = org.lwjgl.opengl.GL11.GL_SCISSOR_TEST;
    public static final int GL_SELECT = org.lwjgl.opengl.GL11.GL_SELECT;
    public static final int GL_SELECTION_BUFFER_POINTER = org.lwjgl.opengl.GL11.GL_SELECTION_BUFFER_POINTER;
    public static final int GL_SELECTION_BUFFER_SIZE = org.lwjgl.opengl.GL11.GL_SELECTION_BUFFER_SIZE;
    public static final int GL_SET = org.lwjgl.opengl.GL11.GL_SET;
    public static final int GL_SHADE_MODEL = org.lwjgl.opengl.GL11.GL_SHADE_MODEL;
    public static final int GL_SHININESS = org.lwjgl.opengl.GL11.GL_SHININESS;
    public static final int GL_SHORT = org.lwjgl.opengl.GL11.GL_SHORT;
    public static final int GL_SMOOTH = org.lwjgl.opengl.GL11.GL_SMOOTH;
    public static final int GL_SPECULAR = org.lwjgl.opengl.GL11.GL_SPECULAR;
    public static final int GL_SPHERE_MAP = org.lwjgl.opengl.GL11.GL_SPHERE_MAP;
    public static final int GL_SPOT_CUTOFF = org.lwjgl.opengl.GL11.GL_SPOT_CUTOFF;
    public static final int GL_SPOT_DIRECTION = org.lwjgl.opengl.GL11.GL_SPOT_DIRECTION;
    public static final int GL_SPOT_EXPONENT = org.lwjgl.opengl.GL11.GL_SPOT_EXPONENT;
    public static final int GL_SRC_ALPHA = org.lwjgl.opengl.GL11.GL_SRC_ALPHA;
    public static final int GL_SRC_ALPHA_SATURATE = org.lwjgl.opengl.GL11.GL_SRC_ALPHA_SATURATE;
    public static final int GL_SRC_COLOR = org.lwjgl.opengl.GL11.GL_SRC_COLOR;
    public static final int GL_STACK_OVERFLOW = org.lwjgl.opengl.GL11.GL_STACK_OVERFLOW;
    public static final int GL_STACK_UNDERFLOW = org.lwjgl.opengl.GL11.GL_STACK_UNDERFLOW;
    public static final int GL_STENCIL = org.lwjgl.opengl.GL11.GL_STENCIL;
    public static final int GL_STENCIL_BITS = org.lwjgl.opengl.GL11.GL_STENCIL_BITS;
    public static final int GL_STENCIL_BUFFER_BIT = org.lwjgl.opengl.GL11.GL_STENCIL_BUFFER_BIT;
    public static final int GL_STENCIL_CLEAR_VALUE = org.lwjgl.opengl.GL11.GL_STENCIL_CLEAR_VALUE;
    public static final int GL_STENCIL_FAIL = org.lwjgl.opengl.GL11.GL_STENCIL_FAIL;
    public static final int GL_STENCIL_FUNC = org.lwjgl.opengl.GL11.GL_STENCIL_FUNC;
    public static final int GL_STENCIL_INDEX = org.lwjgl.opengl.GL11.GL_STENCIL_INDEX;
    public static final int GL_STENCIL_PASS_DEPTH_FAIL = org.lwjgl.opengl.GL11.GL_STENCIL_PASS_DEPTH_FAIL;
    public static final int GL_STENCIL_PASS_DEPTH_PASS = org.lwjgl.opengl.GL11.GL_STENCIL_PASS_DEPTH_PASS;
    public static final int GL_STENCIL_REF = org.lwjgl.opengl.GL11.GL_STENCIL_REF;
    public static final int GL_STENCIL_TEST = org.lwjgl.opengl.GL11.GL_STENCIL_TEST;
    public static final int GL_STENCIL_VALUE_MASK = org.lwjgl.opengl.GL11.GL_STENCIL_VALUE_MASK;
    public static final int GL_STENCIL_WRITEMASK = org.lwjgl.opengl.GL11.GL_STENCIL_WRITEMASK;
    public static final int GL_STEREO = org.lwjgl.opengl.GL11.GL_STEREO;
    public static final int GL_SUBPIXEL_BITS = org.lwjgl.opengl.GL11.GL_SUBPIXEL_BITS;
    public static final int GL_T = org.lwjgl.opengl.GL11.GL_T;
    public static final int GL_T2F_C3F_V3F = org.lwjgl.opengl.GL11.GL_T2F_C3F_V3F;
    public static final int GL_T2F_C4F_N3F_V3F = org.lwjgl.opengl.GL11.GL_T2F_C4F_N3F_V3F;
    public static final int GL_T2F_C4UB_V3F = org.lwjgl.opengl.GL11.GL_T2F_C4UB_V3F;
    public static final int GL_T2F_N3F_V3F = org.lwjgl.opengl.GL11.GL_T2F_N3F_V3F;
    public static final int GL_T2F_V3F = org.lwjgl.opengl.GL11.GL_T2F_V3F;
    public static final int GL_T4F_C4F_N3F_V4F = org.lwjgl.opengl.GL11.GL_T4F_C4F_N3F_V4F;
    public static final int GL_T4F_V4F = org.lwjgl.opengl.GL11.GL_T4F_V4F;
    public static final int GL_TEXTURE = org.lwjgl.opengl.GL11.GL_TEXTURE;
    public static final int GL_TEXTURE_1D = org.lwjgl.opengl.GL11.GL_TEXTURE_1D;
    public static final int GL_TEXTURE_2D = org.lwjgl.opengl.GL11.GL_TEXTURE_2D;
    public static final int GL_TEXTURE_ALPHA_SIZE = org.lwjgl.opengl.GL11.GL_TEXTURE_ALPHA_SIZE;
    public static final int GL_TEXTURE_BINDING_1D = org.lwjgl.opengl.GL11.GL_TEXTURE_BINDING_1D;
    public static final int GL_TEXTURE_BINDING_2D = org.lwjgl.opengl.GL11.GL_TEXTURE_BINDING_2D;
    public static final int GL_TEXTURE_BIT = org.lwjgl.opengl.GL11.GL_TEXTURE_BIT;
    public static final int GL_TEXTURE_BLUE_SIZE = org.lwjgl.opengl.GL11.GL_TEXTURE_BLUE_SIZE;
    public static final int GL_TEXTURE_BORDER = org.lwjgl.opengl.GL11.GL_TEXTURE_BORDER;
    public static final int GL_TEXTURE_BORDER_COLOR = org.lwjgl.opengl.GL11.GL_TEXTURE_BORDER_COLOR;
    public static final int GL_TEXTURE_COMPONENTS = org.lwjgl.opengl.GL11.GL_TEXTURE_COMPONENTS;
    public static final int GL_TEXTURE_COORD_ARRAY = org.lwjgl.opengl.GL11.GL_TEXTURE_COORD_ARRAY;
    public static final int GL_TEXTURE_COORD_ARRAY_POINTER = org.lwjgl.opengl.GL11.GL_TEXTURE_COORD_ARRAY_POINTER;
    public static final int GL_TEXTURE_COORD_ARRAY_SIZE = org.lwjgl.opengl.GL11.GL_TEXTURE_COORD_ARRAY_SIZE;
    public static final int GL_TEXTURE_COORD_ARRAY_STRIDE = org.lwjgl.opengl.GL11.GL_TEXTURE_COORD_ARRAY_STRIDE;
    public static final int GL_TEXTURE_COORD_ARRAY_TYPE = org.lwjgl.opengl.GL11.GL_TEXTURE_COORD_ARRAY_TYPE;
    public static final int GL_TEXTURE_ENV = org.lwjgl.opengl.GL11.GL_TEXTURE_ENV;
    public static final int GL_TEXTURE_ENV_COLOR = org.lwjgl.opengl.GL11.GL_TEXTURE_ENV_COLOR;
    public static final int GL_TEXTURE_ENV_MODE = org.lwjgl.opengl.GL11.GL_TEXTURE_ENV_MODE;
    public static final int GL_TEXTURE_GEN_MODE = org.lwjgl.opengl.GL11.GL_TEXTURE_GEN_MODE;
    public static final int GL_TEXTURE_GEN_Q = org.lwjgl.opengl.GL11.GL_TEXTURE_GEN_Q;
    public static final int GL_TEXTURE_GEN_R = org.lwjgl.opengl.GL11.GL_TEXTURE_GEN_R;
    public static final int GL_TEXTURE_GEN_S = org.lwjgl.opengl.GL11.GL_TEXTURE_GEN_S;
    public static final int GL_TEXTURE_GEN_T = org.lwjgl.opengl.GL11.GL_TEXTURE_GEN_T;
    public static final int GL_TEXTURE_GREEN_SIZE = org.lwjgl.opengl.GL11.GL_TEXTURE_GREEN_SIZE;
    public static final int GL_TEXTURE_HEIGHT = org.lwjgl.opengl.GL11.GL_TEXTURE_HEIGHT;
    public static final int GL_TEXTURE_INTENSITY_SIZE = org.lwjgl.opengl.GL11.GL_TEXTURE_INTENSITY_SIZE;
    public static final int GL_TEXTURE_INTERNAL_FORMAT = org.lwjgl.opengl.GL11.GL_TEXTURE_INTERNAL_FORMAT;
    public static final int GL_TEXTURE_LUMINANCE_SIZE = org.lwjgl.opengl.GL11.GL_TEXTURE_LUMINANCE_SIZE;
    public static final int GL_TEXTURE_MAG_FILTER = org.lwjgl.opengl.GL11.GL_TEXTURE_MAG_FILTER;
    public static final int GL_TEXTURE_MATRIX = org.lwjgl.opengl.GL11.GL_TEXTURE_MATRIX;
    public static final int GL_TEXTURE_MIN_FILTER = org.lwjgl.opengl.GL11.GL_TEXTURE_MIN_FILTER;
    public static final int GL_TEXTURE_PRIORITY = org.lwjgl.opengl.GL11.GL_TEXTURE_PRIORITY;
    public static final int GL_TEXTURE_RED_SIZE = org.lwjgl.opengl.GL11.GL_TEXTURE_RED_SIZE;
    public static final int GL_TEXTURE_RESIDENT = org.lwjgl.opengl.GL11.GL_TEXTURE_RESIDENT;
    public static final int GL_TEXTURE_STACK_DEPTH = org.lwjgl.opengl.GL11.GL_TEXTURE_STACK_DEPTH;
    public static final int GL_TEXTURE_WIDTH = org.lwjgl.opengl.GL11.GL_TEXTURE_WIDTH;
    public static final int GL_TEXTURE_WRAP_S = org.lwjgl.opengl.GL11.GL_TEXTURE_WRAP_S;
    public static final int GL_TEXTURE_WRAP_T = org.lwjgl.opengl.GL11.GL_TEXTURE_WRAP_T;
    public static final int GL_TRANSFORM_BIT = org.lwjgl.opengl.GL11.GL_TRANSFORM_BIT;
    public static final int GL_TRIANGLES = org.lwjgl.opengl.GL11.GL_TRIANGLES;
    public static final int GL_TRIANGLE_FAN = org.lwjgl.opengl.GL11.GL_TRIANGLE_FAN;
    public static final int GL_TRIANGLE_STRIP = org.lwjgl.opengl.GL11.GL_TRIANGLE_STRIP;
    public static final int GL_TRUE = org.lwjgl.opengl.GL11.GL_TRUE;
    public static final int GL_UNPACK_ALIGNMENT = org.lwjgl.opengl.GL11.GL_UNPACK_ALIGNMENT;
    public static final int GL_UNPACK_LSB_FIRST = org.lwjgl.opengl.GL11.GL_UNPACK_LSB_FIRST;
    public static final int GL_UNPACK_ROW_LENGTH = org.lwjgl.opengl.GL11.GL_UNPACK_ROW_LENGTH;
    public static final int GL_UNPACK_SKIP_PIXELS = org.lwjgl.opengl.GL11.GL_UNPACK_SKIP_PIXELS;
    public static final int GL_UNPACK_SKIP_ROWS = org.lwjgl.opengl.GL11.GL_UNPACK_SKIP_ROWS;
    public static final int GL_UNPACK_SWAP_BYTES = org.lwjgl.opengl.GL11.GL_UNPACK_SWAP_BYTES;
    public static final int GL_UNSIGNED_BYTE = org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE;
    public static final int GL_UNSIGNED_INT = org.lwjgl.opengl.GL11.GL_UNSIGNED_INT;
    public static final int GL_UNSIGNED_SHORT = org.lwjgl.opengl.GL11.GL_UNSIGNED_SHORT;
    public static final int GL_V2F = org.lwjgl.opengl.GL11.GL_V2F;
    public static final int GL_V3F = org.lwjgl.opengl.GL11.GL_V3F;
    public static final int GL_VENDOR = org.lwjgl.opengl.GL11.GL_VENDOR;
    public static final int GL_VERSION = org.lwjgl.opengl.GL11.GL_VERSION;
    public static final int GL_VERTEX_ARRAY = org.lwjgl.opengl.GL11.GL_VERTEX_ARRAY;
    public static final int GL_VERTEX_ARRAY_POINTER = org.lwjgl.opengl.GL11.GL_VERTEX_ARRAY_POINTER;
    public static final int GL_VERTEX_ARRAY_SIZE = org.lwjgl.opengl.GL11.GL_VERTEX_ARRAY_SIZE;
    public static final int GL_VERTEX_ARRAY_STRIDE = org.lwjgl.opengl.GL11.GL_VERTEX_ARRAY_STRIDE;
    public static final int GL_VERTEX_ARRAY_TYPE = org.lwjgl.opengl.GL11.GL_VERTEX_ARRAY_TYPE;
    public static final int GL_VIEWPORT = org.lwjgl.opengl.GL11.GL_VIEWPORT;
    public static final int GL_VIEWPORT_BIT = org.lwjgl.opengl.GL11.GL_VIEWPORT_BIT;
    public static final int GL_XOR = org.lwjgl.opengl.GL11.GL_XOR;
    public static final int GL_ZERO = org.lwjgl.opengl.GL11.GL_ZERO;
    public static final int GL_ZOOM_X = org.lwjgl.opengl.GL11.GL_ZOOM_X;
    public static final int GL_ZOOM_Y = org.lwjgl.opengl.GL11.GL_ZOOM_Y;
    // END GENERATED GL11 CONSTANTS
}
