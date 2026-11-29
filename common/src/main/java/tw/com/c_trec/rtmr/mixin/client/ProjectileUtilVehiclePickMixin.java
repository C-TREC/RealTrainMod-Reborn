package tw.com.c_trec.rtmr.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;
import java.util.function.Predicate;

/**
 * port addition (crosshair on moving trains, {@link tw.com.c_trec.rtmr.client.VehiclePick}): only while
 * GameRenderer#pick runs this method (GameRendererVehiclePickMixin), RTM vehicles / bogies / seats are tested with the
 * box where this frame draws them, and the ones whose drawn box may reach the search area are added to the candidates.
 * Other entities and every other caller (projectiles) are unchanged.
 */
@Mixin(ProjectileUtil.class)
public abstract class ProjectileUtilVehiclePickMixin {
    private static final String GET_ENTITY_HIT_RESULT = "getEntityHitResult(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/EntityHitResult;";

    @WrapOperation(method = GET_ENTITY_HIT_RESULT, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"))
    private static List<Entity> rtmr$vehicleCandidates(Level level, Entity except, AABB area, Predicate<Entity> filter, Operation<List<Entity>> original) {
        List<Entity> found = original.call(level, except, area, filter);
        return tw.com.c_trec.rtmr.client.VehiclePick.active() ? tw.com.c_trec.rtmr.client.VehiclePick.addCandidates(found, level, except, area, filter) : found;
    }

    @WrapOperation(method = GET_ENTITY_HIT_RESULT, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;getBoundingBox()Lnet/minecraft/world/phys/AABB;"))
    private static AABB rtmr$vehicleBox(Entity entity, Operation<AABB> original) {
        AABB box = original.call(entity);
        return tw.com.c_trec.rtmr.client.VehiclePick.active() ? tw.com.c_trec.rtmr.client.VehiclePick.pickBox(entity, box) : box;
    }
}
