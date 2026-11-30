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

package jp.ngt.ngtlib.network;

import io.netty.buffer.ByteBuf;
import jp.ngt.ngtlib.block.BlockUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import tw.com.c_trec.rtmr.compat.net.ByteBufUtils;
import tw.com.c_trec.rtmr.compat.net.IMessage;

/**
 * Entity, BlockEntityへのPacket
 */
public abstract class PacketCustom implements IMessage {
    private CompoundTag targetData;

    public PacketCustom() {
    }

    public PacketCustom(Entity entity) {
        this.targetData = new CompoundTag();
        //Level上に他Entityがいない場合、PlayerがID=0になる
		/*if(entity.getId() <= 0)
		{
			throw new IllegalArgumentException("Entity ID is invalid");
		}*/
        this.targetData.putInt("EntityId", entity.getId());
    }

    public PacketCustom(BlockEntity tileEntity) {
        this.targetData = new CompoundTag();
        BlockPos pos = tileEntity.getBlockPos();
        // port: 1.12 rejected y <= 0 (the bottom of the world, or a tile entity whose position was not set yet). 1.20
        // block entity positions are final and worlds go below 0: compare with the minimum build height of the level;
        // a block entity being loaded from disk has no level yet (1.12 had already read its position then).
        if (tileEntity.getLevel() != null && pos.getY() <= tileEntity.getLevel().getMinBuildHeight()) {
            throw new IllegalArgumentException("BlockEntity's position is invalid");
        }
        this.targetData.putInt("PosX", pos.getX());
        this.targetData.putInt("PosY", pos.getY());
        this.targetData.putInt("PosZ", pos.getZ());
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        ByteBufUtils.writeTag(buffer, this.targetData);
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        this.targetData = ByteBufUtils.readTag(buffer);
    }

    //鯖側NBT読み出し時などではClientで
    public Entity getEntity(Level world) {
        if (this.targetData == null || !this.targetData.contains("EntityId")) {
            return null; // port (security, user decision 2026-11-14): a notice without (or with another) target
        }
        int id = this.targetData.getInt("EntityId");
        Entity entity = world.getEntity(id);
        return entity;
    }

    public BlockEntity getTileEntity(Level world) {
        if (this.targetData == null || this.targetData.contains("EntityId")) {
            return null; // port (security, user decision 2026-11-14): a notice without (or with another) target
        }
        int x = this.targetData.getInt("PosX");
        int y = this.targetData.getInt("PosY");
        int z = this.targetData.getInt("PosZ");
        BlockEntity entity = BlockUtil.getTileEntity(world, x, y, z);
        return entity;
    }

    /**
     * port (security, user decision 2026-11-12): the target block position without looking the block entity up
     * (getTileEntity loads, or generates, the chunk), so a handler can check it first; null for an entity target.
     */
    public BlockPos getTargetPos() {
        if (this.targetData == null || this.forEntity()) {
            return null;
        }
        return new BlockPos(this.targetData.getInt("PosX"), this.targetData.getInt("PosY"), this.targetData.getInt("PosZ"));
    }

    /** port (security, user decision 2026-11-14): the target entity id, or Integer.MIN_VALUE for a block / no target */
    public int getTargetEntityId() {
        return this.forEntity() ? this.targetData.getInt("EntityId") : Integer.MIN_VALUE;
    }

    public boolean forEntity() {
        return this.targetData != null && this.targetData.contains("EntityId");
    }
}