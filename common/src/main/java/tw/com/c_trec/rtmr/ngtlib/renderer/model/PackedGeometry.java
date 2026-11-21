package tw.com.c_trec.rtmr.ngtlib.renderer.model;

import jp.ngt.ngtlib.renderer.model.Face;
import jp.ngt.ngtlib.renderer.model.GroupObject;
import jp.ngt.ngtlib.renderer.model.PolygonModel;
import jp.ngt.ngtlib.renderer.model.TextureCoordinate;
import jp.ngt.ngtlib.renderer.model.Vertex;

import jp.ngt.ngtlib.renderer.IRenderer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.ListIterator;
import java.util.Spliterator;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/**
 * port (load-time memory, no behaviour change): the geometry of a loaded pack MQO model kept in arrays instead of
 * ~300 bytes of objects per face (Face, its Vertex[] / TextureCoordinate[] arrays, a Vertex per normal, a
 * TextureCoordinate per face corner). The bench pack set held 8.3M faces = ~3 GB of such objects, which made the
 * 4.6k model sets need more than 4 GB of heap.
 * <p>
 * Every {@link GroupObject#faces} list of the model is replaced by a {@link FaceList}. Rendering (GroupObject.render,
 * NGTRenderHelper.renderCustomModelEveryParts, the culling bounds) reads the arrays and issues exactly the calls the
 * Face objects would. Anything else that touches a list (scripts, collision parts, action part outlines, rail
 * renderers, ...) first makes it "inflate": the list then holds Face objects equal to the originals - same classes,
 * same stored field values (raw float bits / shorts), and the same sharing between them (a vertex used by several
 * faces or groups is one object again, a normal shared inside a face stays shared) - and from then on it is a plain
 * ArrayList whose objects are used by everything, as before. Nothing outside the model can hold one of the original
 * objects: models are packed right after parsing, before any set sees them.
 * <p>
 * Only models whose every group is well-formed are packed (plain Face objects with normals, one Vertex /
 * TextureCoordinate class each); others keep their objects. -Drtm.packcheck=true compares the render calls, bounds
 * and the inflated object graph with the originals for every packed model.
 */
@Environment(EnvType.CLIENT)
public final class PackedGeometry {
    private final int vKind; // Vertex.packKind of every vertex
    private final int tKind; // TextureCoordinate.packKind of every texture coordinate (-1: none)
    private final int[] vF; // VertexFloat: 3 float bits per vertex
    private final short[] vS; // VertexShort: 3 shorts per vertex
    private final int[] tF; // TexCoordinateFloat: 2 float bits per texture coordinate
    private final short[] tS; // TexCoordinateShort: 2 shorts
    /** objects created by inflation, by index; the same index always gives the same object */
    private Vertex[] vObj;
    private TextureCoordinate[] tObj;

    private PackedGeometry(int vKind, int tKind, int vCount, int tCount) {
        this.vKind = vKind;
        this.tKind = tKind;
        this.vF = vKind == 0 ? new int[vCount * 3] : null;
        this.vS = vKind == 1 ? new short[vCount * 3] : null;
        this.tF = tKind == 0 ? new int[tCount * 2] : null;
        this.tS = tKind == 1 ? new short[tCount * 2] : null;
    }

    public static final boolean CHECK = Boolean.getBoolean("rtm.packcheck");

    public static String checkSummary() {
        return PackCheck.summary();
    }

