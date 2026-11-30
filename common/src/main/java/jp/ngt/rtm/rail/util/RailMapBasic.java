/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.rtm.rail.util;

import com.anatawa12.fixRtm.Deprecation;
import jp.ngt.ngtlib.math.BezierCurve;
import jp.ngt.ngtlib.math.ILine;
import jp.ngt.ngtlib.math.LinePosPool;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.math.StraightLine;
import net.minecraft.world.level.Level;
import tw.com.c_trec.rtmr.rail.RailSampleMemo;

public class RailMapBasic extends RailMap {
    protected final RailPosition startRP;
    protected final RailPosition endRP;
    protected double length;

    protected ILine lineHorizontal;
    protected ILine lineVertical;

    public final int fixRTMRailMapVersion;
    public static int fixRTMRailMapVersionCurrent = 1;

    @Deprecated
    public RailMapBasic(RailPosition par1, RailPosition par2) {
        this(par1, par2, 0);
        Deprecation.found("RailMapBasic#RailMapBasic");
    }

    public RailMapBasic(RailPosition par1, RailPosition par2, int version) {
        super();
        this.startRP = par1;
        this.endRP = par2;
        this.fixRTMRailMapVersion = version;
        if (this.startRP.cantEdge * this.startRP.cantCenter < 0) {
            this.startRP.cantCenter = -this.startRP.cantCenter;
        } else if (this.startRP.cantEdge * this.startRP.cantCenter == 0 && this.endRP.cantEdge * this.startRP.cantCenter > 0) {
            this.startRP.cantCenter = -this.startRP.cantCenter;
        }
        this.endRP.cantCenter = this.startRP.cantCenter;
        this.createLine();
    }

    protected void createLine() {
        double x0 = this.startRP.posX;
        double y0 = this.startRP.posY;
        double z0 = this.startRP.posZ;
        double x1 = this.endRP.posX;
        double y1 = this.endRP.posY;
        double z1 = this.endRP.posZ;

        boolean flag1 = (this.endRP.direction - this.startRP.direction) % 4 == 0;
        boolean flag2 = (z0 == z1 || x0 == x1);
        boolean flag3 = (Math.abs(z0 - z1) == Math.abs(x0 - x1) && this.startRP.direction % 2 != 0 && this.endRP.direction % 2 != 0);

        boolean fixRTMV1 = fixRTMRailMapVersion >= 1 &&
                (startRP.anchorYaw != NGTMath.wrapAngle(startRP.direction * 45.0F)
                        || endRP.anchorYaw != NGTMath.wrapAngle(endRP.direction * 45.0F));

        if (flag1 && (flag2 || flag3) && !fixRTMV1) {
            this.lineHorizontal = new StraightLine(z0, x0, z1, x1);
        } else {
            double ddz = Math.abs(z1 - z0);
            double ddx = Math.abs(x1 - x0);
            double max = ddz >= ddx ? ddz : ddx;
            double min = ddz <= ddx ? ddz : ddx;
            if (this.startRP.anchorLengthHorizontal <= 0.0F) {
                boolean b0 = this.startRP.direction % 2 == 0;
                double d1 = b0 ? max : min;
                this.startRP.anchorLengthHorizontal = (float) (d1 * RailPosition.Anchor_Correction_Value);
            }

            if (this.endRP.anchorLengthHorizontal <= 0.0F) {
                boolean b0 = this.endRP.direction % 2 == 0;
                double d1 = b0 ? max : min;
                this.endRP.anchorLengthHorizontal = (float) (d1 * RailPosition.Anchor_Correction_Value);
            }

            double d1 = NGTMath.cos(this.startRP.anchorYaw) * this.startRP.anchorLengthHorizontal;
            double d2 = NGTMath.sin(this.startRP.anchorYaw) * this.startRP.anchorLengthHorizontal;
            double d3 = NGTMath.cos(this.endRP.anchorYaw) * this.endRP.anchorLengthHorizontal;
            double d4 = NGTMath.sin(this.endRP.anchorYaw) * this.endRP.anchorLengthHorizontal;
            this.lineHorizontal = new BezierCurve(z0, x0, z0 + d1, x0 + d2, z1 + d3, x1 + d4, z1, x1);
        }

        double lenXZ = Math.sqrt(NGTMath.pow(x1 - x0, 2) + NGTMath.pow(z1 - z0, 2));

        boolean flagV1 = (this.startRP.anchorLengthVertical == 0.0F && this.endRP.anchorLengthVertical == 0.0F);
        if (flagV1) {
            this.lineVertical = new StraightLine(0.0D, y0, lenXZ, y1);
        } else {
            double d1 = NGTMath.cos(this.startRP.anchorPitch) * this.startRP.anchorLengthVertical;
            double d2 = NGTMath.sin(this.startRP.anchorPitch) * this.startRP.anchorLengthVertical;
            double d3 = NGTMath.cos(this.endRP.anchorPitch) * this.endRP.anchorLengthVertical;
            double d4 = NGTMath.sin(this.endRP.anchorPitch) * this.endRP.anchorLengthVertical;
            this.lineVertical = new BezierCurve(0.0D, y0, d1, y0 + d2, lenXZ - d3, y1 + d4, lenXZ, y1);
        }
    }

