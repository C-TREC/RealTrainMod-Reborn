package jp.ngt.rtm.compat.mtr;

import jp.ngt.rtm.modelpack.state.ResourceStateRail;
import jp.ngt.rtm.rail.TileEntityLargeRailCore;
import jp.ngt.rtm.rail.util.RailMap;
import jp.ngt.rtm.rail.util.RailPosition;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.List;

/**
 * port addition (MTR rail compat): an MTR rail as an RTM {@link RailMap}, for RTM bogies / train placement / installed
 * objects. Index i of split = position u = i / split * total along the rail, where total = extA + length + extB:
 * u 0..extA is a straight extension before end A (only at an MTR dead end next to an RTM rail end, so that bogies
 * can cross the one-block gap between the MTR node and the RTM rail, see {@link MtrRailCompat}), then the MTR centre
 * line (geometry s = u - extA), then the extension after end B.
 * <ul>
 * <li>rail top = MTR node height + 0.0625 (the top of an RTM rail of marker height 0 in the same block); MTR draws its
 * rails 0.3 mm higher</li>
 * <li>yaw = RTM convention atan2(dx, dz) (= 90 degrees - MTR angle), pitch = atan(dy / horizontal), roll = 0 (MTR has
 * no cant)</li>
 * <li>equals / hashCode: the MTR rail id (the RailMap default compares only the start block: two MTR rails leaving
 * the same node would be "equal")</li>
 * <li>never places, breaks or checks blocks (MTR draws its own rails)</li>
 * </ul>
 */
public final class RailMapMtr extends RailMap {
    /** BlockLargeRailBase.THICKNESS: rail top above the node block's bottom (RTM marker height 0) */
    public static final double RAIL_TOP = 0.0625D;

    public final MtrRail rail;
    public final double extA, extB;
    private final double total;
    private final RailPosition startRP, endRP;

    public RailMapMtr(MtrRail rail, double extA, double extB) {
        this.rail = rail;
        this.extA = extA;
        this.extB = extB;
        this.total = extA + rail.length + extB;
        double[] a = this.point(0.0D);
        double[] b = this.point(this.total);
        this.startRP = rp(rail.ax, rail.ay, rail.az, yaw(-rail.dirAx, -rail.dirAz), a[0], this.heightAtU(0.0D), a[1]);
        this.endRP = rp(rail.bx, rail.by, rail.bz, yaw(-rail.dirBx, -rail.dirBz), b[0], this.heightAtU(this.total), b[1]);
    }

    private static float yaw(double dx, double dz) {
        return (float) Math.toDegrees(Math.atan2(dx, dz));
    }

    /** RTM RailPosition at the end (direction = the outward heading rounded to 45 degrees), placed exactly */
    private static RailPosition rp(int x, int y, int z, float outwardYaw, double px, double py, double pz) {
        int dir = Math.round(outwardYaw / 45.0F) & 7;
        RailPosition rp = new RailPosition(x, y, z, dir, 0);
        rp.anchorYaw = jp.ngt.ngtlib.math.NGTMath.wrapAngle(outwardYaw);
        rp.setPosition(px, py, pz);
        return rp;
    }

    public double total() {
        return this.total;
    }

    /** u (0..total) -> geometry s (may be outside 0..length on the extensions) */
    public double toS(double u) {
        return u - this.extA;
    }

    /** {x, z} at u, the extensions continue the end tangents */
    public double[] point(double u) {
        double s = u - this.extA;
        double[] p = new double[2];
        if (s < 0.0D) {
            this.rail.geometry.pointXZ(0.0D, p);
            p[0] += this.rail.dirAx * s;
            p[1] += this.rail.dirAz * s;
        } else if (s > this.rail.length) {
            this.rail.geometry.pointXZ(this.rail.length, p);
            double d = s - this.rail.length;
            p[0] -= this.rail.dirBx * d;
            p[1] -= this.rail.dirBz * d;
        } else {
            this.rail.geometry.pointXZ(s, p);
        }
        return p;
    }

    public double heightAtU(double u) {
        return this.rail.geometry.height(u - this.extA) + RAIL_TOP;
    }

    /** unit tangent (direction of increasing u) */
    public double[] tangentAtU(double u) {
        double[] t = new double[2];
        this.rail.geometry.tangent(u - this.extA, t);
        return t;
    }

