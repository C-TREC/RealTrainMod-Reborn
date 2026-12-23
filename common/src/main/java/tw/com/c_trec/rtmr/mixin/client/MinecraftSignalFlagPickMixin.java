package tw.com.c_trec.rtmr.mixin.client;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tw.com.c_trec.rtmr.item.flag.client.SignalFlagWheelScreen;

/** signal flags: the pick block key opens the flag wheel instead of picking while a hand holds a flag */
@Mixin(Minecraft.class)
public abstract class MinecraftSignalFlagPickMixin {
    @Inject(method = "pickBlock", at = @At("HEAD"), cancellable = true)
    private void rtm$signalFlagWheel(CallbackInfo ci) {
        if (SignalFlagWheelScreen.tryOpen((Minecraft) (Object) this)) ci.cancel();
    }
}
