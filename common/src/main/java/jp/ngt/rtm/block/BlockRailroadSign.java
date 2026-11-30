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

package jp.ngt.rtm.block;

import com.anatawa12.fixRtm.rtm.block.BlockOrnamentMain;
import jp.ngt.ngtlib.block.BlockArgHolder;
import jp.ngt.ngtlib.block.BlockContainerCustomWithMeta;
import jp.ngt.ngtlib.block.BlockUtil;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyMaterial;
import jp.ngt.rtm.block.tileentity.TileEntityRailroadSign;
import jp.ngt.rtm.item.ItemInstalledObject;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

/** Railroad sign (rtm:rrs). Meta: unused (always 0 when placed). */
public class BlockRailroadSign extends BlockContainerCustomWithMeta {
    public BlockRailroadSign() {
        // 1.12 RTMBlock.init chained .setHardness(1.0F).setResistance(5.0F)
        super(LegacyBlockProps.of(LegacyMaterial.CIRCUITS).hardness(1.0F).resistance(5.0F));
        float f0 = 0.0625F;
        this.setAABB(new AABB(f0 * 7.0F, 0.0F, f0 * 7.0F, f0 * 9.0F, 1.5F, f0 * 9.0F));
    }

    @Override
    public BlockEntity createNewTileEntity(BlockPos pos, BlockState state) {
        return new TileEntityRailroadSign(pos, state);
    }

    @Override
    public AABB getBoundingBox(BlockState state, BlockGetter world, BlockPos pos) {
        if (BlockUtil.getBlock(world, pos.above()) != Blocks.AIR) {
            return new AABB(0.0625F * 7.0F, -0.5F, 0.0625F * 7.0F, 0.0625F * 9.0F, 1.0F, 0.0625F * 9.0F);
        } else {
            return new AABB(0.0625F * 7.0F, 0.0F, 0.0625F * 7.0F, 0.0625F * 9.0F, 1.5F, 0.0625F * 9.0F);
        }
    }

    @Override
    public boolean onBlockActivated(BlockArgHolder holder, float hitX, float hitY, float hitZ) {
        if (holder.getWorld().isClientSide) {
            int x = holder.getBlockPos().getX();
            int y = holder.getBlockPos().getY();
            int z = holder.getBlockPos().getZ();
            if (holder.getPlayer().getInventory().getSelected().getItem() == jp.ngt.rtm.RTMItem.crowbar) {
                com.anatawa12.fixRtm.UtilsKt.openGui(holder.getPlayer(), com.anatawa12.fixRtm.gui.GuiId.ChangeOffset, holder.getWorld(), x, y, z);
                return true;
            }
            tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.openGui(holder.getPlayer(), jp.ngt.rtm.RTMCore.MODID, jp.ngt.rtm.RTMCore.guiIdSelectTileEntityTexture, holder.getWorld(), x, y, z);
        }
        return true;
    }

    @Override
    public ItemStack getPickBlock(BlockState state, @Nullable HitResult target, Level world, BlockPos pos, @Nullable Player player) {
        return BlockOrnamentMain.getPickBlock(world, pos, ItemInstalledObject.IstlObjType.RAILLOAD_SIGN);
    }
}
