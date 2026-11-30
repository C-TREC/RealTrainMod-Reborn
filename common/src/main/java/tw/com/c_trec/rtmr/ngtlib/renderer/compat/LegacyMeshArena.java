package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL32C;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Shared GPU storage for display-list geometry (high-poly trains: hundreds of small part meshes per car and frame).
 * <p>
 * A vanilla {@code VertexBuffer} per mesh means one vertex array object per mesh, and the driver cost of switching
 * vertex arrays before every draw was about as large as the draws themselves. Meshes of the {@code NEW_ENTITY}
 * format with sequential indices (everything a display list records) are instead copied into large buffers that
 * share one vertex array each; a draw is then {@code glDrawArrays(mode, first, count)} - or for quads
 * {@code glDrawElementsBaseVertex} with the vanilla shared quad index buffer - and the vertex array is only bound
 * when it is not current already.
 * <p>
 * The picture is the same: same vertex data, same primitives in the same order, same index pattern (vanilla draws
 * these meshes with its sequential index buffers, i.e. identity indices or the quad pattern 0 1 2 2 3 0).
 * Render thread only.
 */
@Environment(EnvType.CLIENT)
final class LegacyMeshArena {
    private LegacyMeshArena() {
    }

    private static final VertexFormat FORMAT = DefaultVertexFormat.NEW_ENTITY;
    private static final int STRIDE = FORMAT.getVertexSize();
    /** vertices per chunk (32 MiB of NEW_ENTITY vertices) */
    private static final int CHUNK_VERTICES = (32 << 20) / STRIDE;
    private static final List<Chunk> CHUNKS = new ArrayList<>();

    /** the vertex array object last bound through GlStateManager (GlStateManagerVaoMixin), -1 = unknown */
    static int currentVao = -1;

    /** statistics */
    static int ranges, rangeDraws, vaoBinds;
    /** statistics: GL draw calls that drew arena ranges (one per range draw, one per multi draw indirect / instanced call of LegacyGL.Batch) */
    static int rangeCalls;

    static String stats() {
        return CHUNKS.size() + " chunks, " + ranges + " meshes, " + rangeDraws + " draws, " + vaoBinds + " vertex array binds, "
                + streamDraws + " streamed, " + streamOrphans + " orphans";
    }

    static int chunkCount() {
        return CHUNKS.size();
    }

    // ---- LegacyGL.Batch: draws of static arena ranges recorded and drawn later by glMultiDraw*Indirect

    /** a range of a static arena chunk (not the streaming buffer, whose storage is reused) */
    static boolean batchable(GpuMesh m) {
        return m instanceof Range r && r.chunk != stream;
    }

    /** a range of the streaming buffer (immediate geometry: its storage is reused for the next immediate draws) */
    static boolean streamed(GpuMesh m) {
        return m instanceof Range r && r.chunk == stream;
    }

    static Object chunkOf(GpuMesh m) {
        return ((Range) m).chunk;
    }

    /** {glMode, elements (quads: 1), first vertex, vertex count or index count} of a {@link #batchable} range */
    static void batchInfo(GpuMesh m, int[] out, int o) {
        Range r = (Range) m;
        out[o] = r.mode.asGLMode;
        boolean quads = r.mode == VertexFormat.Mode.QUADS;
        out[o + 1] = quads ? 1 : 0;
        out[o + 2] = r.first;
        out[o + 3] = quads ? r.indexCount : r.count;
    }

    static void bindChunk(Object chunk) {
        ((Chunk) chunk).bind();
    }

    /** as Range#draw for quads: the shared quad index buffer on the chunk's vertex array (bound), its index type */
    static int quadIndexType(Object c, int indexCount) {
        Chunk chunk = (Chunk) c;
        RenderSystem.AutoStorageIndexBuffer seq = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
        if (!chunk.quadIndexBound || !seq.hasStorage(indexCount)) {
            seq.bind(indexCount);
            chunk.quadIndexBound = true;
        }
        return seq.type().asGLType;
    }

    /** statistics: {@code n} range draws made by {@code calls} GL draw calls (LegacyGL.Batch) */
    static void countDraws(int n, int calls) {
        rangeDraws += n;
        rangeCalls += calls;
    }

    private static final class Chunk {
        final int vao, vbo;
        /** free vertex ranges: start -> length */
        final TreeMap<Integer, Integer> free = new TreeMap<>();
        boolean quadIndexBound;

        final int capacity;

        Chunk() {
            this(CHUNK_VERTICES, GL15C.GL_STATIC_DRAW);
        }

