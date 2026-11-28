package tw.com.c_trec.rtmr.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import tw.com.c_trec.rtmr.train.standing.Standing;

/**
 * Standing floor: an entity standing on a car is tracked like a passenger (rotation and data only, no position /
 * velocity updates: the clients place it on their car from PacketStandingSync); when it leaves the car the next update
 * is a full position packet (vanilla's wasRiding).
 */
@Mixin(ServerEntity.class)
public abstract class ServerEntityStandingMixin {
    @Shadow
    @Final
    private Entity entity;

    @ModifyExpressionValue(method = "sendChanges", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;isPassenger()Z"))
    private boolean rtmr$standingAsPassenger(boolean passenger) {
        return passenger || Standing.isStanding(this.entity);
    }
}
