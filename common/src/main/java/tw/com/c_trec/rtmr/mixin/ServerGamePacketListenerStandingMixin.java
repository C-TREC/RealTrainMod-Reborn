package tw.com.c_trec.rtmr.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import tw.com.c_trec.rtmr.train.standing.Standing;

/**
 * Standing floor: while a player stands on a car the server places it from its reported car position
 * (StandingServer), so its movement packets are handled like a passenger's: the rotation only, no movement checks, no
 * floating kick.
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerStandingMixin {
    @Shadow
    public ServerPlayer player;

    @ModifyExpressionValue(method = {"handleMovePlayer", "tick"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;isPassenger()Z"))
    private boolean rtmr$standingAsPassenger(boolean passenger) {
        return passenger || Standing.isStanding(this.player);
    }
}
