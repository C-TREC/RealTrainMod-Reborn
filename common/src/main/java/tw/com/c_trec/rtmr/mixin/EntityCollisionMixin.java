package tw.com.c_trec.rtmr.mixin;

import com.google.common.collect.ImmutableList;
import tw.com.c_trec.rtmr.ngtlib.entity.ILegacyCollisionBox;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;
import java.util.function.Predicate;

/**
 * Entity#collide: EntityGetter#getEntityCollisions (1.20.4 code), except that entities with a 1.12 collision box
 * different from their entity box ({@link ILegacyCollisionBox}, RTM fluid blobs) collide with that box.
 * Lithium redirects the same call (and defers it to LithiumEntityCollisions), so with Lithium this one is skipped
 * (require = 0) and {@link LithiumEntityCollisionsMixin} swaps the box there instead.
 */
@Mixin(Entity.class)
public abstract class EntityCollisionMixin {
    @Redirect(method = "collide", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getEntityCollisions(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"))
    private List<VoxelShape> rtm$entityCollisions(Level level, Entity entity, AABB collisionBox) {
        if (collisionBox.getSize() < 1.0E-7D) {
            return List.of();
        }
        Predicate<Entity> predicate = entity == null ? EntitySelector.CAN_BE_COLLIDED_WITH : EntitySelector.NO_SPECTATORS.and(entity::canCollideWith);
        List<Entity> list = level.getEntities(entity, collisionBox.inflate(1.0E-7D), predicate);
        if (list.isEmpty()) {
            return List.of();
        }
        ImmutableList.Builder<VoxelShape> builder = ImmutableList.builderWithExpectedSize(list.size());
        for (Entity e : list) {
            builder.add(Shapes.create(e instanceof ILegacyCollisionBox ? ((ILegacyCollisionBox) e).getLegacyCollisionBox() : e.getBoundingBox()));
        }
        return builder.build();
    }
}
