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

package jp.ngt.rtm.entity.npc;

import java.util.function.Predicate;
import jp.ngt.rtm.entity.train.parts.EntityFloor;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import net.minecraft.world.entity.Entity;
import tw.com.c_trec.rtmr.entity.ai.LegacyEntityAIBase;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;

import java.util.List;

public class NPCAIRideTrain extends LegacyEntityAIBase {
    private static final double MAX_RANGE = 32.0D;

    private static final Predicate<Entity> SELECTOR = new Predicate<Entity>() {
        @Override
        public boolean test(Entity entity) {
            return (entity instanceof EntityFloor);
        }
    };

    private final EntityNPC npc;
    private float moveSpeed;
    private EntityFloor target;
    private Path entityPathNavigate;

    public EntityVehicleBase targetTrain;

    public NPCAIRideTrain(EntityNPC par1, float par2) {
        this.npc = par1;
        this.moveSpeed = par2;
    }

    @Override
    public boolean shouldExecute() {
        return this.setTargetSeat();
    }

	/*private boolean setTargetTrain()
	{
		double range = 32.0D;
		AABB aabb = AABB.getBoundingBox(-range, -8.0D, -range, range, 16.0D, range);
		aabb.offset(this.npc.getX(), this.npc.getY(), this.npc.getZ());
		List list = this.npc.level()Obj.getEntitiesWithinAABBExcludingEntity(this.npc, aabb, new IEntitySelector() {
			@Override
			public boolean isEntityApplicable(Entity entity)
			{
				return (entity instanceof EntityTrainBase);
			}
		});

		if(!list.isEmpty())
		{
			for(Object obj : list)
			{
				EntityTrainBase train = (EntityTrainBase)obj;
				if(train != this.target && train.getSpeed() == 0.0F)
				{
					this.entityPathNavigate = this.npc.getNavigator().getPathToEntityLiving(train);
					if(this.entityPathNavigate != null)
					{
						this.target = train;
						return true;
					}
				}
			}
		}

		return false;
	}*/

    @Override
    public boolean shouldContinueExecuting() {
        if (this.target.isRemoved()) {
            return false;
        } else if (this.targetTrain.getSpeed() != 0.0F || this.npc.distanceToSqr(this.targetTrain) > MAX_RANGE * MAX_RANGE) {
            return false;
        } else if (this.npc.distanceToSqr(this.target) < 9.0D) {
            if (this.target.getFirstPassenger() == null) {
                this.npc.startRiding(this.target);
                return false;
            }
            return this.setTargetSeat();
        }

        return !this.npc.getNavigation().isDone();
    }

    private boolean setTargetSeat() {
        AABB aabb = new AABB(-MAX_RANGE, -8.0D, -MAX_RANGE, MAX_RANGE, 16.0D, MAX_RANGE);
        aabb.move(this.npc.getX(), this.npc.getY(), this.npc.getZ()); // 1.12 bug kept: the moved box is discarded (AABB is immutable), the search box stays at the world origin
        List list = this.npc.level().getEntities(this.npc, aabb, SELECTOR);

        if (!list.isEmpty()) {
            EntityFloor nextTarget = null;
            double distance = Double.MAX_VALUE;
            for (Object obj : list) {
                EntityFloor floor = (EntityFloor) obj;
                EntityVehicleBase train = floor.getParentVehicle();
                if (train != null && train != this.targetTrain && train.getSpeed() == 0.0F && floor.getFirstPassenger() == null) {
                    double dsq = this.npc.distanceToSqr(floor);
                    if (dsq < distance) {
                        nextTarget = floor;
                        distance = dsq;
                    }
                }
            }

            if (nextTarget != null) {
                this.entityPathNavigate = this.npc.getNavigation().createPath(nextTarget, 0);
                if (this.entityPathNavigate != null) {
                    this.target = nextTarget;
                    this.targetTrain = nextTarget.getParentVehicle();
                    return true;
                }
            }
        }

        return false;
    }

    @Override
    public void startExecuting() {
        this.npc.getNavigation().moveTo(this.entityPathNavigate, this.moveSpeed);
    }
}