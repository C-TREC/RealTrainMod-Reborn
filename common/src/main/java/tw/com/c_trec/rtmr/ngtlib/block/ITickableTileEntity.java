package tw.com.c_trec.rtmr.ngtlib.block;

import jp.ngt.ngtlib.block.BlockContainerCustom;

/**
 * 1.12.2 {@code net.minecraft.util.ITickable} on a TileEntity: {@code update()} runs every tick on both sides.
 * {@link BlockContainerCustom#getTicker} returns a ticker for block entity types whose class implements this.
 */
public interface ITickableTileEntity {
    void update();
}
