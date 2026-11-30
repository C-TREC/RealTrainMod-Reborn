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

import tw.com.c_trec.rtmr.ngtlib.item.craft.LegacyRecipe;
import jp.ngt.ngtlib.item.craft.RecipeManager;
import jp.ngt.rtm.block.tileentity.TileEntityTrainWorkBench;
import tw.com.c_trec.rtmr.compat.gui.LegacyContainer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Client-only container of the workbench item list (page 1) and recipe (page 2).
 * port: the item on the cursor belongs to the workbench menu (1.12: one per player, InventoryPlayer#getItemStack).
 */
@Environment(EnvType.CLIENT)
public class ContainerRecipe extends LegacyContainer {
    private static final int itemListHeight = 9;

    private Level worldObj;
    private TileEntityTrainWorkBench workBench;
    private GuiRTMWorkBench gui;
    public InventoryUneditable invItems;
    public InventoryUneditable invCraftSample;
    private ItemStack selectedItem;
    private AbstractContainerMenu cursorOwner;

    public ContainerRecipe(GuiRTMWorkBench par1Gui, Level world, TileEntityTrainWorkBench par3) {
        this.worldObj = world;
        this.workBench = par3;
        this.gui = par1Gui;
        this.invItems = new InventoryUneditable(this, 9, itemListHeight);
        this.invCraftSample = new InventoryUneditable(this, 26);
        this.setCurrentPage(1);
    }

    void setCursorOwner(AbstractContainerMenu menu) {
        this.cursorOwner = menu;
    }

    @Override
    public ItemStack getCarried() {
        return this.cursorOwner != null ? this.cursorOwner.getCarried() : super.getCarried();
    }

    @Override
    public void setCarried(ItemStack stack) {
        if (this.cursorOwner != null) {
            this.cursorOwner.setCarried(stack);
        } else {
            super.setCarried(stack);
        }
    }

    @Override
    public boolean canInteractWith(Player player) {
        return true;
    }

    public void setCurrentPage(int par1) {
        // 1.12 inventorySlots.clear(); inventoryItemStacks.clear() (client only: the 1.20 change-tracking lists are unused)
        this.inventorySlots.clear();
        this.gui.pageIndex = par1;

        if (par1 == 1)//アイテム一覧
        {
            this.setItemList(0);
        } else if (par1 == 2)//レシピ
        {
            if (this.selectedItem == null) {
                this.setCurrentPage(1);
                return;
            }

            Recipe<?> recipe = RecipeManager.INSTANCE.getRecipe(this.worldObj, this.selectedItem);
            if (recipe == null) {
                this.setCurrentPage(1);
                return;
            }

            ItemStack[] iarray = RecipeManager.INSTANCE.getRecipeItems(recipe);

            this.addSlotToContainer(new SlotSample(this.invCraftSample, this, 0, 138, 80));
            this.invCraftSample.setItem(0, recipe.getResultItem(this.worldObj.registryAccess()));

            for (int i = 0; i < 5; ++i) {
                for (int j = 0; j < 5; ++j) {
                    int index = j + i * 5;
                    if (index >= iarray.length) {
                        break;
                    }
                    this.addSlotToContainer(new SlotSample(this.invCraftSample, this, index + 1, 8 + j * 18, 44 + i * 18));
                    this.invCraftSample.setItem(index + 1, iarray[index]);
                }
            }
        }
    }

    public static int getMaxScroll(Level world) {
        List<LegacyRecipe> list = RecipeManager.INSTANCE.getRecipeList(world);
        int i0 = (int) Math.ceil((double) list.size() / 9.0D);//切り上げ
        return i0 - itemListHeight;
    }

    public void setItemList(int par1) {
        List<LegacyRecipe> list = RecipeManager.INSTANCE.getRecipeList(this.worldObj);

        for (int i = 0; i < itemListHeight; ++i) {
            for (int j = 0; j < 9; ++j) {
                int index = j + i * 9;
                int index2 = j + (i + par1) * 9;
                if (index2 >= list.size()) {
                    break;
                }
                this.addSlotToContainer(new SlotSample(this.invItems, this, index, 8 + j * 18, 8 + i * 18));
                ItemStack itemstack = list.get(index2).getRecipeOutput().copy();
                itemstack.setCount(1);
                this.invItems.setItem(index, itemstack);
            }
        }
    }

    //GuiTrainWorkBenchから呼ばれる
    public void onSlotClicked(Slot slot) {
        if (slot.getItem() != null) {
            this.selectedItem = slot.getItem();
            this.setCurrentPage(2);
        }
    }

	/*@Override
    protected void retrySlotClick(int par1, int par2, boolean par3, EntityPlayer player)
    {
    	;//NEIで無限ループ防止
    }*/

    @Environment(EnvType.CLIENT)
    public class SlotSample extends Slot {
        private ContainerRecipe myContainer;

        public SlotSample(Container iinv, ContainerRecipe container, int index, int xPos, int yPos) {
            super(iinv, index, xPos, yPos);
            this.myContainer = container;
        }

        @Override
        public boolean mayPlace(ItemStack p_75214_1_) {
            return false;
        }
    }
}
