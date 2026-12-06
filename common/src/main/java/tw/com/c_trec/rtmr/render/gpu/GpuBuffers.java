package tw.com.c_trec.rtmr.render.gpu;

import com.mojang.blaze3d.platform.GlStateManager;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL40C;

import java.nio.ByteBuffer;

/** buffer objects (vertex data) */
@Environment(EnvType.CLIENT)
public final class GpuBuffers {
    private GpuBuffers() {
    }

    /** how often the contents are written: once (STATIC), now and then (DYNAMIC), every frame (STREAM) */
    public enum Usage {
        STATIC(GL15C.GL_STATIC_DRAW), DYNAMIC(GL15C.GL_DYNAMIC_DRAW), STREAM(GL15C.GL_STREAM_DRAW);

        final int gl;

        Usage(int gl) {
            this.gl = gl;
        }
    }

    /** a new buffer name (no storage yet) */
    public static int create() {
        return GlStateManager._glGenBuffers();
    }

    public static void delete(int buffer) {
        GlStateManager._glDeleteBuffers(buffer);
    }

    /** binds {@code buffer} as the vertex source: the buffer the vertex array's attribute pointers then refer to */
    public static void bindVertex(int buffer) {
        GlStateManager._glBindBuffer(GL15C.GL_ARRAY_BUFFER, buffer);
    }

    /** (re)allocates {@code bytes} of storage for the bound vertex buffer, contents undefined (also: orphaning) */
    public static void allocateVertex(long bytes, Usage usage) {
        GL15C.glBufferData(GL15C.GL_ARRAY_BUFFER, bytes, usage.gl);
    }

    /** replaces the storage of the bound vertex buffer with {@code data} */
    public static void uploadVertex(ByteBuffer data, Usage usage) {
        GL15C.glBufferData(GL15C.GL_ARRAY_BUFFER, data, usage.gl);
    }

    /** replaces the storage of the bound vertex buffer with {@code data} */
    public static void uploadVertex(float[] data, Usage usage) {
        GL15C.glBufferData(GL15C.GL_ARRAY_BUFFER, data, usage.gl);
    }

    /** writes {@code data} into the bound vertex buffer at {@code offset} */
    public static void updateVertex(long offset, ByteBuffer data) {
        GL15C.glBufferSubData(GL15C.GL_ARRAY_BUFFER, offset, data);
    }

    /** a new buffer of {@code bytes} (contents undefined); no vertex binding changed */
    public static int createSized(long bytes, Usage usage) {
        int buffer = create();
        GlStateManager._glBindBuffer(GL31C.GL_COPY_WRITE_BUFFER, buffer);
        GL15C.glBufferData(GL31C.GL_COPY_WRITE_BUFFER, bytes, usage.gl);
        GlStateManager._glBindBuffer(GL31C.GL_COPY_WRITE_BUFFER, 0);
        return buffer;
    }

    /** copies {@code bytes} on the GPU from {@code src} at {@code srcOffset} to {@code dst} at {@code dstOffset} (may be the same buffer, ranges apart) */
    public static void copy(int src, long srcOffset, int dst, long dstOffset, long bytes) {
        GlStateManager._glBindBuffer(GL31C.GL_COPY_READ_BUFFER, src);
        GlStateManager._glBindBuffer(GL31C.GL_COPY_WRITE_BUFFER, dst);
        GL31C.glCopyBufferSubData(GL31C.GL_COPY_READ_BUFFER, GL31C.GL_COPY_WRITE_BUFFER, srcOffset, dstOffset, bytes);
        GlStateManager._glBindBuffer(GL31C.GL_COPY_READ_BUFFER, 0);
        GlStateManager._glBindBuffer(GL31C.GL_COPY_WRITE_BUFFER, 0);
    }

    /** reads {@code dst.remaining()} bytes of {@code buffer} from {@code offset} back into {@code dst} (waits for the GPU) */
    public static void read(int buffer, long offset, ByteBuffer dst) {
        GlStateManager._glBindBuffer(GL31C.GL_COPY_READ_BUFFER, buffer);
        GL15C.glGetBufferSubData(GL31C.GL_COPY_READ_BUFFER, offset, dst);
        GlStateManager._glBindBuffer(GL31C.GL_COPY_READ_BUFFER, 0);
    }

    // ---- direct: raw calls that go past Mojang's GlStateManager (no RTMR batch flush, no state tracking); for the
    // legacy layer's own draw path (LegacyGL.Batch), which must not flush itself

    /** what a buffer is bound as for the direct calls */
    public enum Target {
        VERTEX(GL15C.GL_ARRAY_BUFFER), UNIFORM(GL31C.GL_UNIFORM_BUFFER), INDIRECT(GL40C.GL_DRAW_INDIRECT_BUFFER);

        final int gl;

        Target(int gl) {
            this.gl = gl;
        }
    }

    public static int createDirect() {
        return GL15C.glGenBuffers();
    }

    public static void bindDirect(Target target, int buffer) {
        GL15C.glBindBuffer(target.gl, buffer);
    }

    /** (re)allocates {@code bytes} for the buffer bound as {@code target}, contents undefined (orphaning) */
    public static void allocateDirect(Target target, long bytes, Usage usage) {
        GL15C.glBufferData(target.gl, bytes, usage.gl);
    }

    /** writes {@code data} into the buffer bound as {@code target} at {@code offset} */
    public static void updateDirect(Target target, long offset, ByteBuffer data) {
        GL15C.glBufferSubData(target.gl, offset, data);
    }

    /** {@code size} bytes of {@code buffer} from {@code offset} as uniform block binding {@code binding} */
    public static void bindUniformRange(int binding, int buffer, long offset, long size) {
        GL30C.glBindBufferRange(GL31C.GL_UNIFORM_BUFFER, binding, buffer, offset, size);
    }

    /** nothing on uniform block binding {@code binding} */
    public static void unbindUniform(int binding) {
        GL30C.glBindBufferBase(GL31C.GL_UNIFORM_BUFFER, binding, 0);
    }
}
