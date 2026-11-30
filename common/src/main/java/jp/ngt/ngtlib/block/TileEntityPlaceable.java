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

package jp.ngt.ngtlib.block;

import jp.ngt.ngtlib.math.NGTMath;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public abstract class TileEntityPlaceable extends TileEntityCustom {
    private float rotation; //  Y
    private float rotationX; // X
    private float rotationZ; // Z
    private float scale = 1.0F;
    private float offsetX, offsetY, offsetZ;

    public TileEntityPlaceable(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public void readFromNBT(CompoundTag nbt) {
        super.readFromNBT(nbt);
        this.setOffset(
                nbt.getFloat("offsetX"),
                nbt.getFloat("offsetY"),
                nbt.getFloat("offsetZ"),
                false
        );
        this.setRotation(nbt.getFloat("Yaw"), false);
        this.rotationX = nbt.contains("apRotX") ? nbt.getFloat("apRotX") : 0.0F;
        this.rotationZ = nbt.contains("apRotZ") ? nbt.getFloat("apRotZ") : 0.0F;
        this.scale = nbt.contains("apScale") ? nbt.getFloat("apScale") : 1.0F;
    }

    @Override
    public CompoundTag writeToNBT(CompoundTag nbt) {
        super.writeToNBT(nbt);
        nbt.putFloat("Yaw", this.rotation);
        nbt.putFloat("apRotX", this.rotationX);
        nbt.putFloat("apRotZ", this.rotationZ);
        nbt.putFloat("apScale", this.scale);
        nbt.putFloat("offsetX", this.offsetX);
        nbt.putFloat("offsetY", this.offsetY);
        nbt.putFloat("offsetZ", this.offsetZ);
        return nbt;
    }

    public float getRotation() {
        return this.rotation;
    }

    public float getRotationX() {
        return this.rotationX;
    }

    public float getRotationZ() {
        return this.rotationZ;
    }

    public void setRotationXYZS(float x, float y, float z, float s, boolean sync) {
        this.rotationX = x % 360.0F;
        this.rotation = y % 360.0F;
        this.rotationZ = z % 360.0F;
        this.scale = s;
        if (sync) {
            this.sendPacket();
            this.markDirty();
        }
    }

    public void setRotation(float par1, boolean synch) {
        this.rotation = par1 % 360.0F;
        if (synch) {
            this.sendPacket();
            this.markDirty();
        }
    }

    public void setRotation(Player player, float rotationInterval, boolean synch) {
        int yaw = NGTMath.floor(NGTMath.normalizeAngle(-player.getYRot() + 180.0D + (rotationInterval / 2.0D)) / (double) rotationInterval);
        this.setRotation((float) yaw * rotationInterval, synch);
    }

    public float getScale() {
        return this.scale;
    }

    public void setScale(float par1, boolean sync) {
        this.scale = par1;
        if (sync) {
            this.sendPacket();
            this.markDirty();
        }
    }

    public float getOffsetX() {
        return offsetX;
    }

    public float getOffsetY() {
        return offsetY;
    }

    public float getOffsetZ() {
        return offsetZ;
    }

    public void setOffset(float offsetX, float offsetY, float offsetZ, boolean sync) {
        this.offsetX = offsetX;
        this.offsetY = offsetY;
        this.offsetZ = offsetZ;
        if (sync) {
            this.sendPacket();
            this.markDirty();
        }
    }
}
