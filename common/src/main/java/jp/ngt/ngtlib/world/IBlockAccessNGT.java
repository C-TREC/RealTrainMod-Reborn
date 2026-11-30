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

package jp.ngt.ngtlib.world;

import jp.ngt.ngtlib.block.BlockSet;
import net.minecraft.world.level.BlockAndTintGetter;

/** 1.12 IBlockAccess -&gt; 1.20 {@link BlockAndTintGetter} (what the block renderer reads) */
public interface IBlockAccessNGT extends BlockAndTintGetter {
    BlockSet getBlockSet(int x, int y, int z);
}
