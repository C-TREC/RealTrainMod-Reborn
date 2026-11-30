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

import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.ngtlib.math.PooledVec3;
import jp.ngt.ngtlib.math.Vec3;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.cfg.VehicleConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

public class EntityPlane extends EntityVehicle {
    public EntityPlane(EntityType<?> type, Level world) {
        super(type, world);
        this.setStepHeight(0.5F);
    }

    /** 1.12 constructor EntityPlane(World) */
    public EntityPlane(Level world) {
        this(jp.ngt.rtm.RTMEntity.type(EntityPlane.class), world);
    }

    @Override
    protected boolean shouldUpdateMotion() {
        return true;
    }

    @Override
    protected void updateFallState() {
        boolean hovering = (this.getResourceState().getResourceSet().getConfig().hoveringSpeed != 0.0F);
        if (hovering) {
            this.setMotionY(this.getMotionY() * 0.8D);
        } else if (this.speed == 0.0D) {
            super.updateFallState();
        }
    }

    @Override
    protected void updateMotion(LivingEntity entity, float moveStrafe, float moveForward) {
        VehicleConfig cfg = this.getResourceState().getResourceSet().getConfig();
        boolean hovering = (cfg.hoveringSpeed != 0.0F);

        this.speed += moveForward * cfg.getAcceleration(this.onGround());
        float maxSpeed = cfg.getMaxSpeed(this.onGround());
        float f0 = (float) (moveStrafe * cfg.getYawCoefficient(this.onGround()));
        if (!cfg.changeYawOnStopping) {
            f0 *= (this.speed / maxSpeed);
        }
        float maxYaw = cfg.getMaxYaw(this.onGround());
        if (f0 > maxYaw) {
            f0 = maxYaw;
        } else if (f0 < -maxYaw) {
            f0 = -maxYaw;
        }
        this.setYRot(this.getYRot() + f0);

        if (this.speed > maxSpeed) {
            this.speed = maxSpeed;
        } else if (this.speed < 0.0D) {
            if (hovering) {
                if (this.speed < -maxSpeed) {
                    this.speed = -maxSpeed;
                }
            } else {
                this.speed = 0.0D;
            }
        }

        Vec3 vec = this.getMotionVec();
        this.setMotionX(vec.getX());
        this.setMotionZ(vec.getZ());
        double d0 = 0.05D * (1.0D - (this.speed / maxSpeed));
        //this.motionY = this.speed > 0.0D ? vec.yCoord : this.motionY - 0.05D;
        if (!hovering) {
            this.setMotionY(vec.getY() - d0);
        }

        if (moveForward == 0.0F) {
            this.speed *= cfg.getFriction(this.onGround());
        }

        if (Math.abs(this.speed) < 0.001D) {
            this.speed = 0.0D;
            this.setMotionX(0.0D);
            this.setMotionZ(0.0D);
        }

        if (this.speed > 0.0D && !this.onGround()) {
            this.rotationRoll = moveStrafe * (float) (this.speed / maxSpeed) * -cfg.getRollCoefficient(this.onGround());
        } else {
            this.rotationRoll *= 0.75F;
        }

        if (Math.abs(this.rotationRoll) < 0.01F) {
            this.rotationRoll = 0.0F;
        }
    }

    @Override
    protected Vec3 getMotionVec() {
        if ((this.onGround() && this.getXRot() < 0.0F) || this.wasTouchingWater) {
            return super.getMotionVec();
        }
        Vec3 vec = PooledVec3.create(0.0D, 0.0D, this.speed);
        vec = vec.rotateAroundX(this.getXRot());
        vec = vec.rotateAroundY(this.getYRot());
        return vec;
    }

    @Override
    protected void updateRotation() {
        this.setXRot(this.getXRot() * 0.99F);

        if (Math.abs(this.getXRot()) < 0.01F) {
            this.setXRot(0.0F);
        }
    }

    @Override
    public void setUpDown(int par1) {
        VehicleConfig cfg = this.getResourceState().getResourceSet().getConfig();

        if (cfg.hoveringSpeed != 0.0F) {
            this.setMotionY(this.getMotionY() + (double) ((float) par1 * cfg.hoveringSpeed));
        } else {
            if (this.speed > 0.0D) {
                if (par1 != 0) {
                    this.setXRot(this.getXRot() + cfg.getPitchCoefficient(this.onGround()) * (float) par1 * (float) (this.speed / cfg.getMaxSpeed(this.onGround())));
                    if (this.onGround() && this.getXRot() < 1.0F) {
                        this.setXRot(0.0F);
                    }
                }
            }
        }
    }

    @Environment(EnvType.CLIENT)
    public boolean disableUnmount() {
        float speed = this.getSpeed2();
        boolean onGround = this.isOnGround();
        boolean hovering = this.getResourceState().getResourceSet().getConfig().hoveringSpeed != 0.0F;
        // 1.12 Entity#getPosition = (posX, posY + 0.5, posZ)
        BlockPos pos = BlockPos.containing(this.getX(), this.getY() + 0.5D, this.getZ()).below();
        AABB aabb = getLegacyCollisionBox(this.level(), this.level().getBlockState(pos), pos);
        if (aabb != null) {
            aabb = aabb.move(pos);
        }
        boolean onBlock = aabb != null && aabb.maxY >= this.getY();
        return !onGround && (speed > 0.0F || hovering) && !onBlock;
    }

    @Override
    protected ItemStack getVehicleItem() {
        return ItemUtil.create(RTMItem.itemVehicle, 1, 2);
    }

    @Override
    protected ResourceType getSubType() {
        return RTMResource.VEHICLE_PLANE;
    }
}
