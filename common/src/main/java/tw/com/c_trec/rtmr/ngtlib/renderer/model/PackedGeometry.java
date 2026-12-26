package tw.com.c_trec.rtmr.ngtlib.renderer.model;

import jp.ngt.ngtlib.renderer.model.Face;
import jp.ngt.ngtlib.renderer.model.GroupObject;
import jp.ngt.ngtlib.renderer.model.PolygonModel;
import jp.ngt.ngtlib.renderer.model.TextureCoordinate;
import jp.ngt.ngtlib.renderer.model.Vertex;

import jp.ngt.ngtlib.renderer.IRenderer;
import it.unimi.dsi.fastutil.objects.Reference2IntMap;
import it.unimi.dsi.fastutil.objects.Reference2IntOpenHashMap;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.ListIterator;
import java.util.Spliterator;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/**
 * The geometry of a loaded pack MQO model kept in arrays instead of ~300 bytes of objects per face (Face, its
 * Vertex[] / TextureCoordinate[] arrays, a Vertex per normal, a TextureCoordinate per face corner), so large pack sets
 * do not need gigabytes of heap for these objects. The behaviour is unchanged.
 * <p>
 * Every {@link GroupObject#faces} list of the model is replaced by a {@link FaceList}. Rendering (GroupObject.render,
 * NGTRenderHelper.renderCustomModelEveryParts, the culling bounds) reads the arrays and issues exactly the calls the
 * Face objects would. Anything else that touches a list (scripts, collision parts, action part outlines, rail
 * renderers, ...) first makes it "inflate": the list then holds Face objects equal to the originals - same classes,
 * same stored field values (raw float bits / shorts), and the same sharing between them (a vertex used by several
 * faces or groups is one object again, a normal shared inside a face stays shared) - and from then on it is a plain
 * ArrayList whose objects are used by everything. Nothing outside the model can hold one of the original
 * objects: models are packed right after parsing, before any set sees them.
 * <p>
 * Only models whose every group is well-formed are packed (plain Face objects with normals, one Vertex /
 * TextureCoordinate class each); others keep their objects.
 * <p>
 * The arrays ({@link Data}) are immutable once built. Models with equal arrays share them
 * ({@link GeometryInterner}), and the arrays of a model whose display lists are compiled can leave the heap and
 * come back unchanged when read again ({@link GeometryRelease}); every reader goes through {@link #data()}.
 */
@Environment(EnvType.CLIENT)
public final class PackedGeometry {
    private final int vKind; // Vertex.packKind of every vertex
    private final int tKind; // TextureCoordinate.packKind of every texture coordinate (-1: none)
    private final int vCount, tCount;
    /** the arrays; null while released (GeometryRelease) */
    private volatile Data data;
    /** where the arrays are in the spill file once written (they never change, so one copy serves every release) */
    private GeometryRelease.Spilled spilled;
    /** System.currentTimeMillis() of the last read of the arrays */
    volatile long lastUse;
    /** a display list of the model was compiled (GeometryRelease candidate) */
    volatile boolean uploaded;
    /** objects created by inflation, by index; the same index always gives the same object */
    private Vertex[] vObj;
    private TextureCoordinate[] tObj;

    private PackedGeometry(int vKind, int tKind, int vCount, int tCount, Data data) {
        this.vKind = vKind;
        this.tKind = tKind;
        this.vCount = vCount;
        this.tCount = tCount;
        this.data = data;
    }

    /** the vertex / texture coordinate values and the face arrays of every group; immutable */
    static final class Data {
        final int[] vF; // VertexFloat: 3 float bits per vertex
        final short[] vS; // VertexShort: 3 shorts per vertex
        final int[] tF; // TexCoordinateFloat: 2 float bits per texture coordinate
        final short[] tS; // TexCoordinateShort: 2 shorts
        final Packed[] groups;

        Data(int[] vF, short[] vS, int[] tF, short[] tS, Packed[] groups) {
            this.vF = vF;
            this.vS = vS;
            this.tF = tF;
            this.tS = tS;
            this.groups = groups;
        }

