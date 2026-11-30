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

import tw.com.c_trec.rtmr.ngtlib.item.ICreativeSubItems;
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.RTMTooltip;
import net.minecraft.ChatFormatting;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import java.util.List;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * ticketType: 0 ticket, 1 ticket book, 2 IC card. Damage: remaining count / entered flag (1.12 format).
 * Tooltip: ticket book remaining count, "entered" flag; IC card has the enchant glint (1.12 hasEffect).
 */
public class ItemTicket extends Item implements ICreativeSubItems {
    public final int ticketType;

    public ItemTicket(int par1) {
        super(new Item.Properties().stacksTo(1));
        this.ticketType = par1;
    }

    @Override
    public void getSubItems(CreativeModeTab tab, NonNullList<ItemStack> list) {
        if (!NGTRegHandler.isInCreativeTab(this, tab)) {
            return;
        }
        switch (this.ticketType) {
            case 0:
                list.add(ItemUtil.create(this, 1, 1));
                break;
            case 1:
                list.add(ItemUtil.create(this, 1, 11));
                break;
            case 2:
                list.add(ItemUtil.create(this, 1, 0));
                break;
        }
    }

    /** 1.12 addInformation */
    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level world, List<Component> tooltip, TooltipFlag flag) {
        if (this.ticketType == 1) {
            tooltip.add(Component.translatable(RTMTooltip.TICKET_REMAINING).append(":" + ItemUtil.getMetadata(stack))
                    .withStyle(ChatFormatting.GRAY));
        }

        net.minecraft.nbt.CompoundTag nbt = stack.getTag();
        if (nbt != null && nbt.getBoolean("Entered")) {
            tooltip.add(Component.translatable(RTMTooltip.TICKET_ENTERED).withStyle(ChatFormatting.GRAY));
        }
    }

    /** 1.12 hasEffect: IC card glint */
    @Override
    public boolean isFoil(ItemStack itemStack) {
        return this.ticketType == 2;
    }

    /**
     * 1.12 consumeTicket (used by NPC passengers at turnstiles): one ride of the ticket, null when it is used up
     * (1.12 return value kept).
     */
    public static ItemStack consumeTicket(ItemStack itemStack) {
        int damage = ItemUtil.getMetadata(itemStack);
        Item item = itemStack.getItem();
        net.minecraft.nbt.CompoundTag nbt = itemStack.getTag();
        itemStack.shrink(1);

        if (nbt != null && nbt.getBoolean("Entered")) {
            if (damage == 0) {
                return null;
            }
            return ItemUtil.create(item, 1, damage);
        } else if (damage > 0) {
            ItemStack itemStack2 = ItemUtil.create(item, 1, --damage);
            net.minecraft.nbt.CompoundTag nbt2 = new net.minecraft.nbt.CompoundTag();
            nbt2.putBoolean("Entered", true);
            itemStack2.setTag(nbt2);
            return itemStack2;
        }
        return null;
    }
}
