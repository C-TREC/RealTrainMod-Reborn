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

package jp.ngt.rtm.rail;

import tw.com.c_trec.rtmr.rail.RailBaseTicking;

import jp.ngt.ngtlib.block.BlockArgHolder;
import jp.ngt.ngtlib.block.BlockContainerCustomWithMeta;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps;
import jp.ngt.ngtlib.util.PermissionManager;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.RTMMaterial;
import jp.ngt.rtm.item.ItemRail;
import jp.ngt.rtm.modelpack.modelset.ModelSetRail;
import jp.ngt.rtm.modelpack.state.ResourceStateRail;
import tw.com.c_trec.rtmr.platform.RtmPlatform;
import tw.com.c_trec.rtmr.entity.LegacyBlockMaterial;
import jp.ngt.rtm.entity.train.EntityBogie;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class BlockLargeRailBase extends BlockContainerCustomWithMeta {
    public static final float THICKNESS = 0.0625F;
    public static final float AABB_ADD_Y = 256.0F;
    /** 1.12 Block.FULL_BLOCK_AABB */
    private static final AABB FULL_BLOCK_AABB = new AABB(0.0D, 0.0D, 0.0D, 1.0D, 1.0D, 1.0D);

    public BlockLargeRailBase() {
        this(false);
    }

    protected BlockLargeRailBase(boolean tickRandomly) {
        // 1.12: SoundType.GROUND (gravel sounds)
        super(LegacyBlockProps.of(RTMMaterial.RAIL_BASE).hardness(1.0F).lightOpacity(0).resistance(15.0F)
                .sound(SoundType.GRAVEL).tickRandomly(tickRandomly));
        this.setAABB(new AABB(0.0F, 0.0F, 0.0F, 1.0F, THICKNESS, 1.0F));
        // 1.12 getAiPathNodeType: BLOCKED when the rail prevents mob movement, otherwise PathNodeType.RAIL.
        // 1.20 has no RAIL node type; null keeps the vanilla evaluation.
        RtmPlatform.registerDynamicPathNodeType(this, (state, world, pos, neighbor) ->
                this.preventMobMovement(world, pos) ? BlockPathTypes.BLOCKED : null);
    }

    // 1.12 getBlockFaceShape: UNDEFINED (1.20 derives face sturdiness from the shape, never a full face here)

    @Override
    public BlockEntity createNewTileEntity(BlockPos pos, BlockState state) {
        return new TileEntityLargeRailBase(pos, state);
    }

    /** base blocks have no ticker (see RailBaseTicking); same behaviour */
    @Override
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(Level level, BlockState state,
            net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        if (RailBaseTicking.ENABLED && RailBaseTicking.isBaseType(type)) {
            return null;
        }
        return super.getTicker(level, state, type);
    }

    /**
     * 1.12 addCollisionBoxToList: the block box with the rail height, raised by {@link #AABB_ADD_Y} for mobs
     * (1.12 EntityLiving = 1.20 Mob) when the rail model does not allow crossing.
     */
    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        Entity entity = context instanceof EntityCollisionContext ? ((EntityCollisionContext) context).getEntity() : null;
        boolean flag = this.preventMobMovement(world, pos) && entity instanceof Mob;
        return Shapes.create(this.getAABB(world, pos, flag));
    }

    /** 1.12 getCollisionBoundingBox (relative to the block) */
    @Override
    @Nullable
    public AABB getCollisionBoundingBox(BlockState state, BlockGetter world, BlockPos pos) {
        return this.getAABB(world, pos, this.preventMobMovement(world, pos));
    }

    /** 1.12 getAABB(world, x, y, z, par5), relative to the block (1.20 shapes are block-local) */
    private AABB getAABB(BlockGetter world, BlockPos pos, boolean par5) {
        double d0 = par5 ? AABB_ADD_Y : 0.0D;
        AABB aabb = this.getAABBWithState(world, pos);
        aabb = aabb.setMaxY(aabb.maxY + d0);
        return aabb;
    }

    public boolean preventMobMovement(BlockGetter world, BlockPos pos) {
        // while the rail's core is in a chunk not loaded yet, mobs do not cross (as when the model does not allow
        // crossing) instead of the server thread waiting for that chunk; pathfinding reads every rail block near a mob
        if (world.getBlockEntity(pos) instanceof TileEntityLargeRailBase rail && !rail.isCoreLoaded()) {
            return true;
        }
        TileEntityLargeRailCore core = getCore(world, pos);
        if (core != null) {
            ModelSetRail set = core.getResourceState().getResourceSet();
            return !set.getConfig().allowCrossing;
        }
        return false;
    }

    /** 1.12 getSelectedBoundingBox */
    @Override
    public AABB getBoundingBox(BlockState state, BlockGetter world, BlockPos pos) {
        return this.getAABBWithState(world, pos);
    }

    protected AABB getAABBWithState(BlockGetter world, BlockPos pos) {
        BlockEntity tile = world.getBlockEntity(pos);
        if (!(tile instanceof TileEntityLargeRailBase)) {
            return FULL_BLOCK_AABB;
        }

        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();
        float[] fa = ((TileEntityLargeRailBase) tile).getBlockHeights(x, y, z, THICKNESS, false);
        float height2 = 0.0F;
        for (int i = 0; i < 4; ++i) {
            height2 += fa[i];
        }
        height2 *= 0.25F;
        return new AABB(0.0F, 0.0F, 0.0F,
                1.0F, (height2 < THICKNESS ? THICKNESS : height2), 1.0F);
    }

    @Override
    protected boolean removedByPlayer(BlockArgHolder holder, boolean willHarvest) {
        Level world = holder.getWorld();
        Player player = holder.getPlayer();
        BlockPos pos = holder.getBlockPos();
        if (world.isClientSide) {
            return super.removedByPlayer(holder, willHarvest);
        } else {
            if (PermissionManager.INSTANCE.hasPermission(player, RTMCore.EDIT_RAIL)) {
                if (!player.getAbilities().instabuild) {
                    int x = pos.getX();
                    int y = pos.getY();
                    int z = pos.getZ();
                    TileEntityLargeRailCore tile1 = getCore(world, pos);
                    if (tile1 != null) {
                        this.dropRail(world, x, y, z, tile1.getResourceState());
                    }
                }
                return super.removedByPlayer(holder, willHarvest);
            }
            return false;
        }
    }

    protected void dropRail(Level world, int x, int y, int z, ResourceStateRail prop) {
        if (!world.isClientSide) {
            popResource(world, new BlockPos(x, y, z), ItemRail.getRailItem(prop)); // 1.12 spawnAsEntity
        }
    }

    /**
     * 1.12 breakBlock: called when the block at pos is replaced by a different block (Chunk#setBlockState,
     * {@code block1 != block}); 1.20 calls onRemove for every state change, so the same check is made here.
     * The old block entity is still present when this runs (super removes it), as in 1.12.
     */
    @Override
    public void onRemove(BlockState state, Level world, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock())) {
            // the core block itself is its own core. getCore goes through its start point (= this position), whose
            // block is already the new one here: BlockUtil#getTileEntity found nothing, the rail was not broken and every
            // other base block of it was left behind (invisible, still solid)
            TileEntityLargeRailCore core = world.getBlockEntity(pos) instanceof TileEntityLargeRailCore self ? self : getCore(world, pos);
            if (!world.isClientSide && core != null && !core.breaking) {
                core.breaking = true;
                core.breakLogicalRail();
            }
        }
        super.onRemove(state, world, pos, newState, isMoving);
    }

    @Override
    protected boolean onBlockActivated(BlockArgHolder holder, float hitX, float hitY, float hitZ) {
        Level world = holder.getWorld();
        Player player = holder.getPlayer();
        if (!world.isClientSide) {
            TileEntityLargeRailCore core = getCore(world, holder.getBlockPos());
            if (core != null && player.getMainHandItem().getItem() == RTMItem.paddle) {
                core.getRailMap(null).showRailProp();
            }
        }
        return false;
    }

    /** 1.12 onEntityCollidedWithBlock: snow particles from a moving bogie on snow-layer ballast (client; bogies call checkInsideBlocks) */
    @Override
    public void entityInside(BlockState state, Level world, BlockPos pos, Entity entity) {
        if (world.isClientSide) {
            TileEntityLargeRailCore rail = getCore(world, pos);
            if (rail == null || rail.getResourceState() == null) {
                return;
            }
            Block base = rail.getResourceState().block;
            boolean isSnow = (LegacyBlockMaterial.of(base.defaultBlockState()) == LegacyBlockMaterial.SNOW);
            if (isSnow && entity instanceof EntityBogie) {
                EntityTrainBase train = ((EntityBogie) entity).getTrain();
                if (train != null && Math.abs(train.getSpeed()) > 0.0F) {
                    double speed = (double) train.getSpeed() * 0.125D;
                    for (int i = 0; i < 5; ++i) {
                        double d0 = pos.getX() + (double) world.random.nextFloat();
                        double d1 = pos.getY() + (double) world.random.nextFloat() * 0.25D;
                        double d2 = pos.getZ() + (double) world.random.nextFloat();
                        double vx = (d0 - entity.getX()) * speed;
                        double vz = (d2 - entity.getZ()) * speed;
                        world.addParticle(ParticleTypes.ITEM_SNOWBALL, d0, d1, d2, vx, 0.125D, vz); // 1.12 SNOW_SHOVEL
                    }
                }
            }
        }
    }

    public boolean isCore() {
        return false;
    }

    public static TileEntityLargeRailCore getCore(BlockGetter world, BlockPos pos) {
        BlockEntity tile = world.getBlockEntity(pos);
        if (tile instanceof TileEntityLargeRailBase) {
            return ((TileEntityLargeRailBase) tile).getRailCore();
        }
        return null;
    }

    @Override
    public ItemStack getPickBlock(BlockState state, @Nullable HitResult target, Level world, BlockPos pos, @Nullable Player player) {
        TileEntityLargeRailCore core = getCore(world, pos);
        return core != null ? ItemRail.copyItemFromRail(core) : ItemStack.EMPTY;
    }
}
