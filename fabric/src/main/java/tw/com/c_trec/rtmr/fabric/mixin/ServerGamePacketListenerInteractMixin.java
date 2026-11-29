package tw.com.c_trec.rtmr.fabric.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import tw.com.c_trec.rtmr.train.VehicleInteractReach;

/**
 * port addition (user decision 2026-11-30, {@link VehicleInteractReach}): vanilla's reach test of an entity click
 * (eye to the entity box &lt; MAX_INTERACTION_DISTANCE, 6 blocks) also passes for an RTM vehicle / bogie / seat whose
 * box, moved back along its car's path of the ticks the client draws it behind, is within that reach. Every other
 * check of handleInteract (world border, the target entity, the interaction itself) is unchanged. Forge 47 replaces
 * this test with canReach(entity, 3.0): its own mixin in the forge project.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerInteractMixin {
    @Shadow
    public ServerPlayer player;

    @WrapOperation(method = "handleInteract", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/AABB;distanceToSqr(Lnet/minecraft/world/phys/Vec3;)D"))
    private double rtmr$laggedVehicleReach(AABB box, Vec3 eye, Operation<Double> original, @Local Entity entity) {
        double d = original.call(box, eye);
        if (d >= ServerGamePacketListenerImpl.MAX_INTERACTION_DISTANCE
                && VehicleInteractReach.withinLagged(this.player, entity, box, eye, ServerGamePacketListenerImpl.MAX_INTERACTION_DISTANCE)) {
            return 0.0D;
        }
        return d;
    }
}
