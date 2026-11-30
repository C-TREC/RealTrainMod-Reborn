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

package jp.ngt.rtm.entity.train.parts;

import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.rtm.RTMEntity;
import jp.ngt.rtm.entity.EntityInstalledObject;
import jp.ngt.rtm.entity.train.EntityBogie;
import tw.com.c_trec.rtmr.entity.util.EntityLookup;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.List;
import java.util.UUID;

/**
 * port: 1.12 Entity#startRiding(this) without force: 1.20 also refuses riders that cannot ride (e.g. vehicles with a
 * passenger as their vehicle). 1.12 "returns false" on the server when nothing was found (the click then falls
 * through to the item use, as 1.12).
 */
public class EntityTie extends EntityCargo {
    public EntityTie(EntityType<? extends EntityTie> type, Level world) {
        super(type, world);
        this.setSize(3.0F, 0.125F);
    }

    public EntityTie(Level world) {
        this(RTMEntity.type(EntityTie.class), world);
    }

    public EntityTie(Level world, ItemStack itemStack, int x, int y, int z) {
        super(RTMEntity.type(EntityTie.class), world, itemStack, x, y, z);
    }

    public EntityTie(Level world, EntityVehicleBase vehicle, ItemStack itemStack, float[] par4Pos, byte id) {
        super(RTMEntity.type(EntityTie.class), world, vehicle, itemStack, par4Pos, id);
    }

    @Override
    protected void readEntityFromNBT(CompoundTag nbt) {
        super.readEntityFromNBT(nbt);
    }

    @Override
    protected void readCargoFromNBT(CompoundTag nbt) {
        if (nbt.contains("riderUUID_Most", 4) && nbt.contains("riderUUID_Least", 4)) {
            long l0 = nbt.getLong("riderUUID_Most");
            long l1 = nbt.getLong("riderUUID_Least");
            if (l0 != 0L && l1 != 0L) {
                UUID uuid = new UUID(l0, l1);
                // 1.12: linear search of world.loadedEntityList
                Entity entity = EntityLookup.findLoaded(this.level(), uuid);
                if (entity != null) {
                    entity.startRiding(this);
                }
            }
        }
    }

    @Override
    protected void writeEntityToNBT(CompoundTag nbt) {
        super.writeEntityToNBT(nbt);
    }

    @Override
    protected void writeCargoToNBT(CompoundTag nbt) {
        if (this.getFirstPassenger() != null) {
            long l0 = 0L;
            long l1 = 0L;
            UUID uuid = this.getFirstPassenger().getUUID();
            if (uuid != null) {
                l0 = uuid.getMostSignificantBits();
                l1 = uuid.getLeastSignificantBits();
            }
            nbt.putLong("riderUUID_Most", l0);
            nbt.putLong("riderUUID_Least", l1);
        }
    }

    @Override
    public void onUpdate() {
        super.onUpdate();

        Entity passenger = this.getFirstPassenger();
        if (passenger != null && !(passenger instanceof LivingEntity)) {
            passenger.setYRot(this.getYRot());
            passenger.setXRot(this.getXRot());
        }
    }

    @Override
    protected void positionRider(Entity passenger, Entity.MoveFunction moveFunction) {
        // 1.12 Entity#updatePassenger: posY + getMountedYOffset() (height * 0.75) + passenger getYOffset()
        if (this.hasPassenger(passenger)) {
            passenger.setPos(this.getX(), this.getY() + (double) this.getBbHeight() * 0.75D + EntityVehicleBase.getLegacyYOffset(passenger), this.getZ());
        }
    }

    @Override
    public boolean processInitialInteract(Player player, InteractionHand hand) {
        if (this.getFirstPassenger() == null) {
            if (this.level().isClientSide) {
                return true;
            } else {
                double d0 = 1.5D;
                List<Entity> list = this.level().getEntitiesOfClass(Entity.class,
                        new AABB(this.getX() - d0, this.getY() - 0.5D, this.getZ() - d0, this.getX() + d0, this.getY() + 4.5D, this.getZ() + d0),
                        (entity) -> {
                            if (entity instanceof EntityVehiclePart || entity instanceof EntityBogie || entity instanceof EntityInstalledObject) {
                                return false;
                            } else if (entity instanceof EntityVehicleBase) {
                                return EntityTie.this.getParentVehicle() != entity;
                            }
                            return true;
                        }
                );

                if (!list.isEmpty()) {
                    for (Entity entity : list) {
                        entity.startRiding(this);
                        NGTLog.sendChatMessage(player, entity.toString() + " was fixed.");
                        return true;
                    }
                }
                NGTLog.sendChatMessage(player, "Fixable entity not found.");
                return false;
            }
        } else {
            Entity entity = this.getFirstPassenger();
            entity.stopRiding(); // 1.12 dismountRidingEntity
            return true;
        }
    }
}
