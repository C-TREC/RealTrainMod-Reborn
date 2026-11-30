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

import jp.ngt.ngtlib.block.TileEntityCustom;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.block.decoration.DecorationModel;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;

public class TileEntityDecoration extends TileEntityCustom {
    private String modelName = DecorationModel.DEFAULT_MODEL.name;

    public TileEntityDecoration(BlockPos pos, BlockState state) {
        super(NGTRegHandler.getTileEntityType(TileEntityDecoration.class), pos, state);
    }

    @Override
    public void readFromNBT(CompoundTag nbt) {
        super.readFromNBT(nbt);
        this.modelName = nbt.getString("ModelName");
    }

    @Override
    public CompoundTag writeToNBT(CompoundTag nbt) {
        super.writeToNBT(nbt);
        nbt.putString("ModelName", this.modelName);
        return nbt;
    }

    public void setModelName(String par1) {
        this.modelName = par1;
        this.sendPacket();
    }

    public String getModelName() {
        return this.modelName;
    }
}
