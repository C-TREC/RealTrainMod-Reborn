package tw.com.c_trec.rtmr.forge.mixin;

import tw.com.c_trec.rtmr.platform.event.DataPackReloadEvents;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Collection;
import java.util.concurrent.CompletableFuture;

/**
 * DataPackReloadEvents.END on Forge as Fabric API's MinecraftServerMixin fires END_DATA_PACK_RELOAD: when the future of
 * reloadResources completes, on the server thread, with the new resource manager and whether it succeeded (Forge has no
 * end-of-reload event with that flag).
 */
@Mixin(MinecraftServer.class)
public abstract class MinecraftServerReloadMixin {
    @Shadow
    private MinecraftServer.ReloadableResources resources;

    @Inject(method = "reloadResources", at = @At("TAIL"))
    private void rtm$endReload(Collection<String> selectedIds, CallbackInfoReturnable<CompletableFuture<Void>> cir) {
        MinecraftServer server = (MinecraftServer) (Object) this;
        cir.getReturnValue().handleAsync((value, throwable) -> {
            for (DataPackReloadEvents.End l : DataPackReloadEvents.END.listeners()) {
                l.endDataPackReload(server, this.resources.resourceManager(), throwable == null);
            }
            return value;
        }, server);
    }
}
