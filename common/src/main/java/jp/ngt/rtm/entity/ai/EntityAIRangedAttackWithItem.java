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

import jp.ngt.rtm.entity.npc.EntityNPC;
import tw.com.c_trec.rtmr.entity.npc.NPCGuns;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.item.ItemStack;

/**
 * 1.12 EntityAIAttackRanged = 1.20 {@link RangedAttackGoal} (same arguments, mutex MOVE | LOOK)
 */
public class EntityAIRangedAttackWithItem extends RangedAttackGoal {
    private final EntityNPC npc;

    public EntityAIRangedAttackWithItem(EntityNPC par1, double speed, int par3, int maxTime, float range) {
        super(par1, speed, par3, maxTime, range);
        this.npc = par1;
    }

    /** 1.12 shouldExecute */
    @Override
    public boolean canUse() {
        ItemStack item = this.npc.getHeldItem();
        if (item != null && NPCGuns.isGun(item)) {
            return super.canUse();
        }
        return false;
    }
}