        /** the same contents, with the arrays already stored by another model where equal (GeometryInterner) */
        Data interned() {
            Packed[] g = new Packed[this.groups.length];
            for (int i = 0; i < g.length; ++i) g[i] = GeometryInterner.intern(this.groups[i]);
            return new Data(GeometryInterner.intern(this.vF), GeometryInterner.intern(this.vS),
                    GeometryInterner.intern(this.tF), GeometryInterner.intern(this.tS), g);
        }

        boolean contentEquals(Data o) {
            if (!Arrays.equals(this.vF, o.vF) || !Arrays.equals(this.vS, o.vS) || !Arrays.equals(this.tF, o.tF)
                    || !Arrays.equals(this.tS, o.tS) || this.groups.length != o.groups.length) return false;
            for (int i = 0; i < this.groups.length; ++i) {
                if (!this.groups[i].contentEquals(o.groups[i])) return false;
            }
            return true;
        }

        long bytes() {
            long b = 0L;
            if (this.vF != null) b += 16L + 4L * this.vF.length;
            if (this.vS != null) b += 16L + 2L * this.vS.length;
            if (this.tF != null) b += 16L + 4L * this.tF.length;
            if (this.tS != null) b += 16L + 2L * this.tS.length;
            for (Packed p : this.groups) b += p.bytes();
            return b;
        }

        private int vRaw(int vKind, int index, int c) {
            return vKind == 0 ? this.vF[index * 3 + c] : this.vS[index * 3 + c];
        }

        float vx(int vKind, int index, int c) {
            return Vertex.unpackedValue(vKind, this.vRaw(vKind, index, c));
        }

        float tu(int tKind, int index, int c) {
            return TextureCoordinate.unpackedValue(tKind, this.tF != null ? this.tF[index * 2 + c] : this.tS[index * 2 + c]);
        }

        // spill file format (GeometryRelease): the arrays as they are
        void write(DataOutputStream out) throws IOException {
            writeInts(out, this.vF);
            writeShorts(out, this.vS);
            writeInts(out, this.tF);
            writeShorts(out, this.tS);
            out.writeInt(this.groups.length);
            for (Packed p : this.groups) {
                out.writeInt(p.count);
                out.writeInt(p.vertex.length);
                out.write(p.mat);
                for (int v : p.faceNormal) out.writeInt(v);
                for (int v : p.start) out.writeInt(v);
                for (int v : p.vertex) out.writeInt(v);
                for (int v : p.normal) out.writeInt(v);
                for (int v : p.tex) out.writeInt(v);
            }
        }

        static Data read(DataInputStream in, int vKind, int tKind) throws IOException {
            int[] vF = readInts(in);
            short[] vS = readShorts(in);
            int[] tF = readInts(in);
            short[] tS = readShorts(in);
            Packed[] groups = new Packed[in.readInt()];
            for (int g = 0; g < groups.length; ++g) {
                int count = in.readInt(), corners = in.readInt();
                Packed p = new Packed(count, corners);
                in.readFully(p.mat);
                for (int i = 0; i < p.faceNormal.length; ++i) p.faceNormal[i] = in.readInt();
                for (int i = 0; i < p.start.length; ++i) p.start[i] = in.readInt();
                for (int i = 0; i < corners; ++i) p.vertex[i] = in.readInt();
                for (int i = 0; i < corners; ++i) p.normal[i] = in.readInt();
                for (int i = 0; i < corners; ++i) p.tex[i] = in.readInt();
                groups[g] = p;
            }
            return new Data(vF, vS, tF, tS, groups);
        }

        private static void writeInts(DataOutputStream out, int[] a) throws IOException {
            out.writeInt(a == null ? -1 : a.length);
            if (a != null) for (int v : a) out.writeInt(v);
        }

        private static void writeShorts(DataOutputStream out, short[] a) throws IOException {
            out.writeInt(a == null ? -1 : a.length);
            if (a != null) for (short v : a) out.writeShort(v);
        }

        private static int[] readInts(DataInputStream in) throws IOException {
            int n = in.readInt();
            if (n < 0) return null;
            int[] a = new int[n];
            for (int i = 0; i < n; ++i) a[i] = in.readInt();
            return a;
        }

