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

import tw.com.c_trec.rtmr.entity.npc.NPCGuns;

import jp.ngt.rtm.entity.ai.EntityAIRangedAttackWithItem;
import jp.ngt.rtm.entity.ai.EntityAITravelByTrain;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LeapAtTargetGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtTargetGoal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;

/**
 * port: 1.12 EntityAI tasks → the 1.20 vanilla goals with the same mutex bits (Goal.Flag) and logic:
 * EntityAISwimming = FloatGoal, EntityAIWander = RandomStrollGoal, EntityAIWatchClosest = LookAtPlayerGoal,
 * EntityAILookIdle = RandomLookAroundGoal, EntityAILeapAtTarget = LeapAtTargetGoal, EntityAIAttackMelee =
 * MeleeAttackGoal, EntityAIOwnerHurtByTarget / EntityAIOwnerHurtTarget = OwnerHurtByTargetGoal / OwnerHurtTargetGoal,
 * EntityAIHurtByTarget(callsForHelp) = HurtByTargetGoal#setAlertOthers, EntityAINearestAttackableTarget(EntityLiving,
 * IMob.MOB_SELECTOR) = NearestAttackableTargetGoal(Mob, Enemy); tasks = goalSelector, targetTasks = targetSelector.
 */
public class Role {
    private static Map<String, Role> nameMap = new HashMap<String, Role>();

    public static final Role PASSENGER = new RolePassenger("passenger");
    public static final Role ATTENDANT = new RoleAttendant("attendant");
    public static final Role MANNEQUIN = new Role("mannequin");
    public static final Role GUARD = new RoleGuard("guard");
    public static final Role MOTORMAN = new Role("motorman");
    public static final Role SALESPERSON = new RoleSalesperson("salesperson");
    public static final Role BUYER = new RoleSalesperson("buyer");

    public Role(String name) {
        nameMap.put(name, this);
    }

    public static Role getRole(String name) {
        return nameMap.containsKey(name) ? nameMap.get(name) : MANNEQUIN;
    }

    public void init(EntityNPC entity) {
        entity.getNavigation().stop();
        entity.setTarget(null);
        entity.getTasks().removeAllGoals(goal -> true);
        entity.getTargetTasks().removeAllGoals(goal -> true);
    }

    public void onInventoryChanged(EntityNPC entity) {
    }

    //子クラス//////////////////////////////////////////////////////////////////////////////////////////////////////////////////

    public static class RolePassenger extends Role {
        public RolePassenger(String name) {
            super(name);
        }

        @Override
        public void init(EntityNPC entity) {
            super.init(entity);
            entity.getTasks().addGoal(1, new FloatGoal(entity));
            entity.getTasks().addGoal(2, new EntityAITravelByTrain(entity, EntityNPC.SPEED));
            entity.getTasks().addGoal(3, new RandomStrollGoal(entity, EntityNPC.SPEED));
            //entity.tasks.addTask(3, new EntityAIWanderAvoidWater(entity, EntityNPC.SPEED));
            entity.getTasks().addGoal(4, new LookAtPlayerGoal(entity, Player.class, 4.0F));
            entity.getTasks().addGoal(5, new RandomLookAroundGoal(entity));
        }
    }

    public static class RoleAttendant extends Role {
        public RoleAttendant(String name) {
            super(name);
        }

        @Override
        public void init(EntityNPC entity) {
            super.init(entity);
            entity.getTasks().addGoal(1, new FloatGoal(entity));
            entity.getTasks().addGoal(2, new RandomStrollGoal(entity, EntityNPC.SPEED));//デバッグ向けに入れた
            entity.getTasks().addGoal(3, new LookAtPlayerGoal(entity, Player.class, 4.0F));
            entity.getTasks().addGoal(4, new RandomLookAroundGoal(entity));
        }
    }

    /**
     * 1.12: the attack goals are fields of this shared role object, so with several guards they are re-created for the
     * last initialized guard and moved between the guards' goal lists by onInventoryChanged (kept).
     */
    public static class RoleGuard extends Role {
        private Goal aiRangedAttack;
        private Goal aiLeapAtTarget;
        private Goal aiCollideAttack;

        public RoleGuard(String name) {
            super(name);
        }

        @Override
        public void init(EntityNPC entity) {
            this.aiRangedAttack = new EntityAIRangedAttackWithItem(entity, EntityNPC.SPEED * 1.5F, 20, 30, 20.0F);
            this.aiLeapAtTarget = new LeapAtTargetGoal(entity, EntityNPC.SPEED);
            this.aiCollideAttack = new MeleeAttackGoal(entity, EntityNPC.SPEED * 1.5F, true);

            super.init(entity);
            entity.getTasks().addGoal(1, new FloatGoal(entity));
            //
            entity.getTasks().addGoal(4, new RandomStrollGoal(entity, EntityNPC.SPEED));
            entity.getTasks().addGoal(5, new LookAtPlayerGoal(entity, Player.class, 4.0F));
            entity.getTasks().addGoal(6, new RandomLookAroundGoal(entity));
            entity.getTargetTasks().addGoal(1, new OwnerHurtByTargetGoal(entity));
            entity.getTargetTasks().addGoal(2, new OwnerHurtTargetGoal(entity));
            entity.getTargetTasks().addGoal(3, new HurtByTargetGoal(entity).setAlertOthers());
            entity.getTargetTasks().addGoal(4, new NearestAttackableTargetGoal<>(entity, Mob.class, 0, false, false, e -> e instanceof Enemy));
        }

        @Override
        public void onInventoryChanged(EntityNPC entity) {
            entity.getTasks().removeGoal(this.aiRangedAttack);
            entity.getTasks().removeGoal(this.aiLeapAtTarget);
            entity.getTasks().removeGoal(this.aiCollideAttack);

            ItemStack item = entity.getHeldItem();
            if (item != null && NPCGuns.isGun(item)) {
                entity.getTasks().addGoal(3, this.aiRangedAttack);
            } else {
                entity.getTasks().addGoal(2, this.aiLeapAtTarget);
                entity.getTasks().addGoal(3, this.aiCollideAttack);
            }
        }
    }

    public static class RoleSalesperson extends Role {
        public RoleSalesperson(String name) {
            super(name);
        }

        @Override
        public void init(EntityNPC entity) {
            super.init(entity);
            //entity.tasks.addTask(1, new EntityAISwimming(entity));
            //entity.tasks.addTask(2, new EntityAIWander(entity, EntityNPC.SPEED));
            entity.getTasks().addGoal(1, new LookAtPlayerGoal(entity, Player.class, 4.0F));
            entity.getTasks().addGoal(3, new RandomLookAroundGoal(entity));
        }
    }
}
