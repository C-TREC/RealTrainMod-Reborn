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
import tw.com.c_trec.rtmr.ngtlib.block.IRemovedByPlayer;
import tw.com.c_trec.rtmr.ngtlib.block.ISubBlocks;
import tw.com.c_trec.rtmr.ngtlib.block.ITickableTileEntity;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyLight;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyMaterial;

import jp.ngt.ngtlib.util.NGTRegHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.12.2 BlockContainer based NGT block. 1.20: {@link EntityBlock}; ITickable tile entities get a ticker
 * ({@link ITickableTileEntity}).
 */
public abstract class BlockContainerCustom extends Block implements EntityBlock, ILegacyMetaBlock, ISubBlocks, IRemovedByPlayer, IFluidBarrier {
    protected AABB blockAABB = new AABB(0.0F, 0.0F, 0.0F, 1.0F, 1.0F, 1.0F);
    protected final LegacyBlockProps legacyProps;
    private final BlockCustom.ShapeCache shapeCache = new BlockCustom.ShapeCache();

    public BlockContainerCustom(LegacyBlockProps props) {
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

    /*TileEntity関連******************************************************/

    /** 1.12 createNewTileEntity(World, int meta); the meta is {@code getMetaFromState(state)} */
    public abstract BlockEntity createNewTileEntity(BlockPos pos, BlockState state);

    @Override
    public final BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return this.createNewTileEntity(pos, state);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        // 1.12 ITickable tile entities tick on both sides
        return NGTRegHandler.isTickingType(type) ? (l, p, s, be) -> {
            ((ITickableTileEntity) be).update();
            if (!l.isClientSide && be instanceof LegacyLight.ILightValueTile) {
                LegacyLight.sync(be); // 1.12 Block#getLightValue read the tile entity (see LegacyLight)
            }
        } : null;
    }

    /** 1.12 BlockContainer#eventReceived */
    @Override
    public boolean triggerEvent(BlockState state, Level world, BlockPos pos, int id, int param) {
        super.triggerEvent(state, world, pos, id, param);
        BlockEntity tile = world.getBlockEntity(pos);
        return tile != null && tile.triggerEvent(id, param);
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
    public AABB getBoundingBox(BlockState state, BlockGetter world, BlockPos pos) {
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

    /*Item関連******************************************************/

    /** 1.12 dropBlockAsItemWithChance: getItem(0), regardless of the explosion chance */
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        List<ItemStack> list = new ArrayList<>();
        ItemStack stack = this.getItem(0);
        if (!stack.isEmpty()) {
            list.add(stack);
        }
        return list;
    }

    /** 1.12 getPickBlock(state, target, world, pos, player); 1.20 passes no target / player */
    public ItemStack getPickBlock(BlockState state, @Nullable HitResult target, Level world, BlockPos pos, @Nullable Player player) {
        return this.getItem(0);
    }

    @Override
    public ItemStack getCloneItemStack(net.minecraft.world.level.BlockGetter world, BlockPos pos, BlockState state) {
        if (world instanceof Level) {
            ItemStack stack = this.getPickBlock(state, null, (Level) world, pos, null);
            return stack == null ? ItemStack.EMPTY : stack;
        }
        return this.getItem(0);
    }

    protected ItemStack getItem(int damage) {
        return ItemStack.EMPTY;
    }

    @Override
    public void getSubBlocks(CreativeModeTab tab, NonNullList<ItemStack> list) {
        list.add(new ItemStack(this));
    }

    /** 1.12 Block#getStateForPlacement default: getStateFromMeta(ItemBlock#getMetadata(damage)) */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.getStateFromMeta(jp.ngt.ngtlib.item.ItemUtil.getPlacementMetadata(context.getItemInHand()));
    }

    /*Player関連******************************************************/

    @Override
    public InteractionResult use(BlockState state, Level worldIn, BlockPos pos, Player playerIn, InteractionHand hand, BlockHitResult hit) {
        float hitX = (float) (hit.getLocation().x - pos.getX());
        float hitY = (float) (hit.getLocation().y - pos.getY());
        float hitZ = (float) (hit.getLocation().z - pos.getZ());
        boolean b = this.onBlockActivated(new BlockArgHolder().setWorld(worldIn).setBlockPos(pos).setBlockState(state).setPlayer(playerIn).setFacing(hit.getDirection()), hitX, hitY, hitZ);
        return b ? InteractionResult.sidedSuccess(worldIn.isClientSide) : InteractionResult.PASS;
    }

    protected boolean onBlockActivated(BlockArgHolder holder, float hitX, float hitY, float hitZ) {
        return false;
    }

    @Override
    public boolean removedByPlayer(BlockState state, Level world, BlockPos pos, Player player, boolean willHarvest) {
        return this.removedByPlayer(new BlockArgHolder().setBlockState(state).setWorld(world).setBlockPos(pos).setPlayer(player), willHarvest);
    }

    protected boolean removedByPlayer(BlockArgHolder holder, boolean willHarvest) {
        return IRemovedByPlayer.defaultRemovedByPlayer(holder.getWorld(), holder.getBlockPos());
    }

    /*Block関連******************************************************/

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

    @Override
    public void appendHoverText(ItemStack stack, @Nullable BlockGetter world, List<Component> tooltip, TooltipFlag advanced) {
        jp.ngt.ngtlib.util.Usage.INSTANCE.addTooltipComponents(this, jp.ngt.ngtlib.item.ItemUtil.getMetadata(stack), tooltip);
    }
}
