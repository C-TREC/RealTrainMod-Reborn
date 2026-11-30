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

package jp.ngt.ngtlib.math;

import net.minecraft.core.Direction;

public enum Axis {
    POSITIVE_X(Direction.EAST),
    NEGATIVE_X(Direction.WEST),
    POSITIVE_Y(Direction.UP),
    NEGATIVE_Y(Direction.DOWN),
    POSITIVE_Z(Direction.SOUTH),
    NEGATIVE_Z(Direction.NORTH);

    public final Direction face;

    private Axis(Direction par1) {
        this.face = par1;
    }
}