        Chunk(int capacity, int usage) {
            this.capacity = capacity;
            this.vao = GlStateManager._glGenVertexArrays();
            this.vbo = GlStateManager._glGenBuffers();
            BufferUploader.invalidate();
            GlStateManager._glBindVertexArray(this.vao);
            GlStateManager._glBindBuffer(GL15C.GL_ARRAY_BUFFER, this.vbo);
            GL15C.glBufferData(GL15C.GL_ARRAY_BUFFER, (long) capacity * STRIDE, usage);
            FORMAT.setupBufferState();
            this.free.put(0, capacity);
        }

        int alloc(int n) {
            for (Map.Entry<Integer, Integer> e : this.free.entrySet()) {
                int len = e.getValue();
                if (len >= n) {
                    int start = e.getKey();
                    this.free.remove(start);
                    if (len > n) this.free.put(start + n, len - n);
                    return start;
                }
            }
            return -1;
        }

        void release(int start, int n) {
            Map.Entry<Integer, Integer> lo = this.free.floorEntry(start);
            if (lo != null && lo.getKey() + lo.getValue() == start) {
                start = lo.getKey();
                n += lo.getValue();
                this.free.remove(start);
            }
            Integer hiLen = this.free.get(start + n);
            if (hiLen != null) {
                this.free.remove(start + n);
                n += hiLen;
            }
            this.free.put(start, n);
        }

        void bind() {
            if (currentVao != this.vao) {
                BufferUploader.invalidate(); // as VertexBuffer#bind
                vaoBinds++;
                GlStateManager._glBindVertexArray(this.vao);
            }
        }
    }

    /**
     * Copies {@code rendered} into an arena chunk. Returns null (and leaves {@code rendered} untouched) when the mesh
     * is not eligible; otherwise {@code rendered} is released.
     */
    static GpuMesh upload(BufferBuilder.RenderedBuffer rendered, boolean release) {
        BufferBuilder.DrawState ds = rendered.drawState();
        VertexFormat.Mode mode = ds.mode();
        if (ds.format() != FORMAT || ds.indexOnly() || !ds.sequentialIndex() || mode == VertexFormat.Mode.LINES
                || mode == VertexFormat.Mode.LINE_STRIP) {
            return null;
        }
        int n = ds.vertexCount();
        if (n <= 0 || n > CHUNK_VERTICES) return null;
        ByteBuffer data = rendered.vertexBuffer();
        if (data.remaining() != n * STRIDE) return null;
        float[] bounds = GpuMesh.boundsOf(rendered);
        if (release) {
            Range r = put(data, n, ds.indexCount(), mode, bounds);
            rendered.release();
            return r;
        }
        return put(data, n, ds.indexCount(), mode, bounds);
    }

    /** NEW_ENTITY vertices per arena chunk: the most {@link #uploadRaw} takes */
    static final int MAX_VERTICES = CHUNK_VERTICES;

    /**
     * {@link #upload} of {@code n} NEW_ENTITY vertices of a QUADS or TRIANGLES mesh (sequential indices) given as
     * bytes (a direct buffer, from its position, {@code n} vertices long): display lists merged when compiled
     * ({@link ListCompiler}). The mesh is the same as {@link #upload} of a rendered buffer with these bytes.
     */
    static GpuMesh uploadRaw(ByteBuffer data, int n, VertexFormat.Mode mode) {
        if (n <= 0 || n > CHUNK_VERTICES || data.remaining() != n * STRIDE
                || (mode != VertexFormat.Mode.QUADS && mode != VertexFormat.Mode.TRIANGLES)) {
            throw new IllegalArgumentException("arena mesh " + mode + " " + n);
        }
        return put(data, n, mode == VertexFormat.Mode.QUADS ? n / 4 * 6 : n, mode, GpuMesh.boundsOf(data, n, STRIDE));
    }

    private static Range put(ByteBuffer data, int n, int indexCount, VertexFormat.Mode mode, float[] bounds) {
        Chunk chunk = null;
        int start = -1;
        for (Chunk c : CHUNKS) {
            start = c.alloc(n);
            if (start >= 0) {
                chunk = c;
                break;
            }
        }
        if (chunk == null) {
            chunk = new Chunk();
            CHUNKS.add(chunk);
            start = chunk.alloc(n);
        }
        GlStateManager._glBindBuffer(GL15C.GL_ARRAY_BUFFER, chunk.vbo);
        GL15C.glBufferSubData(GL15C.GL_ARRAY_BUFFER, (long) start * STRIDE, data);
        ranges++;
        return new Range(chunk, start, n, indexCount, mode, bounds);
    }

    // ---- immediate geometry (glBegin/glEnd, Tessellator.draw): appended to a streaming buffer instead of re-uploading
    // a VertexBuffer (glBufferData + three vertex array binds) per draw

