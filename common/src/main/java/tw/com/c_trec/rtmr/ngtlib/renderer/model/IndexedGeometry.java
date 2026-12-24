package tw.com.c_trec.rtmr.ngtlib.renderer.model;

import jp.ngt.ngtlib.renderer.model.Face;
import jp.ngt.ngtlib.renderer.model.GroupObject;
import jp.ngt.ngtlib.renderer.model.TextureCoordinate;
import jp.ngt.ngtlib.renderer.model.VecAccuracy;
import jp.ngt.ngtlib.renderer.model.Vertex;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.ngtlib.renderer.model.PackedGeometry.Data;
import tw.com.c_trec.rtmr.ngtlib.renderer.model.PackedGeometry.Packed;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;

/**
 * The geometry of a model cache file while it is read: the tables of the Vertex / TextureCoordinate objects the
 * model shared and its faces as indices into them, which is how the file stores them. {@link #finish} gives the groups
 * the arrays {@link PackedGeometry#pack} makes of the Face objects of the same file (the same numbering, the same
 * stored values) without creating those objects first: a model is hundreds of thousands of them, and numbering them
 * again by identity is the larger part of the time a model set takes to build that way. A file that pack leaves as
 * objects (a face without normals, ...) gets its Face objects.
 */
@Environment(EnvType.CLIENT)
public final class IndexedGeometry {
    private final int vKind, tKind;
    /** the stored fields of the tables (Vertex#packRaw, TextureCoordinate#packRaw): 3 per vertex, 2 per coordinate */
    private final int[] vertices, texCoords;
    private final List<GroupObject> groups = new ArrayList<>();
    /** the faces of each group, numbered as in the file (-1: null) until {@link #pack} renumbers them */
    private final List<Packed> faces = new ArrayList<>();
    /** the faces, counted over all groups, that have no vertexNormals array */
    private final BitSet withoutNormals = new BitSet();
    private int faceOrdinal;
    /** false once a face is one that pack leaves as objects */
    private boolean packable = true;

    // the group being read
    private byte[] mat;
    private int[] faceNormal, start;
    private int[] vertex = new int[4096], normal = new int[4096], tex = new int[4096];
    private int face, corners;
    private boolean faceHasTex;

    public IndexedGeometry(VecAccuracy accuracy, int[] vertices, int[] texCoords) {
        this.vKind = Vertex.packKindOf(accuracy);
        this.tKind = TextureCoordinate.packKindOf(accuracy);
        this.vertices = vertices;
        this.texCoords = texCoords;
    }

    public void beginGroup(GroupObject group, int faceCount) {
        this.endGroup();
        this.groups.add(group);
        this.mat = new byte[faceCount];
        this.faceNormal = new int[faceCount];
        this.start = new int[faceCount + 1];
        this.face = 0;
        this.corners = 0;
    }

    public void beginFace(byte material, boolean hasNormals) {
        this.mat[this.face] = material;
        this.start[this.face] = this.corners;
        if (!hasNormals) {
            this.withoutNormals.set(this.faceOrdinal);
            this.packable = false;
        }
    }

    /** the next corner of the face; {@code normal} is -1 for a face without normals */
    public void corner(int vertex, int texCoord, int normal) {
        int c = this.corners++;
        if (c == this.vertex.length) {
            this.vertex = Arrays.copyOf(this.vertex, c * 2);
            this.normal = Arrays.copyOf(this.normal, c * 2);
            this.tex = Arrays.copyOf(this.tex, c * 2);
        }
        this.vertex[c] = vertex;
        this.tex[c] = texCoord;
        this.normal[c] = normal;
        if (c == this.start[this.face]) {
            this.faceHasTex = texCoord >= 0;
        }
        // a face whose first corner has a texture coordinate and a later one has none cannot be drawn
        if (vertex < 0 || normal < 0 || (this.faceHasTex && texCoord < 0)) {
            this.packable = false;
        }
    }

    public void endFace(int faceNormal) {
        this.faceNormal[this.face++] = faceNormal;
        ++this.faceOrdinal;
        if (faceNormal < 0) {
            this.packable = false;
        }
    }

    private void endGroup() {
        if (this.mat == null) return;
        Packed p = new Packed(this.face, this.corners);
        System.arraycopy(this.mat, 0, p.mat, 0, this.face);
        System.arraycopy(this.faceNormal, 0, p.faceNormal, 0, this.face);
        System.arraycopy(this.start, 0, p.start, 0, this.face);
        p.start[this.face] = this.corners;
        System.arraycopy(this.vertex, 0, p.vertex, 0, this.corners);
        System.arraycopy(this.normal, 0, p.normal, 0, this.corners);
        System.arraycopy(this.tex, 0, p.tex, 0, this.corners);
        this.faces.add(p);
        this.mat = null;
    }

