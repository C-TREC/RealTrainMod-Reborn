package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.nio.ByteBuffer;
import java.nio.DoubleBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.nio.ShortBuffer;

/**
 * LWJGL2 {@code org.lwjgl.opengl.GL15} buffer objects for pack scripts (class alias) and the Groovy classes they compile
 * ({@code tw.com.c_trec.rtmr.compat.script.LegacyGroovyClassLoader}), on the legacy GL layer: CPU-side stores that the
 * client-array pointers of {@link GL11} read ({@link LegacyClientArrays}), never GL buffers. port: pack code used them
 * as vertex / element buffers for {@code glVertexPointer(..., offset)} / {@code glDrawElements(..., offset)}, which the
 * core profile cannot draw; a real buffer bound to GL_ELEMENT_ARRAY_BUFFER would also have changed the vertex array
 * object Minecraft had bound. Queries are not provided. LWJGL2 and LWJGL3 signatures.
 */
@Environment(EnvType.CLIENT)
public final class GL15 {
    private GL15() {
    }

    public static final int GL_FOG_COORD_SRC = 0x8450, GL_FOG_COORD = 0x8451, GL_CURRENT_FOG_COORD = 0x8453,
            GL_FOG_COORD_ARRAY_TYPE = 0x8454, GL_FOG_COORD_ARRAY_STRIDE = 0x8455, GL_FOG_COORD_ARRAY_POINTER = 0x8456,
            GL_FOG_COORD_ARRAY = 0x8457, GL_FOG_COORD_ARRAY_BUFFER_BINDING = 0x889D;
    public static final int GL_SRC0_RGB = 0x8580, GL_SRC1_RGB = 0x8581, GL_SRC2_RGB = 0x8582, GL_SRC0_ALPHA = 0x8588,
            GL_SRC1_ALPHA = 0x8589, GL_SRC2_ALPHA = 0x858A;
    public static final int GL_ARRAY_BUFFER = 0x8892, GL_ELEMENT_ARRAY_BUFFER = 0x8893, GL_ARRAY_BUFFER_BINDING = 0x8894,
            GL_ELEMENT_ARRAY_BUFFER_BINDING = 0x8895, GL_VERTEX_ARRAY_BUFFER_BINDING = 0x8896, GL_NORMAL_ARRAY_BUFFER_BINDING = 0x8897,
            GL_COLOR_ARRAY_BUFFER_BINDING = 0x8898, GL_INDEX_ARRAY_BUFFER_BINDING = 0x8899, GL_TEXTURE_COORD_ARRAY_BUFFER_BINDING = 0x889A,
            GL_EDGE_FLAG_ARRAY_BUFFER_BINDING = 0x889B, GL_SECONDARY_COLOR_ARRAY_BUFFER_BINDING = 0x889C,
            GL_FOG_COORDINATE_ARRAY_BUFFER_BINDING = 0x889D, GL_WEIGHT_ARRAY_BUFFER_BINDING = 0x889E,
            GL_VERTEX_ATTRIB_ARRAY_BUFFER_BINDING = 0x889F;
    public static final int GL_STREAM_DRAW = 0x88E0, GL_STREAM_READ = 0x88E1, GL_STREAM_COPY = 0x88E2, GL_STATIC_DRAW = 0x88E4,
            GL_STATIC_READ = 0x88E5, GL_STATIC_COPY = 0x88E6, GL_DYNAMIC_DRAW = 0x88E8, GL_DYNAMIC_READ = 0x88E9, GL_DYNAMIC_COPY = 0x88EA;
    public static final int GL_READ_ONLY = 0x88B8, GL_WRITE_ONLY = 0x88B9, GL_READ_WRITE = 0x88BA;
    public static final int GL_BUFFER_SIZE = 0x8764, GL_BUFFER_USAGE = 0x8765, GL_BUFFER_ACCESS = 0x88BB, GL_BUFFER_MAPPED = 0x88BC,
            GL_BUFFER_MAP_POINTER = 0x88BD;
    public static final int GL_SAMPLES_PASSED = 0x8914, GL_QUERY_COUNTER_BITS = 0x8864, GL_CURRENT_QUERY = 0x8865,
            GL_QUERY_RESULT = 0x8866, GL_QUERY_RESULT_AVAILABLE = 0x8867;

    // ---- names
    public static int glGenBuffers() { return LegacyClientArrays.genBuffer(); }
    public static void glGenBuffers(IntBuffer out) { for (int i = out.position(); i < out.limit(); i++) out.put(i, glGenBuffers()); }
    public static void glGenBuffers(int[] out) { for (int i = 0; i < out.length; i++) out[i] = glGenBuffers(); }
    public static void glDeleteBuffers(int buffer) { LegacyClientArrays.deleteBuffer(buffer); }
    public static void glDeleteBuffers(IntBuffer buffers) { for (int i = buffers.position(); i < buffers.limit(); i++) glDeleteBuffers(buffers.get(i)); }
    public static void glDeleteBuffers(int[] buffers) { for (int b : buffers) glDeleteBuffers(b); }
    public static boolean glIsBuffer(int buffer) { return LegacyClientArrays.isBuffer(buffer); }
    public static void glBindBuffer(int target, int buffer) { LegacyClientArrays.bindBuffer(target, buffer); }

