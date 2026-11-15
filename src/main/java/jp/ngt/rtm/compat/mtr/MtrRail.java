package jp.ngt.rtm.compat.mtr;

import net.minecraft.core.BlockPos;

/**
 * port addition (MTR rail compat): immutable copy of one MTR train rail (snapshot record, see {@link MtrNetwork}).
 * End A is where the geometry parameter s = 0 lies, end B is s = length. Records of MTR rails that did not change
 * are reused between snapshots, so identity means "same MTR rail object, same geometry".
 */
public final class MtrRail {
    /** MTR rail hex id ({@code TwoPositionsBase#getHexId}) */
    public final String id;
    /** node block positions (MTR {@code Position}) of the ends */
    public final int ax, ay, az, bx, by, bz;
    public final long nodeA, nodeB;
    public final MtrRailGeometry geometry;
    /** horizontal length */
    public final double length;
    /** unit tangents pointing into the rail from end A / end B (horizontal) */
    public final double dirAx, dirAz, dirBx, dirBz;
    /** centre line bounds (x / z) */
    public final double minX, minZ, maxX, maxZ;
    /** lowest / highest rail top (y + 0.0625) */
    public final double minTop, maxTop;

    public MtrRail(String id, int ax, int ay, int az, int bx, int by, int bz, MtrRailGeometry geometry) {
        this.id = id;
        this.ax = ax;
        this.ay = ay;
        this.az = az;
        this.bx = bx;
        this.by = by;
        this.bz = bz;
        this.nodeA = BlockPos.asLong(ax, ay, az);
        this.nodeB = BlockPos.asLong(bx, by, bz);
        this.geometry = geometry;
        this.length = geometry.length();
        double[] t = new double[2];
        geometry.tangent(0.0D, t);
        this.dirAx = t[0];
        this.dirAz = t[1];
        geometry.tangent(this.length, t);
        this.dirBx = -t[0];
        this.dirBz = -t[1];
        double x0 = Double.MAX_VALUE, z0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, z1 = -Double.MAX_VALUE;
        double y0 = Double.MAX_VALUE, y1 = -Double.MAX_VALUE;
        int n = Math.max(2, (int) Math.ceil(this.length / 0.5D) + 1);
        double[] p = new double[2];
        for (int i = 0; i < n; ++i) {
            double s = this.length * i / (n - 1);
            geometry.pointXZ(s, p);
            x0 = Math.min(x0, p[0]);
            x1 = Math.max(x1, p[0]);
            z0 = Math.min(z0, p[1]);
            z1 = Math.max(z1, p[1]);
            double y = geometry.height(s);
            y0 = Math.min(y0, y);
            y1 = Math.max(y1, y);
        }
        this.minX = x0;
        this.minZ = z0;
        this.maxX = x1;
        this.maxZ = z1;
        this.minTop = y0 + RailMapMtr.RAIL_TOP;
        this.maxTop = y1 + RailMapMtr.RAIL_TOP;
    }

    public boolean isEndA(long node) {
        return node == this.nodeA;
    }

    /** the other end's node */
    public long otherNode(long node) {
        return node == this.nodeA ? this.nodeB : this.nodeA;
    }

    /** unit tangent pointing into the rail from the given end node */
    public double dirX(long node) {
        return node == this.nodeA ? this.dirAx : this.dirBx;
    }

    public double dirZ(long node) {
        return node == this.nodeA ? this.dirAz : this.dirBz;
    }

    /** rail top at s */
    public double top(double s) {
        return this.geometry.height(s) + RailMapMtr.RAIL_TOP;
    }

    @Override
    public String toString() {
        return "MTR rail " + this.id + " (" + this.ax + "," + this.ay + "," + this.az + ")-(" + this.bx + "," + this.by + "," + this.bz + ") "
                + String.format("%.2f", this.length) + " m";
    }
}
