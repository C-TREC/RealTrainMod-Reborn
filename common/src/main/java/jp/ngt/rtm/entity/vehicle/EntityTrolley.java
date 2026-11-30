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

package jp.ngt.rtm.entity.vehicle;

import com.anatawa12.fixRtm.rtm.entity.vehicle.EntityTrolleyKt;
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.math.Vec3;
import jp.ngt.ngtlib.network.PacketNBT;
import jp.ngt.ngtlib.util.PermissionManager;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.modelpack.IResourceSelector;
import jp.ngt.rtm.modelpack.modelset.ModelSetVehicle;
import jp.ngt.rtm.modelpack.state.ResourceState;
import net.minecraft.CrashReportCategory;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * 1.12 EntityTrolley extends EntityMinecartEmpty (1.20 Minecart). Size 0.98 x 0.7 (1.12 EntityMinecart setSize, the
 * registered type size).
 */
public class EntityTrolley extends Minecart implements IResourceSelector {
    /** 1.12 Entity#entityCollisionReduction (only used by EntityMinecart#applyEntityCollision) */
    private static final float ENTITY_COLLISION_REDUCTION = 0.9F;

    private ResourceState<ModelSetVehicle> state = new ResourceState<>(RTMResource.VEHICLE_TROLLEY, this);

    public EntityTrolley(EntityType<?> type, Level world) {
        super(type, world);
    }

    /** 1.12 constructor EntityTrolley(World) */
    public EntityTrolley(Level world) {
        this(jp.ngt.rtm.RTMEntity.type(EntityTrolley.class), world);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag nbt) {
        super.addAdditionalSaveData(nbt);
        nbt.put("State", this.getResourceState().writeToNBT());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag nbt) {
        super.readAdditionalSaveData(nbt);
        this.getResourceState().readFromNBT(nbt.getCompound("State"));

        if (this.level() != null && this.level().isClientSide) {
            this.updateResourceState();
        }
    }

    int count;

    @Override
    public final void tick() {
        super.tick();

        if (!this.level().isClientSide) {
            this.setDeltaMovement(this.getDeltaMovement().multiply(0.9D, 1.0D, 0.9D));
            EntityTrolley entity = this.getNearestTrolley();
            if (entity != null) {
                this.applyAttraction(entity);
            }
            this.count = 0;
        }
        ++this.count;
    }

    private EntityTrolley getNearestTrolley() {
        final double range = 3.0D;
        Vec3 myMotion = this.getMotionVec();
        List<EntityTrolley> list = this.level().getEntitiesOfClass(EntityTrolley.class,
                new AABB(this.getX() - range, this.getY(), this.getZ() - range, this.getX() + range, this.getY() + range, this.getZ() + range));
        EntityTrolley target = null;
        double distance = Double.MAX_VALUE;
        for (EntityTrolley entity : list) {
            if (entity != this) {
                Vec3 difVec = new Vec3(this.getX() - entity.getX(), this.getY() - entity.getY(), this.getZ() - entity.getZ());
                double angle = NGTMath.wrapAngle((float) NGTMath.toDegrees(myMotion.getAngle(difVec)));
                if (Math.abs(angle) <= 90.0D) {
                    double d0 = difVec.length();
                    if (distance > d0) {
                        target = entity;
                        distance = d0;
                    }
                }
            }
        }
        return target;
    }

    private void applyAttraction(EntityTrolley entity) {
        Vec3 myMotion = this.getMotionVec();
        Vec3 difVec = new Vec3(this.getX() - entity.getX(), this.getY() - entity.getY(), this.getZ() - entity.getZ());
        float conDis = this.getResourceState().getResourceSet().getConfig().connectionDistance +
                entity.getResourceState().getResourceSet().getConfig().connectionDistance;
        double distance = difVec.length();
        if (distance <= (conDis * 1.5D) && distance >= conDis) {
            final double coe = 0.7D;
            double d0 = myMotion.length() * coe * (distance / conDis);
            Vec3 addVec = difVec.multi(distance);
            entity.setDeltaMovement(entity.getDeltaMovement().add(addVec.getX() * d0, addVec.getY() * d0, addVec.getZ() * d0));
            entity.hurtMarked = true; // 1.12 markVelocityChanged
        } else if (distance < (conDis * 0.9D)) {
            final double coe = 0.5D;
            entity.setDeltaMovement(entity.getDeltaMovement().scale(coe));
            entity.hurtMarked = true;
        }
    }

    protected Vec3 getMotionVec() {
        net.minecraft.world.phys.Vec3 m = this.getDeltaMovement();
        return new Vec3(m.x, m.y, m.z);
    }