    /** after the last group: the groups get their geometry, in arrays when {@link PackedGeometry#pack} would pack it */
    public void finish() {
        this.endGroup();
        if (!this.packable || !this.pack()) {
            this.createFaces();
        }
    }

    /**
     * Numbers the vertices and texture coordinates as pack does (by first use: of a face its texture coordinates,
     * then its normal, its vertices and its vertex normals) and installs the arrays; false when no face uses a vertex.
     */
    private boolean pack() {
        int[] vNew = new int[this.vertices.length / 3], tNew = new int[this.texCoords.length / 2];
        Arrays.fill(vNew, -1);
        Arrays.fill(tNew, -1);
        int vCount = 0, tCount = 0;
        for (Packed p : this.faces) {
            for (int j = 0; j < p.count; ++j) {
                int s = p.start[j], e = p.start[j + 1];
                for (int c = s; c < e; ++c) {
                    int t = p.tex[c];
                    if (t < 0) continue;
                    if (tNew[t] < 0) tNew[t] = tCount++;
                    p.tex[c] = tNew[t];
                }
                int n = p.faceNormal[j];
                if (vNew[n] < 0) vNew[n] = vCount++;
                p.faceNormal[j] = vNew[n];
                vCount = renumber(p.vertex, s, e, vNew, vCount);
                vCount = renumber(p.normal, s, e, vNew, vCount);
            }
        }
        if (vCount == 0) return false;
        int tk = tCount == 0 ? -1 : this.tKind;
        int[] vF = this.vKind == 0 ? new int[vCount * 3] : null;
        short[] vS = this.vKind == 1 ? new short[vCount * 3] : null;
        int[] tF = tk == 0 ? new int[tCount * 2] : null;
        short[] tS = tk == 1 ? new short[tCount * 2] : null;
        copy(this.vertices, vNew, 3, vF, vS);
        copy(this.texCoords, tNew, 2, tF, tS);
        PackedGeometry.install(this.groups, this.vKind, tk, vCount, tCount,
                new Data(vF, vS, tF, tS, this.faces.toArray(new Packed[0])));
        return true;
    }

    private static int renumber(int[] indices, int from, int to, int[] renumbered, int count) {
        for (int c = from; c < to; ++c) {
            int i = indices[c];
            if (renumbered[i] < 0) renumbered[i] = count++;
            indices[c] = renumbered[i];
        }
        return count;
    }

    /** the values of the table entries that got a number, {@code width} each, to their new places */
    private static void copy(int[] table, int[] renumbered, int width, int[] toInts, short[] toShorts) {
        for (int old = 0; old < renumbered.length; ++old) {
            int i = renumbered[old];
            if (i < 0) continue;
            for (int c = 0; c < width; ++c) {
                int raw = table[old * width + c];
                if (toInts != null) toInts[i * width + c] = raw;
                else if (toShorts != null) toShorts[i * width + c] = (short) raw;
            }
        }
    }

    /** the Face objects of the file, sharing one Vertex / TextureCoordinate object per table entry */
    private void createFaces() {
        Vertex[] v = new Vertex[this.vertices.length / 3];
        for (int i = 0; i < v.length; ++i) {
            v[i] = Vertex.unpack(this.vKind, this.vertices[i * 3], this.vertices[i * 3 + 1], this.vertices[i * 3 + 2]);
        }
        TextureCoordinate[] t = new TextureCoordinate[this.texCoords.length / 2];
        for (int i = 0; i < t.length; ++i) {
            t[i] = TextureCoordinate.unpack(this.tKind, this.texCoords[i * 2], this.texCoords[i * 2 + 1]);
        }
        int ordinal = 0;
        for (int g = 0; g < this.groups.size(); ++g) {
            Packed p = this.faces.get(g);
            List<Face> list = this.groups.get(g).faces;
            for (int j = 0; j < p.count; ++j, ++ordinal) {
                int s = p.start[j], n = p.start[j + 1] - s;
                Face f = new Face(n, p.mat[j]);
                boolean normals = !this.withoutNormals.get(ordinal);
                if (normals) f.vertexNormals = new Vertex[n];
                for (int i = 0; i < n; ++i) {
                    f.vertices[i] = at(v, p.vertex[s + i]);
                    f.textureCoordinates[i] = at(t, p.tex[s + i]);
                    if (normals) f.vertexNormals[i] = at(v, p.normal[s + i]);
                }
                f.faceNormal = at(v, p.faceNormal[j]);
                list.add(f);
            }
        }
    }

    private static <T> T at(T[] table, int index) {
        return index < 0 ? null : table[index];
    }
}
