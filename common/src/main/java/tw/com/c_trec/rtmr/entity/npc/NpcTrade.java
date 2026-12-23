package tw.com.c_trec.rtmr.entity.npc;

import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.RTMItem.MoneyType;
import jp.ngt.rtm.entity.npc.Menu;
import jp.ngt.rtm.entity.npc.MenuEntry;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import tw.com.c_trec.rtmr.item.flattening.ItemFlattening;

/**
 * The trades of a salesperson / buyer NPC (ContainerNPC). The counter is the NPC's inventory, the menu slots from
 * {@link #COUNTER_FIRST_SLOT}: the player puts money or goods there, a trade takes them and puts the bought item or the
 * money there. The rules are those of 1.12 GuiSalesperson. 1.12 ran them on the client and set each slot by packet, so
 * any client could put any item in a slot; the server runs them ({@code PacketNpcTrade})
 * and the screen only uses {@link #money} / {@link #salePayment} for what it shows.
 */
public final class NpcTrade {
    /** the first menu slot of the counter (36 player slots and 4 NPC armour slots come before it) */
    public static final int COUNTER_FIRST_SLOT = 4 * 9 + 4;

    private NpcTrade() {
    }

    public static boolean isMoney(ItemStack item) {
        return ItemFlattening.isFamily(item, RTMItem.money);
    }

    /** the money on the counter (yen) */
    public static int money(AbstractContainerMenu menu) {
        int amount = 0;
        for (int i = COUNTER_FIRST_SLOT; i < menu.slots.size(); ++i) {
            ItemStack item = menu.slots.get(i).getItem();
            if (isMoney(item)) {
                amount += MoneyType.getPrice(ItemUtil.getMetadata(item)) * item.getCount();
            }
        }
        return amount;
    }

    /** what a buyer pays for everything on the counter; -1 when money or an item it does not buy is there */
    public static int salePayment(AbstractContainerMenu menu, Menu list) {
        int payment = 0;
        for (int i = COUNTER_FIRST_SLOT; i < menu.slots.size(); ++i) {
            ItemStack item = menu.slots.get(i).getItem();
            if (item.isEmpty()) {
                continue;
            }
            if (isMoney(item)) {
                return -1;
            }
            int price = 0;
            for (MenuEntry entry : list.getList()) {
                if (sameKind(item, entry.item) && entry.item.getCount() == 1) {
                    price = entry.price * item.getCount();
                    break;
                }
            }
            if (price <= 0) {
                return -1;
            }
            payment += price;
        }
        return payment;
    }

    /**
     * the item a player chose from the menu: entry {@code index}, or {@code count} times it (the menu screen's - / +
     * buttons, 1.12 GuiSalesperson); null when there is no such entry or the count is more than it allows
     */
    public static MenuEntry chosen(Menu list, int index, int count) {
        if (index < 0 || index >= list.getList().size()) {
            return null;
        }
        MenuEntry entry = list.get(index);
        if (count <= 0) {
            return entry;
        }
        if (count > entry.maxCount) {
            return null;
        }
        ItemStack item = entry.item.copy();
        item.setCount(item.getCount() * count);
        return new MenuEntry(item, entry.price * count);
    }

    /** sells {@code entry} for the money on the counter, with the change; false when the money is not enough */
    public static boolean buy(AbstractContainerMenu menu, MenuEntry entry) {
        int payment = money(menu);
        if (payment < entry.price) {
            return false;
        }
        for (int i = COUNTER_FIRST_SLOT; i < menu.slots.size(); ++i) {
            Slot slot = menu.slots.get(i);
            if (isMoney(slot.getItem())) {
                slot.set(ItemStack.EMPTY);
            }
        }
        for (int i = COUNTER_FIRST_SLOT; i < menu.slots.size(); ++i) {
            Slot slot = menu.slots.get(i);
            if (!slot.hasItem()) {
                slot.set(entry.item.copy());
                break;
            }
        }
        payBack(menu, payment - entry.price);
        return true;
    }

    /** buys everything on the counter; false when there is nothing it buys, money, or an item it does not buy */
    public static boolean sell(AbstractContainerMenu menu, Menu list) {
        int payment = salePayment(menu, list);
        if (payment <= 0) {
            return false;
        }
        for (int i = COUNTER_FIRST_SLOT; i < menu.slots.size(); ++i) {
            Slot slot = menu.slots.get(i);
            if (slot.hasItem()) {
                slot.set(ItemStack.EMPTY);
            }
        }
        payBack(menu, payment);
        return true;
    }

    /** 1.12: the biggest coin first, one stack per empty counter slot; what does not fit is not paid (kept) */
    private static void payBack(AbstractContainerMenu menu, int payment) {
        int left = payment;
        for (int i = COUNTER_FIRST_SLOT; i < menu.slots.size() && left > 0; ++i) {
            Slot slot = menu.slots.get(i);
            if (slot.hasItem()) {
                continue;
            }
            for (int id = MoneyType.values().length - 1; id >= 0; --id) {
                int price = MoneyType.getPrice(id);
                if (left >= price) {
                    int count = left / price;
                    left -= count * price;
                    slot.set(ItemUtil.create(RTMItem.money, count, id));
                    break;
                }
            }
        }
    }

    private static boolean sameKind(ItemStack a, ItemStack b) {
        return a.getItem() == b.getItem() && ItemUtil.getMetadata(a) == ItemUtil.getMetadata(b);
    }
}
