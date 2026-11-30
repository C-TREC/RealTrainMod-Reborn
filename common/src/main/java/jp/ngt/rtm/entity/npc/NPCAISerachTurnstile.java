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

import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.rtm.RTMBlock;
import jp.ngt.rtm.item.ItemTicket;
import net.minecraft.world.level.block.Block;
import tw.com.c_trec.rtmr.entity.ai.LegacyEntityAIBase;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

public class NPCAISerachTurnstile extends LegacyEntityAIBase {
    /** port: 1.12 used y = -1 for "no turnstile found"; 1.20 blocks can be at y < 0 (same decision as PacketSelectResource) */
    private static final int NOT_FOUND = Integer.MIN_VALUE;

    protected final EntityNPC npc;
    protected float moveSpeed;
    protected final int[] targetBlockPos = new int[3];
    protected Path entityPathNavigate;
    public boolean openedTurnstile;

    public NPCAISerachTurnstile(EntityNPC par1, float par2) {
        this.npc = par1;
        this.moveSpeed = par2;
    }

    @Override
    public boolean shouldExecute() {
        return this.setTargetTurnstile();
    }

    private boolean setTargetTurnstile() {
        this.openedTurnstile = false;
        this.targetBlockPos[1] = NOT_FOUND;
        int x = NGTMath.floor(this.npc.getX());
        int y = NGTMath.floor(this.npc.getY());
        int z = NGTMath.floor(this.npc.getZ());
        int range = 32;
        double distance = Double.MAX_VALUE;
        for (int i = -range; i < range; ++i) {
            for (int j = -8; j < 16; ++j) {
                for (int k = -range; k < range; ++k) {
                    Block block = BlockUtil.getBlock(this.npc.level(), x + i, y + j, z + k);
                    if (block == RTMBlock.turnstile) {
                        double dsq = this.npc.distanceToSqr(x + i, y + j, z + k);
                        if (dsq < distance) {
                            this.targetBlockPos[0] = x + i;
                            this.targetBlockPos[1] = y + j;
                            this.targetBlockPos[2] = z + k;
                            distance = dsq;
                        }
                    }
                }
            }
        }

        if (this.targetBlockPos[1] != NOT_FOUND) {
            Vec3 vec3 = new Vec3(this.targetBlockPos[0] + 0.5D, this.targetBlockPos[1], this.targetBlockPos[2] + 0.5D);
            //vec3 = RandomPositionGenerator.findRandomTargetBlockTowards(this.npc, 3, 1, vec3);
            if (vec3 != null) {
                this.entityPathNavigate = this.npc.getNavigation().createPath(vec3.x, vec3.y, vec3.z, 0);
                if (this.entityPathNavigate != null) {
                    return true;
                }
            }
        }

        return false;
    }

    @Override
    public boolean shouldContinueExecuting() {
        boolean b0 = this.npc.getNavigation().isDone();
        //double d0 = this.npc.distanceToSqr(this.targetBlockPos[0] + 0.5D, this.targetBlockPos[1] + 0.5D, this.targetBlockPos[2] + 0.5D);
        if (b0 && this.useTicket())//d0 < 9.0D)
        {
            RTMBlock.turnstile.openGate(this.npc.level(), this.targetBlockPos[0], this.targetBlockPos[1], this.targetBlockPos[2], null);
            this.openedTurnstile = true;
            return false;
        }
        return !b0;
    }

    private boolean useTicket() {
        InventoryNPC inventory = this.npc.inventory;
        int index = inventory.hasItem(ItemTicket.class);
        if (index >= 0) {
            ItemStack stack = inventory.getItem(index);
            if (((ItemTicket) stack.getItem()).ticketType != 2) {
                inventory.setItem(index, ItemTicket.consumeTicket(stack));
            }
            return true;
        }
        return false;
    }

    @Override
    public void startExecuting() {
        this.npc.getNavigation().moveTo(this.entityPathNavigate, this.moveSpeed);
    }
}