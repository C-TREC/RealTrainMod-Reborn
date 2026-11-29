package tw.com.c_trec.rtmr.forge.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import tw.com.c_trec.rtmr.train.VehicleInteractReach;

/**
 * port addition (user decision 2026-11-30, {@link VehicleInteractReach}): Forge 47's reach test of an entity click
 * (canReach(entity, 3.0) = the entity box inflated by its pick radius within entity reach + 3 of the eye) also passes
 * for an RTM vehicle / bogie / seat whose box, moved back along its car's path of the ticks the client draws it
 * behind, is within that reach. Every other check of handleInteract is unchanged (vanilla: the fabric project's mixin).
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerInteractMixin {
    @WrapOperation(method = "handleInteract", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;canReach(Lnet/minecraft/world/entity/Entity;D)Z"))
    private boolean rtmr$laggedVehicleReach(ServerPlayer player, Entity entity, double padding, Operation<Boolean> original) {
        if (original.call(player, entity, padding)) {
            return true;
        }
        double reach = player.getEntityReach() + padding;
        return VehicleInteractReach.withinLagged(player, entity, entity.getBoundingBox().inflate(entity.getPickRadius()),
                player.getEyePosition(), reach * reach);
    }
}
