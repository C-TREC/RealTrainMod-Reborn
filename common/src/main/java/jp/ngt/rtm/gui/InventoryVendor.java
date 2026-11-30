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

package jp.ngt.rtm.gui;

import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.rtm.gui.vendor.ContainerTicketVendor;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.Component;

public class InventoryVendor implements Container {
    public static final byte SLOT_SIZE = 12;

    private ContainerTicketVendor container;
    private ItemStack[] stackList;

    public InventoryVendor(ContainerTicketVendor par1) {
        this.container = par1;
        this.stackList = ItemUtil.getEmptyArray(SLOT_SIZE);//money_in:1, card:1, money_out:9, ticket:1
    }

    @Override
    public int getContainerSize() {
        return this.stackList.length;
    }

    @Override
    public ItemStack getItem(int par1) {
        return par1 >= this.stackList.length ? null : this.stackList[par1];
    }

    public String getName() {
        return "Vendor";
    }

    public boolean hasCustomName() {
        return false;
    }

    @Override
    public ItemStack removeItemNoUpdate(int par1) {
        // 1.12: returns the stack without removing it (kept)
        return this.getItem(par1);
    }

    @Override
    public ItemStack removeItem(int par1, int par2) {
        ItemStack stack = this.getItem(par1);
        if (!stack.isEmpty()) {
            if (stack.getCount() <= par2) {
                this.setItem(par1, ItemStack.EMPTY);
                return stack;
            } else {
                stack = stack.split(par2);
                if (this.getItem(par1).getCount() == 0) {
                    this.setItem(par1, ItemStack.EMPTY);
                }

                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public void setItem(int index, ItemStack stack) {
        if (index < this.stackList.length) {
            this.stackList[index] = stack;
        }
    }

    @Override
    public int getMaxStackSize() {
        return 64;
    }

    @Override
    public void setChanged() {
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    @Override
    public void startOpen(Player player) {
    }

    @Override
    public void stopOpen(Player player) {
    }

    @Override
    public boolean canPlaceItem(int par1, ItemStack par2) {
        return true;
    }

    public Component getDisplayName() {
        return Component.literal(this.getName());
    }

    public int getField(int id) {
        // TODO 自動生成されたメソッド・スタブ
        return 0;
    }

    public void setField(int id, int value) {
        // TODO 自動生成されたメソッド・スタブ

    }

    public int getFieldCount() {
        // TODO 自動生成されたメソッド・スタブ
        return 0;
    }

    @Override
    public void clearContent() {
        // TODO 自動生成されたメソッド・スタブ

    }

    @Override
    public boolean isEmpty() {
        // TODO 自動生成されたメソッド・スタブ
        return false;
    }
}