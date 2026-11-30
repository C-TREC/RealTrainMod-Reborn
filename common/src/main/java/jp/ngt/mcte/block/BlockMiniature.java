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

package jp.ngt.mcte.block;

import jp.apple.appleextended.gui.AppleGuiHelper;
import jp.ngt.mcte.MCTE;
import jp.ngt.mcte.item.ItemMiniature;
import jp.ngt.mcte.item.ItemMiniature.MiniatureMode;
import jp.ngt.ngtlib.block.BlockArgHolder;
import jp.ngt.ngtlib.block.BlockContainerCustom;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyLight;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyMaterial;
import jp.ngt.ngtlib.block.NGTObject;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.rtm.RTMItem;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * port notes:
 * <ul>
 *   <li>light: the tile entity's MiniatureBlockState light value through the {@link LegacyLight} property.</li>
 *   <li>hardness: {@link #getDestroyProgress} with the tile entity hardness.</li>
 *   <li>limitation: getExplosionResistance / isLadder / isBurning / isFireSource read the tile entity in 1.12; 1.20 has
 *       no per-position hook for them (resistance is per block, climbable / fire are tags).</li>
 * </ul>
 */
public class BlockMiniature extends BlockContainerCustom {
    public BlockMiniature() {
        // 1.12 super(Material.ROCK); setLightOpacity(0)
        super(LegacyBlockProps.of(LegacyMaterial.ROCK).lightOpacity(0));
        this.registerDefaultState(this.stateDefinition.any().setValue(LegacyLight.LIGHT, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(LegacyLight.LIGHT);
    }

    @Override
    public BlockEntity createNewTileEntity(BlockPos pos, BlockState state) {
        return new TileEntityMiniature(pos, state);
    }

    @Override
    protected boolean onBlockActivated(BlockArgHolder holder, float hitX, float hitY, float hitZ) {
        if (NGTUtil.isEquippedItem(holder.getPlayer(), RTMItem.crowbar)) {
            if (holder.getWorld().isClientSide) {
                AppleGuiHelper.openOffsetGui(
                        this.getMiniatureTileEntity(holder.getWorld(), holder.getBlockPos()));
            }
            return true;
        }

        ItemStack stack = holder.getPlayer().getInventory().getSelected();
        if (stack == null || stack.getItem() != MCTE.itemMiniature) {
            if (!holder.getWorld().isClientSide) {
                TileEntityMiniature tile = this.getMiniatureTileEntity(holder.getWorld(), holder.getBlockPos());
                tile.setRotation((float) NGTMath.normalizeAngle(tile.getRotation() + MCTE.rotationInterval), true);
            }
            return true;
        }
        return false;
    }

    private TileEntityMiniature getMiniatureTileEntity(BlockGetter world, BlockPos pos) {
        BlockEntity tile = world.getBlockEntity(pos);
        return tile instanceof TileEntityMiniature ? (TileEntityMiniature) tile : null;
    }

    //隣からRS入力
    @Override
    protected void neighborChanged(BlockArgHolder holder) {
        if (!holder.getWorld().isClientSide) {
            TileEntityMiniature te = this.getMiniatureTileEntity(holder.getWorld(), holder.getBlockPos());
            te.port.onNeighborBlockChange(te);
        }
    }

    /***********************************************************************************************/

    /** 1.12 getBlockHardness: the MiniatureBlockState hardness */
    public float getBlockHardness(BlockState blockState, BlockGetter world, BlockPos pos) {
        return this.getMiniatureTileEntity(world, pos).getMBState().hardness;
    }

    @Override
    public float getDestroyProgress(BlockState state, Player player, BlockGetter world, BlockPos pos) {
        return destroyProgress(this.getBlockHardness(state, world, pos), state, player);
    }

    /** 1.12 ForgeHooks.blockStrength / 1.20 BlockBehaviour#getDestroyProgress with a tile entity hardness */
    public static float destroyProgress(float hardness, BlockState state, Player player) {
        if (hardness < 0.0F) {
            return 0.0F;
        }
        int i = player.hasCorrectToolForDrops(state) ? 30 : 100;
        return player.getDestroySpeed(state) / hardness / (float) i;
    }

    /**
     * 1.12 addCollisionBoxToList: the custom collision boxes (absolute, rotated). Without custom boxes 1.12 added
     * getCollisionBoundingBox = TileEntityMiniature#getSelectBox, a box relative to the block centre tested as an
     * absolute box, which never touched an entity away from the world origin: no collision (kept, see
     * TileEntityMiniature#getSelectBox).
     */
    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        TileEntityMiniature tile = this.getMiniatureTileEntity(world, pos);
        if (tile == null) {
            return super.getCollisionShape(state, world, pos, context);
        }
        List<AABB> aabbList = tile.getCollisionBoxes(pos.getX(), pos.getY(), pos.getZ());
        VoxelShape shape = Shapes.empty();
        if (aabbList.isEmpty()) {
            AABB aabb = tile.getSelectBox(pos.getX(), pos.getY(), pos.getZ());
            if (aabb != null && isNearOrigin(aabb, pos)) {
                shape = Shapes.create(aabb.move(-pos.getX(), -pos.getY(), -pos.getZ()));
            }
        } else {
            for (AABB aabb : aabbList) {
                if (aabb != null) {
                    shape = Shapes.or(shape, Shapes.create(aabb.move(-pos.getX(), -pos.getY(), -pos.getZ())));
                }
            }
        }
        return shape;
    }

    /** the 1.12 fallback box could only meet an entity that stood within it, i.e. near the world origin */
    private static boolean isNearOrigin(AABB aabb, BlockPos pos) {
        return Math.abs(pos.getX()) <= 1 && Math.abs(pos.getY()) <= 1 && Math.abs(pos.getZ()) <= 1;
    }

    @Override
    public boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    protected int getWeakPower(BlockArgHolder holder) {
        return this.getStrongPower(holder);
    }

    @Override
    protected int getStrongPower(BlockArgHolder holder) {
        TileEntityMiniature te = this.getMiniatureTileEntity(holder.getBlockAccess(), holder.getBlockPos());
        if (te == null) {
            return 0;
        }
        // 1.20 passes the direction from the neighbour; 1.12 passed the side of the neighbour (the same face)
        int power = te.port.isProvidingPower(te, holder.getFacing());
        return power > 0 ? power : te.getMBState().redstonePower;
    }

    // 1.12 shouldCheckWeakPower false: not a redstone conductor (LegacyBlockProps: not a full cube)
    // 1.12 canConnectRedstone: getStrongPower(holder) > 0
    // port (limitation): 1.20 redstone wire connects to every signal source; the 1.12 conditional connection has no hook

    /*@Override
    public boolean isBed(IBlockAccess world, BlockPos pos, Entity player)
    {
    	return this.getMiniatureTileEntity(world, pos).getMBState().isBed();
    }*/

    /**
     * 1.12 getDrops returned the miniature item, but dropBlockAsItemWithChance (the only caller on harvest) is
     * overridden to drop nothing: a broken miniature drops nothing (the item comes back by pick block). Kept.
     */
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        return new ArrayList<ItemStack>();
    }

    @Override
    public ItemStack getPickBlock(BlockState state, @Nullable HitResult target, Level world, BlockPos pos, @Nullable Player player) {
        return this.getMiniatureItem(world, pos);
    }

    private ItemStack getMiniatureItem(BlockGetter world, BlockPos pos) {
        return getMiniatureItem(this.getMiniatureTileEntity(world, pos));
    }

    private static ItemStack getMiniatureItem(TileEntityMiniature tile) {
        NGTObject ngto = tile.blocksObject;
        float scale = tile.scale;
        float mx = tile.offsetX;
        float my = tile.offsetY;
        float mz = tile.offsetZ;
        MiniatureMode mode = tile.mode;
        MiniatureBlockState state = tile.getMBState();
        return ItemMiniature.createMiniatureItem(ngto, scale, mx, my, mz, mode, state);
    }

    /** 1.12 canEntityDestroy: false (ender dragon / wither) */
    public boolean canEntityDestroy(BlockState state, BlockGetter world, BlockPos pos, Entity entity) {
        return false;
    }
}
