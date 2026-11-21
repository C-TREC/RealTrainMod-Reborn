package tw.com.c_trec.rtmr.mcte.mixin.client;

import jp.ngt.mcte.world.WorldProviderMegaCity;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.LevelHeightAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 1.12 WorldProviderMegaCity#getHorizon = 16 (the sky below the horizon turns dark from y 16, not 63) */
@Mixin(ClientLevel.ClientLevelData.class)
public abstract class ClientLevelDataMixin {
    @Inject(method = "getHorizonHeight", at = @At("HEAD"), cancellable = true)
    private void mcte$megaCityHorizon(LevelHeightAccessor level, CallbackInfoReturnable<Double> cir) {
        if (level instanceof ClientLevel cl && cl.dimension() == WorldProviderMegaCity.LEVEL) {
            cir.setReturnValue(WorldProviderMegaCity.HORIZON);
        }
    }
}
