package tw.com.c_trec.rtmr.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import jp.ngt.rtm.event.RTMEventHandler;
import tw.com.c_trec.rtmr.util.EntityPerfIndex;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.12 GetCollisionBoxesEvent (RTMEventHandler#onCollison -> CollisionHelper, model {@code collisionParts}): in 1.12
 * Entity#move asked World#getCollisionBoxes(entity, box expanded by the motion) and the handler added the RTM model
 * collision boxes for players. Here the boxes join the entity collision shapes that Entity#collide stores before
 * resolving the movement (the local is modified at its STORE, so this also applies when another mod redirects the
 * getEntityCollisions call). port (perf): the movement is the collide argument itself (MixinExtras @Local, never
 * reassigned before the STORE) instead of a field written at HEAD for every entity.
 */
@Mixin(Entity.class)
public abstract class CollisionPartsMixin {
    @ModifyVariable(method = "collide", at = @At("STORE"), ordinal = 0, require = 0)
    private List<VoxelShape> rtm$collisionParts(List<VoxelShape> shapes, @Local(argsOnly = true) Vec3 movement) {
        Entity self = (Entity) (Object) this;
        if (!(self instanceof Player) || movement == null) {
            return shapes;
        }
        AABB box = self.getBoundingBox().expandTowards(movement);
        List<AABB> boxes = new ArrayList<>();
        if (EntityPerfIndex.TIME) {
            long t0 = System.nanoTime();
            RTMEventHandler.onCollison(self, box, boxes);
            EntityPerfIndex.COLLISION_NS[self.level().isClientSide ? 1 : 0].add(System.nanoTime() - t0);
            EntityPerfIndex.COLLISION_CALLS[self.level().isClientSide ? 1 : 0].increment();
        } else {
            RTMEventHandler.onCollison(self, box, boxes);
        }
        if (boxes.isEmpty()) {
            return shapes;
        }
        List<VoxelShape> list = new ArrayList<>(shapes.size() + boxes.size());
        list.addAll(shapes);
        for (AABB aabb : boxes) {
            list.add(Shapes.create(aabb));
        }
        return list;
    }
}
