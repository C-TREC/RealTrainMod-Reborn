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

package jp.ngt.mcte.editor;

import net.minecraft.core.Direction;

import org.jetbrains.annotations.Nullable;

public enum EditorTransform {
    Transform_RotateX(Direction.EAST, null),
    Transform_RotateY(Direction.UP, null),
    Transform_RotateZ(Direction.SOUTH, null),
    Transform_MirrorX(Direction.UP, Direction.UP),
    Transform_MirrorY(Direction.SOUTH, Direction.SOUTH),
    Transform_MirrorZ(Direction.UP, Direction.UP);

    public final Direction axis1;
    @Nullable
    public final Direction axis2;

    private EditorTransform(Direction par1, @Nullable Direction par2) {
        this.axis1 = par1;
        this.axis2 = par2;
    }
}