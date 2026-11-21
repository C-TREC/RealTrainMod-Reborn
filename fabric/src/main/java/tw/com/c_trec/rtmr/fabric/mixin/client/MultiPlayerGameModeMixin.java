package tw.com.c_trec.rtmr.fabric.mixin.client;

import tw.com.c_trec.rtmr.ngtlib.block.IRemovedByPlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Forge 1.12 {@code Block#removedByPlayer} on the client (prediction) for NGT/RTM blocks: replaces the
 * {@code setBlock(pos, fluid, 11)} in {@code destroyBlock}. Forge passed willHarvest = false on the client.
 */
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
    @Shadow
    @Final
    private Minecraft minecraft;

    @Redirect(method = "destroyBlock", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"))
    private boolean rtm$removedByPlayer(Level instance, BlockPos pos, BlockState newState, int flags) {
        BlockState state = instance.getBlockState(pos);
        if (state.getBlock() instanceof IRemovedByPlayer && this.minecraft.player != null) {
            return ((IRemovedByPlayer) state.getBlock()).removedByPlayer(state, instance, pos, this.minecraft.player, false);
        }
        return instance.setBlock(pos, newState, flags);
    }
}
