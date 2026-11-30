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

package jp.ngt.mcte.block;

import jp.ngt.mcte.block.RSPortSet.PortType;
import jp.ngt.mcte.world.MCTEWorld;
import tw.com.c_trec.rtmr.mcte.world.MiniatureServerLevel;
import jp.ngt.ngtlib.block.BlockArgHolder;
import jp.ngt.ngtlib.block.BlockCustomWithMeta;
import jp.ngt.ngtlib.block.BlockUtil;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyMaterial;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

public class BlockPort extends BlockCustomWithMeta {
    public final PortType type;

    public BlockPort(PortType par1) {
        // 1.12 super(Material.ROCK); isOpaqueCube true; shouldCheckWeakPower = (type == OUT)
        super(LegacyBlockProps.of(LegacyMaterial.ROCK).opaqueCube().redstoneConductor(par1 == PortType.OUT));
        this.type = par1;
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    //隣からRS入力
    @Override
    protected void neighborChanged(BlockArgHolder holder) {
        // 1.12: only inside a miniature (world instanceof MCTEWorld); port: the ServerLevel view of an MCTEWorld
        //  (a miniature without simulation calls onMiniatureNeighborChanged itself)
        if (holder.getWorld() instanceof MiniatureServerLevel level) {
            this.onMiniatureNeighborChanged(level.getMCTEWorld(), holder.getBlockPos());
        }
    }

    /** 1.12 neighborChanged in an MCTEWorld */
    public void onMiniatureNeighborChanged(MCTEWorld world, BlockPos pos) {
        if (this.type == PortType.OUT) {
            int power = world.getStrongPower(pos);
            if (BlockUtil.getMetadata(world, pos) != power) {
                world.setBlock(pos, this.getStateFromMeta(power), 3);
                world.onPortChanged(pos.getX(), pos.getY(), pos.getZ());
            }
        }
    }

    @Override
    protected int getWeakPower(BlockArgHolder holder) {
        return this.getStrongPower(holder);
    }

    @Override
    protected int getStrongPower(BlockArgHolder holder) {
        int meta = BlockUtil.getMetadata(holder.getBlockAccess(), holder.getBlockPos());
        return this.type == PortType.IN ? meta : 0;
    }

    @Override
    public boolean isSignalSource(BlockState state) {
        return true;
    }
}
