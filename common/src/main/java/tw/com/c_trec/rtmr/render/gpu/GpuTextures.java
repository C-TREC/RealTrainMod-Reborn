package tw.com.c_trec.rtmr.render.gpu;

import com.mojang.blaze3d.platform.GlStateManager;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL14C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GL45C;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;

/**
 * 2D textures. Units are named as GL does ({@link #UNIT0} + n), parameter names / values are the GL ones the legacy
 * layer and pack scripts speak (GL_TEXTURE_MIN_FILTER, GL_NEAREST, ...). Pixels are ARGB ints (BGRA /
 * UNSIGNED_INT_8_8_8_8_REV in GL terms), as 1.12 TextureUtil uploaded them.
 */
@Environment(EnvType.CLIENT)
public final class GpuTextures {
    private GpuTextures() {
    }

    /** texture unit 0 (the colour texture) */
    public static final int UNIT0 = GL13C.GL_TEXTURE0;

    private static int direct = -1;

    public static int create() {
        return GlStateManager._genTexture();
    }

    /** deletes the texture name (Mojang's binding cache is not told, as the 1.12 code this stands for did not) */
    public static void delete(int id) {
        GL11C.glDeleteTextures(id);
    }

    public static int activeUnit() {
        return GlStateManager._getActiveTexture();
    }

    public static void activeUnit(int unit) {
        GlStateManager._activeTexture(unit);
    }

    /** binds {@code id} as the 2D texture of the active unit */
    public static void bind(int id) {
        GlStateManager._bindTexture(id);
    }

    /**
     * {@link #bind} that reaches GL also when Mojang's binding cache already names {@code id}: without direct state access
     * (macOS) Iris binds every RenderSystem#setShaderTexture(0) with a raw call the cache does not see, so the texture
     * the cache names may no longer be the bound one
     */
    public static void bindUncached(int id) {
        GlStateManager._bindTexture(id);
        GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, id);
    }

    /** the 2D texture bound on the active unit, asked from GL (not from Mojang's cache) */
    public static int bound() {
        return GlStateManager._getInteger(GL11C.GL_TEXTURE_BINDING_2D);
    }

    /** sets a parameter of the 2D texture bound on the active unit */
    public static void parameter(int pname, int value) {
        GlStateManager._texParameter(GL11C.GL_TEXTURE_2D, pname, value);
    }

    /** sets a parameter of the texture bound to {@code target} (GL_TEXTURE_2D ...) on the active unit */
    public static void parameterOn(int target, int pname, int value) {
        GlStateManager._texParameter(target, pname, value);
    }

    /** {@link #parameterOf} can set a parameter of a texture without binding it */
    public static boolean canSetUnbound() {
        int d = direct;
        if (d < 0) direct = d = GL.getCapabilities().glTextureParameteri != 0L ? 1 : 0;
        return d == 1;
    }

    /** sets a parameter of texture {@code id} without binding it (only when {@link #canSetUnbound}) */
    public static void parameterOf(int id, int pname, int value) {
        GL45C.glTextureParameteri(id, pname, value);
    }

    /** pixel unpack / pack setting (row length, skips, alignment) */
    public static void pixelStore(int pname, int value) {
        GlStateManager._pixelStore(pname, value);
    }

    /** writes ARGB {@code pixels} ({@code width} x {@code height}) to level 0 of the bound texture at 0, 0 */
    public static void writeArgb(int width, int height, int[] pixels) {
        GL11C.glTexSubImage2D(GL11C.GL_TEXTURE_2D, 0, 0, 0, width, height, GL12C.GL_BGRA, GL12C.GL_UNSIGNED_INT_8_8_8_8_REV, pixels);
    }

    /** reads level 0 of the bound texture as ARGB ints into {@code dst} (waits for the GPU) */
    public static void readArgb(IntBuffer dst) {
        GL11C.glGetTexImage(GL11C.GL_TEXTURE_2D, 0, GL12C.GL_BGRA, GL12C.GL_UNSIGNED_INT_8_8_8_8_REV, dst);
    }

    /** (re)allocates level 0 of the bound texture as {@code width} x {@code height} RGBA8, contents undefined */
    public static void allocateRgba8(int width, int height) {
        GlStateManager._texImage2D(GL11C.GL_TEXTURE_2D, 0, GL11C.GL_RGBA8, width, height, 0, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, (IntBuffer) null);
    }

    /** (re)allocates level 0 of the bound texture as {@code width} x {@code height} 24-bit depth, contents undefined */
    public static void allocateDepth24(int width, int height) {
        GL11C.glTexImage2D(GL11C.GL_TEXTURE_2D, 0, GL14C.GL_DEPTH_COMPONENT24, width, height, 0, GL11C.GL_DEPTH_COMPONENT, GL11C.GL_UNSIGNED_INT, (ByteBuffer) null);
    }

    /** copies {@code width} x {@code height} from 0, 0 of the bound read framebuffer into the bound texture (depth texture: its depth) */
    public static void copyFromFramebuffer(int width, int height) {
        GL11C.glCopyTexSubImage2D(GL11C.GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height);
    }

    /** copies level 0 ({@code width} x {@code height} from 0, 0) of 2D texture {@code src} into 2D texture {@code dst}, on the GPU */
    public static void copy(int src, int dst, int width, int height) {
        GL43C.glCopyImageSubData(src, GL11C.GL_TEXTURE_2D, 0, 0, 0, 0, dst, GL11C.GL_TEXTURE_2D, 0, 0, 0, 0, width, height, 1);
    }

    /** writes RGBA bytes ({@code width} x {@code height}) to level 0 of the bound texture at 0, 0 */
    public static void writeRgba(int width, int height, IntBuffer pixels) {
        GL11C.glTexSubImage2D(GL11C.GL_TEXTURE_2D, 0, 0, 0, width, height, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, pixels);
    }

    /** reads level 0 of the bound texture as RGBA bytes into {@code dst} (waits for the GPU) */
    public static void readRgba(IntBuffer dst) {
        GL11C.glGetTexImage(GL11C.GL_TEXTURE_2D, 0, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, dst);
    }
}
