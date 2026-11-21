package tw.com.c_trec.rtmr.forge.mixin;

import tw.com.c_trec.rtmr.platform.event.ServerEntityEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * ServerEntityEvents on Forge at Fabric API's points (ServerWorldServerEntityHandlerMixin): ENTITY_LOAD at the end of
 * EntityCallbacks#onTrackingStart, ENTITY_UNLOAD at the start of onTrackingEnd (Forge's EntityJoinLevelEvent comes before
 * the entity is in the level).
 */
@Mixin(targets = "net.minecraft.server.level.ServerLevel$EntityCallbacks")
public abstract class ServerEntityCallbacksMixin {
    @Shadow
    @Final
    ServerLevel field_26936;

    @Inject(method = "onTrackingStart(Lnet/minecraft/world/entity/Entity;)V", at = @At("TAIL"))
    private void rtm$load(Entity entity, CallbackInfo ci) {
        for (ServerEntityEvents.Load l : ServerEntityEvents.ENTITY_LOAD.listeners()) {
            l.onLoad(entity, this.field_26936);
        }
    }

    @Inject(method = "onTrackingEnd(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"))
    private void rtm$unload(Entity entity, CallbackInfo ci) {
        for (ServerEntityEvents.Unload l : ServerEntityEvents.ENTITY_UNLOAD.listeners()) {
            l.onUnload(entity, this.field_26936);
        }
    }
}
