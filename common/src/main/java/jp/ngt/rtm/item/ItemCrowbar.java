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

package jp.ngt.rtm.item;

import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.block.BlockConverter;
import tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler;
import jp.ngt.rtm.rail.TileEntityLargeRailBase;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 1.12: ItemSword(ToolMaterial.IRON) (6 attack damage, 250 uses). 1.20 SwordItem(IRON, 3, -2.4F) gives the same
 * damage (1 + 2 + 3).
 * Use on a block (1.12 onItemUse): iron block (client) opens the model converter GUI; cobblestone (server) builds the
 * converter when the structure is complete; any other block (server) removes orphaned large rail bases
 * (getRailCore() == null) in the 64x64 area around the clicked block on its Y level.
 */
public class ItemCrowbar extends SwordItem {
    public ItemCrowbar() {
        super(Tiers.IRON, 3, -2.4F, new Item.Properties());
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level world = context.getLevel();
        Player player = context.getPlayer();
        BlockPos pos = context.getClickedPos();
        int bx = pos.getX();
        int by = pos.getY();
        int bz = pos.getZ();

        if (world.isClientSide) {
            if (BlockUtil.getBlock(world, pos) == Blocks.IRON_BLOCK && player != null) {
                LegacyGuiHandler.openGui(player, RTMCore.MODID, RTMCore.guiIdConvertModel, world, player.getId(), 0, 0);
            }
        } else {
            if (BlockUtil.getBlock(world, pos) == Blocks.COBBLESTONE) {
                byte b0 = BlockConverter.shouldCreateConverter(world, bx, by, bz);
                if (b0 >= 0 && !tw.com.c_trec.rtmr.api.RtmSteelmaking.isEnabled()) {
                    // port addition (RtmSteelmaking): an add-on replaced RTM's steelmaking
                    if (player != null) {
                        jp.ngt.ngtlib.io.NGTLog.sendChatMessage(player, "message.rtm.steelmaking_disabled", tw.com.c_trec.rtmr.api.RtmSteelmaking.disabledBy());
                    }
                } else if (b0 >= 0) {
                    BlockConverter.createConverter(world, bx, by, bz, b0, false);
                }
            } else {
                removeOrphanedRailBases(world, bx, by, bz);
            }
        }
        return InteractionResult.sidedSuccess(world.isClientSide); // 1.12 always SUCCESS
    }

    /** 1.12 onItemUse scan: setBlockToAir for every TileEntityLargeRailBase whose core is gone. Returns the count. */
    public static int removeOrphanedRailBases(Level world, int bx, int by, int bz) {
        int count = 0;
        for (int i = 0; i < 64; ++i) {
            for (int j = 0; j < 64; ++j) {
                BlockPos pos2 = new BlockPos(bx + i - 32, by, bz + j - 32);
                BlockEntity tile0 = world.getBlockEntity(pos2);
                if (tile0 instanceof TileEntityLargeRailBase && ((TileEntityLargeRailBase) tile0).getRailCore() == null) {
                    world.removeBlock(pos2, false);
                    ++count;
                }
            }
        }
        return count;
    }
}
