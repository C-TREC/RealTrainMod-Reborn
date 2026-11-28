package tw.com.c_trec.rtmr.mixin.client;

import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import tw.com.c_trec.rtmr.train.standing.Standing;

/** Standing floor: no inside-a-block overlay while the own player's head passes a block on a car (low tunnel). */
@Mixin(ScreenEffectRenderer.class)
public abstract class ScreenEffectRendererStandingMixin {
    @Inject(method = "getViewBlockingState", at = @At("HEAD"), cancellable = true)
    private static void rtmr$standingNoOverlay(Player player, CallbackInfoReturnable<BlockState> cir) {
        if (Standing.isStanding(player)) {
            cir.setReturnValue(null);
        }
    }
}
