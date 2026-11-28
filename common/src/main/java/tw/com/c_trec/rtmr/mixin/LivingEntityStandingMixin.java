package tw.com.c_trec.rtmr.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tw.com.c_trec.rtmr.train.standing.Standing;

/**
 * Standing floor: the walk animation of a standing entity from its movement in the car, not in the world (being
 * carried by the car is no walking).
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityStandingMixin {
    @Shadow
    protected abstract void updateWalkAnimation(float distance);

    @Inject(method = "calculateEntityAnimation", at = @At("HEAD"), cancellable = true)
    private void rtmr$standingWalk(boolean includeHeight, CallbackInfo ci) {
        Standing s = Standing.get((LivingEntity) (Object) this);
        if (s == null) {
            return;
        }
        double dx = s.x - s.ax, dz = s.z - s.az;
        s.ax = s.x;
        s.az = s.z;
        this.updateWalkAnimation((float) Math.sqrt(dx * dx + dz * dz));
        ci.cancel();
    }
}
