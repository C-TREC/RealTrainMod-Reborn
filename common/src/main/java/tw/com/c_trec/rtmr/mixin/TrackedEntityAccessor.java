package tw.com.c_trec.rtmr.mixin;

import net.minecraft.server.network.ServerPlayerConnection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Set;

/**
 * fixRTM NotifyUntracked: 1.12 EntityTrackerEntry#trackingPlayers
 */
@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
public interface TrackedEntityAccessor {
    @Accessor("seenBy")
    Set<ServerPlayerConnection> rtm$getSeenBy();

    /** dev check (RetrackSelfTest): stop tracking for one player, as when the player leaves the range */
    @org.spongepowered.asm.mixin.gen.Invoker("removePlayer")
    void rtm$removePlayer(net.minecraft.server.level.ServerPlayer player);

    /** dev check (RetrackSelfTest): the range / chunk check that starts tracking again */
    @org.spongepowered.asm.mixin.gen.Invoker("updatePlayer")
    void rtm$updatePlayer(net.minecraft.server.level.ServerPlayer player);
}
