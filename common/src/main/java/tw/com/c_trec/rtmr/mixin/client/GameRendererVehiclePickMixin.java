package tw.com.c_trec.rtmr.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.Predicate;

/**
 * port addition (crosshair on moving trains): the entity part of the crosshair pick tests the boxes of RTM vehicles,
 * bogies and seats where this frame draws them ({@link tw.com.c_trec.rtmr.client.VehiclePick}).
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererVehiclePickMixin {
    @WrapOperation(method = "pick(F)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/projectile/ProjectileUtil;getEntityHitResult(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/EntityHitResult;"))
    private EntityHitResult rtmr$vehiclePick(Entity shooter, Vec3 from, Vec3 to, AABB area, Predicate<Entity> filter, double maxDistSq,
                                             Operation<EntityHitResult> original, @Local(argsOnly = true) float partialTicks) {
        tw.com.c_trec.rtmr.client.VehiclePick.begin(partialTicks);
        try {
            return original.call(shooter, from, to, area, filter, maxDistSq);
        } finally {
            tw.com.c_trec.rtmr.client.VehiclePick.end();
        }
    }
}