    /**
     * u of the point nearest to (x, z): the centre line, or the extension line beyond an end. With
     * {@code unbounded} the result continues beyond 0 / total along the end tangents (negative / > total = past the
     * end), for the routing.
     */
    public double nearestU(double x, double z, boolean unbounded) {
        MtrRail r = this.rail;
        double s = r.geometry.nearest(x, z);
        double[] p = new double[2];
        if (s <= 1.0E-9D) {
            r.geometry.pointXZ(0.0D, p);
            double back = -((x - p[0]) * r.dirAx + (z - p[1]) * r.dirAz);
            if (back > 0.0D) {
                s = -back;
            }
        } else if (s >= r.length - 1.0E-9D) {
            r.geometry.pointXZ(r.length, p);
            double fwd = -((x - p[0]) * r.dirBx + (z - p[1]) * r.dirBz);
            if (fwd > 0.0D) {
                s = r.length + fwd;
            }
        }
        double u = s + this.extA;
        if (!unbounded) {
            u = u < 0.0D ? 0.0D : (u > this.total ? this.total : u);
        }
        return u;
    }

    private double uOf(int split, int index) {
        return split == 0 ? 0.0D : this.total * (double) index / (double) split;
    }

    @Override
    public RailPosition getStartRP() {
        return this.startRP;
    }

    @Override
    public RailPosition getEndRP() {
        return this.endRP;
    }

    @Override
    public double getLength() {
        double dy = (double) (this.rail.by - this.rail.ay);
        return dy == 0.0D ? this.total : Math.sqrt(this.total * this.total + dy * dy);
    }

    @Override
    public int getNearlestPoint(int split, double x, double z) {
        if (this.total <= 0.0D) {
            return 0;
        }
        double u = this.nearestU(x, z, false);
        int i = (int) Math.round(u / this.total * (double) split);
        return i < 0 ? 0 : (i > split ? split : i);
    }

    @Override
    public double[] getRailPos(int split, int index) {
        double[] p = this.point(this.uOf(split, index));
        return new double[]{p[1], p[0]};
    }

    @Override
    public double getRailHeight(int split, int index) {
        return this.heightAtU(this.uOf(split, index));
    }

    @Override
    public float getRailYaw(int split, int index) {
        double[] t = this.tangentAtU(this.uOf(split, index));
        return yaw(t[0], t[1]);
    }

    @Override
    public float getRailPitch(int split, int index) {
        double s = this.uOf(split, index) - this.extA;
        if (s < 0.0D || s > this.rail.length) {
            return 0.0F;
        }
        return (float) Math.toDegrees(Math.atan(this.rail.geometry.slope(s)));
    }

    @Override
    public float getRailRoll(int split, int index) {
        return 0.0F;
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof RailMapMtr && ((RailMapMtr) obj).rail.id.equals(this.rail.id);
    }

    @Override
    public int hashCode() {
        return this.rail.id.hashCode();
    }

    /* MTR draws and owns its rails: nothing is ever placed, broken or checked in the world */

    @Override
    protected void createRailList(ResourceStateRail prop) {
        this.rails.clear();
    }

    @Override
    public void setRail(Level world, Block block, int x0, int y0, int z0, ResourceStateRail prop) {
    }

    @Override
    public void prepareBaseBlocks(Level world, int x0, int y0, int z0) {
    }

    @Override
    public void placeRailBlocks(Level world, Block block, int x0, int y0, int z0, ResourceStateRail prop) {
    }

    @Override
    public void breakRail(Level world, ResourceStateRail prop, TileEntityLargeRailCore core) {
    }

    @Override
    public boolean canPlaceRail(Level world, boolean isCreative, ResourceStateRail prop) {
        return false;
    }

    @Override
    public List<int[]> getRailBlockList(ResourceStateRail prop, boolean regenerate) {
        return new ArrayList<>();
    }

    @Override
    public List<int[]> getExistingRailBlockList(ResourceStateRail prop, boolean regenerate) {
        return new ArrayList<>();
    }

    @Override
    public String toString() {
        return "RailMapMtr[" + this.rail + (this.extA > 0.0D || this.extB > 0.0D ? String.format(", ext %.2f / %.2f", this.extA, this.extB) : "") + "]";
    }
}
