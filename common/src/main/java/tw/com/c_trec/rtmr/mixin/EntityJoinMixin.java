package tw.com.c_trec.rtmr.mixin;

import jp.ngt.rtm.event.RTMEventHandler;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.12 EntityJoinWorldEvent for RTMEventHandler#onEntitySpawn ("delete bat"): every server-side entity addition
 * (spawned, generated, or loaded with its chunk) passes PersistentEntitySectionManager#addEntity; returning false
 * keeps the entity out of the world like the cancelled 1.12 event.
 * port: a cancelled chunk-loaded bat stayed in the 1.12 chunk's entity list (saved again, never ticked); here it is
 * not added, so it is not saved again either.
 */
@Mixin(PersistentEntitySectionManager.class)
public abstract class EntityJoinMixin {
    @Inject(method = "addEntity(Lnet/minecraft/world/level/entity/EntityAccess;Z)Z", at = @At("HEAD"), cancellable = true)
    private void rtm$entityJoin(EntityAccess entity, boolean worldGenSpawned, CallbackInfoReturnable<Boolean> cir) {
        if (entity instanceof Entity && RTMEventHandler.onEntitySpawn((Entity) entity)) {
            cir.setReturnValue(false);
        }
    }
}
