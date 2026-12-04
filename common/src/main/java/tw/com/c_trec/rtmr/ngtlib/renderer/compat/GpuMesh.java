package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Geometry uploaded to the GPU that {@link LegacyGL} draws: either a vanilla {@link VertexBuffer} (one vertex array
 * object per mesh) or a range of a shared {@link LegacyMeshArena} buffer (one vertex array object for many meshes, so
 * consecutive display-list draws do not switch vertex arrays). Both draw the same vertices with the same primitives in
 * the same order.
 */
@Environment(EnvType.CLIENT)
interface GpuMesh {
    /** make this mesh's vertex array current (may skip the GL call when it already is) */
    void bind();

    /** draw with the vertex array bound by {@link #bind} */
    void draw();

    void close();

    /**
     * port (perf, LegacyDrawRecorder): false once closed (its storage may hold other geometry since); a recorded draw of
     * a mesh that is no longer live is not replayed
     */
    default boolean live() {
        return true;
    }

    /**
     * object-space bounding box {minX, minY, minZ, maxX, maxY, maxZ} of a filled-primitive mesh (triangles / quads /
     * strips / fans), null when unknown or not such a mesh (no frustum test, see LegacyGL#draw)
     */
    default float[] bounds() {
        return null;
    }

    /**
     * a mesh drawing vertices {@code first} .. {@code first + count - 1} of this one (same primitive mode, whole
     * primitives), sharing its storage: closing it does nothing, no bounds. Null when this kind of mesh cannot do that.
     */
    default GpuMesh sub(int first, int count) {
        return null;
    }

    /**
     * port (perf, ReplayBake): the vertex format of a mesh whose vertices {@link #readVertices} can copy (sequential
     * QUADS / TRIANGLES); null = cannot
     */
    default VertexFormat bakeFormat() {
        return null;
    }

    default VertexFormat.Mode bakeMode() {
        return null;
    }

    /** vertices {@link #readVertices} copies */
    default int bakeCount() {
        return 0;
    }

    /** copies the {@link #bakeCount} vertices into {@code dst} from its position (render thread) */
    default void readVertices(ByteBuffer dst) {
        throw new UnsupportedOperationException();
    }

    /** glGetBufferSubData of {@code dst.remaining()} bytes of {@code vbo} from {@code offset} */
    static void readBuffer(int vbo, long offset, ByteBuffer dst) {
        com.mojang.blaze3d.platform.GlStateManager._glBindBuffer(org.lwjgl.opengl.GL31C.GL_COPY_READ_BUFFER, vbo);
        org.lwjgl.opengl.GL15C.glGetBufferSubData(org.lwjgl.opengl.GL31C.GL_COPY_READ_BUFFER, offset, dst);
        com.mojang.blaze3d.platform.GlStateManager._glBindBuffer(org.lwjgl.opengl.GL31C.GL_COPY_READ_BUFFER, 0);
    }

    /** {@link #bounds()} of the vertices of {@code rendered} (call before uploading / releasing it) */
    static float[] boundsOf(BufferBuilder.RenderedBuffer rendered) {
        BufferBuilder.DrawState ds = rendered.drawState();
        VertexFormat.Mode mode = ds.mode();
        // NEW_ENTITY, or Iris' extension of it (IrisVertexFormats.ENTITY: the same elements first, position at 0)
        if (!positionFirst(ds.format()) || ds.indexOnly() || (mode != VertexFormat.Mode.TRIANGLES
                && mode != VertexFormat.Mode.QUADS && mode != VertexFormat.Mode.TRIANGLE_STRIP && mode != VertexFormat.Mode.TRIANGLE_FAN)) {
            return null;
        }
        return boundsOf(rendered.vertexBuffer(), ds.vertexCount(), ds.format().getVertexSize());
    }

    /** the format starts with NEW_ENTITY's position element (3 floats at offset 0) */
    static boolean positionFirst(VertexFormat f) {
        if (f == DefaultVertexFormat.NEW_ENTITY) return true;
        return !f.getElements().isEmpty() && f.getElements().get(0) == DefaultVertexFormat.ELEMENT_POSITION;
    }

    /** {@link #bounds()} of {@code n} NEW_ENTITY vertices of {@code stride} bytes from the position of {@code data} */
    static float[] boundsOf(ByteBuffer data, int n, int stride) {
        ByteBuffer buf = data.duplicate().order(ByteOrder.nativeOrder());
        int base = buf.position();
        if (n <= 0 || buf.remaining() < n * stride) return null;
        float[] b = {Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY,
                Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY};
        for (int i = 0; i < n; ++i) {
            int o = base + i * stride; // Position = element 0 (3 floats)
            for (int k = 0; k < 3; ++k) {
                float v = buf.getFloat(o + 4 * k);
                if (!Float.isFinite(v)) return null;
                if (v < b[k]) b[k] = v;
                if (v > b[k + 3]) b[k + 3] = v;
            }
        }
        return b;
    }

    /** a vanilla VertexBuffer */
    final class Vb implements GpuMesh {
        final VertexBuffer vb;
        private final float[] bounds;
        /** what the vertices are (ReplayBake), null format = not readable (indexed, strips, lines ...) */
        private final VertexFormat format;
        private final VertexFormat.Mode mode;
        private final int count;

        Vb(VertexBuffer vb) {
            this(vb, null, null);
        }

        Vb(VertexBuffer vb, float[] bounds, BufferBuilder.DrawState ds) {
            this.vb = vb;
            this.bounds = bounds;
            boolean readable = ds != null && !ds.indexOnly() && ds.sequentialIndex() && positionFirst(ds.format())
                    && (ds.mode() == VertexFormat.Mode.QUADS || ds.mode() == VertexFormat.Mode.TRIANGLES) && ds.vertexCount() > 0;
            this.format = readable ? ds.format() : null;
            this.mode = readable ? ds.mode() : null;
            this.count = readable ? ds.vertexCount() : 0;
        }

        @Override
        public VertexFormat bakeFormat() {
            return this.closed ? null : this.format;
        }

        @Override
        public VertexFormat.Mode bakeMode() {
            return this.mode;
        }

        @Override
        public int bakeCount() {
            return this.count;
        }

        @Override
        public void readVertices(ByteBuffer dst) {
            int id = ((tw.com.c_trec.rtmr.mixin.client.VertexBufferAccessor) this.vb).rtm$getVertexBufferId();
            ByteBuffer d = dst.slice();
            d.limit(this.count * this.format.getVertexSize());
            readBuffer(id, 0L, d);
        }

        @Override
        public void bind() {
            this.vb.bind();
        }

        @Override
        public void draw() {
            this.vb.draw();
        }

        private boolean closed;

        @Override
        public void close() {
            this.closed = true;
            this.vb.close();
        }

        @Override
        public boolean live() {
            return !this.closed;
        }

        @Override
        public float[] bounds() {
            return this.bounds;
        }
    }
}
