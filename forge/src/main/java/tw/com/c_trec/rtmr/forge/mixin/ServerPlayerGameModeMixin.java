package tw.com.c_trec.rtmr.forge.mixin;

import tw.com.c_trec.rtmr.ngtlib.block.IRemovedByPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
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
 * Forge 1.12 {@code Block#removedByPlayer} for NGT/RTM blocks ({@link IRemovedByPlayer}), as the Fabric build's
 * tw.com.c_trec.rtmr.fabric.mixin.ServerPlayerGameModeMixin: Forge's destroyBlock already removes the block through
 * {@code BlockState#onDestroyedByPlayer} (its removedByPlayer) in removeBlock(pos, canHarvest); RTM blocks get their
 * own with willHarvest = !creative && hasCorrectToolForDrops (the Fabric build's value), others Forge's call.
 */
@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerGameModeMixin {
    @Shadow
    @Final
    protected ServerPlayer player;

    @Redirect(method = "removeBlock(Lnet/minecraft/core/BlockPos;Z)Z", remap = false, at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraft/world/level/block/state/BlockState;onDestroyedByPlayer(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;ZLnet/minecraft/world/level/material/FluidState;)Z"))
    private boolean rtm$removedByPlayer(BlockState state, Level level, BlockPos pos, Player player, boolean canHarvest, FluidState fluid) {
        if (state.getBlock() instanceof IRemovedByPlayer && level instanceof ServerLevel) {
            boolean willHarvest = !this.player.isCreative() && this.player.hasCorrectToolForDrops(state);
            // Forge's default onDestroyedByPlayer calls playerWillDestroy first (break sound / particles for the other
            // players, game event); vanilla / Fabric call it before removing the block as well
            state.getBlock().playerWillDestroy(level, pos, state, this.player);
            return ((IRemovedByPlayer) state.getBlock()).removedByPlayer(state, level, pos, this.player, willHarvest);
        }
        return state.onDestroyedByPlayer(level, pos, player, canHarvest, fluid);
    }
}
