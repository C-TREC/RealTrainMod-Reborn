package tw.com.c_trec.rtmr.mixin;

import tw.com.c_trec.rtmr.rail.RailBaseTicking;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** port (perf): client-side setup tick of rail base blocks in the vanilla block entity tick slot (see RailBaseTicking) */
@Mixin(Level.class)
public abstract class LevelRailBaseTickMixin {
    @Inject(method = "tickBlockEntities", at = @At("HEAD"))
    private void rtm$tickRailBases(CallbackInfo ci) {
        Level level = (Level) (Object) this;
        if (level.isClientSide && RailBaseTicking.ENABLED) {
            RailBaseTicking.tickClient(level);
        }
    }
}