    /** port (perf): the horizontal line (replaced only by createLine / RailMapTurntable), for render caches' keys */
    public ILine getLineHorizontal() {
        return this.lineHorizontal;
    }

    /** port (perf): the vertical line, see {@link #getLineHorizontal} */
    public ILine getLineVertical() {
        return this.lineVertical;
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
        if (this.length <= 0.0D) {
            double height = this.endRP.posY - this.startRP.posY;
            if (height == 0.0D) {
                this.length = this.lineHorizontal.getLength();
            } else {
                double d0 = this.lineHorizontal.getLength();
                this.length = Math.sqrt(d0 * d0 + height * height);
            }
        }
        return this.length;
    }

    @Override
    public int getNearlestPoint(int par1, double par2, double par3) {
        return this.lineHorizontal.getNearlestPoint(par1, par2, par3);
    }

    @Override
    public double[] getRailPos(int par1, int par2) {
        RailSampleMemo.Split m = this.memoSplit(par1, par2);
        if (m != null) {
            if (m.has(par2, RailSampleMemo.POS)) return LinePosPool.get(m.posA[par2], m.posB[par2]);
            double[] p = this.railPos(par1, par2);
            m.posA[par2] = p[0];
            m.posB[par2] = p[1];
            m.set(par2, RailSampleMemo.POS);
            return p;
        }
        return this.railPos(par1, par2);
    }

    private double[] railPos(int par1, int par2) {
        double ratio = par1 == 0 ? 0.0D : (double) par2 / (double) par1;
        return this.getRailPos(ratio);
    }

    public double[] getRailPos(double ratio) {
        return this.lineHorizontal.getPoint(ratio);
    }

    @Override
    public double getRailHeight(int par1, int par2) {
        RailSampleMemo.Split m = this.memoSplit(par1, par2);
        if (m != null) {
            if (!m.has(par2, RailSampleMemo.HEIGHT)) {
                m.height[par2] = this.railHeight(par1, par2);
                m.set(par2, RailSampleMemo.HEIGHT);
            }
            return m.height[par2];
        }
        return this.railHeight(par1, par2);
    }

    private double railHeight(int par1, int par2) {
        double ratio = par1 == 0 ? 0.0D : (double) par2 / (double) par1;
        return this.getRailHeight(ratio);
    }

    public double getRailHeight(double ratio) {
        float railWidth = 3.0F;
        double height = this.lineVertical.getPoint(ratio)[1];
        float cant = this.getRailRoll(ratio);
        if (cant != 0.0F) {
            double h2 = Math.abs(NGTMath.sin(cant) * railWidth * 0.5F);
            height += h2;
        }
        return height;
    }

    @Override
    public float getRailYaw(int par1, int par2) {
        RailSampleMemo.Split m = this.memoSplit(par1, par2);
        if (m != null) {
            if (!m.has(par2, RailSampleMemo.YAW)) {
                m.yaw[par2] = this.railYaw(par1, par2);
                m.set(par2, RailSampleMemo.YAW);
            }
            return m.yaw[par2];
        }
        return this.railYaw(par1, par2);
    }

