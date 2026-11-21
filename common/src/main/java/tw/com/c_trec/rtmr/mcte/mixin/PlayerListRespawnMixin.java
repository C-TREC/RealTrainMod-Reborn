package tw.com.c_trec.rtmr.mcte.mixin;

import jp.ngt.mcte.world.WorldProviderMegaCity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.12 WorldProviderMegaCity#canRespawnHere = true: Forge respawned a player who died in MEGA_CITY in MEGA_CITY, at
 * its bed there (Forge kept one bed per dimension) or else at the world spawn x/z on the surface. 1.20 has one
 * respawn point: a player who dies in MEGA_CITY respawns there unless that point is in MEGA_CITY too; the point
 * itself is kept for later deaths elsewhere (as the overworld bed was in 1.12).
 */
@Mixin(PlayerList.class)
public abstract class PlayerListRespawnMixin {
    @Shadow
    @Final
    private MinecraftServer server;

    @Unique
    private static final ThreadLocal<Boolean> MCTE_MEGA_CITY_RESPAWN = new ThreadLocal<>();

    @Inject(method = "respawn", at = @At("HEAD"))
    private void mcte$head(ServerPlayer player, boolean keepEverything, CallbackInfoReturnable<ServerPlayer> cir) {
        boolean mega = !keepEverything && player.level().dimension() == WorldProviderMegaCity.LEVEL
                && player.getRespawnDimension() != WorldProviderMegaCity.LEVEL
                && this.server.getLevel(WorldProviderMegaCity.LEVEL) != null;
        MCTE_MEGA_CITY_RESPAWN.set(mega);
    }

    @Inject(method = "respawn", at = @At("RETURN"))
    private void mcte$tail(ServerPlayer player, boolean keepEverything, CallbackInfoReturnable<ServerPlayer> cir) {
        MCTE_MEGA_CITY_RESPAWN.remove();
    }

    @Redirect(method = "respawn", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;getRespawnPosition()Lnet/minecraft/core/BlockPos;"))
    private BlockPos mcte$respawnPosition(ServerPlayer player) {
        return Boolean.TRUE.equals(MCTE_MEGA_CITY_RESPAWN.get()) ? null : player.getRespawnPosition();
    }

    @Redirect(method = "respawn", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/MinecraftServer;overworld()Lnet/minecraft/server/level/ServerLevel;"))
    private ServerLevel mcte$respawnLevel(MinecraftServer server) {
        if (Boolean.TRUE.equals(MCTE_MEGA_CITY_RESPAWN.get())) {
            ServerLevel mega = server.getLevel(WorldProviderMegaCity.LEVEL);
            if (mega != null) return mega;
        }
        return server.overworld();
    }
}
