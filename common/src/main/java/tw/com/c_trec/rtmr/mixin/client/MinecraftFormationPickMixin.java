package tw.com.c_trec.rtmr.mixin.client;

import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tw.com.c_trec.rtmr.formation.client.FormationClient;

/** formation tool: the pick block key on a train reads its formation into the tool in hand instead of picking */
@Mixin(Minecraft.class)
public abstract class MinecraftFormationPickMixin {
    @Inject(method = "pickBlock", at = @At("HEAD"), cancellable = true)
    private void rtm$formationRead(CallbackInfo ci) {
        if (FormationClient.tryReadTrain((Minecraft) (Object) this)) ci.cancel();
    }
}
