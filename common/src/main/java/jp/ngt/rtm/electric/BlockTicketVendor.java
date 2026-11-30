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

package jp.ngt.rtm.electric;

import com.anatawa12.fixRtm.rtm.block.BlockOrnamentMain;
import jp.ngt.ngtlib.block.BlockArgHolder;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyBlockProps;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyMaterial;
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.block.BlockMachineBase;
import jp.ngt.rtm.item.ItemInstalledObject.IstlObjType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public class BlockTicketVendor extends BlockMachineBase {
    public BlockTicketVendor() {
        super(LegacyBlockProps.of(LegacyMaterial.ROCK).lightOpacity(0));
    }

    @Override
    public BlockEntity createNewTileEntity(BlockPos pos, BlockState state) {
        return new TileEntityTicketVendor(pos, state);
    }

    @Override
    public boolean onBlockActivated(BlockArgHolder holder, float hitX, float hitY, float hitZ) {
        Level world = holder.getWorld();
        BlockPos pos = holder.getBlockPos();
        net.minecraft.world.entity.player.Player player = holder.getPlayer();
        int x = pos.getX();
        int y = pos.getY();
        int z = pos.getZ();

        if (jp.ngt.ngtlib.util.NGTUtil.isEquippedItem(player, jp.ngt.rtm.RTMItem.crowbar)) {
            if (world.isClientSide) {
                net.minecraft.world.level.block.entity.BlockEntity te = world.getBlockEntity(pos);
                jp.apple.appleextended.gui.AppleGuiHelper.openOffsetGui(te);
            }
        } else {
            if (!player.isShiftKeyDown()) {
                tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.openGui(player, jp.ngt.rtm.RTMCore.MODID, jp.ngt.rtm.RTMCore.guiIdTicketVendor, world, x, y, z);
            } else {
                tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.openGui(player, jp.ngt.rtm.RTMCore.MODID, jp.ngt.rtm.RTMCore.guiIdSelectTileEntityModel, world, x, y, z);
            }
        }

        return true;
    }

    /** 1.12 dropBlockAsItemWithChance */
    @Override
    public List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        List<ItemStack> list = new ArrayList<>();
        list.add(ItemUtil.create(RTMItem.installedObject, 1, IstlObjType.TICKET_VENDOR.id));
        return list;
    }

    @Override
    public ItemStack getPickBlock(BlockState state, @Nullable HitResult target, Level world, BlockPos pos, @Nullable Player player) {
        return BlockOrnamentMain.getPickBlock(world, pos, IstlObjType.TICKET_VENDOR);
    }
}
