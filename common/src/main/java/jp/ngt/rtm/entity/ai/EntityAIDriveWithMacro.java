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

import jp.ngt.rtm.entity.npc.EntityMotorman;
import jp.ngt.rtm.entity.npc.macro.MacroExecutor;
import jp.ngt.rtm.entity.train.EntityTrainBase;


public class EntityAIDriveWithMacro extends LegacyEntityAIBase {
    private final EntityMotorman motorman;
    private MacroExecutor executor;

    public EntityAIDriveWithMacro(EntityMotorman par1) {
        this.motorman = par1;
        this.setMutexBits(1);
    }

    public void setMacro(String[] args) {
        this.executor = new MacroExecutor(args);
    }

    @Override
    public boolean shouldExecute() {
        return this.motorman.getVehicle() instanceof EntityTrainBase && this.executor != null && !this.executor.finished();
    }

    @Override
    public void startExecuting() {
        this.executor.start(this.motorman.level());
    }

    @Override
    public boolean shouldContinueExecuting() {
        if (!this.shouldExecute()) {
            this.executor.stop(this.motorman.level());
            return false;
        }
        return true;
    }

    @Override
    public void updateTask() {
        this.executor.tick(this.motorman.level(), (EntityTrainBase) this.motorman.getVehicle());
    }
}