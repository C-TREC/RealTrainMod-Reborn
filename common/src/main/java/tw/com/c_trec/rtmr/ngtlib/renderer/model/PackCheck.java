package tw.com.c_trec.rtmr.ngtlib.renderer.model;

import jp.ngt.ngtlib.renderer.model.Face;
import jp.ngt.ngtlib.renderer.model.GroupObject;
import jp.ngt.ngtlib.renderer.model.PolygonModel;
import jp.ngt.ngtlib.renderer.model.TextureCoordinate;
import jp.ngt.ngtlib.renderer.model.Vertex;

import jp.ngt.ngtlib.renderer.IRenderer;
import jp.ngt.ngtlib.renderer.NGTRenderHelper;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Dev check of {@link PackedGeometry} (-Drtm.packcheck=true; the models then stay inflated): for every packed model,
 * the renderer calls of the arrays (all faces and per material, smooth and flat) and the culling bounds must equal the
 * ones of the original Face objects, and the inflated objects must be an exact copy of the originals: same classes,
 * same stored values, and the same sharing (a bijection between original and inflated objects).
 */
@Environment(EnvType.CLIENT)
final class PackCheck {
    private static final Logger LOGGER = LoggerFactory.getLogger("RTM pack check");
    static final AtomicLong MODELS = new AtomicLong(), GROUPS = new AtomicLong(), FACES = new AtomicLong(),
            CALLS = new AtomicLong(), FAILED = new AtomicLong();

    private PackCheck() {
    }

    /** records every call as raw bits */
    private static final class Rec implements IRenderer {
        final List<Integer> calls = new ArrayList<>();

        @Override
        public void startDrawing(int par1) {
            this.calls.add(-1);
            this.calls.add(par1);
        }

        @Override
        public int draw() {
            this.calls.add(-2);
            return 0;
        }

        @Override
        public void addVertexWithUV(float x, float y, float z, float u, float v) {
            this.calls.add(-3);
            for (float f : new float[]{x, y, z, u, v}) this.calls.add(Float.floatToRawIntBits(f));
        }

        @Override
        public void setNormal(float x, float y, float z) {
            this.calls.add(-4);
            for (float f : new float[]{x, y, z}) this.calls.add(Float.floatToRawIntBits(f));
        }

        @Override
        public void setBrightness(int par1) {
            this.calls.add(-5);
        }

        @Override
        public void setColor(int r, int g, int b, int a) {
            this.calls.add(-6);
        }
    }