    // ---- storage
    public static void glBufferData(int target, long size, int usage) { LegacyClientArrays.bufferData(target, size, usage); }
    public static void glBufferData(int target, ByteBuffer data, int usage) { LegacyClientArrays.bufferData(target, data, usage); }
    public static void glBufferData(int target, ShortBuffer data, int usage) { LegacyClientArrays.bufferData(target, data, usage); }
    public static void glBufferData(int target, IntBuffer data, int usage) { LegacyClientArrays.bufferData(target, data, usage); }
    public static void glBufferData(int target, FloatBuffer data, int usage) { LegacyClientArrays.bufferData(target, data, usage); }
    public static void glBufferData(int target, LongBuffer data, int usage) { LegacyClientArrays.bufferData(target, data, usage); }
    public static void glBufferData(int target, DoubleBuffer data, int usage) { LegacyClientArrays.bufferData(target, data, usage); }
    public static void glBufferData(int target, short[] data, int usage) { glBufferData(target, ShortBuffer.wrap(data), usage); }
    public static void glBufferData(int target, int[] data, int usage) { glBufferData(target, IntBuffer.wrap(data), usage); }
    public static void glBufferData(int target, float[] data, int usage) { glBufferData(target, FloatBuffer.wrap(data), usage); }
    public static void glBufferData(int target, long[] data, int usage) { glBufferData(target, LongBuffer.wrap(data), usage); }
    public static void glBufferData(int target, double[] data, int usage) { glBufferData(target, DoubleBuffer.wrap(data), usage); }

    public static void glBufferSubData(int target, long offset, ByteBuffer data) { LegacyClientArrays.bufferSubData(target, offset, data); }
    public static void glBufferSubData(int target, long offset, ShortBuffer data) { LegacyClientArrays.bufferSubData(target, offset, data); }
    public static void glBufferSubData(int target, long offset, IntBuffer data) { LegacyClientArrays.bufferSubData(target, offset, data); }
    public static void glBufferSubData(int target, long offset, FloatBuffer data) { LegacyClientArrays.bufferSubData(target, offset, data); }
    public static void glBufferSubData(int target, long offset, LongBuffer data) { LegacyClientArrays.bufferSubData(target, offset, data); }
    public static void glBufferSubData(int target, long offset, DoubleBuffer data) { LegacyClientArrays.bufferSubData(target, offset, data); }
    public static void glBufferSubData(int target, long offset, short[] data) { glBufferSubData(target, offset, ShortBuffer.wrap(data)); }
    public static void glBufferSubData(int target, long offset, int[] data) { glBufferSubData(target, offset, IntBuffer.wrap(data)); }
    public static void glBufferSubData(int target, long offset, float[] data) { glBufferSubData(target, offset, FloatBuffer.wrap(data)); }
    public static void glBufferSubData(int target, long offset, long[] data) { glBufferSubData(target, offset, LongBuffer.wrap(data)); }
    public static void glBufferSubData(int target, long offset, double[] data) { glBufferSubData(target, offset, DoubleBuffer.wrap(data)); }

    public static void glGetBufferSubData(int target, long offset, ByteBuffer out) { LegacyClientArrays.getBufferSubData(target, offset, out); }
    public static void glGetBufferSubData(int target, long offset, ShortBuffer out) { LegacyClientArrays.getBufferSubData(target, offset, out); }
    public static void glGetBufferSubData(int target, long offset, IntBuffer out) { LegacyClientArrays.getBufferSubData(target, offset, out); }
    public static void glGetBufferSubData(int target, long offset, FloatBuffer out) { LegacyClientArrays.getBufferSubData(target, offset, out); }
    public static void glGetBufferSubData(int target, long offset, LongBuffer out) { LegacyClientArrays.getBufferSubData(target, offset, out); }
    public static void glGetBufferSubData(int target, long offset, DoubleBuffer out) { LegacyClientArrays.getBufferSubData(target, offset, out); }

    public static int glGetBufferParameteri(int target, int pname) { return LegacyClientArrays.bufferParameter(target, pname); }
    public static void glGetBufferParameter(int target, int pname, IntBuffer out) { out.put(out.position(), glGetBufferParameteri(target, pname)); }
    public static void glGetBufferParameteriv(int target, int pname, IntBuffer out) { glGetBufferParameter(target, pname, out); }

    /** the storage itself: what is written into it is in the buffer (unmapping copies nothing) */
    public static ByteBuffer glMapBuffer(int target, int access) { return LegacyClientArrays.mapBuffer(target); }
    public static ByteBuffer glMapBuffer(int target, int access, ByteBuffer oldBuffer) { return glMapBuffer(target, access); }
    public static ByteBuffer glMapBuffer(int target, int access, long length, ByteBuffer oldBuffer) { return glMapBuffer(target, access); }
    public static boolean glUnmapBuffer(int target) { return true; }
}
