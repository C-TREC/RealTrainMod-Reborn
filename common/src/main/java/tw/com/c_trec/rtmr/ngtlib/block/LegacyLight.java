package tw.com.c_trec.rtmr.ngtlib.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * Tile entity driven block light (phase 1 decision): 1.12 {@code Block#getLightValue(state, world, pos)} read the
 * tile entity (Forge per-position light). 1.20 light is per block state, so blocks with such light have the state
 * property {@link #LIGHT} ({@link LegacyBlockProps} maps it to the light emission), and the server keeps it equal to
 * the 1.12 value ({@link ILightValueTile#getLightValue()}) after every tile entity update ({@link #sync}). The client
 * gets the state with the block update, as it got the relight in 1.12.
 * <p>
 * The property is not part of the 1.12 meta: {@code getStateFromMeta} gives light 0 and the tile entity sets it on
 * its first update (old worlds: one tick without light).
 */
public final class LegacyLight {
    public static final IntegerProperty LIGHT = IntegerProperty.create("light", 0, 15);

    private LegacyLight() {
    }

    /** a tile entity that gives the 1.12 Block#getLightValue of its block */
    public interface ILightValueTile {
        int getLightValue();
    }

    /** server: sets the light property of the tile entity's block to the 1.12 light value (no neighbour updates) */
    public static void sync(BlockEntity tile) {
        Level level = tile.getLevel();
        if (level == null || level.isClientSide || tile.isRemoved() || !(tile instanceof ILightValueTile)) {
            return;
        }
        BlockPos pos = tile.getBlockPos();
        BlockState state = level.getBlockState(pos);
        if (!state.hasProperty(LIGHT)) {
            return;
        }
        int value = Math.max(0, Math.min(15, ((ILightValueTile) tile).getLightValue()));
        if (state.getValue(LIGHT) != value) {
            level.setBlock(pos, state.setValue(LIGHT, value), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }
}
