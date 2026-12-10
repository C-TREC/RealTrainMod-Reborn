package tw.com.c_trec.rtmr.forge.mixin;

import tw.com.c_trec.rtmr.ngtlib.block.IRemovedByPlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Forge 1.12 {@code Block#removedByPlayer} on the client (prediction) for NGT/RTM blocks, as the Fabric build's
 * tw.com.c_trec.rtmr.fabric.mixin.client.MultiPlayerGameModeMixin: Forge's destroyBlock calls BlockState#onDestroyedByPlayer
 * (willHarvest false on the client) where vanilla sets the fluid state; RTM blocks get removedByPlayer(..., false).
 */
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Redirect(method = "destroyBlock", at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraft/world/level/block/state/BlockState;onDestroyedByPlayer(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;ZLnet/minecraft/world/level/material/FluidState;)Z"))
    private boolean rtm$removedByPlayer(BlockState state, Level level, BlockPos pos, Player player, boolean willHarvest, FluidState fluid) {
        if (state.getBlock() instanceof IRemovedByPlayer && this.minecraft.player != null) {
            // Forge's default onDestroyedByPlayer calls playerWillDestroy first (break sound / particles, game event)
            state.getBlock().playerWillDestroy(level, pos, state, this.minecraft.player);
            return ((IRemovedByPlayer) state.getBlock()).removedByPlayer(state, level, pos, this.minecraft.player, false);
        }
        return state.onDestroyedByPlayer(level, pos, player, willHarvest, fluid);
    }
}