        private static short[] readShorts(DataInputStream in) throws IOException {
            int n = in.readInt();
            if (n < 0) return null;
            short[] a = new short[n];
            for (int i = 0; i < n; ++i) a[i] = in.readShort();
            return a;
        }
    }

    /** Packs every group of the model, or leaves it unchanged when one group cannot be packed exactly. */
    public static void pack(PolygonModel model) {
        List<GroupObject> groups = model.groupObjects;
        // identity maps to int without boxing (was IdentityHashMap<_, Integer>); the same numbering (first
        // appearance in traversal order)
        Reference2IntOpenHashMap<Vertex> vIndex = new Reference2IntOpenHashMap<>();
        Reference2IntOpenHashMap<TextureCoordinate> tIndex = new Reference2IntOpenHashMap<>();
        vIndex.defaultReturnValue(-1);
        tIndex.defaultReturnValue(-1);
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
        int tk = tKind == -2 ? -1 : tKind;
        int vCount = vIndex.size(), tCount = tIndex.size();
        int[] vF = vKind == 0 ? new int[vCount * 3] : null;
        short[] vS = vKind == 1 ? new short[vCount * 3] : null;
        int[] tF = tk == 0 ? new int[tCount * 2] : null;
        short[] tS = tk == 1 ? new short[tCount * 2] : null;
        for (Reference2IntMap.Entry<Vertex> e : vIndex.reference2IntEntrySet()) {
            Vertex v = e.getKey();
            int i = e.getIntValue();
            for (int c = 0; c < 3; ++c) {
                if (vF != null) vF[i * 3 + c] = v.packRaw(c);
                else vS[i * 3 + c] = (short) v.packRaw(c);
            }
        }
        for (Reference2IntMap.Entry<TextureCoordinate> e : tIndex.reference2IntEntrySet()) {
            TextureCoordinate t = e.getKey();
            int i = e.getIntValue();
            for (int c = 0; c < 2; ++c) {
                if (tF != null) tF[i * 2 + c] = t.packRaw(c);
                else tS[i * 2 + c] = (short) t.packRaw(c);
            }
        }
        // pass 2: the per-face arrays
        Packed[] packed = new Packed[groups.size()];
        for (int gi = 0; gi < groups.size(); ++gi) {
            List<Face> faces = groups.get(gi).faces;
            int fc = faces.size(), corners = 0;
            for (Face f : faces) corners += f.vertices.length;
            Packed p = new Packed(fc, corners);
            int c = 0;
            for (int j = 0; j < fc; ++j) {
                Face f = faces.get(j);
                p.mat[j] = f.materialId;
                p.faceNormal[j] = vIndex.getInt(f.faceNormal);
                p.start[j] = c;
                for (int i = 0; i < f.vertices.length; ++i, ++c) {
                    p.vertex[c] = vIndex.getInt(f.vertices[i]);
                    p.normal[c] = vIndex.getInt(f.vertexNormals[i]);
                    TextureCoordinate t = f.textureCoordinates[i];
                    p.tex[c] = t == null ? -1 : tIndex.getInt(t);
                }
            }
            p.start[fc] = c;
            packed[gi] = p;
        }
        install(groups, vKind, tk, vCount, tCount, new Data(vF, vS, tF, tS, packed));
    }

    /** makes the arrays the geometry of the groups: the faces list of each becomes a {@link FaceList} on them */
    static void install(List<GroupObject> groups, int vKind, int tKind, int vCount, int tCount, Data data) {
        PackedGeometry geo = new PackedGeometry(vKind, tKind, vCount, tCount, data);
        List<FaceList> lists = new ArrayList<>(groups.size());
        for (int gi = 0; gi < groups.size(); ++gi) {
            lists.add(new FaceList(geo, gi, data.groups[gi].count));
        }
        if (GeometryInterner.ENABLED) {
            geo.data = data.interned();
        }
        for (int i = 0; i < groups.size(); ++i) {
            groups.get(i).faces = lists.get(i);
        }
        GeometryRelease.notePacked(geo);
    }

    // ---- the arrays: resident, released, read back ----

    /** the arrays for a reader, read back from the spill file first when they were released */
    Data data() {
        Data d = this.data;
        if (d == null) {
            d = this.restore();
        }
        this.lastUse = System.currentTimeMillis();
        return d;
    }

