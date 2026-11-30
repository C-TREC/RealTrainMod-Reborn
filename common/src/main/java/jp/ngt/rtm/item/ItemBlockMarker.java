/*
 *
 *  * KaizPatchX
 *  *
 *  * Original code (c) 2021 Kaiz_JP and other contributors.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): rewritten in Java and ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is derived from KaizPatchX (RTM 1.7.10), which is licensed under the GNU Lesser General
 *  * Public License version 3 (with the Original RTM Author Exception).
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.rtm.item;

import jp.ngt.ngtlib.item.ItemColoredBlock;
import tw.com.c_trec.rtmr.KaizGuiIds;
import jp.ngt.rtm.RTMCore;
import tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * KaizPatchX behavior (user decision 2026-11-11): K {@code ItemBlockMarker} (Kotlin), the item of the rail markers.
 * Right click in the air opens the marker item settings screen (marker height 0..15, item NBT byte "MarkerHeight");
 * a placed marker gets that height (BlockMarker#setPlacedBy); the tooltip shows the height and the item glints when
 * it is above 0. Otherwise the 1.12 ItemColored block item.
 */
public class ItemBlockMarker extends ItemColoredBlock {
    private static final String HEIGHT_NBT_KEY = "MarkerHeight";
    public static final int MIN_HEIGHT = 0;
    public static final int MAX_HEIGHT = 15;

    public ItemBlockMarker(Block block) {
        super(block);
    }

    /** port (item flattening): the diagonal / merged marker items, see ItemColoredBlock#ItemColoredBlock(Block, boolean) */
    public ItemBlockMarker(Block block, boolean extraKind) {
        super(block, extraKind);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
        ItemStack itemStack = player.getItemInHand(hand);
        if (world.isClientSide) {
            LegacyGuiHandler.openGui(player, RTMCore.MODID, KaizGuiIds.guiIdMarkerItemSettings, world, 0, 0, 0);
            return InteractionResultHolder.consume(itemStack);
        }
        return InteractionResultHolder.pass(itemStack);
    }

    @Override
    public void appendHoverText(ItemStack itemStack, @Nullable Level world, List<Component> list, TooltipFlag flag) {
        super.appendHoverText(itemStack, world, list, flag);
        list.add(Component.translatable("item.marker.height").append(": " + getMarkerHeight(itemStack)).withStyle(ChatFormatting.GRAY));
    }

    @Override
    public boolean isFoil(ItemStack itemStack) {
        return getMarkerHeight(itemStack) > MIN_HEIGHT;
    }

    public static int getMarkerHeight(@Nullable ItemStack itemStack) {
        if (itemStack == null || !itemStack.hasTag()) {
            return MIN_HEIGHT;
        }
        return clampMarkerHeight(itemStack.getTag().getByte(HEIGHT_NBT_KEY));
    }

    public static void setMarkerHeight(@Nullable ItemStack itemStack, int height) {
        if (itemStack == null) {
            return;
        }
        itemStack.getOrCreateTag().putByte(HEIGHT_NBT_KEY, (byte) clampMarkerHeight(height));
    }

    public static int clampMarkerHeight(int height) {
        return Math.max(MIN_HEIGHT, Math.min(MAX_HEIGHT, height));
    }
}
