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

package jp.apple.appleextended.tileentity;

import jp.ngt.ngtlib.block.TileEntityPlaceable;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.modelpack.IResourceSelector;
import jp.ngt.rtm.modelpack.modelset.ModelSetTrain;
import jp.ngt.rtm.modelpack.state.ResourceState;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A train model (body + both bogies) shown as a block. port: TileEntityCustom provides the 1.12 overrides of this
 * class (update packet / tag = the full writeToNBT, applied with readFromNBT).
 */
@SuppressWarnings({"rawtypes"})
public class TileEntityTrainModel extends TileEntityPlaceable implements IResourceSelector<ModelSetTrain> {

    private final ResourceState<ModelSetTrain> resourceState;

    public TileEntityTrainModel(BlockPos pos, BlockState state) {
        super(NGTRegHandler.getTileEntityType(TileEntityTrainModel.class), pos, state);
        this.resourceState = new ResourceState<>(
                RTMResource.TRAIN_EC,
                this
        );
        if (this.resourceState.getResourceName() == null) {
            this.resourceState.setResourceName("Dummy");
        }
    }

    @Override
    public ResourceState<ModelSetTrain> getResourceState() {
        return this.resourceState;
    }

    @Override
    public void updateResourceState() {
        this.markDirty();
        if (this.level != null && !this.level.isClientSide) {
            this.level.sendBlockUpdated(this.worldPosition,
                    this.level.getBlockState(this.worldPosition),
                    this.level.getBlockState(this.worldPosition), 3);
        }
    }

    @Override
    public int[] getSelectorPos() {
        BlockPos pos = this.getPos();
        return new int[]{pos.getX(), pos.getY(), pos.getZ()};
    }

    @Override
    public boolean closeGui(ResourceState par1) {
        return true;
    }

    @Override
    public void readFromNBT(CompoundTag compound) {
        super.readFromNBT(compound);
        if (compound.contains("State")) {
            this.resourceState.readFromNBT(compound.getCompound("State"));
        } else {
            this.resourceState.readFromNBT(compound);
        }
    }

    @Override
    public CompoundTag writeToNBT(CompoundTag compound) {
        super.writeToNBT(compound);
        compound.put("State", this.resourceState.writeToNBT());
        return compound;
    }
}