    boolean isResident() {
        return this.data != null;
    }

    int vKind() {
        return this.vKind;
    }

    int tKind() {
        return this.tKind;
    }

    private synchronized Data restore() {
        Data d = this.data;
        if (d != null) return d;
        long start = System.nanoTime();
        try {
            d = GeometryRelease.read(this.spilled, this.vKind, this.tKind);
        } catch (IOException e) {
            // the file was written and read back before the arrays were dropped, and this process keeps it open
            throw new IllegalStateException("RTM: cannot read released model geometry back from the spill file", e);
        }
        if (GeometryInterner.ENABLED) d = d.interned();
        this.lastUse = System.currentTimeMillis();
        this.data = d;
        GeometryRelease.noteRestored(d, System.nanoTime() - start);
        return d;
    }

    /** GeometryRelease thread: drops the arrays when they are in the spill file and nobody read them since */
    void release() {
        Data d = this.data;
        if (d == null) return;
        long seen = this.lastUse;
        GeometryRelease.Spilled s;
        synchronized (this) {
            s = this.spilled;
        }
        if (s == null) {
            s = GeometryRelease.spill(d, this.vKind, this.tKind); // outside the lock: readers are not held up
            if (s == null) return;
            GeometryRelease.freeWhenGone(this, s);
        }
        synchronized (this) {
            this.spilled = s;
            if (this.data == d && this.lastUse == seen) {
                this.data = null;
                GeometryRelease.noteReleased(d);
            }
        }
    }

    private Vertex vertex(Data d, int index) {
        if (this.vObj == null) this.vObj = new Vertex[this.vCount];
        Vertex v = this.vObj[index];
        if (v == null) {
            int k = this.vKind;
            v = Vertex.unpack(k, d.vRaw(k, index, 0), d.vRaw(k, index, 1), d.vRaw(k, index, 2));
            this.vObj[index] = v;
        }
        return v;
    }

