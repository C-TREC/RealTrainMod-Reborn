package tw.com.c_trec.rtmr.mixin;

import tw.com.c_trec.rtmr.util.EntityPerfIndex;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * port (perf): which cells of the chunk section hold a BlockScaffold / BlockScaffoldStairs state (one bit per cell,
 * allocated only for sections that have had one). Filled when the section is built with its block states (chunk
 * loading) or read from a chunk packet (only when the palette lists such a state: PalettedContainer#maybeHas) and kept
 * exact by every block state write of the section.
 */
@Mixin(LevelChunkSection.class)
public abstract class LevelChunkSectionPerfMixin implements EntityPerfIndex.SectionFlag {
    /** bit (y << 8 | z << 4 | x); null: no scaffold state in this section */
    @Unique
    private long[] rtm$scaffoldBits;

    @Unique
    private void rtm$scan() {
        LevelChunkSection self = (LevelChunkSection) (Object) this;
        long[] bits = null;
        if (self.maybeHas(EntityPerfIndex::isScaffold)) {
            for (int i = 0; i < 4096; ++i) {
                if (EntityPerfIndex.isScaffold(self.getBlockState(i & 15, i >> 8, (i >> 4) & 15))) {
                    if (bits == null) {
                        bits = new long[64];
                    }
                    bits[i >> 6] |= 1L << i;
                }
            }
        }
        this.rtm$scaffoldBits = bits;
    }

    @Inject(method = "<init>(Lnet/minecraft/world/level/chunk/PalettedContainer;Lnet/minecraft/world/level/chunk/PalettedContainerRO;)V", at = @At("RETURN"))
    private void rtm$scanOnBuild(CallbackInfo ci) {
        this.rtm$scan();
    }

    @Inject(method = "read", at = @At("RETURN"))
    private void rtm$scanOnRead(FriendlyByteBuf buf, CallbackInfo ci) {
        this.rtm$scan();
    }

    @Inject(method = "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;", at = @At("HEAD"))
    private void rtm$trackWrite(int x, int y, int z, BlockState state, boolean lock, CallbackInfoReturnable<BlockState> cir) {
        int i = y << 8 | z << 4 | x;
        if (EntityPerfIndex.isScaffold(state)) {
            if (this.rtm$scaffoldBits == null) {
                // LevelChunk#setBlockState prepares the section (and registers the chunk) before it gets here
                this.rtm$scaffoldBits = new long[64];
                EntityPerfIndex.onSectionMarkedDirectly();
            }
            this.rtm$scaffoldBits[i >> 6] |= 1L << i;
        } else if (this.rtm$scaffoldBits != null) {
            this.rtm$scaffoldBits[i >> 6] &= ~(1L << i);
        }
    }

    @Override
    public boolean rtm$mayHaveScaffold() {
        return this.rtm$scaffoldBits != null;
    }

    @Override
    public boolean rtm$scaffoldAt(int x, int y, int z) {
        long[] bits = this.rtm$scaffoldBits;
        int i = y << 8 | z << 4 | x;
        return bits != null && (bits[i >> 6] & (1L << i)) != 0L;
    }

    @Override
    public void rtm$prepareScaffold() {
        if (this.rtm$scaffoldBits == null) {
            this.rtm$scaffoldBits = new long[64];
        }
    }
}
