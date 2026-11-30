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

package jp.ngt.ngtlib.entity;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 1.12 NGTLib EntityCustom on the 1.20 entity API.
 * <p>
 * port: the 1.12 entry points RTM entities override are kept as methods with the 1.12 names and called from the
 * 1.20 hooks: {@link #tick()} -> {@link #onUpdate()} (1.12 Entity#onUpdate = onEntityUpdate = 1.20 baseTick),
 * {@link #remove} (kill / discard) -> {@link #setDead()}. {@code super.setDead()} in a subclass marks the entity
 * removed (1.12 isDead = true), the same as 1.12 Entity#setDead.
 */
public abstract class EntityCustom extends Entity {
    public EntityCustom(EntityType<?> type, Level world) {
        super(type, world);
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        this.syncData();//モデルデータ同期
    }

    /**
     * DataManagerを使わないデータの同期
     */
    public abstract void syncData();

    // getFirstPassenger(): the 1.20 Entity method has the same semantics as the 1.12 NGTLib one

    @Override
    public void tick() {
        this.onUpdate();
    }

    /**
     * 1.12 Entity#onUpdate (default: onEntityUpdate)
     */
    public void onUpdate() {
        super.tick();
    }

    @Override
    public void remove(RemovalReason reason) {
        if (reason == RemovalReason.KILLED || reason == RemovalReason.DISCARDED) {
            this.setDead();
        } else {
            super.remove(reason);
        }
    }

    /**
     * 1.12 Entity#setDead
     */
    public void setDead() {
        super.remove(RemovalReason.KILLED);
    }

    /**
     * 1.12 Entity#isDead
     */
    public boolean isDead() {
        return this.isRemoved();
    }

    public double getMotionX() {
        return this.getDeltaMovement().x;
    }

    public void setMotionX(double par1) {
        Vec3 v = this.getDeltaMovement();
        this.setDeltaMovement(par1, v.y, v.z);
    }

    public double getMotionY() {
        return this.getDeltaMovement().y;
    }

    public void setMotionY(double par1) {
        Vec3 v = this.getDeltaMovement();
        this.setDeltaMovement(v.x, par1, v.z);
    }

    public double getMotionZ() {
        return this.getDeltaMovement().z;
    }

    public void setMotionZ(double par1) {
        Vec3 v = this.getDeltaMovement();
        this.setDeltaMovement(v.x, v.y, par1);
    }
}
