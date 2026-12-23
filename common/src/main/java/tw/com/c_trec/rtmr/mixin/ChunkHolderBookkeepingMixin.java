package tw.com.c_trec.rtmr.mixin;

import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tw.com.c_trec.rtmr.chunk.ChunkBookkeeping;
import tw.com.c_trec.rtmr.chunk.ChunkHolderBookkeeping;

import java.util.concurrent.Executor;

/** {@link ChunkBookkeeping}: a holder's ticket level and save state as they change */
@Mixin(ChunkHolder.class)
public abstract class ChunkHolderBookkeepingMixin implements ChunkHolderBookkeeping {
    @Unique
    private long rtmr$seq;
    @Unique
    private long rtmr$saveKey = -1L;
    @Unique
    private ChunkMap rtmr$map;

    @Inject(method = "updateFutures", at = @At("TAIL"))
    private void rtmr$futuresUpdated(ChunkMap chunkMap, Executor executor, CallbackInfo ci) {
        ChunkBookkeeping.onFuturesUpdated(chunkMap, (ChunkHolder) (Object) this);
    }

    @Inject(method = "refreshAccessibility", at = @At("TAIL"))
    private void rtmr$accessibilityRefreshed(CallbackInfo ci) {
        ChunkBookkeeping.onAccessibilityRefreshed((ChunkHolder) (Object) this);
    }

    @Override
    public long rtmr$seq() {
        return this.rtmr$seq;
    }

    @Override
    public void rtmr$setSeq(long seq) {
        this.rtmr$seq = seq;
    }

    @Override
    public long rtmr$saveKey() {
        return this.rtmr$saveKey;
    }

    @Override
    public void rtmr$setSaveKey(long key) {
        this.rtmr$saveKey = key;
    }

    @Override
    public ChunkMap rtmr$map() {
        return this.rtmr$map;
    }

    @Override
    public void rtmr$setMap(ChunkMap map) {
        this.rtmr$map = map;
    }
}
