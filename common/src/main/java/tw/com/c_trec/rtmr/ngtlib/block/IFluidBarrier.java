package tw.com.c_trec.rtmr.ngtlib.block;

import net.minecraft.world.level.block.state.BlockState;

/**
 * A block that says itself whether fluids stop at it. 1.12 water and buckets asked only the Material
 * ({@link LegacyMaterial#blocksMovement}); 1.20 asks {@code BlockState#isSolid}, which is false for every RTM block that
 * is not an opaque cube. isSolid has to stay false: the MOTION_BLOCKING height map (rain, snow) is made from it.
 * Read by {@code FlowingFluidBarrierMixin} (flowing), by the blocks' {@code canBeReplaced(BlockState, Fluid)} (bucket,
 * dispenser) and by {@code FluidUtilBarrierMixin} (Forge fluid containers).
 */
public interface IFluidBarrier {
    /** true: no fluid flows into this block or is poured into it */
    boolean stopsFluids();

    static boolean stopsFluids(BlockState state) {
        return state.getBlock() instanceof IFluidBarrier barrier && barrier.stopsFluids();
    }
}
