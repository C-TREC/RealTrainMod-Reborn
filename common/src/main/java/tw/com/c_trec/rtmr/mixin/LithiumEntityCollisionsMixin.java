package tw.com.c_trec.rtmr.mixin;

import tw.com.c_trec.rtmr.ngtlib.entity.ILegacyCollisionBox;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Slice;

/**
 * Lithium counterpart of {@link EntityCollisionMixin}: with Lithium (0.12.x) Entity#collide gets the entity shapes from
 * this iterator, which builds them with Shapes.create(other.getBoundingBox()); entities with a 1.12 collision box
 * ({@link ILegacyCollisionBox}) use that box. The slice starts at canCollideWith so the moving entity's own
 * getBoundingBox() (world border check) is left alone. Lithium also uses this iterator for its hard-entity checks,
 * where 1.12 used the collision box too. Without Lithium the target is missing and nothing is applied.
 */
@Pseudo
@Mixin(targets = "me.jellysquid.mods.lithium.common.entity.LithiumEntityCollisions$1$1", remap = false)
public abstract class LithiumEntityCollisionsMixin {
    @Redirect(method = "computeNext*", require = 0,
            slice = @Slice(from = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;canCollideWith(Lnet/minecraft/world/entity/Entity;)Z", remap = true)),
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;getBoundingBox()Lnet/minecraft/world/phys/AABB;", remap = true))
    private AABB rtm$legacyCollisionBox(Entity other) {
        return other instanceof ILegacyCollisionBox ? ((ILegacyCollisionBox) other).getLegacyCollisionBox() : other.getBoundingBox();
    }
}
