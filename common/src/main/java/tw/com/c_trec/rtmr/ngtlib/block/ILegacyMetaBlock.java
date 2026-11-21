package tw.com.c_trec.rtmr.ngtlib.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1.12.2 {@code Block#getStateFromMeta} / {@code Block#getMetaFromState} for NGT/RTM blocks.
 * 1.20.4 has no block metadata; every RTM block that used metadata stores it in a BlockState property
 * that reproduces the meta values exactly (see docs/block-meta-map.md), and implements this interface.
 * Blocks without metadata use the defaults (1.12: meta 0 &lt;-&gt; default state).
 */
public interface ILegacyMetaBlock {
    default BlockState getStateFromMeta(int meta) {
        return ((Block) this).defaultBlockState();
    }

    default int getMetaFromState(BlockState state) {
        return 0;
    }
}
