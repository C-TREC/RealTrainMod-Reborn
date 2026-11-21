package tw.com.c_trec.rtmr.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.chunk.storage.IOWorker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Vanilla data-integrity fix (not RTM behaviour): 1.20.4 {@code IOWorker#loadAsync} hands out the tag of a chunk save that
 * is still pending ({@code PendingStore.data}) without copying it, and {@code ChunkStorage#upgradeChunkTag} always puts and
 * removes {@code "__context"} on that tag (even for current chunks) while the IO thread may be serialising the same object
 * in {@code runStore}. The result is "Failed to store chunk" (ConcurrentModificationException in CompoundTag.write), a
 * truncated region entry and the chunk being lost ("Failed to read chunk ... EOFException", then regenerated). Later
 * Minecraft versions copy the pending tag too. It matters for the RTM world conversion, which loads and unloads many
 * chunks (a chunk is often reloaded while its save is pending); otherwise vanilla is unchanged.
 */
@Mixin(IOWorker.class)
public abstract class IOWorkerMixin {
    /** the loadAsync task (lambda): Optional.ofNullable(pendingStore.data) -> a copy; ordinal 1 is a fresh tag read from the region file */
    @ModifyArg(method = "method_27943", at = @At(value = "INVOKE",
            target = "Ljava/util/Optional;ofNullable(Ljava/lang/Object;)Ljava/util/Optional;", ordinal = 0, remap = false))
    private Object rtm$copyPendingTag(Object data) {
        return data instanceof CompoundTag tag ? tag.copy() : data;
    }
}