    /** Packs every group of the model, or leaves it unchanged when one group cannot be packed exactly. */
    public static void pack(PolygonModel model) {
        List<GroupObject> groups = model.groupObjects;
        IdentityHashMap<Vertex, Integer> vIndex = new IdentityHashMap<>();
        IdentityHashMap<TextureCoordinate, Integer> tIndex = new IdentityHashMap<>();
        int vKind = -2, tKind = -2;
        // pass 1: check and number the objects (in traversal order)
        for (GroupObject g : groups) {
            if (g == null || g.faces == null || g.faces.getClass() != ArrayList.class) return;
            for (Face f : g.faces) {
                if (f == null || f.getClass() != Face.class) return;
                int n = f.vertices.length;
                if (f.textureCoordinates == null || f.textureCoordinates.length != n || f.vertexNormals == null
                        || f.vertexNormals.length != n || f.faceNormal == null) return;
                boolean hasTex = n > 0 && f.textureCoordinates[0] != null;
                for (int i = 0; i < n; ++i) {
                    Vertex v = f.vertices[i], nv = f.vertexNormals[i];
                    if (v == null || nv == null) return;
                    TextureCoordinate t = f.textureCoordinates[i];
                    if (hasTex && t == null) return; // rendering would throw at this corner: keep the objects
                    if (t != null) {
                        int k = t.packKind();
                        if (k < 0 || (tKind != -2 && tKind != k)) return;
                        tKind = k;
                        tIndex.putIfAbsent(t, tIndex.size());
                    }
                }
                for (int i = -1; i < n * 2; ++i) {
                    Vertex v = i < 0 ? f.faceNormal : i < n ? f.vertices[i] : f.vertexNormals[i - n];
                    int k = v.packKind();
                    if (k < 0 || (vKind != -2 && vKind != k)) return;
                    vKind = k;
                    vIndex.putIfAbsent(v, vIndex.size());
                }
            }
        }
        if (vIndex.isEmpty()) return;
        PackedGeometry geo = new PackedGeometry(vKind, tKind == -2 ? -1 : tKind, vIndex.size(), tIndex.size());
        vIndex.forEach((v, i) -> {
            for (int c = 0; c < 3; ++c) {
                if (geo.vF != null) geo.vF[i * 3 + c] = v.packRaw(c);
                else geo.vS[i * 3 + c] = (short) v.packRaw(c);
            }
        });
        tIndex.forEach((t, i) -> {
            for (int c = 0; c < 2; ++c) {
                if (geo.tF != null) geo.tF[i * 2 + c] = t.packRaw(c);
                else geo.tS[i * 2 + c] = (short) t.packRaw(c);
            }
        });
        // pass 2: the per-face arrays
        List<FaceList> lists = new ArrayList<>(groups.size());
        for (GroupObject g : groups) {
            List<Face> faces = g.faces;
            int fc = faces.size(), corners = 0;
            for (Face f : faces) corners += f.vertices.length;
            Packed p = new Packed(fc, corners);
            int c = 0;
            for (int j = 0; j < fc; ++j) {
                Face f = faces.get(j);
                p.mat[j] = f.materialId;
                p.faceNormal[j] = vIndex.get(f.faceNormal);
                p.start[j] = c;
                for (int i = 0; i < f.vertices.length; ++i, ++c) {
                    p.vertex[c] = vIndex.get(f.vertices[i]);
                    p.normal[c] = vIndex.get(f.vertexNormals[i]);
                    TextureCoordinate t = f.textureCoordinates[i];
                    p.tex[c] = t == null ? -1 : tIndex.get(t);
                }
            }
            p.start[fc] = c;
            lists.add(new FaceList(geo, p));
        }
        if (CHECK) {
            PackCheck.check(model, geo, lists);
        }
        for (int i = 0; i < groups.size(); ++i) {
            groups.get(i).faces = lists.get(i);
        }
    }

    // --- values as the objects return them ---

    private int vRaw(int index, int c) {
        return this.vF != null ? this.vF[index * 3 + c] : this.vS[index * 3 + c];
    }

    float vx(int index, int c) {
        return Vertex.unpackedValue(this.vKind, this.vRaw(index, c));
    }

    float tu(int index, int c) {
        return TextureCoordinate.unpackedValue(this.tKind, this.tF != null ? this.tF[index * 2 + c] : this.tS[index * 2 + c]);
    }

    private Vertex vertex(int index) {
        if (this.vObj == null) this.vObj = new Vertex[(this.vF != null ? this.vF.length : this.vS.length) / 3];
        Vertex v = this.vObj[index];
        if (v == null) {
            v = Vertex.unpack(this.vKind, this.vRaw(index, 0), this.vRaw(index, 1), this.vRaw(index, 2));
            this.vObj[index] = v;
        }
        return v;
    }

