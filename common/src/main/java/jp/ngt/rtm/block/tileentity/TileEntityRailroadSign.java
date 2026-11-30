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

import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.ngtlib.block.TileEntityPlaceable;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.modelpack.IResourceSelector;
import jp.ngt.rtm.modelpack.modelset.TextureSetRRS;
import jp.ngt.rtm.modelpack.state.ResourceState;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

@SuppressWarnings("rawtypes")
public class TileEntityRailroadSign extends TileEntityPlaceable implements IResourceSelector {
    private ResourceState<TextureSetRRS> state = new ResourceState<>(RTMResource.RRS, this);

    public TileEntityRailroadSign(BlockPos pos, BlockState blockState) {
        super(NGTRegHandler.getTileEntityType(TileEntityRailroadSign.class), pos, blockState);
    }

    @Override
    public void readFromNBT(CompoundTag nbt) {
        super.readFromNBT(nbt);
        this.state.readFromNBT(nbt.getCompound("State"));
        if (this.state.version < 1) {
            this.getResourceState().setResourceName(nbt.getString("textureName"));
        }
    }

    @Override
    public CompoundTag writeToNBT(CompoundTag nbt) {
        super.writeToNBT(nbt);
        nbt.put("State", this.state.writeToNBT());
        return nbt;
    }

    @Override
    @Environment(EnvType.CLIENT)
    public AABB getRenderBoundingBox() {
        return new AABB(net.minecraft.world.phys.Vec3.atLowerCornerOf(this.getPos()), net.minecraft.world.phys.Vec3.atLowerCornerOf(this.getPos().offset(1, 2, 1))).move(getOffsetX(), getOffsetY(), getOffsetZ());
    }

    @Override
    public void updateResourceState() {
        if (this.level == null || !this.level.isClientSide) {
            this.sendPacket();
            this.markDirty();
            if (this.level != null) {
                BlockUtil.markBlockForUpdate(this.getWorld(), this.getPos());
            }
        }
    }

    @Override
    public int[] getSelectorPos() {
        return new int[]{this.getPos().getX(), this.getPos().getY(), this.getPos().getZ()};
    }

    @Override
    public ResourceState<TextureSetRRS> getResourceState() {
        return this.state;
    }

    @Override
    public boolean closeGui(ResourceState par1) {
        return true;
    }
}
