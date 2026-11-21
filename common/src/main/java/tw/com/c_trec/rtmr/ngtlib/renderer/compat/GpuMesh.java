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

    /** {@link #bounds()} of the vertices of {@code rendered} (call before uploading / releasing it) */
    static float[] boundsOf(BufferBuilder.RenderedBuffer rendered) {
        BufferBuilder.DrawState ds = rendered.drawState();
        VertexFormat.Mode mode = ds.mode();
        if (ds.format() != DefaultVertexFormat.NEW_ENTITY || ds.indexOnly() || (mode != VertexFormat.Mode.TRIANGLES
                && mode != VertexFormat.Mode.QUADS && mode != VertexFormat.Mode.TRIANGLE_STRIP && mode != VertexFormat.Mode.TRIANGLE_FAN)) {
            return null;
        }
        return boundsOf(rendered.vertexBuffer(), ds.vertexCount(), ds.format().getVertexSize());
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

        Vb(VertexBuffer vb) {
            this(vb, null);
        }

        Vb(VertexBuffer vb, float[] bounds) {
            this.vb = vb;
            this.bounds = bounds;
        }

        @Override
        public void bind() {
            this.vb.bind();
        }

        @Override
        public void draw() {
            this.vb.draw();
        }

        @Override
        public void close() {
            this.vb.close();
        }

        @Override
        public float[] bounds() {
            return this.bounds;
        }
    }

    /** benchmark only (-Drtm.perf.dual=true): arena range and own buffer of the same mesh, chosen per draw */
    final class Dual implements GpuMesh {
        final GpuMesh arena, own;

        Dual(GpuMesh arena, GpuMesh own) {
            this.arena = arena;
            this.own = own;
        }

        private GpuMesh pick() {
            return RenderPerf.arena ? this.arena : this.own;
        }

        @Override
        public void bind() {
            this.pick().bind();
        }

        @Override
        public void draw() {
            this.pick().draw();
        }

        @Override
        public void close() {
            this.arena.close();
            this.own.close();
        }

        @Override
        public float[] bounds() {
            return this.arena.bounds();
        }
    }
}
