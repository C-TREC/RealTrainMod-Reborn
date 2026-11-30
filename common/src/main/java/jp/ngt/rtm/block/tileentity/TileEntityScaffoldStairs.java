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

package jp.ngt.rtm.block.tileentity;

import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.math.PooledVec3;
import jp.ngt.ngtlib.math.Vec3;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.modelpack.ResourceType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

@SuppressWarnings("rawtypes")
public class TileEntityScaffoldStairs extends TileEntityScaffold {
    public TileEntityScaffoldStairs(BlockPos pos, BlockState state) {
        super(NGTRegHandler.getTileEntityType(TileEntityScaffoldStairs.class), pos, state);
    }

    @Override
    protected ResourceType getSubType() {
        return RTMResource.ORNAMENT_STAIR;
    }

    @Override
    protected Vec3 getVec(float par1) {
        double d0 = NGTMath.sin(45.0F);
        return PooledVec3.create(0.0F, par1 * d0, par1 * d0);
    }
}
