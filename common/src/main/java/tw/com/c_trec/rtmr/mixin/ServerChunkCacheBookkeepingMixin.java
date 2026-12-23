package tw.com.c_trec.rtmr.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerChunkCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import tw.com.c_trec.rtmr.chunk.ChunkBookkeeping;
import tw.com.c_trec.rtmr.chunk.ChunkMapBookkeeping;

/** {@link ChunkBookkeeping}: tickChunks walks the holders that can be ticking */
@Mixin(ServerChunkCache.class)
public abstract class ServerChunkCacheBookkeepingMixin {
    @WrapOperation(method = "tickChunks", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ChunkMap;getChunks()Ljava/lang/Iterable;"))
    private Iterable<ChunkHolder> rtmr$tickingHolders(ChunkMap map, Operation<Iterable<ChunkHolder>> original) {
        if (!ChunkBookkeeping.enabled) {
            return original.call(map);
        }
        return ((ChunkMapBookkeeping) map).rtmr$tickingHolders();
    }
}
