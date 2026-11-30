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
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/** 1.12 IInventory -> 1.20 Container: display-only slots (taking / splitting gives nothing) */
public class InventoryUneditable implements Container {
    private ItemStack[] stackList;
    private int inventoryWidth;

    public InventoryUneditable(AbstractContainerMenu container, int size) {
        this.stackList = ItemUtil.getEmptyArray(size);
        this.inventoryWidth = 1;
    }

    public InventoryUneditable(AbstractContainerMenu container, int width, int height) {
        int k = width * height;
        this.stackList = ItemUtil.getEmptyArray(k);
        this.inventoryWidth = width;
    }

    @Override
    public int getContainerSize() {
        return this.stackList.length;
    }

    @Override
    public ItemStack getItem(int par1) {
        return par1 >= this.getContainerSize() ? ItemStack.EMPTY : this.stackList[par1];
    }

    public String getName() {
        return "container.uneditable";
    }

    @Override
    public ItemStack removeItemNoUpdate(int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItem(int index, int size) {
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
        return false;
    }

    @Override
    public void clearContent() {
    }

    /** 1.12 returned false (auto-generated stub) */
    @Override
    public boolean isEmpty() {
        return false;
    }
}
