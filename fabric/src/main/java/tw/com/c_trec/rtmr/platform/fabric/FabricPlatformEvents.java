package tw.com.c_trec.rtmr.platform.fabric;

import tw.com.c_trec.rtmr.platform.event.DataPackReloadEvents;
import tw.com.c_trec.rtmr.platform.event.PlayerBlockBreakEvents;
import tw.com.c_trec.rtmr.platform.event.ServerChunkEvents;
import tw.com.c_trec.rtmr.platform.event.ServerEntityEvents;
import tw.com.c_trec.rtmr.platform.event.ServerPlayConnectionEvents;
import tw.com.c_trec.rtmr.platform.event.UseBlockCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

/**
 * Fires the common jp.ngt.rtm.platform.event hooks from the Fabric API events the 1.20.4 port registered with
 * directly (same events, same points; the RTM listeners run in their registration order).
 */
public final class FabricPlatformEvents {
    private static boolean registered;

    private FabricPlatformEvents() {
    }

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            for (ServerPlayConnectionEvents.Join l : ServerPlayConnectionEvents.JOIN.listeners()) {
                l.onPlayReady(handler, sender, server);
            }
        });
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents.CHUNK_LOAD.register((world, chunk) -> {
            for (ServerChunkEvents.Load l : ServerChunkEvents.CHUNK_LOAD.listeners()) {
                l.onChunkLoad(world, chunk);
            }
        });
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents.CHUNK_UNLOAD.register((world, chunk) -> {
            for (ServerChunkEvents.Unload l : ServerChunkEvents.CHUNK_UNLOAD.listeners()) {
                l.onChunkUnload(world, chunk);
            }
        });
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            for (ServerEntityEvents.Load l : ServerEntityEvents.ENTITY_LOAD.listeners()) {
                l.onLoad(entity, world);
            }
        });
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.ENTITY_UNLOAD.register((entity, world) -> {
            for (ServerEntityEvents.Unload l : ServerEntityEvents.ENTITY_UNLOAD.listeners()) {
                l.onUnload(entity, world);
            }
        });
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resourceManager, success) -> {
            for (DataPackReloadEvents.End l : DataPackReloadEvents.END.listeners()) {
                l.endDataPackReload(server, resourceManager, success);
            }
        });
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register(UseBlockCallback::invoke);
        net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.BEFORE.register(PlayerBlockBreakEvents::invokeBefore);
    }
}
