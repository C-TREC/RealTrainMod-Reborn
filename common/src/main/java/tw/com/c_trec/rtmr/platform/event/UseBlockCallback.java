package tw.com.c_trec.rtmr.platform.event;

import tw.com.c_trec.rtmr.platform.PlatformEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

/**
 * A player right clicks a block, on both sides, before the item / block use (Fabric: UseBlockCallback). The first
 * result that is not PASS ends the event and is the interaction's result. Architectury's RIGHT_CLICK_BLOCK has no
 * hit vector, which NGTLib's protection check needs.
 */
public final class UseBlockCallback {
    public static final PlatformEvent<Listener> EVENT = new PlatformEvent<>();

    private UseBlockCallback() {
    }

    @FunctionalInterface
    public interface Listener {
        InteractionResult interact(Player player, Level world, InteractionHand hand, BlockHitResult hitResult);
    }

    /** for the loader glue */
    public static InteractionResult invoke(Player player, Level world, InteractionHand hand, BlockHitResult hitResult) {
        for (Listener l : EVENT.listeners()) {
            InteractionResult r = l.interact(player, world, hand, hitResult);
            if (r != InteractionResult.PASS) {
                return r;
            }
        }
        return InteractionResult.PASS;
    }
}
