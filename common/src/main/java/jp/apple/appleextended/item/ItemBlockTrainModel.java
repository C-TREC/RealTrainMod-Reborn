/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.apple.appleextended.item;

import jp.apple.appleextended.tileentity.TileEntityTrainModel;
import jp.ngt.ngtlib.item.ItemArgHolderBase.ItemArgHolder;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.item.ItemWithModel;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.state.ResourceState;
import jp.ngt.rtm.rail.BlockLargeRailBase;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The train model block's item (an ItemWithModel, not an ItemBlock): right-click with sneak opens the model
 * selection, otherwise it places the block on the server (no client-side prediction, as in 1.12) with the item's
 * model; placed on an RTM rail block it is raised 0.2325. Registered as appleextended:train_model_block,
 * unlocalized "item.tile.train_model_block", tab applelib_tab.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public class ItemBlockTrainModel extends ItemWithModel {

    private final Block block;

    public ItemBlockTrainModel(Block block) {
        super();
        this.block = block;
    }

    @Override
    protected ResourceType getModelType(ItemStack itemStack) {

        return RTMResource.TRAIN_EC;
    }

    @Override
    protected ResourceState getNewState(ItemStack itemStack, ResourceType type) {

        ResourceState state = new ResourceState(type, null);
        state.setResourceName("Dummy");
        return state;
    }

    @Override
    @Environment(EnvType.CLIENT)
    public jp.ngt.rtm.compat.gui.GuiScreen newGuiScreen(ItemArgHolder holder) {

        return this.newGuiSelectModel(holder);
    }

    @Override
    protected InteractionResultHolder<ItemStack> onItemRightClick(ItemArgHolder holder) {

        return super.onItemRightClick(holder);
    }

    @Override
    protected InteractionResultHolder<ItemStack> onItemUse(ItemArgHolder holder, float hitX, float hitY, float hitZ) {
        Level world = holder.getWorld();
        Player player = holder.getPlayer();
        ItemStack stack = holder.getItemStack();
        BlockPos pos = holder.getBlockPos();
        Direction facing = holder.getFacing();


        if (player.isShiftKeyDown()) {
            return super.onItemUse(holder, hitX, hitY, hitZ);
        }

        if (!world.isClientSide) {
            BlockPos placePos = pos;
            // 1.12 Block#isReplaceable
            if (!world.getBlockState(placePos).canBeReplaced()) {
                placePos = placePos.relative(facing);
            }

            if (stack.getCount() > 0 && player.mayUseItemAt(placePos, facing, stack) && mayPlace(world, placePos, player)) {
                // 1.12 getStateForPlacement(world, pos, facing, hitX..., meta, player, hand): the default state
                BlockState iblockstate = this.block.defaultBlockState();

                if (world.setBlock(placePos, iblockstate, 11)) {
                    iblockstate = world.getBlockState(placePos);
                    if (iblockstate.getBlock() == this.block) {
                        this.block.setPlacedBy(world, placePos, iblockstate, player, stack);

                        BlockEntity te = world.getBlockEntity(placePos);
                        if (te instanceof TileEntityTrainModel) {
                            ResourceState itemState = this.getModelState(stack);
                            TileEntityTrainModel trainTe = (TileEntityTrainModel) te;

                            trainTe.getResourceState().readFromNBT(itemState.writeToNBT());

                            Block hitBlock = world.getBlockState(pos).getBlock();
                            if (hitBlock instanceof BlockLargeRailBase) {
                                trainTe.setOffset(0, 0.2325F, 0, false);
                            }

                            trainTe.markDirty();
                            world.sendBlockUpdated(placePos, iblockstate, iblockstate, 3);
                        }
                    }
                    // 1.12: shrinks in creative mode too
                    stack.shrink(1);
                    return InteractionResultHolder.success(stack);
                }
            }
        }
        return InteractionResultHolder.success(stack);
    }

    /**
     * 1.12 World#mayPlace(block, pos, skipCollisionCheck = false, side, placer): the block's collision box free of
     * entities other than the placer (checkNoEntityCollision), the current block replaceable, Block#canPlaceBlockAt
     * (default: replaceable)
     */
    private boolean mayPlace(Level world, BlockPos pos, Player player) {
        BlockState state = this.block.defaultBlockState();
        VoxelShape shape = state.getCollisionShape(world, pos, CollisionContext.empty());
        return (shape.isEmpty() || world.isUnobstructed(player, shape.move(pos.getX(), pos.getY(), pos.getZ())))
                && world.getBlockState(pos).canBeReplaced();
    }
}
