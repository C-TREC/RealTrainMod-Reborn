package tw.com.c_trec.rtmr.platform.event;

import tw.com.c_trec.rtmr.platform.PlatformEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Before a player breaks a block on the server (Fabric: PlayerBlockBreakEvents.BEFORE, from
 * ServerPlayerGameMode#destroyBlock). false from any listener cancels the break; the rest are not called.
 */
public final class PlayerBlockBreakEvents {
    public static final PlatformEvent<Before> BEFORE = new PlatformEvent<>();

    private PlayerBlockBreakEvents() {
    }

    @FunctionalInterface
    public interface Before {
        boolean beforeBlockBreak(Level world, Player player, BlockPos pos, BlockState state, BlockEntity blockEntity);
    }

    /** for the loader glue: true = break */
    public static boolean invokeBefore(Level world, Player player, BlockPos pos, BlockState state, BlockEntity blockEntity) {
        for (Before l : BEFORE.listeners()) {
            if (!l.beforeBlockBreak(world, player, pos, state, blockEntity)) {
                return false;
            }
        }
        return true;
    }
}
