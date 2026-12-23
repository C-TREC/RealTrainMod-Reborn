package tw.com.c_trec.rtmr.compat.dh;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Fewer triangles for a {@link FarMesh} seen from far away (Garland and Heckbert's quadric error metric): the corners
 * at the same place are joined, then edges are collapsed, cheapest first, while the shape moves less than a given
 * distance (the size of a pixel at the distance the result is drawn from); then, when it still has more than a given
 * number of triangles, further. Open borders and the borders between colours are kept by planes through them. Small
 * parts collapse to nothing on their own. Triangles keep their colour. Any thread; pure function.
 */
public final class FarMeshSimplify {
    private FarMeshSimplify() {
    }

    /**
     * {@code m} with the shape kept within about {@code tolerance} blocks, and at most {@code maxTriangles} (then
     * coarser)
     */
    public static FarMesh simplify(FarMesh m, float tolerance, int maxTriangles) {
        if (m.triangles() < 4) return m;
        return new Run(m).run((double) tolerance * tolerance, maxTriangles);
    }

    private static final class Run {
        double[] px, py, pz;
        /** 10 doubles per vertex: a2 ab ac ad b2 bc bd c2 cd d2 */
        double[] q;
        int[] ver;
        boolean[] dead;
        int nv;
        int[] face; // 3 per face, -1 when removed
        int[] col;
        int liveFaces;
        int[][] vf; // faces of each vertex
        int[] vfn;

        Run(FarMesh m) {
            int nf = m.triangles();
            this.face = new int[nf * 3];
            this.col = m.rgb.clone();
            Map<Long, Integer> weld = new HashMap<>();
            this.px = new double[nf];
            this.py = new double[nf];
            this.pz = new double[nf];
            for (int f = 0; f < nf; ++f) {
                for (int k = 0; k < 3; ++k) {
                    float x = m.xyz[f * 9 + k * 3], y = m.xyz[f * 9 + k * 3 + 1], z = m.xyz[f * 9 + k * 3 + 2];
                    long key = (Math.round(x * 1024.0D) & 0x1FFFFFL) << 42 | (Math.round(y * 1024.0D) & 0x1FFFFFL) << 21 | (Math.round(z * 1024.0D) & 0x1FFFFFL);
                    Integer v = weld.get(key);
                    if (v == null) {
                        if (this.nv == this.px.length) {
                            this.px = Arrays.copyOf(this.px, this.nv * 2);
                            this.py = Arrays.copyOf(this.py, this.nv * 2);
                            this.pz = Arrays.copyOf(this.pz, this.nv * 2);
                        }
                        v = this.nv++;
                        this.px[v] = x;
                        this.py[v] = y;
                        this.pz[v] = z;
                        weld.put(key, v);
                    }
                    this.face[f * 3 + k] = v;
                }
            }
            this.q = new double[this.nv * 10];
            this.ver = new int[this.nv];
            this.dead = new boolean[this.nv];
            this.vf = new int[this.nv][];
            this.vfn = new int[this.nv];
            for (int f = 0; f < nf; ++f) {
                int a = this.face[f * 3], b = this.face[f * 3 + 1], c = this.face[f * 3 + 2];
                if (a == b || b == c || a == c) {
                    this.face[f * 3] = -1; // welded to nothing
                    continue;
                }
                this.liveFaces++;
                for (int k = 0; k < 3; ++k) this.addFace(this.face[f * 3 + k], f);
                double[] pl = this.plane(a, b, c);
                if (pl != null) for (int k = 0; k < 3; ++k) addPlane(this.q, this.face[f * 3 + k], pl[0], pl[1], pl[2], pl[3], 1.0D);
            }
            // borders: open edges and edges between colours keep a plane through them, upright on their face
            Map<Long, int[]> edges = new HashMap<>();
            for (int f = 0; f < nf; ++f) {
                if (this.face[f * 3] < 0) continue;
                for (int k = 0; k < 3; ++k) {
                    int a = this.face[f * 3 + k], b = this.face[f * 3 + (k + 1) % 3];
                    long key = (long) Math.min(a, b) << 32 | Math.max(a, b);
                    int[] e = edges.get(key);
                    if (e == null) edges.put(key, new int[]{f, -1, 1});
                    else {
                        e[1] = f;
                        e[2]++;
                    }
                }
            }
            for (Map.Entry<Long, int[]> en : edges.entrySet()) {
                int[] e = en.getValue();
                boolean border = e[2] == 1 || (e[2] == 2 && this.col[e[0]] != this.col[e[1]]);
                if (!border) continue;
                int a = (int) (en.getKey() >>> 32), b = (int) (long) en.getKey();
                double[] pl = this.plane(this.face[e[0] * 3], this.face[e[0] * 3 + 1], this.face[e[0] * 3 + 2]);
                if (pl == null) continue;
                double ex = this.px[b] - this.px[a], ey = this.py[b] - this.py[a], ez = this.pz[b] - this.pz[a];
                double nx = ey * pl[2] - ez * pl[1], ny = ez * pl[0] - ex * pl[2], nz = ex * pl[1] - ey * pl[0];
                double l = Math.sqrt(nx * nx + ny * ny + nz * nz);
                if (l < 1.0E-12D) continue;
                nx /= l;
                ny /= l;
                nz /= l;
                double d = -(nx * this.px[a] + ny * this.py[a] + nz * this.pz[a]);
                double w = e[2] == 1 ? 4.0D : 2.0D;
                addPlane(this.q, a, nx, ny, nz, d, w);
                addPlane(this.q, b, nx, ny, nz, d, w);
            }
        }

        private void addFace(int v, int f) {
            int[] l = this.vf[v];
            if (l == null) l = this.vf[v] = new int[6];
            else if (this.vfn[v] == l.length) l = this.vf[v] = Arrays.copyOf(l, l.length * 2);
            l[this.vfn[v]++] = f;
        }

        /** unit normal and d of face a b c, null when it has no area */
        private double[] plane(int a, int b, int c) {
            double ux = this.px[b] - this.px[a], uy = this.py[b] - this.py[a], uz = this.pz[b] - this.pz[a];
            double vx = this.px[c] - this.px[a], vy = this.py[c] - this.py[a], vz = this.pz[c] - this.pz[a];
            double nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
            double l = Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (l < 1.0E-12D) return null;
            nx /= l;
            ny /= l;
            nz /= l;
            return new double[]{nx, ny, nz, -(nx * this.px[a] + ny * this.py[a] + nz * this.pz[a])};
        }

        private static void addPlane(double[] q, int v, double a, double b, double c, double d, double w) {
            int o = v * 10;
            q[o] += w * a * a;
            q[o + 1] += w * a * b;
            q[o + 2] += w * a * c;
            q[o + 3] += w * a * d;
            q[o + 4] += w * b * b;
            q[o + 5] += w * b * c;
            q[o + 6] += w * b * d;
            q[o + 7] += w * c * c;
            q[o + 8] += w * c * d;
            q[o + 9] += w * d * d;
        }

        private double error(int a, int b, double x, double y, double z) {
            int i = a * 10, j = b * 10;
            double[] q = this.q;
            double q0 = q[i] + q[j], q1 = q[i + 1] + q[j + 1], q2 = q[i + 2] + q[j + 2], q3 = q[i + 3] + q[j + 3], q4 = q[i + 4] + q[j + 4];
            double q5 = q[i + 5] + q[j + 5], q6 = q[i + 6] + q[j + 6], q7 = q[i + 7] + q[j + 7], q8 = q[i + 8] + q[j + 8], q9 = q[i + 9] + q[j + 9];
            return q0 * x * x + 2 * q1 * x * y + 2 * q2 * x * z + 2 * q3 * x + q4 * y * y + 2 * q5 * y * z + 2 * q6 * y + q7 * z * z + 2 * q8 * z + q9;
        }

        /** a collapse of edge a b: cost, where to and the vertex versions it was made for */
        private record Cand(double cost, int a, int b, double x, double y, double z, int va, int vb) {
        }

        private Cand cand(int a, int b) {
            double best = Double.MAX_VALUE, bx = 0, by = 0, bz = 0;
            for (int s = 0; s < 3; ++s) {
                double x = s == 0 ? this.px[a] : s == 1 ? this.px[b] : (this.px[a] + this.px[b]) * 0.5D;
                double y = s == 0 ? this.py[a] : s == 1 ? this.py[b] : (this.py[a] + this.py[b]) * 0.5D;
                double z = s == 0 ? this.pz[a] : s == 1 ? this.pz[b] : (this.pz[a] + this.pz[b]) * 0.5D;
                double e = Math.max(0.0D, this.error(a, b, x, y, z));
                if (e < best) {
                    best = e;
                    bx = x;
                    by = y;
                    bz = z;
                }
            }
            return new Cand(best, a, b, bx, by, bz, this.ver[a], this.ver[b]);
        }

        FarMesh run(double tol2, int maxTriangles) {
            PriorityQueue<Cand> heap = new PriorityQueue<>((u, v) -> Double.compare(u.cost, v.cost));
            java.util.HashSet<Long> seen = new java.util.HashSet<>();
            for (int f = 0; f < this.face.length / 3; ++f) {
                if (this.face[f * 3] < 0) continue;
                for (int k = 0; k < 3; ++k) {
                    int a = this.face[f * 3 + k], b = this.face[f * 3 + (k + 1) % 3];
                    if (seen.add((long) Math.min(a, b) << 32 | Math.max(a, b))) heap.add(this.cand(a, b));
                }
            }
            seen = null;
            while (!heap.isEmpty()) {
                Cand c = heap.poll();
                if (c.cost > tol2 && this.liveFaces <= maxTriangles) break;
                if (this.dead[c.a] || this.dead[c.b] || this.ver[c.a] != c.va || this.ver[c.b] != c.vb) continue;
                if (this.flips(c.a, c.b, c.x, c.y, c.z) || this.flips(c.b, c.a, c.x, c.y, c.z)) continue;
                this.collapse(c, heap);
            }
            float[] xyz = new float[this.liveFaces * 9];
            int[] rgb = new int[this.liveFaces];
            int n = 0;
            for (int f = 0; f < this.face.length / 3; ++f) {
                if (this.face[f * 3] < 0) continue;
                for (int k = 0; k < 3; ++k) {
                    int v = this.face[f * 3 + k];
                    xyz[n * 9 + k * 3] = (float) this.px[v];
                    xyz[n * 9 + k * 3 + 1] = (float) this.py[v];
                    xyz[n * 9 + k * 3 + 2] = (float) this.pz[v];
                }
                rgb[n++] = this.col[f];
            }
            return n == rgb.length ? new FarMesh(xyz, rgb) : new FarMesh(Arrays.copyOf(xyz, n * 9), Arrays.copyOf(rgb, n));
        }

        /** moving vertex a to x y z would turn one of its faces (not shared with b) over, or make it a sliver */
        private boolean flips(int a, int b, double x, double y, double z) {
            int[] l = this.vf[a];
            for (int i = 0; i < this.vfn[a]; ++i) {
                int f = l[i];
                if (this.face[f * 3] < 0) continue;
                int o0 = this.face[f * 3], o1 = this.face[f * 3 + 1], o2 = this.face[f * 3 + 2];
                if (o0 == b || o1 == b || o2 == b) continue; // removed by the collapse
                double[] before = this.normal(o0, o1, o2, -1, 0, 0, 0);
                double[] after = this.normal(o0, o1, o2, a, x, y, z);
                if (before == null) continue;
                if (after == null) return true;
                if (before[0] * after[0] + before[1] * after[1] + before[2] * after[2] < 0.3D) return true;
            }
            return false;
        }

        private double[] normal(int a, int b, int c, int moved, double x, double y, double z) {
            double ax = a == moved ? x : this.px[a], ay = a == moved ? y : this.py[a], az = a == moved ? z : this.pz[a];
            double bx = b == moved ? x : this.px[b], by = b == moved ? y : this.py[b], bz = b == moved ? z : this.pz[b];
            double cx = c == moved ? x : this.px[c], cy = c == moved ? y : this.py[c], cz = c == moved ? z : this.pz[c];
            double ux = bx - ax, uy = by - ay, uz = bz - az, vx = cx - ax, vy = cy - ay, vz = cz - az;
            double nx = uy * vz - uz * vy, ny = uz * vx - ux * vz, nz = ux * vy - uy * vx;
            double l = Math.sqrt(nx * nx + ny * ny + nz * nz);
            return l < 1.0E-14D ? null : new double[]{nx / l, ny / l, nz / l};
        }

        private void collapse(Cand c, PriorityQueue<Cand> heap) {
            int a = c.a, b = c.b;
            this.px[a] = c.x;
            this.py[a] = c.y;
            this.pz[a] = c.z;
            for (int k = 0; k < 10; ++k) this.q[a * 10 + k] += this.q[b * 10 + k];
            this.dead[b] = true;
            this.ver[a]++;
            int[] lb = this.vf[b];
            for (int i = 0; i < this.vfn[b]; ++i) {
                int f = lb[i];
                if (this.face[f * 3] < 0) continue;
                boolean hasA = false;
                for (int k = 0; k < 3; ++k) if (this.face[f * 3 + k] == a) hasA = true;
                if (hasA) {
                    this.face[f * 3] = -1; // the collapsed edge's faces go
                    this.liveFaces--;
                    continue;
                }
                for (int k = 0; k < 3; ++k) if (this.face[f * 3 + k] == b) this.face[f * 3 + k] = a;
                this.addFace(a, f);
            }
            // the faces of a now: new costs of its edges
            int[] la = this.vf[a];
            int w = 0;
            for (int i = 0; i < this.vfn[a]; ++i) {
                int f = la[i];
                if (this.face[f * 3] < 0) continue;
                la[w++] = f; // drop removed faces from the list
                for (int k = 0; k < 3; ++k) {
                    int o = this.face[f * 3 + k];
                    if (o != a) heap.add(this.cand(a, o)); // the older ones of a's edges are stale (its version)
                }
            }
            this.vfn[a] = w;
        }
    }
}
