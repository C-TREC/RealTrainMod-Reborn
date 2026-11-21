package tw.com.c_trec.rtmr.platform.forge;

import tw.com.c_trec.rtmr.platform.event.PlayerBlockBreakEvents;
import tw.com.c_trec.rtmr.platform.event.ServerChunkEvents;
import tw.com.c_trec.rtmr.platform.event.ServerPlayConnectionEvents;
import tw.com.c_trec.rtmr.platform.event.UseBlockCallback;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ChunkEvent;

/**
 * Fires the common jp.ngt.rtm.platform.event hooks on Forge (Fabric: tw.com.c_trec.rtmr.platform.fabric.FabricPlatformEvents,
 * from the Fabric API events). From the closest Forge events (PORTING.md "Forge 47" lists the timing of each):
 * <ul>
 * <li>ServerPlayConnectionEvents.JOIN: PlayerLoggedInEvent (end of PlayerList#placeNewPlayer, as Fabric's JOIN)</li>
 * <li>ServerChunkEvents: ChunkEvent.Load / Unload of server LevelChunks (ChunkMap full-chunk promotion / unload lambda)</li>
 * <li>UseBlockCallback: PlayerInteractEvent.RightClickBlock (client and server; a non-PASS result cancels with that result)</li>
 * <li>PlayerBlockBreakEvents.BEFORE: BlockEvent.BreakEvent (server; false cancels the break)</li>
 * </ul>
 * ServerEntityEvents and DataPackReloadEvents.END come from mixins at Fabric's points (jp.ngt.rtm.forge.mixin).
 */
public final class ForgePlatformEvents {
    private static boolean registered;

    private ForgePlatformEvents() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        MinecraftForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p && p.getServer() != null) {
                for (ServerPlayConnectionEvents.Join l : ServerPlayConnectionEvents.JOIN.listeners()) {
                    l.onPlayReady(p.connection, null, p.getServer());
                }
            }
        });
        MinecraftForge.EVENT_BUS.addListener((ChunkEvent.Load e) -> {
            if (e.getLevel() instanceof ServerLevel level && e.getChunk() instanceof LevelChunk chunk) {
                for (ServerChunkEvents.Load l : ServerChunkEvents.CHUNK_LOAD.listeners()) {
                    l.onChunkLoad(level, chunk);
                }
            }
        });
        MinecraftForge.EVENT_BUS.addListener((ChunkEvent.Unload e) -> {
            if (e.getLevel() instanceof ServerLevel level && e.getChunk() instanceof LevelChunk chunk) {
                for (ServerChunkEvents.Unload l : ServerChunkEvents.CHUNK_UNLOAD.listeners()) {
                    l.onChunkUnload(level, chunk);
                }
            }
        });
        MinecraftForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock e) -> {
            InteractionResult r = UseBlockCallback.invoke(e.getEntity(), e.getLevel(), e.getHand(), e.getHitVec());
            if (r != InteractionResult.PASS) {
                e.setCanceled(true);
                e.setCancellationResult(r);
            }
        });
        MinecraftForge.EVENT_BUS.addListener((BlockEvent.BreakEvent e) -> {
            if (e.getLevel() instanceof net.minecraft.world.level.Level level
                    && !PlayerBlockBreakEvents.invokeBefore(level, e.getPlayer(), e.getPos(), e.getState(), level.getBlockEntity(e.getPos()))) {
                e.setCanceled(true);
            }
        });
    }
}
