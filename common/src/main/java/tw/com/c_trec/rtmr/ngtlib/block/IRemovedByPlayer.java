package tw.com.c_trec.rtmr.ngtlib.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Forge 1.12.2 {@code Block#removedByPlayer}: replaces the block removal when a player breaks the block
 * (after {@code playerWillDestroy}); returning false keeps the block. Called on both sides by
 * {@code ServerPlayerGameModeMixin} / {@code MultiPlayerGameModeMixin}.
 * The default (Forge) implementation is {@link #defaultRemovedByPlayer}.
 */
public interface IRemovedByPlayer {
    boolean removedByPlayer(BlockState state, Level world, BlockPos pos, Player player, boolean willHarvest);

    /** Forge default: set the block to air (keeping a waterlogged fluid, as vanilla 1.20 does) */
    static boolean defaultRemovedByPlayer(Level world, BlockPos pos) {
        return world.setBlock(pos, world.getFluidState(pos).createLegacyBlock(), world.isClientSide ? 11 : 3);
    }
}
