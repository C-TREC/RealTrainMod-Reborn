/*
 *
 *  * RealTrainMod 1.7.10 / KaizPatchX
 *  *
 *  * Original code (c) NGT-5479 (RealTrainMod), distributed with permission; see LICENSE.txt.
 *  * Modifications (c) 2021 Kaiz_JP and other contributors (KaizPatchX).
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * The KaizPatchX and RealTrainMod:Reborn changes are licensed under the GNU Lesser General Public
 *  * License version 3 (with the Original RTM Author Exception).
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.ngtlib.math;

import net.minecraft.util.Mth;

/**
 * 1.7.10 NGTLib / KaizPatchX class (K ngtlib/math/VecHelper.java), called by pack render scripts (platform doors).
 * KaizPatchX behavior (user decision 2026-11-11): script-callable class with K's code
 * (1.7.10 MathHelper.sin/cos = 1.20 Mth.sin/cos, same 65536-entry table).
 */
public class VecHelper {
    public static float[] rotateAroundX(float x, float y, float z, float rotation) {
        float r = NGTMath.toRadians(rotation);
        float f1 = Mth.cos(r);
        float f2 = Mth.sin(r);
        float y2 = y * f1 + z * f2;
        float z2 = z * f1 - y * f2;
        return new float[]{x, y2, z2};
    }

    public static float[] rotateAroundY(float x, float y, float z, float rotation) {
        float r = NGTMath.toRadians(rotation);
        float f1 = Mth.cos(r);
        float f2 = Mth.sin(r);
        float x2 = x * f1 + z * f2;
        float z2 = z * f1 - x * f2;
        return new float[]{x2, y, z2};
    }

    public static float[] rotateAroundZ(float x, float y, float z, float rotation) {
        float r = NGTMath.toRadians(rotation);
        float f1 = Mth.cos(r);
        float f2 = Mth.sin(r);
        float x2 = x * f1 + y * f2;
        float y2 = y * f1 - x * f2;
        return new float[]{x2, y2, z};
    }
}
