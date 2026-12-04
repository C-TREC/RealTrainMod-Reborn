package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.lwjgl.system.MemoryUtil;

import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.DoubleBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayList;

/**
 * port: the client vertex arrays and buffer objects of fixed-function GL, on the legacy GL layer: {@code gl*Pointer},
 * {@code glEnable/DisableClientState}, {@code glPush/PopClientAttrib}, {@code glDrawArrays}, {@code glDrawElements}
 * ({@link GL11}), {@code glClientActiveTexture} ({@link GL13}) and the GL15 buffer objects ({@link GL15}). None of it
 * is usable in the 1.20.1 core profile (the client-array calls have no function there: LWJGL3 aborted the JVM, see
 * {@link GL13}); the CR400AF-2001 JS pack (26.11.14) draws its gangway bellows, pantograph / lower tube meshes and LED
 * scroller this way from Groovy classes it compiles (FloatBuffers, a VBO with an element buffer, display lists).
 * <p>
 * Buffer objects are CPU-side byte stores with names of their own, never GL buffers (binding a real element buffer
 * would change the vertex array object Minecraft has bound). A pointer names client memory (a direct NIO buffer, read
 * at draw time as GL did) or, while a buffer is bound to GL_ARRAY_BUFFER, an offset into that buffer. A draw reads the
 * enabled arrays and feeds the vertices into a {@link LegacyGL.Mesh} like glBegin / glEnd, so display-list compilation,
 * GL_SELECT picking, the translucent pass and Iris treat it like immediate geometry; disabled arrays leave the current
 * colour / normal / texture coordinate. Texture coordinates are read for unit 0 only (the lightmap unit's array is
 * ignored: the current lightmap applies, as for every legacy draw). A draw that would read outside its data (a pointer
 * past the end of its buffer, an unknown buffer, a raw client address without a buffer) throws before anything is drawn
 * (a script error, reported once). Render thread only.
 */
@Environment(EnvType.CLIENT)
public final class LegacyClientArrays {
    private LegacyClientArrays() {
    }

    /** the arrays drawn ({@link #pointer} targets) */
    static final int VERTEX = 0, NORMAL = 1, COLOR = 2, TEXCOORD = 3;
    private static final int GL_ARRAY_BUFFER = 0x8892, GL_ELEMENT_ARRAY_BUFFER = 0x8893;
    private static final int GL_TEXTURE0 = 0x84C0;
    private static final int MAX_CLIENT_ATTRIB_STACK = 16;

    /** one array: GL's pointer state of it */
    private static final class Pointer {
        boolean enabled;
        int size, type = GL11.GL_FLOAT, stride;
        /** the buffer bound to GL_ARRAY_BUFFER when the pointer was set (0: client memory) */
        int buffer;
        long offset;
        /** client memory from the pointer on (native order); {@code keep} holds the script's buffer reachable */
        ByteBuffer client;
        Buffer keep;

        Pointer(int size) {
            this.size = size;
        }

        Pointer copy() {
            Pointer p = new Pointer(this.size);
            p.enabled = this.enabled;
            p.type = this.type;
            p.stride = this.stride;
            p.buffer = this.buffer;
            p.offset = this.offset;
            p.client = this.client;
            p.keep = this.keep;
            return p;
        }
    }

    /** the client vertex-array state (what GL_CLIENT_VERTEX_ARRAY_BIT saves) */
    private static final class ArrayState {
        final Pointer[] arrays;
        int clientActiveTexture = GL_TEXTURE0;
        int arrayBinding, elementBinding;

        ArrayState() {
            this.arrays = new Pointer[]{new Pointer(4), new Pointer(3), new Pointer(4), new Pointer(4)};
        }

        ArrayState(ArrayState o) {
            this.arrays = new Pointer[4];
            for (int i = 0; i < 4; i++) this.arrays[i] = o.arrays[i].copy();
            this.clientActiveTexture = o.clientActiveTexture;
            this.arrayBinding = o.arrayBinding;
            this.elementBinding = o.elementBinding;
        }
    }