    private TextureCoordinate texCoord(int index) {
        if (index < 0) return null;
        if (this.tObj == null) this.tObj = new TextureCoordinate[(this.tF != null ? this.tF.length : this.tS.length) / 2];
        TextureCoordinate t = this.tObj[index];
        if (t == null) {
            t = TextureCoordinate.unpack(this.tKind, this.tF != null ? this.tF[index * 2] : this.tS[index * 2],
                    this.tF != null ? this.tF[index * 2 + 1] : this.tS[index * 2 + 1]);
            this.tObj[index] = t;
        }
        return t;
    }

    /** per-group arrays (immutable once built) */
    static final class Packed {
        final int count;
        final byte[] mat;
        final int[] faceNormal;
        final int[] start; // corners of face j: start[j] .. start[j + 1] - 1
        final int[] vertex, normal, tex;

        Packed(int count, int corners) {
            this.count = count;
            this.mat = new byte[count];
            this.faceNormal = new int[count];
            this.start = new int[count + 1];
            this.vertex = new int[corners];
            this.normal = new int[corners];
            this.tex = new int[corners];
        }
    }

    /**
     * GroupObject.faces of a packed model: answers size / isEmpty from the arrays and inflates itself (once, for
     * good) before any other operation, so every method behaves as the ArrayList of the original Face objects.
     */
    public static final class FaceList extends ArrayList<Face> {
        private final PackedGeometry geo;
        private volatile Packed packed;
        private final int packedCount;

        FaceList(PackedGeometry geo, Packed packed) {
            super(0);
            this.geo = geo;
            this.packed = packed;
            this.packedCount = packed.count;
        }

        /** the arrays while the list is not inflated, else null */
        Packed packed() {
            return this.packed;
        }

        PackedGeometry geometry() {
            return this.geo;
        }

        private void inflate() {
            if (this.packed == null) return;
            synchronized (this.geo) {
                Packed p = this.packed;
                if (p == null) return;
                super.ensureCapacity(p.count);
                for (int j = 0; j < p.count; ++j) {
                    int s = p.start[j], n = p.start[j + 1] - s;
                    Face f = new Face(n, p.mat[j]);
                    f.vertexNormals = new Vertex[n];
                    for (int i = 0; i < n; ++i) {
                        f.vertices[i] = this.geo.vertex(p.vertex[s + i]);
                        f.textureCoordinates[i] = this.geo.texCoord(p.tex[s + i]);
                        f.vertexNormals[i] = this.geo.vertex(p.normal[s + i]);
                    }
                    f.faceNormal = this.geo.vertex(p.faceNormal[j]);
                    super.add(f);
                }
                this.packed = null;
            }
        }

        // --- the same calls as NGTRenderHelper.addFaceWithMatrix(face, tessellator, null, -1, smoothing) ---

        /** renders the faces (of material matId, or all when matId < 0) from the arrays; false when inflated */
        public boolean render(IRenderer tessellator, boolean smoothing, int matId) {
            Packed p = this.packed;
            if (p == null) return false;
            PackedGeometry g = this.geo;
            for (int j = 0; j < p.count; ++j) {
                if (matId >= 0 && p.mat[j] != matId) continue;
                if (!smoothing) {
                    int fn = p.faceNormal[j];
                    tessellator.setNormal(g.vx(fn, 0), g.vx(fn, 1), g.vx(fn, 2));
                }
                int s = p.start[j], e = p.start[j + 1];
                boolean hasTexture = e > s && p.tex[s] >= 0;
                for (int c = s; c < e; ++c) {
                    if (smoothing) {
                        int nv = p.normal[c];
                        tessellator.setNormal(g.vx(nv, 0), g.vx(nv, 1), g.vx(nv, 2));
                    }
                    int v = p.vertex[c];
                    if (hasTexture) {
                        int t = p.tex[c];
                        tessellator.addVertexWithUV(g.vx(v, 0), g.vx(v, 1), g.vx(v, 2), g.tu(t, 0), g.tu(t, 1));
                    } else {
                        tessellator.addVertexWithUV(g.vx(v, 0), g.vx(v, 1), g.vx(v, 2), 0.0F, 0.0F);
                    }
                }
            }
            return true;
        }

