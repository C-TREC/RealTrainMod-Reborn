package tw.com.c_trec.rtmr.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * 1.12 WeatherEffectDummy / RenderWeatherEffectDummy: AppleExtended added every client vehicle to
 * {@code world.weatherEffects}, which RenderGlobal drew before the chunk-sorted entities without the "is the entity's
 * render chunk drawn" check, so a vehicle stayed visible while its chunk section was not (yet) compiled. In this port
 * the vehicle's own renderer does the WeatherEffectDummy rendering (RenderVehicleBase: no frustum / distance cull,
 * pass 1 in LegacyTranslucentPass group GLOBAL); this mixin removes the remaining 1.20 condition, the compiled-section
 * check of LevelRenderer#renderLevel, for RTM vehicles (EntityVehicleBase = 1.12 vehicles with a WeatherEffectDummy).
 */
@Mixin(LevelRenderer.class)
public abstract class VehicleChunkRenderMixin {
    @Unique
    private Entity rtm$entity;

    @WrapOperation(method = "renderLevel", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;blockPosition()Lnet/minecraft/core/BlockPos;"))
    private BlockPos rtm$captureEntity(Entity entity, Operation<BlockPos> original) {
        this.rtm$entity = entity;
        return original.call(entity);
    }

    @WrapOperation(method = "renderLevel", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;isChunkCompiled(Lnet/minecraft/core/BlockPos;)Z"))
    private boolean rtm$vehicleSection(LevelRenderer self, BlockPos pos, Operation<Boolean> original) {
        Entity entity = this.rtm$entity;
        this.rtm$entity = null;
        if (entity instanceof EntityVehicleBase && entity.blockPosition().equals(pos)) {
            return true;
        }
        return original.call(self, pos);
    }
}