    private static ArrayState cur = new ArrayState();
    /** glPushClientAttrib entries; null = pushed without GL_CLIENT_VERTEX_ARRAY_BIT (nothing to restore here) */
    private static final ArrayList<ArrayState> STACK = new ArrayList<>();

    /** a buffer object */
    private static final class Store {
        ByteBuffer data = ByteBuffer.allocate(0).order(ByteOrder.nativeOrder());
        int usage = GL15.GL_STATIC_DRAW;
    }

    private static final Int2ObjectOpenHashMap<Store> BUFFERS = new Int2ObjectOpenHashMap<>();
    private static int nextBuffer = 1;

    // ------------------------------------------------------------------ buffer objects

    static int genBuffer() {
        while (BUFFERS.containsKey(nextBuffer) || nextBuffer <= 0) nextBuffer = nextBuffer <= 0 ? 1 : nextBuffer + 1;
        int id = nextBuffer++;
        BUFFERS.put(id, new Store());
        return id;
    }

    static void deleteBuffer(int id) {
        if (id == 0 || BUFFERS.remove(id) == null) return;
        // GL: a deleted buffer that is bound becomes unbound (the pointers keep its name; a draw from it fails)
        if (cur.arrayBinding == id) cur.arrayBinding = 0;
        if (cur.elementBinding == id) cur.elementBinding = 0;
    }

    static boolean isBuffer(int id) {
        return id != 0 && BUFFERS.containsKey(id);
    }

    static void bindBuffer(int target, int id) {
        // compatibility profile: binding an unused name creates the buffer
        if (id != 0 && !BUFFERS.containsKey(id)) BUFFERS.put(id, new Store());
        if (target == GL_ARRAY_BUFFER) cur.arrayBinding = id;
        else if (target == GL_ELEMENT_ARRAY_BUFFER) cur.elementBinding = id;
    }

    static int binding(int target) {
        return target == GL_ARRAY_BUFFER ? cur.arrayBinding : target == GL_ELEMENT_ARRAY_BUFFER ? cur.elementBinding : 0;
    }

    private static Store bound(int target) {
        int id = binding(target);
        Store s = id == 0 ? null : BUFFERS.get(id);
        if (s == null) throw new IllegalStateException("no buffer bound to target 0x" + Integer.toHexString(target));
        return s;
    }

    /** glBufferData with a size: new zeroed storage */
    static void bufferData(int target, long size, int usage) {
        if (size < 0 || size > Integer.MAX_VALUE) throw new IllegalArgumentException("buffer size " + size);
        Store s = bound(target);
        s.data = ByteBuffer.allocate((int) size).order(ByteOrder.nativeOrder());
        s.usage = usage;
    }

    /** glBufferData with data: a copy of the remaining elements of {@code data} */
    static void bufferData(int target, Buffer data, int usage) {
        ByteBuffer bytes = remainingBytes(data);
        Store s = bound(target);
        ByteBuffer copy = ByteBuffer.allocate(bytes.remaining()).order(ByteOrder.nativeOrder());
        copy.put(0, bytes, bytes.position(), bytes.remaining());
        s.data = copy;
        s.usage = usage;
    }

    static void bufferSubData(int target, long offset, Buffer data) {
        ByteBuffer bytes = remainingBytes(data);
        Store s = bound(target);
        if (offset < 0 || offset + bytes.remaining() > s.data.capacity()) {
            throw new IndexOutOfBoundsException("glBufferSubData " + offset + " + " + bytes.remaining() + " outside a buffer of " + s.data.capacity());
        }
        s.data.put((int) offset, bytes, bytes.position(), bytes.remaining());
    }

