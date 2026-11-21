package tw.com.c_trec.rtmr.forge.mixin;

import tw.com.c_trec.rtmr.platform.client.ClientEntityEvents;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** ClientEntityEvents.ENTITY_LOAD on Forge at Fabric API's point: end of ClientLevel$EntityCallbacks#onTrackingStart */
@Mixin(targets = "net.minecraft.client.multiplayer.ClientLevel$EntityCallbacks")
public abstract class ClientEntityCallbacksMixin {
    @Shadow
    @Final
    ClientLevel field_27735;

    @Inject(method = "onTrackingStart(Lnet/minecraft/world/entity/Entity;)V", at = @At("TAIL"))
    private void rtm$load(Entity entity, CallbackInfo ci) {
        for (ClientEntityEvents.Load l : ClientEntityEvents.ENTITY_LOAD.listeners()) {
            l.onLoad(entity, this.field_27735);
        }
    }
}
