package tw.com.c_trec.rtmr.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectCollection;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import tw.com.c_trec.rtmr.chunk.ChunkBookkeeping;
import tw.com.c_trec.rtmr.chunk.ChunkMapBookkeeping;

/** {@link ChunkBookkeeping}: the order of the chunk map, and the save loop of processUnloads */
@Mixin(ChunkMap.class)
public abstract class ChunkMapBookkeepingMixin implements ChunkMapBookkeeping {
    @Shadow
    private volatile Long2ObjectLinkedOpenHashMap<ChunkHolder> visibleChunkMap;
    @Shadow
    @Final
    private Long2ObjectLinkedOpenHashMap<ChunkHolder> updatingChunkMap;

    @Unique
    private final ChunkBookkeeping.State rtmr$bookkeeping = new ChunkBookkeeping.State();

    @Override
    public ChunkBookkeeping.State rtmr$bookkeeping() {
        return this.rtmr$bookkeeping;
    }

    @Override
    public Iterable<ChunkHolder> rtmr$tickingHolders() {
        return ChunkBookkeeping.tickingHolders(this.rtmr$bookkeeping, this.visibleChunkMap, this.updatingChunkMap);
    }

    @WrapOperation(method = "updateChunkScheduling", at = @At(value = "INVOKE", remap = false,
            target = "Lit/unimi/dsi/fastutil/longs/Long2ObjectLinkedOpenHashMap;put(JLjava/lang/Object;)Ljava/lang/Object;"))
    private Object rtmr$put(Long2ObjectLinkedOpenHashMap<Object> map, long pos, Object holder, Operation<Object> original) {
        Object old = original.call(map, pos, holder);
        if (holder instanceof ChunkHolder h) {
            ChunkBookkeeping.onPut((ChunkMap) (Object) this, h);
        }
        return old;
    }

    @WrapOperation(method = "processUnloads", at = @At(value = "INVOKE", remap = false,
            target = "Lit/unimi/dsi/fastutil/longs/Long2ObjectLinkedOpenHashMap;values()Lit/unimi/dsi/fastutil/objects/ObjectCollection;"))
    private ObjectCollection<Object> rtmr$saveLoop(Long2ObjectLinkedOpenHashMap<Object> map, Operation<ObjectCollection<Object>> original) {
        if (!ChunkBookkeeping.enabled || map != (Object) this.visibleChunkMap) {
            return original.call(map);
        }
        @SuppressWarnings({"unchecked", "rawtypes"})
        ObjectCollection<Object> c = (ObjectCollection) ChunkBookkeeping.saveCandidates(this.rtmr$bookkeeping, this.visibleChunkMap, this.updatingChunkMap);
        return c;
    }
}