    static void getBufferSubData(int target, long offset, Buffer out) {
        Store s = bound(target);
        int shift = shift(out), n = out.remaining() << shift;
        if (offset < 0 || offset + n > s.data.capacity()) {
            throw new IndexOutOfBoundsException("glGetBufferSubData " + offset + " + " + n + " outside a buffer of " + s.data.capacity());
        }
        ByteBuffer src = s.data.slice((int) offset, n).order(ByteOrder.nativeOrder());
        if (out instanceof ByteBuffer b) b.put(b.position(), src, 0, n);
        else if (out instanceof ShortBuffer b) b.put(b.position(), src.asShortBuffer(), 0, b.remaining());
        else if (out instanceof IntBuffer b) b.put(b.position(), src.asIntBuffer(), 0, b.remaining());
        else if (out instanceof FloatBuffer b) b.put(b.position(), src.asFloatBuffer(), 0, b.remaining());
        else if (out instanceof LongBuffer b) b.put(b.position(), src.asLongBuffer(), 0, b.remaining());
        else if (out instanceof DoubleBuffer b) b.put(b.position(), src.asDoubleBuffer(), 0, b.remaining());
    }

    static int bufferParameter(int target, int pname) {
        Store s = bound(target);
        return switch (pname) {
            case GL15.GL_BUFFER_SIZE -> s.data.capacity();
            case GL15.GL_BUFFER_USAGE -> s.usage;
            case GL15.GL_BUFFER_ACCESS -> GL15.GL_READ_WRITE;
            default -> 0;
        };
    }

    /** glMapBuffer: the storage itself (writes go straight into the buffer) */
    static ByteBuffer mapBuffer(int target) {
        return bound(target).data.duplicate().clear().order(ByteOrder.nativeOrder());
    }

    // ------------------------------------------------------------------ client state

    static void clientActiveTexture(int texture) {
        cur.clientActiveTexture = texture;
    }

    static int clientActiveTexture() {
        return cur.clientActiveTexture;
    }

    /** glEnable/DisableClientState; arrays the layer does not draw (index, edge flag, fog ...) are ignored */
    static void clientState(int cap, boolean enable) {
        int a = arrayOf(cap);
        if (a >= 0) cur.arrays[a].enabled = enable;
    }

    static boolean isClientState(int cap) {
        int a = arrayOf(cap);
        return a >= 0 && cur.arrays[a].enabled;
    }

    static boolean isClientArrayCap(int cap) {
        return cap == GL11.GL_VERTEX_ARRAY || cap == GL11.GL_NORMAL_ARRAY || cap == GL11.GL_COLOR_ARRAY || cap == GL11.GL_TEXTURE_COORD_ARRAY;
    }

    /** the array of a client-state cap; -1 = not drawn (texture coordinates of units other than 0 included) */
    private static int arrayOf(int cap) {
        return switch (cap) {
            case GL11.GL_VERTEX_ARRAY -> VERTEX;
            case GL11.GL_NORMAL_ARRAY -> NORMAL;
            case GL11.GL_COLOR_ARRAY -> COLOR;
            case GL11.GL_TEXTURE_COORD_ARRAY -> cur.clientActiveTexture == GL_TEXTURE0 ? TEXCOORD : -1;
            default -> -1;
        };
    }

    static void pushClientAttrib(int mask) {
        if (STACK.size() >= MAX_CLIENT_ATTRIB_STACK) return; // GL_STACK_OVERFLOW: nothing pushed
        STACK.add((mask & GL11.GL_CLIENT_VERTEX_ARRAY_BIT) != 0 ? new ArrayState(cur) : null);
    }

    static void popClientAttrib() {
        if (STACK.isEmpty()) return; // GL_STACK_UNDERFLOW
        ArrayState s = STACK.remove(STACK.size() - 1);
        if (s != null) cur = s;
    }

    static int clientAttribStackDepth() {
        return STACK.size();
    }

    // ------------------------------------------------------------------ pointers

    /** a pointer into client memory: {@code data} from its position on (LWJGL2 / LWJGL3 Buffer forms) */
    static void pointer(int array, int size, int type, int stride, Buffer data) {
        Pointer p = target(array);
        if (p == null) return;
        ByteBuffer view;
        if (data instanceof ByteBuffer b) {
            view = b.duplicate().clear().position(b.position()).slice().order(ByteOrder.nativeOrder());
        } else {
            if (!data.isDirect()) throw new IllegalArgumentException(data.getClass().getSimpleName() + " is not direct");
            // GL reads from the pointer on, not bounded by the buffer's limit
            view = MemoryUtil.memByteBuffer(MemoryUtil.memAddress(data), (data.capacity() - data.position()) << shift(data))
                    .order(ByteOrder.nativeOrder());
        }
        set(p, size, type, stride);
        p.buffer = 0;
        p.offset = 0;
        p.client = view;
        p.keep = data;
    }

