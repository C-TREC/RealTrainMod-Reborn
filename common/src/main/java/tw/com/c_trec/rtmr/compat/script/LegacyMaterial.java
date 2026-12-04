package tw.com.c_trec.rtmr.compat.script;

import net.minecraft.world.level.block.state.BlockState;

/**
 * 1.12 {@code IBlockState#getMaterial()} for pack scripts: 1.20 has no block materials, so the material questions
 * scripts ask are answered from the block state, as 1.20 answers them. The SRG names of these methods reach here
 * through their MCP names (LegacySrgLinks).
 */
public final class LegacyMaterial {
    private final BlockState state;

    LegacyMaterial(BlockState state) {
        this.state = state;
    }

    public boolean isLiquid() {
        return !this.state.getFluidState().isEmpty();
    }

    @SuppressWarnings("deprecation")
    public boolean isSolid() {
        return this.state.isSolid();
    }

    @SuppressWarnings("deprecation")
    public boolean blocksMovement() {
        return this.state.blocksMotion();
    }

    public boolean isOpaque() {
        return this.state.canOcclude();
    }

    public boolean isReplaceable() {
        return this.state.canBeReplaced();
    }


    @Override
    public String toString() {
        return "Material{" + this.state + "}";
    }
}