    /** vertices of the streaming buffer (4 MiB) */
    private static final int STREAM_VERTICES = (4 << 20) / STRIDE;
    private static Chunk stream;
    private static int streamHead;
    static int streamDraws, streamOrphans;

    /**
     * Copies {@code rendered} behind the previous immediate meshes of the streaming buffer (orphaning its storage when
     * full, so the GPU never waits for data still in use) and returns it for one draw; null when not eligible
     * ({@code rendered} untouched), otherwise {@code rendered} is released.
     */
    static GpuMesh stream(BufferBuilder.RenderedBuffer rendered) {
        BufferBuilder.DrawState ds = rendered.drawState();
        VertexFormat.Mode mode = ds.mode();
        if (ds.format() != FORMAT || ds.indexOnly() || !ds.sequentialIndex() || mode == VertexFormat.Mode.LINES
                || mode == VertexFormat.Mode.LINE_STRIP) {
            return null;
        }
        int n = ds.vertexCount();
        if (n <= 0 || n > STREAM_VERTICES) return null;
        ByteBuffer data = rendered.vertexBuffer();
        if (data.remaining() != n * STRIDE) return null;
        float[] bounds = GpuMesh.boundsOf(rendered);
        if (stream == null) {
            stream = new Chunk(STREAM_VERTICES, GL15C.GL_STREAM_DRAW);
            streamHead = 0;
        }
        GlStateManager._glBindBuffer(GL15C.GL_ARRAY_BUFFER, stream.vbo);
        if (streamHead + n > STREAM_VERTICES) {
            GL15C.glBufferData(GL15C.GL_ARRAY_BUFFER, (long) STREAM_VERTICES * STRIDE, GL15C.GL_STREAM_DRAW); // orphan
            streamHead = 0;
            streamOrphans++;
        }
        GL15C.glBufferSubData(GL15C.GL_ARRAY_BUFFER, (long) streamHead * STRIDE, data);
        rendered.release();
        Range r = new Range(stream, streamHead, n, ds.indexCount(), mode, bounds);
        streamHead += n;
        streamDraws++;
        return r;
    }

    private static final class Range implements GpuMesh {
        final Chunk chunk;
        final int first, count, indexCount;
        final VertexFormat.Mode mode;
        final float[] bounds;
        boolean closed;

        Range(Chunk chunk, int first, int count, int indexCount, VertexFormat.Mode mode, float[] bounds) {
            this.bounds = bounds;
            this.chunk = chunk;
            this.first = first;
            this.count = count;
            this.indexCount = indexCount;
            this.mode = mode;
        }

        @Override
        public void bind() {
            this.chunk.bind();
        }

        @Override
        public void draw() {
            rangeDraws++;
            rangeCalls++;
            if (this.mode == VertexFormat.Mode.QUADS) {
                // vanilla: glDrawElements(GL_TRIANGLES, n / 4 * 6, type, 0) with the shared quad index buffer
                RenderSystem.AutoStorageIndexBuffer seq = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS);
                if (!this.chunk.quadIndexBound || !seq.hasStorage(this.indexCount)) {
                    seq.bind(this.indexCount); // element array binding of this chunk's vertex array
                    this.chunk.quadIndexBound = true;
                }
                GL32C.glDrawElementsBaseVertex(this.mode.asGLMode, this.indexCount, seq.type().asGLType, 0L, this.first);
            } else {
                // vanilla: glDrawElements(mode, n, type, 0) with identity indices 0..n-1
                GL11C.glDrawArrays(this.mode.asGLMode, this.first, this.count);
            }
        }

        @Override
        public void close() {
            if (!this.closed && !this.view) {
                // pending batched draws may still name this range: drawn before it can be handed out again
                if (RenderSystem.isOnRenderThread()) LegacyGL.flushBatch();
                this.closed = true;
                this.chunk.release(this.first, this.count);
            }
        }

        /** a {@link #sub} range: draws part of another range, owns nothing */
        boolean view;
        /** the range a {@link #view} draws part of */
        Range parent;

        @Override
        public boolean live() {
            return !this.closed && (this.parent == null || this.parent.live());
        }

        @Override
        public GpuMesh sub(int first, int count) {
            if (first < 0 || count <= 0 || first + count > this.count) return null;
            int prim = this.mode == VertexFormat.Mode.QUADS ? 4 : this.mode == VertexFormat.Mode.TRIANGLES ? 3 : 0;
            if (prim == 0 || first % prim != 0 || count % prim != 0) return null;
            Range r = new Range(this.chunk, this.first + first, count, prim == 4 ? count / 4 * 6 : count, this.mode, null);
            r.view = true;
            r.parent = this;
            return r;
        }

        @Override
        public float[] bounds() {
            return this.bounds;
        }
    }
}
