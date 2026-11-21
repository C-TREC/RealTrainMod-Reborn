package tw.com.c_trec.rtmr.appleextended.mixin;

import jp.apple.appleextended.log.BlockLogHandler;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** AppleExtended BlockLogHandler: Forge's block snapshot capture around a player's item use (see BlockLogHandler) */
@Mixin(ItemStack.class)
public abstract class ItemStackPlaceCaptureMixin {
    @Inject(method = "useOn", at = @At("HEAD"))
    private void rtm$aeBeginCapture(UseOnContext ctx, CallbackInfoReturnable<InteractionResult> cir) {
        if (!ctx.getLevel().isClientSide) { // server thread only (the client thread runs useOn too)
            BlockLogHandler.beginItemUse((ItemStack) (Object) this, ctx);
        }
    }

    @Inject(method = "useOn", at = @At("RETURN"))
    private void rtm$aeEndCapture(UseOnContext ctx, CallbackInfoReturnable<InteractionResult> cir) {
        if (!ctx.getLevel().isClientSide) {
            BlockLogHandler.endItemUse(ctx, cir.getReturnValue());
        }
    }
}
