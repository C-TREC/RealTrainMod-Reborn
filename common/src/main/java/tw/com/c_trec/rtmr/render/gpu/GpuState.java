package tw.com.c_trec.rtmr.render.gpu;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;

/**
 * Pipeline state asked from (or set directly on) the driver, behind Mojang's caches: what the legacy layer answers
 * for state it does not track itself, and the few things RTMR saves and restores around foreign code. Names / values
 * are the GL ones (GL_BLEND, GL_DEPTH_WRITEMASK, ...).
 */
@Environment(EnvType.CLIENT)
public final class GpuState {
    private GpuState() {
    }

    public static boolean isEnabled(int cap) {
        return GL11C.glIsEnabled(cap);
    }

    public static boolean getBoolean(int pname) {
        return GL11C.glGetBoolean(pname);
    }

    public static void getBooleans(int pname, ByteBuffer out) {
        GL11C.glGetBooleanv(pname, out);
    }

    public static int getInteger(int pname) {
        return GL11C.glGetInteger(pname);
    }

    public static void getFloats(int pname, FloatBuffer out) {
        GL11C.glGetFloatv(pname, out);
    }

    /** the oldest error flag, cleared (0 = none) */
    public static int error() {
        return GL11C.glGetError();
    }

    /** clears every error flag */
    public static void clearErrors() {
        while (GL11C.glGetError() != GL11C.GL_NO_ERROR) {
        }
    }

    public static void viewport(int x, int y, int width, int height) {
        GL11C.glViewport(x, y, width, height);
    }

    /**
     * video memory in KiB the driver reports (NVIDIA: dedicated, AMD: free texture memory), -1 when it reports none;
     * clears the error flags either way
     */
    public static long videoMemoryKiB() {
        long kib = -1L;
        try {
            GLCapabilities caps = GL.getCapabilities();
            if (caps.GL_NVX_gpu_memory_info) {
                kib = GL11C.glGetInteger(0x9047) & 0xFFFFFFFFL; // GPU_MEMORY_INFO_DEDICATED_VIDMEM_NVX
            } else if (caps.GL_ATI_meminfo) {
                int[] v = new int[4];
                GL11C.glGetIntegerv(0x87FC, v); // TEXTURE_FREE_MEMORY_ATI
                kib = v[0] & 0xFFFFFFFFL;
            }
        } finally {
            clearErrors();
        }
        return kib;
    }

    /** the program in use, asked from the driver */
    public static int currentProgram() {
        return GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM);
    }

    /** the bound vertex array, asked from the driver */
    public static int boundVertexArray() {
        return GL11C.glGetInteger(GL30C.GL_VERTEX_ARRAY_BINDING);
    }

    /** the bound vertex buffer, asked from the driver */
    public static int boundVertexBuffer() {
        return GL11C.glGetInteger(GL15C.GL_ARRAY_BUFFER_BINDING);
    }

    /** the active texture unit, asked from the driver (not Mojang's cache, {@link GpuTextures#activeUnit()}) */
    public static int activeTextureUnit() {
        return GL11C.glGetInteger(GL13C.GL_ACTIVE_TEXTURE);
    }

    /** the 2D texture bound on the active unit, asked from the driver */
    public static int boundTexture() {
        return GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
    }

    /** turns capability {@code cap} on in GL directly (not through Mojang's GlStateManager: no batch flush, its cache not told) */
    public static void enable(int cap) {
        GL11C.glEnable(cap);
    }

    /** turns capability {@code cap} off in GL directly (see {@link #enable}) */
    public static void disable(int cap) {
        GL11C.glDisable(cap);
    }

    /** the face culling mode (GL_BACK / GL_FRONT / GL_FRONT_AND_BACK), directly */
    public static void cullFace(int mode) {
        GL11C.glCullFace(mode);
    }

    /** "version, renderer (vendor)" of the driver, for the log */
    public static String driverDescription() {
        return GL11C.glGetString(GL11C.GL_VERSION) + ", " + GL11C.glGetString(GL11C.GL_RENDERER) + " (" + GL11C.glGetString(GL11C.GL_VENDOR) + ")";
    }

    /** largest uniform block in bytes */
    public static int maxUniformBlockSize() {
        return GL11C.glGetInteger(GL31C.GL_MAX_UNIFORM_BLOCK_SIZE);
    }

    /** the alignment uniform block ranges must start at, in bytes */
    public static int uniformBufferOffsetAlignment() {
        return GL11C.glGetInteger(GL31C.GL_UNIFORM_BUFFER_OFFSET_ALIGNMENT);
    }

    /** number of uniform block bindings */
    public static int maxUniformBufferBindings() {
        return GL11C.glGetInteger(GL31C.GL_MAX_UNIFORM_BUFFER_BINDINGS);
    }
}
