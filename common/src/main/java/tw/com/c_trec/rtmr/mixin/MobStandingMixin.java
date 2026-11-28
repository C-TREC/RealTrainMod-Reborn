package tw.com.c_trec.rtmr.mixin;

import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tw.com.c_trec.rtmr.train.standing.Standing;

/**
 * Standing floor (user decision 2026-11-28): a mob on a car does not walk by itself (path finding works on world
 * blocks, not on the moving car): after its AI step the path and the walk / jump input are dropped. Looking,
 * attacking what is in reach, being pushed and knocked back still happen.
 */
@Mixin(Mob.class)
public abstract class MobStandingMixin {
    @Inject(method = "serverAiStep", at = @At("TAIL"))
    private void rtmr$standingNoWalk(CallbackInfo ci) {
        Mob self = (Mob) (Object) this;
        if (Standing.isStanding(self)) {
            self.getNavigation().stop();
            self.setXxa(0.0F);
            self.setYya(0.0F);
            self.setZza(0.0F);
            self.setJumping(false);
        }
    }
}