        /** BlockEntityCulling bounds loop over every face vertex from the arrays; null when inflated */
        public float[][] accumulateBounds(float[] b) {
            Packed p = this.packed;
            if (p == null) return null;
            PackedGeometry g = this.geo;
            for (int c = 0; c < p.start[p.count]; ++c) {
                int v = p.vertex[c];
                float x = g.vx(v, 0), y = g.vx(v, 1), z = g.vx(v, 2);
                if (b == null) {
                    b = new float[]{x, y, z, x, y, z};
                } else {
                    b[0] = Math.min(b[0], x);
                    b[1] = Math.min(b[1], y);
                    b[2] = Math.min(b[2], z);
                    b[3] = Math.max(b[3], x);
                    b[4] = Math.max(b[4], y);
                    b[5] = Math.max(b[5], z);
                }
            }
            return new float[][]{b};
        }

        // --- size without inflating; everything else inflates first ---

        @Override
        public int size() {
            return this.packed != null ? this.packedCount : super.size();
        }

        @Override
        public boolean isEmpty() {
            return this.size() == 0;
        }

        @Override public void trimToSize() { inflate(); super.trimToSize(); }
        @Override public void ensureCapacity(int minCapacity) { inflate(); super.ensureCapacity(minCapacity); }
        @Override public boolean contains(Object o) { inflate(); return super.contains(o); }
        @Override public int indexOf(Object o) { inflate(); return super.indexOf(o); }
        @Override public int lastIndexOf(Object o) { inflate(); return super.lastIndexOf(o); }
        @Override public Object clone() { inflate(); return super.clone(); }
        @Override public Object[] toArray() { inflate(); return super.toArray(); }
        @Override public <T> T[] toArray(T[] a) { inflate(); return super.toArray(a); }
        @Override public Face get(int index) { inflate(); return super.get(index); }
        @Override public Face set(int index, Face element) { inflate(); return super.set(index, element); }
        @Override public boolean add(Face face) { inflate(); return super.add(face); }
        @Override public void add(int index, Face element) { inflate(); super.add(index, element); }
        @Override public Face remove(int index) { inflate(); return super.remove(index); }
        @Override public boolean equals(Object o) { inflate(); return super.equals(o); }
        @Override public int hashCode() { inflate(); return super.hashCode(); }
        @Override public boolean remove(Object o) { inflate(); return super.remove(o); }
        @Override public void clear() { inflate(); super.clear(); }
        @Override public boolean addAll(Collection<? extends Face> c) { inflate(); return super.addAll(c); }
        @Override public boolean addAll(int index, Collection<? extends Face> c) { inflate(); return super.addAll(index, c); }
        @Override protected void removeRange(int fromIndex, int toIndex) { inflate(); super.removeRange(fromIndex, toIndex); }
        @Override public boolean removeAll(Collection<?> c) { inflate(); return super.removeAll(c); }
        @Override public boolean retainAll(Collection<?> c) { inflate(); return super.retainAll(c); }
        @Override public ListIterator<Face> listIterator(int index) { inflate(); return super.listIterator(index); }
        @Override public ListIterator<Face> listIterator() { inflate(); return super.listIterator(); }
        @Override public Iterator<Face> iterator() { inflate(); return super.iterator(); }
        @Override public List<Face> subList(int fromIndex, int toIndex) { inflate(); return super.subList(fromIndex, toIndex); }
        @Override public void forEach(Consumer<? super Face> action) { inflate(); super.forEach(action); }
        @Override public Spliterator<Face> spliterator() { inflate(); return super.spliterator(); }
        @Override public boolean removeIf(Predicate<? super Face> filter) { inflate(); return super.removeIf(filter); }
        @Override public void replaceAll(UnaryOperator<Face> operator) { inflate(); super.replaceAll(operator); }
        @Override public void sort(Comparator<? super Face> c) { inflate(); super.sort(c); }
        @Override public boolean containsAll(Collection<?> c) { inflate(); return super.containsAll(c); }
        @Override public String toString() { inflate(); return super.toString(); }
    }
}