    private TextureCoordinate texCoord(Data d, int index) {
        if (index < 0) return null;
        if (this.tObj == null) this.tObj = new TextureCoordinate[this.tCount];
        TextureCoordinate t = this.tObj[index];
        if (t == null) {
            t = TextureCoordinate.unpack(this.tKind, d.tF != null ? d.tF[index * 2] : d.tS[index * 2],
                    d.tF != null ? d.tF[index * 2 + 1] : d.tS[index * 2 + 1]);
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

        boolean contentEquals(Packed o) {
            return this.count == o.count && Arrays.equals(this.mat, o.mat) && Arrays.equals(this.faceNormal, o.faceNormal)
                    && Arrays.equals(this.start, o.start) && Arrays.equals(this.vertex, o.vertex)
                    && Arrays.equals(this.normal, o.normal) && Arrays.equals(this.tex, o.tex);
        }

        int contentHash() {
            int h = this.count;
            h = 31 * h + Arrays.hashCode(this.mat);
            h = 31 * h + Arrays.hashCode(this.faceNormal);
            h = 31 * h + Arrays.hashCode(this.vertex);
            h = 31 * h + Arrays.hashCode(this.normal);
            return 31 * h + Arrays.hashCode(this.tex);
        }

        long bytes() {
            return 40L + 16L + this.mat.length + 16L * 5 + 4L * (this.faceNormal.length + this.start.length
                    + this.vertex.length + this.normal.length + this.tex.length);
        }
    }

    /**
     * GroupObject.faces of a packed model: answers size / isEmpty from the arrays and inflates itself (once, for
     * good) before any other operation, so every method behaves as the ArrayList of the original Face objects.
     */
    public static final class FaceList extends ArrayList<Face> {
        private final PackedGeometry geo;
        private final int group;
        private final int packedCount;
        /** false until inflated: the faces are in geo's arrays */
        private volatile boolean inflated;

        FaceList(PackedGeometry geo, int group, int packedCount) {
            super(0);
            this.geo = geo;
            this.group = group;
            this.packedCount = packedCount;
        }

        PackedGeometry geometry() {
            return this.geo;
        }

        private void inflate() {
            if (this.inflated) return;
            synchronized (this.geo) {
                if (this.inflated) return;
                Data d = this.geo.data();
                Packed p = d.groups[this.group];
                super.ensureCapacity(p.count);
                for (int j = 0; j < p.count; ++j) {
                    int s = p.start[j], n = p.start[j + 1] - s;
                    Face f = new Face(n, p.mat[j]);
                    f.vertexNormals = new Vertex[n];
                    for (int i = 0; i < n; ++i) {
                        f.vertices[i] = this.geo.vertex(d, p.vertex[s + i]);
                        f.textureCoordinates[i] = this.geo.texCoord(d, p.tex[s + i]);
                        f.vertexNormals[i] = this.geo.vertex(d, p.normal[s + i]);
                    }
                    f.faceNormal = this.geo.vertex(d, p.faceNormal[j]);
                    super.add(f);
                }
                this.inflated = true;
            }
        }

        // --- the same calls as NGTRenderHelper.addFaceWithMatrix(face, tessellator, null, -1, smoothing) ---

        /** renders the faces (of material matId, or all when matId < 0) from the arrays; false when inflated */
        public boolean render(IRenderer tessellator, boolean smoothing, int matId) {
            if (this.inflated) return false;
            PackedGeometry g = this.geo;
            Data d = g.data();
            Packed p = d.groups[this.group];
            int vk = g.vKind, tk = g.tKind;
            for (int j = 0; j < p.count; ++j) {
                if (matId >= 0 && p.mat[j] != matId) continue;
                if (!smoothing) {
                    int fn = p.faceNormal[j];
                    tessellator.setNormal(d.vx(vk, fn, 0), d.vx(vk, fn, 1), d.vx(vk, fn, 2));
                }
                int s = p.start[j], e = p.start[j + 1];
                boolean hasTexture = e > s && p.tex[s] >= 0;
                for (int c = s; c < e; ++c) {
                    if (smoothing) {
                        int nv = p.normal[c];
                        tessellator.setNormal(d.vx(vk, nv, 0), d.vx(vk, nv, 1), d.vx(vk, nv, 2));
                    }
                    int v = p.vertex[c];
                    if (hasTexture) {
                        int t = p.tex[c];
                        tessellator.addVertexWithUV(d.vx(vk, v, 0), d.vx(vk, v, 1), d.vx(vk, v, 2), d.tu(tk, t, 0), d.tu(tk, t, 1));
                    } else {
                        tessellator.addVertexWithUV(d.vx(vk, v, 0), d.vx(vk, v, 1), d.vx(vk, v, 2), 0.0F, 0.0F);
                    }
                }
            }
            return true;
        }

        /** BlockEntityCulling bounds loop over every face vertex from the arrays; null when inflated */
        public float[][] accumulateBounds(float[] b) {
            if (this.inflated) return null;
            PackedGeometry g = this.geo;
            Data d = g.data();
            Packed p = d.groups[this.group];
            int vk = g.vKind;
            for (int c = 0; c < p.start[p.count]; ++c) {
                int v = p.vertex[c];
                float x = d.vx(vk, v, 0), y = d.vx(vk, v, 1), z = d.vx(vk, v, 2);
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

        /** GroupObject.forEachTriangle from the arrays; false when inflated */
        public boolean forEachTriangle(GroupObject.TriangleConsumer consumer) {
            if (this.inflated) return false;
            PackedGeometry g = this.geo;
            Data d = g.data();
            Packed p = d.groups[this.group];
            int vk = g.vKind;
            for (int j = 0; j < p.count; ++j) {
                for (int c = p.start[j]; c + 2 < p.start[j + 1]; c += 3) {
                    int a = p.vertex[c], b = p.vertex[c + 1], e = p.vertex[c + 2];
                    consumer.triangle(d.vx(vk, a, 0), d.vx(vk, a, 1), d.vx(vk, a, 2),
                            d.vx(vk, b, 0), d.vx(vk, b, 1), d.vx(vk, b, 2),
                            d.vx(vk, e, 0), d.vx(vk, e, 1), d.vx(vk, e, 2));
                }
            }
            return true;
        }

        // --- size without inflating; everything else inflates first ---

        @Override
        public int size() {
            return !this.inflated ? this.packedCount : super.size();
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
