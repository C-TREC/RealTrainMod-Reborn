package tw.com.c_trec.rtmr.mixin;

import jp.ngt.rtm.modelpack.IResourceSelector;
import tw.com.c_trec.rtmr.util.EntityPerfIndex;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityInLevelCallback;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * port (perf): IResourceSelector entities join / leave {@link EntityPerfIndex.LevelIndex#rtm$resourceSelectors()} when
 * the entity section manager (persistent: server, transient: client) sets / resets their level callback
 */
@Mixin(Entity.class)
public abstract class EntityPerfIndexMixin {
    @Inject(method = "setLevelCallback", at = @At("HEAD"))
    private void rtm$indexResourceSelector(EntityInLevelCallback callback, CallbackInfo ci) {
        if ((Object) this instanceof IResourceSelector) {
            EntityPerfIndex.onLevelCallback((Entity) (Object) this, callback);
        }
    }
}
