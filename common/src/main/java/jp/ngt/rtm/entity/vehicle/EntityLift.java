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
import jp.ngt.ngtlib.math.Vec3;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.block.tileentity.TileEntityMechanism;
import jp.ngt.rtm.modelpack.ResourceType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

public class EntityLift extends EntityVehicle {
    private TileEntityMechanism currentPulley;
    //同期なし
    private BlockPos currentPulleyPos = new BlockPos(0, 0, 0);
    //同期なし
    private float totalMove;
    //同期なし
    private long prevTime;

    public EntityLift(EntityType<?> type, Level world) {
        super(type, world);
    }

    /** 1.12 constructor EntityLift(World) */
    public EntityLift(Level world) {
        this(jp.ngt.rtm.RTMEntity.type(EntityLift.class), world);
    }

    @Override
    protected void readEntityFromNBT(CompoundTag nbt) {
        super.readEntityFromNBT(nbt);
        int[] ia = nbt.getIntArray("pulley_pos");
        if (ia.length == 3) {
            this.currentPulleyPos = new BlockPos(ia[0], ia[1], ia[2]);
        }
        this.totalMove = nbt.getFloat("total_move");
    }

    @Override
    protected void writeEntityToNBT(CompoundTag nbt) {
        super.writeEntityToNBT(nbt);
        int[] ia = {this.currentPulleyPos.getX(), this.currentPulleyPos.getY(), this.currentPulleyPos.getZ()};
        nbt.putIntArray("pulley_pos", ia);
        nbt.putFloat("total_move", this.totalMove);
    }

    @Override
    protected boolean shouldUpdateMotion() {
        return true;
    }

    @Override
    protected void updateMotion(LivingEntity entity, float moveStrafe, float moveForward) {
        ;
    }

    @Override
    protected void updateMovement() {
        if (this.currentPulley == null) {
            BlockEntity tileEntity = this.level().getBlockEntity(this.currentPulleyPos);
            if (tileEntity instanceof TileEntityMechanism) {
                this.currentPulley = (TileEntityMechanism) tileEntity;
            }
        }

        if (this.currentPulley != null) {
            long time = System.currentTimeMillis();
            int timeDif = (this.prevTime <= 0) ? 0 : (int) (time - this.prevTime);//前回値未設定時はDif算出しない
            this.prevTime = time;
            LiftMotion motion = this.currentPulley.getMotion(this, this.totalMove, timeDif);
            this.setPosRaw(motion.pos.getX(), motion.pos.getY(), motion.pos.getZ());
            this.setYRot(motion.yaw);
            this.setXRot(motion.pitch);
            this.totalMove = motion.move;
            // port deviation: 1.12 offset the old box by the new position (setEntityBoundingBox(box.offset(posX, posY, posZ)):
            //  the server box drifted away from the lift). Harmless in 1.12, where using / attacking an entity was checked by
            //  position; 1.20 checks the distance to the box (handleInteract), so the lift could no longer be used. The box
            //  is kept at the position (= the client box, which 1.12 recomputed from the position too).
            this.setBoundingBox(this.makeBoundingBox());

            if (motion.mecha != this.currentPulley) {
                this.setMecha(motion.mecha);
            }
        }
    }

    @Override
    protected void updateFallState() {
        ;
    }

    @Override
    protected Vec3 getMotionVec() {
        return Vec3.ZERO;
    }

    public void setMecha(TileEntityMechanism mecha) {
        this.currentPulley = mecha;
        this.currentPulleyPos = mecha.getPos();
    }

    @Override
    protected ItemStack getVehicleItem() {
        return ItemUtil.create(RTMItem.itemVehicle, 1, VehicleType.LIFT.id);
    }

    @Override
    protected ResourceType getSubType() {
        return RTMResource.VEHICLE_LIFT;
    }
}