    /** a pointer as an offset: into the buffer bound to GL_ARRAY_BUFFER (without one, a raw address: not supported) */
    static void pointer(int array, int size, int type, int stride, long offset) {
        Pointer p = target(array);
        if (p == null) return;
        set(p, size, type, stride);
        p.buffer = cur.arrayBinding;
        p.offset = offset;
        p.client = null;
        p.keep = null;
    }

    private static Pointer target(int array) {
        if (array == TEXCOORD && cur.clientActiveTexture != GL_TEXTURE0) return null; // lightmap unit: ignored
        return cur.arrays[array];
    }

    private static void set(Pointer p, int size, int type, int stride) {
        if (size < 1 || size > 4 || stride < 0 || typeSize(type) == 0) {
            throw new IllegalArgumentException("pointer size " + size + " type 0x" + Integer.toHexString(type) + " stride " + stride);
        }
        p.size = size;
        p.type = type;
        p.stride = stride;
    }

    // ------------------------------------------------------------------ draws

    private static final ByteBuffer[] SRC = new ByteBuffer[4];
    private static final int[] BASE = new int[4], STRIDE = new int[4];
    private static int[] scratch = new int[256];

    static void drawArrays(int mode, int first, int count) {
        if (count <= 0) return;
        if (first < 0) throw new IllegalArgumentException("glDrawArrays first " + first);
        draw(mode, null, first, count, first + count - 1);
    }

    /** glDrawElements from client memory: the remaining indices of {@code indices} (unsigned) */
    static void drawElements(int mode, Buffer indices) {
        int n = indices.remaining(), p = indices.position();
        int[] idx = scratch(n);
        if (indices instanceof IntBuffer b) {
            for (int i = 0; i < n; i++) idx[i] = b.get(p + i);
        } else if (indices instanceof ShortBuffer b) {
            for (int i = 0; i < n; i++) idx[i] = b.get(p + i) & 0xFFFF;
        } else if (indices instanceof ByteBuffer b) {
            for (int i = 0; i < n; i++) idx[i] = b.get(p + i) & 0xFF;
        } else {
            throw new IllegalArgumentException("unsupported index buffer " + indices.getClass().getName());
        }
        drawIndexed(mode, idx, n);
    }

    /** glDrawElements with {@code count} indices of {@code type} from client memory ({@code data} from its position) */
    static void drawElements(int mode, int count, int type, ByteBuffer data) {
        ByteBuffer b = data.duplicate().order(ByteOrder.nativeOrder());
        drawIndexed(mode, readIndices(b, b.position(), count, type), count);
    }

    /** glDrawElements with an offset into the buffer bound to GL_ELEMENT_ARRAY_BUFFER */
    static void drawElements(int mode, int count, int type, long offset) {
        if (count <= 0) return;
        Store s = cur.elementBinding == 0 ? null : BUFFERS.get(cur.elementBinding);
        if (s == null) throw new IllegalStateException("glDrawElements with an index offset and no element buffer bound");
        if (offset < 0 || offset > Integer.MAX_VALUE) throw new IndexOutOfBoundsException("index offset " + offset);
        drawIndexed(mode, readIndices(s.data, (int) offset, count, type), count);
    }

    private static int[] readIndices(ByteBuffer b, int at, int count, int type) {
        int size = switch (type) {
            case GL11.GL_UNSIGNED_INT -> 4;
            case GL11.GL_UNSIGNED_SHORT -> 2;
            case GL11.GL_UNSIGNED_BYTE -> 1;
            default -> throw new IllegalArgumentException("index type 0x" + Integer.toHexString(type));
        };
        if (count < 0 || (long) at + (long) count * size > b.limit()) {
            throw new IndexOutOfBoundsException(count + " indices from " + at + " outside " + b.limit() + " bytes");
        }
        int[] idx = scratch(count);
        for (int i = 0; i < count; i++) {
            int o = at + i * size;
            idx[i] = size == 4 ? b.getInt(o) : size == 2 ? b.getShort(o) & 0xFFFF : b.get(o) & 0xFF;
        }
        return idx;
    }

