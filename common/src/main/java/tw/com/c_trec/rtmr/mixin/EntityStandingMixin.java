package tw.com.c_trec.rtmr.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import tw.com.c_trec.rtmr.train.standing.Standing;
import tw.com.c_trec.rtmr.train.standing.StandingPhysics;

/**
 * Standing floor (tw.com.c_trec.rtmr.train.standing): the {@link Standing} of an entity, and while it stands
 * <ul>
 * <li>Entity#move runs in the car ({@link StandingPhysics#move}) on the side that moves the entity (the own player's
 *     client, the server for other entities); elsewhere it does nothing (the entity is placed from its car position);</li>
 * <li>no suffocation in world blocks (a low tunnel over the car) and no push out of them (items, orbs).</li>
 * </ul>
 * An entity without a Standing (nearly all) pays one field read per call.
 */
@Mixin(Entity.class)
public abstract class EntityStandingMixin implements Standing.Holder {
    @Unique
    @Nullable
    private Standing rtmr$standing;

    @Override
    public Standing rtmr$getStanding() {
        return this.rtmr$standing;
    }

    @Override
    public void rtmr$setStanding(@Nullable Standing standing) {
        this.rtmr$standing = standing;
    }

    @Inject(method = "move", at = @At("HEAD"), cancellable = true)
    private void rtmr$standingMove(MoverType type, Vec3 movement, CallbackInfo ci) {
        Standing s = this.rtmr$standing;
        if (s == null) {
            return;
        }
        Entity self = (Entity) (Object) this;
        boolean simulated = self.level().isClientSide ? self instanceof Player p && p.isLocalPlayer() : !(self instanceof Player);
        if (simulated && StandingPhysics.movedElsewhere(self, s)) {
            // teleported (command, ender pearl, server correction) since it was last placed: off the car, the vanilla move
            StandingPhysics.detach(self, s, false);
            return;
        }
        ci.cancel();
        if (simulated) {
            StandingPhysics.move(self, s, movement);
        }
    }

    @Inject(method = "isInWall", at = @At("HEAD"), cancellable = true)
    private void rtmr$standingInWall(CallbackInfoReturnable<Boolean> cir) {
        if (this.rtmr$standing != null) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "moveTowardsClosestSpace", at = @At("HEAD"), cancellable = true)
    private void rtmr$standingPushOut(double x, double y, double z, CallbackInfo ci) {
        if (this.rtmr$standing != null) {
            ci.cancel();
        }
    }
}
