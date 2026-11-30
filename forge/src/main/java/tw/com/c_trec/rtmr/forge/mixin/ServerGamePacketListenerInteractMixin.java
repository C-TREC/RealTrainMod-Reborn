package tw.com.c_trec.rtmr.forge.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import tw.com.c_trec.rtmr.train.VehicleInteractReach;
import net.minecraftforge.common.ForgeMod;

/**
 * port addition (user decision 2026-11-30, {@link VehicleInteractReach}): Forge's reach test of an entity click also
 * passes for an RTM vehicle / bogie / seat whose box, moved back along its car's path of the ticks the client draws it
 * behind, is within that reach. Every other check of handleInteract is unchanged (vanilla: the fabric project's mixin).
 * <p>The test differs between Forge 1.20.1 builds: 47.3 calls canReach(entity, 3.0) (entity reach attribute + creative
 * bonus + 3), 47.4 calls canReachRaw(entity, 3.0) (the attribute value + 3); both = the entity box inflated by its pick
 * radius within that distance of the eye. One handler per name, each optional (require = 0): only the one the running
 * Forge has applies, and a later Forge that calls neither just loses this addition instead of failing to start
 * (0.3.0 / 0.3.1 required canReach and did not start on Forge 47.4).
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerInteractMixin {
    /** Forge 47.3 and earlier */
    @WrapOperation(method = "handleInteract", require = 0, at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraft/server/level/ServerPlayer;canReach(Lnet/minecraft/world/entity/Entity;D)Z"))
    private boolean rtmr$laggedVehicleReach(ServerPlayer player, Entity entity, double padding, Operation<Boolean> original) {
        if (original.call(player, entity, padding)) {
            return true;
        }
        return rtmr$withinLagged(player, entity, player.getEntityReach() + padding);
    }

    /** Forge 47.4 */
    @WrapOperation(method = "handleInteract", require = 0, at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraft/server/level/ServerPlayer;canReachRaw(Lnet/minecraft/world/entity/Entity;D)Z"))
    private boolean rtmr$laggedVehicleReachRaw(ServerPlayer player, Entity entity, double padding, Operation<Boolean> original) {
        if (original.call(player, entity, padding)) {
            return true;
        }
        return rtmr$withinLagged(player, entity, player.getAttributeValue(ForgeMod.ENTITY_REACH.get()) + padding);
    }

    private static boolean rtmr$withinLagged(ServerPlayer player, Entity entity, double reach) {
        return VehicleInteractReach.withinLagged(player, entity, entity.getBoundingBox().inflate(entity.getPickRadius()),
                player.getEyePosition(), reach * reach);
    }
}