    private static int[] scratch(int n) {
        if (scratch.length < n) scratch = new int[Math.max(n, scratch.length * 2)];
        return scratch;
    }

    private static void drawIndexed(int mode, int[] idx, int count) {
        if (count <= 0) return;
        int max = 0;
        for (int i = 0; i < count; i++) {
            if (idx[i] < 0) throw new IndexOutOfBoundsException("vertex index " + Integer.toUnsignedString(idx[i]));
            if (idx[i] > max) max = idx[i];
        }
        draw(mode, idx, 0, count, max);
    }

    /**
     * reads the enabled arrays for {@code count} vertices (indices {@code idx}, or first .. first + count - 1) into a
     * mesh; every source is resolved and bounds-checked before the mesh is begun (an exception inside would leave the
     * shared vertex builder open)
     */
    private static void draw(int mode, int[] idx, int first, int count, int maxIndex) {
        ArrayState s = cur;
        if (!s.arrays[VERTEX].enabled) return; // GL draws nothing without a vertex array
        for (int a = 0; a < 4; a++) {
            Pointer p = s.arrays[a];
            if (!p.enabled) {
                SRC[a] = null;
                continue;
            }
            int comps = a == NORMAL ? 3 : p.size, elem = typeSize(p.type);
            int stride = p.stride != 0 ? p.stride : comps * elem;
            ByteBuffer src;
            long base;
            if (p.client != null) {
                src = p.client;
                base = 0;
            } else {
                Store st = p.buffer == 0 ? null : BUFFERS.get(p.buffer);
                if (st == null) {
                    throw new IllegalStateException(p.buffer == 0
                            ? "array pointer is a raw client address (no buffer was bound): not supported"
                            : "array pointer names deleted buffer " + p.buffer);
                }
                src = st.data;
                base = p.offset;
            }
            long end = base + (long) maxIndex * stride + (long) comps * elem;
            if (base < 0 || end > src.capacity()) {
                throw new IndexOutOfBoundsException("vertex " + maxIndex + " of an array reads up to byte " + end + " of " + src.capacity());
            }
            SRC[a] = src;
            BASE[a] = (int) base;
            STRIDE[a] = stride;
        }
        Pointer tp = s.arrays[TEXCOORD], cp = s.arrays[COLOR], np = s.arrays[NORMAL], vp = s.arrays[VERTEX];
        ByteBuffer ts = SRC[TEXCOORD], cs = SRC[COLOR], ns = SRC[NORMAL], vs = SRC[VERTEX];
        int te = typeSize(tp.type), ce = typeSize(cp.type), ne = typeSize(np.type), ve = typeSize(vp.type);
        LegacyGL.Mesh mesh = LegacyGL.beginImmediate(mode);
        for (int k = 0; k < count; k++) {
            int i = idx != null ? idx[k] : first + k;
            if (ts != null) {
                int o = BASE[TEXCOORD] + i * STRIDE[TEXCOORD];
                mesh.tex(read(ts, o, tp.type, false), tp.size > 1 ? read(ts, o + te, tp.type, false) : 0.0F);
            }
            if (cs != null) {
                int o = BASE[COLOR] + i * STRIDE[COLOR];
                mesh.color(colour(read(cs, o, cp.type, true)), colour(read(cs, o + ce, cp.type, true)),
                        colour(read(cs, o + 2 * ce, cp.type, true)), cp.size > 3 ? colour(read(cs, o + 3 * ce, cp.type, true)) : 255);
            }
            if (ns != null) {
                int o = BASE[NORMAL] + i * STRIDE[NORMAL];
                mesh.normal(read(ns, o, np.type, true), read(ns, o + ne, np.type, true), read(ns, o + 2 * ne, np.type, true));
            }
            int o = BASE[VERTEX] + i * STRIDE[VERTEX];
            float x = read(vs, o, vp.type, false), y = vp.size > 1 ? read(vs, o + ve, vp.type, false) : 0.0F;
            float z = vp.size > 2 ? read(vs, o + 2 * ve, vp.type, false) : 0.0F;
            if (vp.size > 3) {
                float w = read(vs, o + 3 * ve, vp.type, false);
                if (w != 0.0F && w != 1.0F) {
                    x /= w;
                    y /= w;
                    z /= w;
                }
            }
            mesh.vertex(x, y, z);
        }
        for (int a = 0; a < 4; a++) SRC[a] = null; // keeps no script buffer reachable
        mesh.end();
    }

