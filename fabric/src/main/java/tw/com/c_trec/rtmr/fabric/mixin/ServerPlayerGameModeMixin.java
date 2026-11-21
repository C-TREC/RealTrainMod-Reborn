package tw.com.c_trec.rtmr.fabric.mixin;

import tw.com.c_trec.rtmr.ngtlib.block.IRemovedByPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Forge 1.12 {@code Block#removedByPlayer(state, world, pos, player, willHarvest)} for NGT/RTM blocks
 * ({@link IRemovedByPlayer}): replaces {@code removeBlock(pos, false)} in {@code destroyBlock}.
 * willHarvest = Forge canHarvestBlock (false in creative).
 */
@Mixin(ServerPlayerGameMode.class)
public abstract class ServerPlayerGameModeMixin {
    @Shadow
    protected ServerLevel level;
    @Shadow
    @Final
    protected ServerPlayer player;

    @Redirect(method = "destroyBlock", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;removeBlock(Lnet/minecraft/core/BlockPos;Z)Z"))
    private boolean rtm$removedByPlayer(ServerLevel instance, BlockPos pos, boolean isMoving) {
        BlockState state = instance.getBlockState(pos);
        if (state.getBlock() instanceof IRemovedByPlayer) {
            boolean willHarvest = !this.player.isCreative() && this.player.hasCorrectToolForDrops(state);
            return ((IRemovedByPlayer) state.getBlock()).removedByPlayer(state, instance, pos, this.player, willHarvest);
        }
        return instance.removeBlock(pos, isMoving);
    }
}
