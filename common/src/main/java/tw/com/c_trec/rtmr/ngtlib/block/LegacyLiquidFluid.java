package tw.com.c_trec.rtmr.ngtlib.block;

import jp.ngt.ngtlib.block.BlockLiquidBase;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * port: the fluid state of a {@link BlockLiquidBase} (1.12 Forge {@code Fluid} + the fluid side of
 * {@code BlockFluidBase}). It never ticks or spreads by itself - RTM's block logic does that, as in 1.12 - and exists
 * so that the vanilla fluid renderer draws the block (Forge ModelFluid), liquid ray traces hit it (1.12
 * canCollideCheck(hitIfLiquid)) and the {@code minecraft:lava} fluid tag can give Material.LAVA its entity effects.
 */
public class LegacyLiquidFluid extends Fluid {
    private final String name;
    /** 1.12 Material.LAVA (BlockMeltedMetal): vanilla flowing liquids do not replace it */
    private final boolean lavaMaterial;
    private BlockLiquidBase block;
    private final FluidState[] states = new FluidState[16];

    public LegacyLiquidFluid(String name, boolean lavaMaterial) {
        this.name = name;
        this.lavaMaterial = lavaMaterial;
        this.registerDefaultState(this.getStateDefinition().any().setValue(BlockLiquidBase.META, 0));
        for (int i = 0; i < 16; ++i) {
            this.states[i] = this.defaultFluidState().setValue(BlockLiquidBase.META, i);
        }
    }

    public void setBlock(BlockLiquidBase block) {
        this.block = block;
    }

    public BlockLiquidBase getBlock() {
        return this.block;
    }

    /** 1.12 Fluid#getName */
    public String getName() {
        return this.name;
    }

    public FluidState getLegacyState(int meta) {
        return this.states[meta & 15];
    }

    @Override
    protected void createFluidStateDefinition(StateDefinition.Builder<Fluid, FluidState> builder) {
        builder.add(BlockLiquidBase.META);
    }

    @Override
    public Item getBucket() {
        return Items.AIR;
    }

    /**
     * 1.12 BlockDynamicLiquid#canFlowInto: vanilla water / lava flow into any liquid of another material except
     * Material.LAVA.
     */
    @Override
    protected boolean canBeReplacedWith(FluidState state, BlockGetter level, BlockPos pos, Fluid fluid, Direction direction) {
        return !this.lavaMaterial && fluid != this;
    }

    @Override
    protected Vec3 getFlow(BlockGetter level, BlockPos pos, FluidState state) {
        return this.block.getFlowVector(level, pos);
    }

    @Override
    public int getTickDelay(LevelReader level) {
        return 5;
    }

    @Override
    protected float getExplosionResistance() {
        return 0.0F;
    }

    /**
     * Entity-side height (1.12 isMaterialInBB / isInLava tested the whole block, whatever the level): a full block.
     */
    @Override
    public float getHeight(FluidState state, BlockGetter level, BlockPos pos) {
        return 1.0F;
    }

    /**
     * Forge BlockFluidBase#getFluidHeightForRender of the block itself: LEVEL 0 (getMaxRenderHeightMeta) is drawn
     * 8/9 high, others getQuantaPercentage * quantaFraction = (8 - LEVEL) / 8 * 8 / 9 (negative above 8: ignored by
     * the corner average, as in Forge). A fluid block above makes it 1 (vanilla renderer).
     */
    @Override
    public float getOwnHeight(FluidState state) {
        int meta = state.getValue(BlockLiquidBase.META);
        if (meta == 0) {
            return 8.0F / 9.0F;
        }
        // port: the 1.20 fluid renderer builds occlusion shapes from these heights and throws on negative / NaN ones
        // and subtracts 0.001 from the top corners (a 0 corner becomes negative): heights &lt;= 0 (Forge ignored a negative
        // height in the corner average) are drawn as 0.01 (vanilla never has fluid heights below 1/9)
        return Math.max(0.01F, (8 - meta) / 8.0F * (8.0F / 9.0F));
    }

    @Override
    public VoxelShape getShape(FluidState state, BlockGetter level, BlockPos pos) {
        return Shapes.block();
    }

    @Override
    protected BlockState createLegacyBlock(FluidState state) {
        return this.block.getStateFromMeta(state.getValue(BlockLiquidBase.META));
    }

    @Override
    public boolean isSource(FluidState state) {
        return false;
    }

    @Override
    public int getAmount(FluidState state) {
        return 8;
    }
}
