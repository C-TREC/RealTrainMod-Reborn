/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.rtm.block.tileentity;

import jp.ngt.ngtlib.block.EnumFace;
import jp.ngt.rtm.RTMBlock;
import jp.ngt.rtm.block.BlockMirror.MirrorType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * ブロック1つの鏡面
 * <p>
 * port (user decision 2026-11-13: mirror reflections drawn): KaizPatchX 1.7.10 MirrorComponent (AppleExtended 1.12
 * had an empty dummy here and drew nothing). The viewer is the main camera's eye position instead of the 1.7.10
 * renderViewEntity (same point in first person; in third person the reflection follows the camera that is shown).
 */
public class MirrorComponent {
    public MirrorObject mirrorObject;
    public final int blockX;
    public final int blockY;
    public final int blockZ;
    public final double mirrorX;
    public final double mirrorY;
    public final double mirrorZ;

    /**
     * プレーヤーから鏡中心への視線
     */
    private float lookX;
    private float lookY;
    private float lookZ;
    public float uMin;
    public float uMax;
    public float vMin;
    public float vMax;

    public boolean calledFromRenderer;
    private boolean skipRender = false;

    private final float[] whPos = new float[4];

    public MirrorComponent(int x, int y, int z, MirrorType type, EnumFace face) {
        this.blockX = x;
        this.blockY = y;
        this.blockZ = z;

        //鏡面の中心
        float f0 = type == MirrorType.Mono_Panel ? -0.4375F : 0.5F;
        this.mirrorX = (double) this.blockX + 0.5D + (double) (face.normal[0] * f0);
        this.mirrorY = (double) this.blockY + 0.5D + (double) (face.normal[1] * f0);
        this.mirrorZ = (double) this.blockZ + 0.5D + (double) (face.normal[2] * f0);
    }

    public Vec3 getMirrorPos(EnumFace face) {
        double x = this.mirrorX * (double) Math.abs(face.normal[0]);
        double y = this.mirrorY * (double) Math.abs(face.normal[1]);
        double z = this.mirrorZ * (double) Math.abs(face.normal[2]);
        return new Vec3(x, y, z);
    }

    /** 1.7.10 update(MirrorObject, EntityLivingBase viewer): {@code eye} = the viewer's eye position */
    public void update(MirrorObject obj, Vec3 eye, Level level) {
        EnumFace face = obj.face;

        //視線ベクトル
        float vx = (float) (this.mirrorX - eye.x);
        float vy = (float) (this.mirrorY - eye.y);
        float vz = (float) (this.mirrorZ - eye.z);
        this.lookX = vx;
        this.lookY = vy;
        this.lookZ = vz;

        this.skipRender = !(this.canLook(face) && this.calledFromRenderer);
        this.calledFromRenderer = false;

        if (obj.type == MirrorType.Hexa_Cube) {
            BlockPos pos = new BlockPos(this.blockX + (int) face.normal[0], this.blockY + (int) face.normal[1], this.blockZ + (int) face.normal[2]);
            BlockState state = level.getBlockState(pos);
            // 1.7.10 Block#isNormalCube (opaque full cube, not a power source) -> 1.20 isRedstoneConductor
            this.skipRender |= (state.isRedstoneConductor(level, pos) || state.getBlock() == RTMBlock.mirrorCube);
        }

        if (this.skipRender) {
            return;
        }

        //反転した視線ベクトル(相対座標)
        float fx = vx * face.flip[0];
        float fy = vy * face.flip[1];
        float fz = vz * face.flip[2];

        float xn = fx - 0.5F;
        float xp = fx + 0.5F;
        float yn = fy - 0.5F;
        float yp = fy + 0.5F;
        float zn = fz - 0.5F;
        float zp = fz + 0.5F;

        switch (face) {
            case BOTTOM:
                this.setupUV(obj, -zp, -zn, xn, xp, fy);
                break;
            case TOP:
                this.setupUV(obj, zn, zp, xn, xp, fy);
                break;
            case BACK:
                this.setupUV(obj, -yp, -yn, -xp, -xn, fz);
                break;
            case FRONT:
                this.setupUV(obj, -yp, -yn, xn, xp, fz);
                break;
            case LEFT:
                this.setupUV(obj, -yp, -yn, zn, zp, fx);
                break;
            case RIGHT:
                this.setupUV(obj, -yp, -yn, -zp, -zn, fx);
                break;
            default:
                break;
        }
    }

    private void setupUV(MirrorObject obj, float hNeg, float hPos, float wNeg, float wPos, float d) {
        obj.setSize(-hNeg, -hPos, -wPos, -wNeg);

        this.whPos[0] = wPos;
        this.whPos[1] = wNeg;
        this.whPos[2] = hPos;
        this.whPos[3] = hNeg;
    }

    public void updateFrustrum(float t, float b, float l, float r) {
        double w = 1.0D / (double) (r - l);
        double h = 1.0D / (double) (t - b);
        this.uMin = (float) ((double) (-l - this.whPos[0]) * w);
        this.uMax = (float) ((double) (-l - this.whPos[1]) * w);
        this.vMin = (float) ((double) (-b - this.whPos[2]) * h);
        this.vMax = (float) ((double) (-b - this.whPos[3]) * h);
    }

    public boolean skipRender() {
        return this.skipRender;
    }

    /**
     * 鏡面がプレーヤーから見えてるかどうか
     */
    private boolean canLook(EnumFace face) {
        float f0 = this.lookX * face.normal[0] + this.lookY * face.normal[1] + this.lookZ * face.normal[2];
        return f0 <= 0.0F;
    }
}
