package tw.com.c_trec.rtmr.mixin.client;

import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tw.com.c_trec.rtmr.train.standing.Standing;

/** Standing floor: the own player on a car is not pushed out of world blocks (the car passes through them). */
@Mixin(LocalPlayer.class)
public abstract class LocalPlayerStandingMixin {
    @Inject(method = "moveTowardsClosestSpace", at = @At("HEAD"), cancellable = true)
    private void rtmr$standingPushOut(double x, double z, CallbackInfo ci) {
        if (Standing.isStanding((LocalPlayer) (Object) this)) {
            ci.cancel();
        }
    }
}