    /**
     * 1.12 EntityMinecart#applyEntityCollision with this entity's entityCollisionReduction 0.9 (1.20 has no
     * reduction field; the rest is the 1.20 AbstractMinecart#push, same as 1.12)
     */
    @Override
    public void push(Entity entity) {
        if (!this.level().isClientSide) {
            if (!entity.noPhysics && !this.noPhysics) {
                if (!this.hasPassenger(entity)) {
                    double d0 = entity.getX() - this.getX();
                    double d1 = entity.getZ() - this.getZ();
                    double d2 = d0 * d0 + d1 * d1;
                    if (d2 >= 9.999999747378752E-5D) {
                        d2 = Math.sqrt(d2);
                        d0 /= d2;
                        d1 /= d2;
                        double d3 = 1.0D / d2;
                        if (d3 > 1.0D) {
                            d3 = 1.0D;
                        }
                        d0 *= d3;
                        d1 *= d3;
                        d0 *= 0.10000000149011612D;
                        d1 *= 0.10000000149011612D;
                        d0 *= (double) (1.0F - ENTITY_COLLISION_REDUCTION);
                        d1 *= (double) (1.0F - ENTITY_COLLISION_REDUCTION);
                        d0 *= 0.5D;
                        d1 *= 0.5D;
                        if (entity instanceof AbstractMinecart) {
                            double d4 = entity.getX() - this.getX();
                            double d5 = entity.getZ() - this.getZ();
                            net.minecraft.world.phys.Vec3 vec3 = new net.minecraft.world.phys.Vec3(d4, 0.0D, d5).normalize();
                            net.minecraft.world.phys.Vec3 vec31 = new net.minecraft.world.phys.Vec3(Mth.cos(this.getYRot() * 0.017453292F), 0.0D, Mth.sin(this.getYRot() * 0.017453292F)).normalize();
                            double d6 = Math.abs(vec3.dot(vec31));
                            if (d6 < 0.800000011920929D) {
                                return;
                            }

                            net.minecraft.world.phys.Vec3 m0 = this.getDeltaMovement();
                            net.minecraft.world.phys.Vec3 m1 = entity.getDeltaMovement();
                            boolean otherPowered = ((AbstractMinecart) entity).getMinecartType() == AbstractMinecart.Type.FURNACE;
                            boolean thisPowered = this.getMinecartType() == AbstractMinecart.Type.FURNACE;
                            if (otherPowered && !thisPowered) {
                                this.setDeltaMovement(m0.multiply(0.2D, 1.0D, 0.2D));
                                this.push(m1.x - d0, 0.0D, m1.z - d1);
                                entity.setDeltaMovement(m1.multiply(0.95D, 1.0D, 0.95D));
                            } else if (!otherPowered && thisPowered) {
                                entity.setDeltaMovement(m1.multiply(0.2D, 1.0D, 0.2D));
                                entity.push(m0.x + d0, 0.0D, m0.z + d1);
                                this.setDeltaMovement(m0.multiply(0.95D, 1.0D, 0.95D));
                            } else {
                                double d7 = (m1.x + m0.x) / 2.0D;
                                double d8 = (m1.z + m0.z) / 2.0D;
                                this.setDeltaMovement(m0.multiply(0.2D, 1.0D, 0.2D));
                                this.push(d7 - d0, 0.0D, d8 - d1);
                                entity.setDeltaMovement(m1.multiply(0.2D, 1.0D, 0.2D));
                                entity.push(d7 + d0, 0.0D, d8 + d1);
                            }
                        } else {
                            this.push(-d0, 0.0D, -d1);
                            entity.push(d0 / 4.0D, 0.0D, d1 / 4.0D);
                        }
                    }
                }
            }
        }
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        if (player.isShiftKeyDown()) {
            if (this.level().isClientSide) {
                tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.openGui(player, RTMCore.MODID, RTMCore.guiIdSelectEntityModel, player.level(), this.getId(), 0, 0);
            }
            return InteractionResult.CONSUME; // 1.12 true
        }

        return super.interact(player, hand);
    }

    @Override
    public ResourceState<ModelSetVehicle> getResourceState() {
        return this.state;
    }

    @Override
    public void updateResourceState() {
        if (this.level() == null || !this.level().isClientSide) {
            PacketNBT.sendToClient(this);
        }

        if (this.level().isClientSide) {
        }
    }

    @Override
    public int[] getSelectorPos() {
        return new int[]{this.getId(), jp.ngt.rtm.network.PacketSelectResource.ENTITY_Y, 0}; // port: was -1
    }

    @Override
    public boolean closeGui(ResourceState par1) {
        return true;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!this.level().isClientSide && source.getEntity() instanceof Player) {
            Player player = (Player) source.getEntity();
            if (PermissionManager.INSTANCE.hasPermission(player, RTMCore.EDIT_VEHICLE)) {
                this.discard(); // 1.12 setDead

                if (!player.getAbilities().instabuild) {
                    this.spawnAtLocation(ItemUtil.create(RTMItem.itemVehicle, 1, 3), 0.5F);
                }
            }
        }
        return true;
    }

    @Override
    public void fillCrashReportCategory(CrashReportCategory category) {
        super.fillCrashReportCategory(category);
        EntityTrolleyKt.addEntityCrashInfo(this, category);
    }
}