    private float railYaw(int par1, int par2) {
        double ratio = par1 == 0 ? 0.0D : (double) par2 / (double) par1;
        return this.getRailYaw(ratio);
    }

    public float getRailYaw(double ratio) {
        return NGTMath.toDegrees((float) this.lineHorizontal.getSlope(ratio));
    }

    @Override
    public float getRailPitch(int par1, int par2) {
        RailSampleMemo.Split m = this.memoSplit(par1, par2);
        if (m != null) {
            if (!m.has(par2, RailSampleMemo.PITCH)) {
                m.pitch[par2] = this.railPitch(par1, par2);
                m.set(par2, RailSampleMemo.PITCH);
            }
            return m.pitch[par2];
        }
        return this.railPitch(par1, par2);
    }

    private float railPitch(int par1, int par2) {
        double ratio = par1 == 0 ? 0.0D : (double) par2 / (double) par1;
        return this.getRailPitch(ratio);
    }

    public float getRailPitch(double ratio) {
        return NGTMath.toDegrees((float) this.lineVertical.getSlope(ratio));
    }

    @Override
    public float getRailRoll(int split, int t) {
        RailSampleMemo.Split m = this.memoSplit(split, t);
        if (m != null) {
            if (!m.has(t, RailSampleMemo.ROLL)) {
                m.roll[t] = this.railRoll(split, t);
                m.set(t, RailSampleMemo.ROLL);
            }
            return m.roll[t];
        }
        return this.railRoll(split, t);
    }

    private float railRoll(int split, int t) {
        double ratio = split == 0 ? 0.0D : (double) t / (double) split;
        return this.getRailRoll(ratio);
    }

    /** port (perf): render-thread sample memo ({@link RailSampleMemo}) */
    private RailSampleMemo sampleMemo;

    /**
     * port (perf): the stored samples of {@code split} when {@code index} is one of its sample points and this is the
     * render thread, else null (computed as before). Only RailMapBasic / RailMapSwitch: their lines are only replaced
     * by createLine (RailMapTurntable moves its line); every input of the samples is checked on each use.
     */
    private RailSampleMemo.Split memoSplit(int split, int index) {
        if (split <= 0 || index < 0 || index > split || split > RailSampleMemo.MAX_SPLIT || !RailSampleMemo.active()) {
            return null;
        }
        Class<?> c = this.getClass();
        if (c != RailMapBasic.class && c != RailMapSwitch.class) return null;
        RailSampleMemo m = this.sampleMemo;
        if (m == null) this.sampleMemo = m = new RailSampleMemo();
        m.matches(this.lineHorizontal, this.lineVertical, this.startRP.posY, this.endRP.posY, this.startRP.cantEdge,
                this.startRP.cantCenter, this.startRP.cantRandom, this.endRP.cantEdge);
        return m.split(split);
    }

    public float getRailRoll(double ratio) {
        float ft = (float) (2.0D * Math.max(0.0D, Math.min(1.0D, ratio)));
        float c1 = (ft <= 1.0F) ? ((1.0F - ft) * this.startRP.cantEdge) : ((ft - 1.0F) * -this.endRP.cantEdge);
        float c2 = (ft <= 1.0F) ? (ft * this.startRP.cantCenter) : ((2.0F - ft) * this.startRP.cantCenter);
        float cunt = c1 + c2;
        float rand = 0.0F;
        if (this.startRP.cantRandom > 0.0F) {
            float x = (float) (getLength() * ratio) * this.startRP.cantRandom;
            float scale = 3.0F;
            rand = NGTMath.getSin(x) + NGTMath.getSin(x * 0.51F) + NGTMath.getSin(x * 0.252F) + NGTMath.getSin(x * 0.1253F) * 0.25F * scale;
        }
        return cunt + rand;
    }

    public boolean hasPoint(int x, int z) {
        boolean flag1 = this.startRP.blockX == x && this.startRP.blockZ == z;
        boolean flag2 = this.endRP.blockX == x && this.endRP.blockZ == z;
        return flag1 || flag2;
    }

    public boolean isGettingPowered(Level world) {
        return this.startRP.checkRSInput(world) && this.endRP.checkRSInput(world);
    }
}