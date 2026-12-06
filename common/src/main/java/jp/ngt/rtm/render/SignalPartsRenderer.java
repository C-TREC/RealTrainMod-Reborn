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

package jp.ngt.rtm.render;

import jp.ngt.rtm.electric.TileEntitySignal;
import jp.ngt.rtm.modelpack.modelset.ModelSetSignal;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public class SignalPartsRenderer extends TileEntityPartsRenderer<ModelSetSignal> {
    public SignalPartsRenderer(String... par1) {
        super(par1);
    }

    public int getTick(BlockEntity par1) {
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyDrawRecorder.volatileInput(); // port (perf): input a record cannot hold
        return par1 == null ? 0 : ((TileEntitySignal) par1).tick;
    }

    public float getBlockDirection(BlockEntity par1) {
        if (par1 == null) {
            return 0.0F;
        }
        return ((TileEntitySignal) par1).getBlockDirection();
    }

    /**
     * KaizPatchX addition (add-only, user decision 2026-11-11; RTM-Machine-v2.0 scripts call it): the X rotation
     * (AppleExtended TileEntityPlaceable#getRotationX)
     */
    public float getPitch(BlockEntity par1) {
        if (par1 == null) {
            return 0.0F;
        }
        return ((TileEntitySignal) par1).getRotationX();
    }

    /**
     * KaizPatchX addition (add-only, user decision 2026-11-11): the Z rotation (AppleExtended
     * TileEntityPlaceable#getRotationZ)
     */
    public float getRoll(BlockEntity par1) {
        if (par1 == null) {
            return 0.0F;
        }
        return ((TileEntitySignal) par1).getRotationZ();
    }

    public float getRotation(BlockEntity par1) {
        if (par1 == null) {
            return 0.0F;
        }
        return ((TileEntitySignal) par1).getRotation();
    }

    public int getSignal(BlockEntity par1) {
        if (par1 == null) {
            return 0;
        }
        return ((TileEntitySignal) par1).getSignal();
    }

    public Block getBlock(BlockEntity par1) {
        if (par1 == null) {
            return Blocks.AIR;
        }
        return ((TileEntitySignal) par1).getRenderBlock();
    }

    public boolean isOpaqueCube(BlockEntity par1) {
        if (par1 == null) {
            return true;
        }
        return par1.getLevel().getBlockState(par1.getBlockPos()).isSolidRender(par1.getLevel(), par1.getBlockPos());
    }
}