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

package jp.ngt.rtm.entity.ai;

import tw.com.c_trec.rtmr.entity.ai.LegacyEntityAIBase;

import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.entity.npc.EntityNPC;
import jp.ngt.rtm.entity.npc.NPCAIEnterStation;
import jp.ngt.rtm.entity.npc.NPCAILeaveStation;
import jp.ngt.rtm.entity.npc.NPCAIRideTrain;
import jp.ngt.rtm.entity.train.parts.EntityFloor;


public class EntityAITravelByTrain extends LegacyEntityAIBase {
    public static final int WAIT_COEFFICIENT = 20;
    public static final int TO_MINUTES = 60 * 20 / 3;

    protected final NPCAIEnterStation aiEnterStation;
    protected final NPCAIRideTrain aiRideTrain;
    protected final LegacyEntityAIBase aiLeaveStation;

    private EntityNPC npc;
    private float moveSpeed;

    private LegacyEntityAIBase activeTask;
    /** port: game tick of the previous shouldExecute call (see shouldExecute) */
    private int lastEvalTick = -1;
    private int evalTicks;
    private int count;

    public EntityAITravelByTrain(EntityNPC par1, float par2) {
        this.npc = par1;
        this.moveSpeed = par2;
        this.setMutexBits(1);

        this.aiEnterStation = new NPCAIEnterStation(par1, par2);
        this.aiRideTrain = new NPCAIRideTrain(par1, par2);
        this.aiLeaveStation = new NPCAILeaveStation(par1, par2);
    }

    @Override
    public boolean shouldExecute() {
        // port: 1.12 EntityAITasks called shouldExecute of a waiting task every 3 ticks and count is in those calls
        // (TO_MINUTES = 60 * 20 / 3); 1.20 calls canUse every 2 ticks, so count goes down once per 3 elapsed ticks.
        int now = this.npc.tickCount;
        int elapsed = this.lastEvalTick < 0 ? 3 : now - this.lastEvalTick;
        this.lastEvalTick = now;
        if (this.count > 0) {
            this.evalTicks += elapsed;
            while (this.count > 0 && this.evalTicks >= 3) {
                this.evalTicks -= 3;
                --this.count;
            }
            return false;
        }
        this.evalTicks = 0;

        if (this.activeTask == null) {
            this.activeTask = this.aiEnterStation;
            if (this.npc.isPassenger()) {
                // 1.12 startRiding(null) threw a NullPointerException (server crash); logged instead
                RTMCore.LOGGER.error("[npc] EntityAITravelByTrain: startRiding(null) of a riding NPC (1.12 NullPointerException) at {}", this.npc.position());
            }
        } else if (this.activeTask == this.aiRideTrain) {
            if (this.npc.isPassenger() && ((EntityFloor) this.npc.getVehicle()).getParentVehicle().getSpeed() == 0.0F) {
                this.dismount();

                if (this.npc.getRandom().nextInt(4) == 0) {
                    this.activeTask = this.aiRideTrain;
                } else {
                    this.activeTask = this.aiLeaveStation;
                    this.aiRideTrain.targetTrain = null;
                }
            }
        }

        return this.activeTask.shouldExecute();
    }

    private void dismount() {
        EntityFloor floor = ((EntityFloor) this.npc.getVehicle());
        assert floor != null;
        this.npc.stopRiding();
        floor.onDismount(this.npc);
    }

    @Override
    public boolean shouldContinueExecuting() {
        boolean flag = this.activeTask.shouldContinueExecuting();
        if (!flag) {
            if (this.activeTask == this.aiEnterStation) {
                if (this.aiEnterStation.openedTurnstile) {
                    this.activeTask = this.aiRideTrain;
                    if (this.activeTask.shouldExecute()) {
                        this.activeTask.startExecuting();
                        return true;
                    }
                }
            } else if (this.activeTask == this.aiRideTrain) {
                if (this.npc.isPassenger()) {
                    this.count = (this.npc.getRandom().nextInt(WAIT_COEFFICIENT) + 1) * TO_MINUTES;
                    return false;
                }
            } else if (this.activeTask == this.aiLeaveStation) {
                this.count = (this.npc.getRandom().nextInt(WAIT_COEFFICIENT) + 1) * TO_MINUTES;
                this.activeTask = null;
                return false;
            }
        }
        return flag;
    }

    @Override
    public void startExecuting() {
        this.activeTask.startExecuting();
    }

    @Override
    public void updateTask() {
        this.activeTask.updateTask();
    }
}