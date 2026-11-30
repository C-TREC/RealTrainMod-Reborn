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
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.rtm.modelpack.IResourceSelector;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.modelset.ModelSetOrnament;
import jp.ngt.rtm.modelpack.state.ResourceState;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

@SuppressWarnings({"rawtypes", "unchecked"})
public abstract class TileEntityOrnament extends TileEntityPlaceable implements IResourceSelector {
    private ResourceState<ModelSetOrnament> state = new ResourceState<>(this.getSubType(), this);
    private byte attachedSide;
    private float randomScale;

    public TileEntityOrnament(BlockEntityType<?> type, BlockPos pos, BlockState blockState) {
        super(type, pos, blockState);
    }

    @Override
    public void readFromNBT(CompoundTag nbt) {
        super.readFromNBT(nbt);
        this.state.readFromNBT(nbt.getCompound("State"));
        this.attachedSide = nbt.getByte("AttachedSide");
        this.randomScale = nbt.getFloat("RandomScale");
    }

    @Override
    public CompoundTag writeToNBT(CompoundTag nbt) {
        super.writeToNBT(nbt);
        nbt.put("State", this.state.writeToNBT());
        nbt.putByte("AttachedSide", this.attachedSide);
        nbt.putFloat("RandomScale", this.getRandomScale());
        return nbt;
    }

    public byte getAttachedSide() {
        return this.attachedSide;
    }

    public void setAttachedSide(byte side) {
        this.attachedSide = side;
        this.markDirty();
    }

    public float getRandomScale() {
        if (this.randomScale <= 0.0F) {
            float min = this.getResourceState().getResourceSet().getConfig().minRandomScale;
            float randF = NGTMath.RANDOM.nextFloat();
            this.randomScale = min + (1.0F - min) * randF;
        }
        return this.randomScale;
    }

    @Override
    public boolean shouldRenderInPass(int pass) {
        return pass >= 0;
    }

    @Override
    @Environment(EnvType.CLIENT)
    public AABB getRenderBoundingBox() {
        float[] box = this.getResourceState().getResourceSet().getConfig().renderAABB;
        BlockPos pos = this.getPos();
        return new AABB(
                pos.getX() + box[0], pos.getY() + box[1], pos.getZ() + box[2],
                pos.getX() + box[3], pos.getY() + box[4], pos.getZ() + box[5]);
    }

    @Override
    public ResourceState<ModelSetOrnament> getResourceState() {
        return this.state;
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
    public boolean closeGui(ResourceState par1) {
        return true;
    }

    protected abstract ResourceType getSubType();

    /** 1.12 addInfoToCrashReport (fixRTM TileEntityOrnamentKt) */
    @Override
    public void fillCrashReportCategory(net.minecraft.CrashReportCategory reportCategory) {
        super.fillCrashReportCategory(reportCategory);
        com.anatawa12.fixRtm.rtm.block.tileentity.TileEntityOrnamentKt.addInfoToCrashReport(this, reportCategory);
    }
}
