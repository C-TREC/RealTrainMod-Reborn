/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.ngtlib.block;

import tw.com.c_trec.rtmr.ngtlib.block.IFluidBarrier;
import tw.com.c_trec.rtmr.ngtlib.block.ILegacyMetaBlock;
import tw.com.c_trec.rtmr.ngtlib.block.ISubBlocks;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyMaterial;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class BlockCustom extends Block implements ILegacyMetaBlock, ISubBlocks, IFluidBarrier {
    protected AABB blockAABB = new AABB(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
    protected final LegacyBlockProps legacyProps;
    private final ShapeCache shapeCache = new ShapeCache();

    public BlockCustom(LegacyBlockProps props) {
        super(props.build());
        this.legacyProps = props;
    }

    /** the 1.12 Material of this block (here: 1.20 blocks have none; used by EntityBullet) */
    public LegacyMaterial getLegacyMaterial() {
        return this.legacyProps.material;
    }

    @Override
    public boolean stopsFluids() {
        return this.legacyProps.material.blocksMovement;
    }

    /** a bucket or dispenser asks this before it pours a fluid here */
    @Override
    public boolean canBeReplaced(BlockState state, Fluid fluid) {
        return !this.stopsFluids() && super.canBeReplaced(state, fluid);
    }

    /*描画関連******************************************************/

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    /** 1.12 ambient occlusion value (see LegacyBlockProps#getShadeBrightness) */
    @Override
    public float getShadeBrightness(BlockState state, net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos) {
        return this.legacyProps.getShadeBrightness();
    }

    /** 1.12 lightOpacity (setLightOpacity / fullBlock default) */
    @Override
    public int getLightBlock(BlockState state, BlockGetter level, BlockPos pos) {
        return this.legacyProps.isOpaqueCube() ? super.getLightBlock(state, level, pos) : this.legacyProps.getLightBlock();
    }

    @Override
    public boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        return !this.legacyProps.isOpaqueCube() && this.legacyProps.getLightBlock() == 0;
    }

    /*AABB関連******************************************************/

    protected void setAABB(AABB par1) {
        this.blockAABB = par1;
    }

    /** 1.12 getBoundingBox (selection box), relative to the block position */
    public AABB getBoundingBox(BlockState state, BlockGetter source, BlockPos pos) {
        return this.blockAABB;
    }

    /** 1.12 getCollisionBoundingBox; null = no collision */
    @Nullable
    public AABB getCollisionBoundingBox(BlockState state, BlockGetter world, BlockPos pos) {
        return this.getBoundingBox(state, world, pos);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return this.shapeCache.get(this.getBoundingBox(state, level, pos));
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return this.shapeCache.get(this.getCollisionBoundingBox(state, level, pos));
    }

    /*Block関連******************************************************/

    /** 1.12 Block#getStateForPlacement default: getStateFromMeta(ItemBlock#getMetadata(damage)) */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.getStateFromMeta(jp.ngt.ngtlib.item.ItemUtil.getPlacementMetadata(context.getItemInHand()));
    }

    @Override
    public void neighborChanged(BlockState state, Level world, BlockPos pos, Block block, BlockPos fromPos, boolean isMoving) {
        this.neighborChanged(new BlockArgHolder().setBlockState(state).setWorld(world).setBlockPos(pos));
    }

    protected void neighborChanged(BlockArgHolder holder) {
        ;
    }

    @Override
    public boolean isSignalSource(BlockState state) {
        return false;
    }

    @Override
    public int getSignal(BlockState state, BlockGetter access, BlockPos pos, Direction side) {
        return this.getWeakPower(new BlockArgHolder().setBlockState(state).setBlockAccess(access).setBlockPos(pos).setFacing(side));
    }

    protected int getWeakPower(BlockArgHolder holder) {
        return 0;
    }

    @Override
    public int getDirectSignal(BlockState state, BlockGetter access, BlockPos pos, Direction side) {
        return this.getStrongPower(new BlockArgHolder().setBlockState(state).setBlockAccess(access).setBlockPos(pos).setFacing(side));
    }

    protected int getStrongPower(BlockArgHolder holder) {
        return 0;
    }

    // 1.12 shouldCheckWeakPower(holder) defaulted to isNormalCube: 1.20 isRedstoneConductor (LegacyBlockProps).
    // 1.12 canConnectRedstone(holder) defaulted to canProvidePower && side != null: identical to the 1.20
    // RedStoneWireBlock rule (isSignalSource), so no override is needed.

    /**
     * 1.12 default drops: Item.getItemFromBlock(this) x1, damageDropped(state) = 0, kept with the
     * explosion chance.
     */
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        List<ItemStack> list = new ArrayList<>();
        ItemStack stack = this.getDroppedItem(state);
        if (!stack.isEmpty()) {
            list.add(stack);
        }
        return BlockUtil.applyExplosionChance(list, builder);
    }

    /** 1.12 getItemDropped + damageDropped + quantityDropped (default: this block, meta 0, 1) */
    protected ItemStack getDroppedItem(BlockState state) {
        return new ItemStack(this);
    }

    @Override
    public void getSubBlocks(CreativeModeTab tab, NonNullList<ItemStack> list) {
        list.add(new ItemStack(this));
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter world, List<Component> tooltip, TooltipFlag advanced) {
        jp.ngt.ngtlib.util.Usage.INSTANCE.addTooltipComponents(this, jp.ngt.ngtlib.item.ItemUtil.getMetadata(stack), tooltip);
    }

    /** caches the VoxelShape of the last AABB (RTM shapes are mostly constant per block) */
    static final class ShapeCache {
        private volatile Object[] last;

        VoxelShape get(@Nullable AABB aabb) {
            if (aabb == null) {
                return Shapes.empty();
            }
            Object[] l = this.last;
            if (l != null && l[0].equals(aabb)) {
                return (VoxelShape) l[1];
            }
            VoxelShape shape = Shapes.create(aabb);
            this.last = new Object[]{aabb, shape};
            return shape;
        }
    }
}
