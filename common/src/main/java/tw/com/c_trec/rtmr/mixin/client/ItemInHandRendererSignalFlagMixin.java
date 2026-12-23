package tw.com.c_trec.rtmr.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tw.com.c_trec.rtmr.item.flag.client.SignalFlagFirstPerson;

/** signal flags: this player's arms and flags in first person while a signal is given, in place of the usual hands */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererSignalFlagMixin {
    @Inject(method = "renderHandsWithItems", at = @At("HEAD"), cancellable = true)
    private void rtm$signalFlagFirstPerson(float partialTicks, PoseStack matrices, MultiBufferSource.BufferSource buffers, LocalPlayer player,
                                          int light, CallbackInfo ci) {
        if (SignalFlagFirstPerson.render((ItemInHandRenderer) (Object) this, player, matrices, buffers, light)) ci.cancel();
    }
}
