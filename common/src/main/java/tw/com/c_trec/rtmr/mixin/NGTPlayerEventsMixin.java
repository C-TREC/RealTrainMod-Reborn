package tw.com.c_trec.rtmr.mixin;

import jp.ngt.ngtlib.event.NGTEventHandler;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The Forge player events used by NGTLib's protection (NGTEventHandler), at the same places as 1.12 Forge:
 * PlayerInteractEvent.EntityInteract in Player#interactOn after the spectator check (cancel = PASS), and
 * AttackEntityEvent at the start of Player#attack (1.12 attackTargetEntityWithCurrentItem). Both run on the client
 * (after the interaction packet was sent) and on the server.
 */
@Mixin(Player.class)
public abstract class NGTPlayerEventsMixin {
    @Inject(method = "interactOn", at = @At("HEAD"), cancellable = true)
    private void rtm$entityInteract(Entity entity, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        Player player = (Player) (Object) this;
        if (player.isSpectator()) {
            return;
        }
        if (NGTEventHandler.onPlayerInteractEntity(player, entity)) {
            cir.setReturnValue(InteractionResult.PASS);
        }
    }

    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void rtm$attackEntity(Entity target, CallbackInfo ci) {
        if (NGTEventHandler.onPlayerAttackEntity((Player) (Object) this, target)) {
            ci.cancel();
        }
    }
}