    private static int colour(float c) {
        return Math.max(0, Math.min(255, Math.round(c * 255.0F)));
    }

    /** one component; {@code normalized}: integer types map to [0, 1] (unsigned) / [-1, 1] (signed) as GL does */
    private static float read(ByteBuffer b, int at, int type, boolean normalized) {
        return switch (type) {
            case GL11.GL_FLOAT -> b.getFloat(at);
            case GL11.GL_DOUBLE -> (float) b.getDouble(at);
            case GL11.GL_UNSIGNED_BYTE -> normalized ? (b.get(at) & 0xFF) / 255.0F : b.get(at) & 0xFF;
            case GL11.GL_BYTE -> normalized ? Math.max(-1.0F, b.get(at) / 127.0F) : b.get(at);
            case GL11.GL_UNSIGNED_SHORT -> normalized ? (b.getShort(at) & 0xFFFF) / 65535.0F : b.getShort(at) & 0xFFFF;
            case GL11.GL_SHORT -> normalized ? Math.max(-1.0F, b.getShort(at) / 32767.0F) : b.getShort(at);
            case GL11.GL_UNSIGNED_INT -> normalized ? (float) ((b.getInt(at) & 0xFFFFFFFFL) / 4294967295.0) : (float) (b.getInt(at) & 0xFFFFFFFFL);
            case GL11.GL_INT -> normalized ? Math.max(-1.0F, (float) (b.getInt(at) / 2147483647.0)) : b.getInt(at);
            default -> 0.0F;
        };
    }

    private static int typeSize(int type) {
        return switch (type) {
            case GL11.GL_BYTE, GL11.GL_UNSIGNED_BYTE -> 1;
            case GL11.GL_SHORT, GL11.GL_UNSIGNED_SHORT -> 2;
            case GL11.GL_INT, GL11.GL_UNSIGNED_INT, GL11.GL_FLOAT -> 4;
            case GL11.GL_DOUBLE -> 8;
            default -> 0;
        };
    }

    /** log2 of the element size of an NIO buffer */
    private static int shift(Buffer b) {
        if (b instanceof ByteBuffer) return 0;
        if (b instanceof ShortBuffer) return 1;
        if (b instanceof IntBuffer || b instanceof FloatBuffer) return 2;
        if (b instanceof LongBuffer || b instanceof DoubleBuffer) return 3;
        throw new IllegalArgumentException("unsupported buffer " + b.getClass().getName());
    }

    /** the remaining elements of {@code data} as native-order bytes (a view for direct buffers, else a copy) */
    private static ByteBuffer remainingBytes(Buffer data) {
        if (data instanceof ByteBuffer b) return b.slice().order(ByteOrder.nativeOrder());
        int n = data.remaining() << shift(data);
        if (data.isDirect()) return MemoryUtil.memByteBuffer(MemoryUtil.memAddress(data), n).order(ByteOrder.nativeOrder());
        ByteBuffer out = ByteBuffer.allocate(n).order(ByteOrder.nativeOrder());
        if (data instanceof ShortBuffer b) out.asShortBuffer().put(b.duplicate());
        else if (data instanceof IntBuffer b) out.asIntBuffer().put(b.duplicate());
        else if (data instanceof FloatBuffer b) out.asFloatBuffer().put(b.duplicate());
        else if (data instanceof LongBuffer b) out.asLongBuffer().put(b.duplicate());
        else if (data instanceof DoubleBuffer b) out.asDoubleBuffer().put(b.duplicate());
        return out;
    }
}