    static void check(PolygonModel model, PackedGeometry geo, List<PackedGeometry.FaceList> lists) {
        List<GroupObject> groups = model.groupObjects;
        String name = model.fileName;
        try {
            List<List<Face>> originals = new ArrayList<>();
            for (int gi = 0; gi < groups.size(); ++gi) {
                List<Face> orig = new ArrayList<>(groups.get(gi).faces);
                originals.add(orig);
                PackedGeometry.FaceList list = lists.get(gi);
                if (list.size() != orig.size()) fail(name, gi, "size");
                TreeSet<Byte> mats = new TreeSet<>();
                for (Face f : orig) mats.add(f.materialId);
                for (boolean smoothing : new boolean[]{false, true}) {
                    Rec a = new Rec(), b = new Rec();
                    for (Face f : orig) NGTRenderHelper.addFace(f, a, smoothing);
                    list.render(b, smoothing, -1);
                    compare(name, gi, "render smoothing=" + smoothing, a, b);
                    for (byte m : mats) {
                        Rec c = new Rec(), d = new Rec();
                        for (Face f : orig) if (f.materialId == m) NGTRenderHelper.addFace(f, c, smoothing);
                        list.render(d, smoothing, m);
                        compare(name, gi, "material " + m + " smoothing=" + smoothing, c, d);
                    }
                }
                float[] b1 = null;
                for (Face face : orig) {
                    for (Vertex v : face.vertices) {
                        if (b1 == null) {
                            b1 = new float[]{v.getX(), v.getY(), v.getZ(), v.getX(), v.getY(), v.getZ()};
                        } else {
                            b1[0] = Math.min(b1[0], v.getX());
                            b1[1] = Math.min(b1[1], v.getY());
                            b1[2] = Math.min(b1[2], v.getZ());
                            b1[3] = Math.max(b1[3], v.getX());
                            b1[4] = Math.max(b1[4], v.getY());
                            b1[5] = Math.max(b1[5], v.getZ());
                        }
                    }
                }
                float[] b2 = list.accumulateBounds(null)[0];
                if (!java.util.Arrays.equals(b1, b2)) fail(name, gi, "bounds");
                FACES.addAndGet(orig.size());
            }
            // inflate every list and compare the object graphs
            IdentityHashMap<Object, Object> o2n = new IdentityHashMap<>(), n2o = new IdentityHashMap<>();
            for (int gi = 0; gi < groups.size(); ++gi) {
                List<Face> orig = originals.get(gi);
                PackedGeometry.FaceList list = lists.get(gi);
                for (int j = 0; j < orig.size(); ++j) {
                    Face a = orig.get(j), b = list.get(j);
                    if (b.getClass() != Face.class || a.materialId != b.materialId || a.vertices.length != b.vertices.length
                            || a.textureCoordinates.length != b.textureCoordinates.length
                            || (a.vertexNormals == null) != (b.vertexNormals == null)
                            || a.vertexNormals.length != b.vertexNormals.length) {
                        fail(name, gi, "face " + j);
                        continue;
                    }
                    same(name, gi, o2n, n2o, a.faceNormal, b.faceNormal);
                    for (int i = 0; i < a.vertices.length; ++i) {
                        same(name, gi, o2n, n2o, a.vertices[i], b.vertices[i]);
                        same(name, gi, o2n, n2o, a.vertexNormals[i], b.vertexNormals[i]);
                        same(name, gi, o2n, n2o, a.textureCoordinates[i], b.textureCoordinates[i]);
                    }
                }
            }
            // port (memory): the spill file format of GeometryRelease gives back the same arrays
            PackedGeometry.Data data = geo.data();
            if (!GeometryRelease.roundTrip(data, geo.vKind(), geo.tKind()).contentEquals(data)) fail(name, -1, "spill round trip");
            MODELS.incrementAndGet();
            GROUPS.addAndGet(groups.size());
        } catch (Throwable t) {
            FAILED.incrementAndGet();
            LOGGER.error("[packcheck] {} failed with an exception", name, t);
        }
    }

    private static void same(String name, int gi, IdentityHashMap<Object, Object> o2n, IdentityHashMap<Object, Object> n2o,
                             Object a, Object b) {
        if (a == null || b == null) {
            if (a != b) fail(name, gi, "null");
            return;
        }
        Object prevB = o2n.putIfAbsent(a, b), prevA = n2o.putIfAbsent(b, a);
        if ((prevB != null && prevB != b) || (prevA != null && prevA != a)) {
            fail(name, gi, "sharing");
            return;
        }
        if (a.getClass() != b.getClass()) {
            fail(name, gi, "class");
        } else if (a instanceof Vertex va) {
            Vertex vb = (Vertex) b;
            for (int c = 0; c < 3; ++c) if (va.packRaw(c) != vb.packRaw(c)) fail(name, gi, "vertex value");
            if (Float.floatToRawIntBits(va.getX()) != Float.floatToRawIntBits(vb.getX())) fail(name, gi, "vertex getX");
        } else {
            TextureCoordinate ta = (TextureCoordinate) a, tb = (TextureCoordinate) b;
            for (int c = 0; c < 2; ++c) if (ta.packRaw(c) != tb.packRaw(c)) fail(name, gi, "uv value");
        }
    }

    private static void compare(String name, int gi, String what, Rec a, Rec b) {
        CALLS.addAndGet(a.calls.size());
        if (!a.calls.equals(b.calls)) fail(name, gi, what);
    }

    private static void fail(String name, int gi, String what) {
        if (FAILED.incrementAndGet() < 50) LOGGER.error("[packcheck] MISMATCH {} group {}: {}", name, gi, what);
    }

    static String summary() {
        return String.format("[packcheck] models %d, groups %d, faces %d, renderer call values compared %d, mismatches %d",
                MODELS.get(), GROUPS.get(), FACES.get(), CALLS.get(), FAILED.get());
    }
}
