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

import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.modelpack.ResourceType;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

@SuppressWarnings("rawtypes")
public class TileEntityPoint extends TileEntityMachineBase {
    private boolean activated = false;
    private float move = 24.0F;

    public TileEntityPoint(BlockPos pos, BlockState state) {
        super(NGTRegHandler.getTileEntityType(TileEntityPoint.class), pos, state);
    }

    @Override
    public void readFromNBT(CompoundTag nbt) {
        super.readFromNBT(nbt);
        this.activated = nbt.getBoolean("Activated");
        this.move = nbt.getFloat("Move");
    }

    @Override
    public CompoundTag writeToNBT(CompoundTag nbt) {
        super.writeToNBT(nbt);
        nbt.putBoolean("Activated", this.activated);
        nbt.putFloat("Move", this.move);
        return nbt;
    }

    public boolean isActivated() {
        return this.activated;
    }

    public void setActivated(boolean par1) {
        this.activated = par1;
        this.sendPacket();
        this.markDirty();
    }

    public float getMove() {
        return this.move;
    }

    public void setMove(float par1) {
        this.move = par1;
        this.sendPacket();
        this.markDirty();
    }

    @Override
    @Environment(EnvType.CLIENT)
    public AABB getRenderBoundingBox() {
        AABB bb = new AABB(net.minecraft.world.phys.Vec3.atLowerCornerOf(this.getPos().offset(-1, 0, -1)), net.minecraft.world.phys.Vec3.atLowerCornerOf(this.getPos().offset(2, 1, 2)));
        return bb.move(getOffsetX(), getOffsetY(), getOffsetZ());
    }

    @Override
    public ResourceType getSubType() {
        return RTMResource.MACHINE_POINT;
    }
}
