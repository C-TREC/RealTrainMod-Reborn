package tw.com.c_trec.rtmr.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.Ticket;
import net.minecraft.util.SortedArraySet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tw.com.c_trec.rtmr.chunk.ChunkBookkeeping;
import tw.com.c_trec.rtmr.chunk.DistanceManagerBookkeeping;

/** {@link ChunkBookkeeping}: purgeStaleTickets walks the chunks holding a ticket with a time limit */
@Mixin(DistanceManager.class)
public abstract class DistanceManagerBookkeepingMixin implements DistanceManagerBookkeeping {
    @Unique
    private final LongOpenHashSet rtmr$timed = new LongOpenHashSet();
    @Unique
    private int rtmr$purges;

    @Inject(method = "addTicket(JLnet/minecraft/server/level/Ticket;)V", at = @At("HEAD"))
    private void rtmr$addTicket(long pos, Ticket<?> ticket, CallbackInfo ci) {
        if (ChunkBookkeeping.hasTimeLimit(ticket)) {
            this.rtmr$timed.add(pos);
        }
    }

    @WrapOperation(method = "purgeStaleTickets", at = @At(value = "INVOKE", remap = false,
            target = "Lit/unimi/dsi/fastutil/longs/Long2ObjectOpenHashMap;long2ObjectEntrySet()Lit/unimi/dsi/fastutil/longs/Long2ObjectMap$FastEntrySet;"))
    private Long2ObjectMap.FastEntrySet<SortedArraySet<Ticket<?>>> rtmr$purgeEntries(Long2ObjectOpenHashMap<SortedArraySet<Ticket<?>>> tickets,
                                                                                    Operation<Long2ObjectMap.FastEntrySet<SortedArraySet<Ticket<?>>>> original) {
        if (ChunkBookkeeping.fullPurge(++this.rtmr$purges)) {
            return original.call(tickets);
        }
        return ChunkBookkeeping.timedEntries(tickets, this.rtmr$timed);
    }

    @Override
    public int rtmr$timedChunks() {
        return this.rtmr$timed.size();
    }

    @Override
    public boolean rtmr$isTimed(long pos) {
        return this.rtmr$timed.contains(pos);
    }
}
