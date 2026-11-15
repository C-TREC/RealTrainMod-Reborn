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

package jp.apple.appleextended.block;

import jp.apple.appleextended.gui.AppleGuiHelper;
import jp.apple.appleextended.tileentity.TileEntityTrainModel;
import jp.ngt.ngtlib.block.LegacyBlockProps;
import jp.ngt.ngtlib.block.LegacyMaterial;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.compat.gui.LegacyGuiHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.List;

/**
 * 1.12: {@code BlockContainer(Material.IRON)}, no hardness (0), ENTITYBLOCK_ANIMATED (only the tile entity renderer
 * draws), not opaque / not a full cube, full-block bounding box, "appleextended:train_model_block", no creative tab
 * (the ItemWithModel item has it). The item is not an ItemBlock, so 1.12 Item.getItemFromBlock(this) was AIR: the
 * block drops nothing and pick-block gives nothing.
 */
public class BlockTrainModel extends AppleTileBlock {

    public BlockTrainModel() {
        super(LegacyBlockProps.of(LegacyMaterial.IRON));
    }

    @Override
    protected BlockEntity createNewTileEntity(BlockPos pos, BlockState state) {
        return new TileEntityTrainModel(pos, state);
    }

    @Override
    public RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    /** 1.12 TRAIN_MODEL_AABB (0..1 cube) for selection and collision */
    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.block();
    }

    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        return Collections.emptyList();
    }

    /** 1.12 onBlockPlacedBy (called by ItemBlockTrainModel, as 1.12 ItemBlock-less placement did) */
    @Override
    public void setPlacedBy(Level worldIn, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(worldIn, pos, state, placer, stack);
        BlockEntity te = worldIn.getBlockEntity(pos);
        if (te instanceof TileEntityTrainModel && placer != null) {
            float yaw = placer.getYHeadRot(); // 1.12 rotationYawHead
            float normalized = ((yaw % 360f) + 360f) % 360f;
            float snapped = Math.round(normalized / 45f) * 45f;
            ((TileEntityTrainModel) te).setRotation(snapped, false);
        }
    }

    @Override
    protected boolean onBlockActivated(Level worldIn, BlockPos pos, BlockState state,
                                       Player playerIn, InteractionHand hand,
                                       Direction facing, float hitX, float hitY, float hitZ) {

        if (worldIn.isClientSide) {
            BlockEntity te = worldIn.getBlockEntity(pos);
            if (te instanceof TileEntityTrainModel) {

                if (playerIn.getItemInHand(hand).getItem() == RTMItem.crowbar) {
                    AppleGuiHelper.openOffsetGui(te);
                    return true;
                }

                if (playerIn.isShiftKeyDown()) {
                    LegacyGuiHandler.openGui(playerIn, RTMCore.MODID,
                            RTMCore.guiIdSelectTileEntityModel,
                            worldIn, pos.getX(), pos.getY(), pos.getZ());
                    return true;
                }
            }
        }
        return false;
    }
}
