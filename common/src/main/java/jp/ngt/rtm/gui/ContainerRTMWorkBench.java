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
import jp.ngt.rtm.RTMBlock;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.block.tileentity.TileEntityTrainWorkBench;
import tw.com.c_trec.rtmr.compat.gui.IContainerListener;
import tw.com.c_trec.rtmr.compat.gui.LegacyContainer;
import jp.ngt.rtm.item.ItemRail;
import jp.ngt.rtm.modelpack.ModelPackManager;
import jp.ngt.rtm.modelpack.state.ResourceStateRail;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.Optional;

public class ContainerRTMWorkBench extends LegacyContainer {
    private CraftingContainer craftMatrix = new TransientCraftingContainer(this, 5, 5);
    private CraftingContainer invBallast = new TransientCraftingContainer(this, 5, 1);
    private InventoryUneditable sample = new InventoryUneditable(this, 1, 1);
    private ResultContainer craftResult = new ResultContainer();

    private Level worldObj;
    private TileEntityTrainWorkBench workBench;
    protected Player thePlayer;
    private int lastCraftingTime;
    private boolean isCreativeMode;

    public String modelName;
    public float railHeight = 0.0625F;

    /**
     * 0:通常, 1:レール用
     */
    protected int workbenchType;

    public ContainerRTMWorkBench(Inventory inventory, Level world, TileEntityTrainWorkBench par3, boolean par4) {
        this.worldObj = world;
        this.thePlayer = inventory.player;
        this.workBench = par3;
        this.workBench.readItemsFromTile(this.craftMatrix, this.invBallast);
        this.workbenchType = par3.getBlockMetadata();
        this.isCreativeMode = par4;

        this.modelName = ModelPackManager.INSTANCE.getResourceSet(RTMResource.RAIL, "1067mm_Wood").getConfig().getName();

        //完成品スロット
        this.addSlotToContainer(new SlotWorkBench(inventory.player, this.craftMatrix, this.craftResult, 0, 138, 38));

        //見本スロット
        this.addSlotToContainer(new Slot(this.sample, 0, 138, 12));

        //クラフトスロット
        for (int i = 0; i < 5; ++i) {
            for (int j = 0; j < 5; ++j) {
                this.addSlotToContainer(new Slot(this.craftMatrix, j + i * 5, 8 + j * 18, 12 + i * 18));
            }
        }

        //インベントリ(手持ち)
        for (int i = 0; i < 9; ++i) {
            this.addSlotToContainer(new Slot(inventory, i, 8 + i * 18, 164));//1Slot:18
        }

        if (this.workbenchType == 1) {
            //道床スロット
            for (int i = 0; i < 5; ++i) {
                this.addSlotToContainer(new Slot(this.invBallast, i, 8 + i * 18, 104));
            }
        } else if (this.workbenchType == 0) {
            //インベントリ
            for (int i = 0; i < 3; ++i) {
                for (int j = 0; j < 9; ++j) {
                    this.addSlotToContainer(new Slot(inventory, j + i * 9 + 9, 8 + j * 18, 106 + i * 18));
                }
            }
        }

        this.onCraftMatrixChanged(this.craftMatrix);

        if (this.workbenchType == 1 && this.isCreativeMode) {
            this.setItemToSampleSlot(ItemRail.getRailItem(ItemRail.getDefaultProperty()));
        }
    }

    @Override
    public ItemStack slotClick(int slotId, int dragType, ClickType clickTypeIn, Player player) {
        if (slotId >= 0 && slotId < this.inventorySlots.size()) {
            Slot slot = (Slot) this.inventorySlots.get(slotId);
            if (slot != null && slot.container == this.sample) {
                return ItemStack.EMPTY;//サンプル表示用スロットは除外
            }
        }
        return super.slotClick(slotId, dragType, clickTypeIn, player);
    }

    @Override
    public void onCraftMatrixChanged(Container inventory) {
        if (this.workBench.isCrafting()) {
            return;
        }

        // 1.12 CraftingManager.findMatchingRecipe(craftMatrix, world): vanilla + NGTLib recipes (see LegacyRecipe)
        Optional<CraftingRecipe> recipe = this.worldObj.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, this.craftMatrix, this.worldObj);
        ItemStack stack = ItemStack.EMPTY;

        if (recipe.isPresent()) {
            // 1.12 getRecipeOutput (the template stack, not getCraftingResult)
            stack = recipe.get().getResultItem(this.worldObj.registryAccess());

            if (stack.getItem() == RTMItem.itemLargeRail) {
                if (this.workbenchType == 0) {
                    stack = ItemStack.EMPTY;
                } else if (this.workbenchType == 1) {
                    ResourceStateRail prop = this.getProperty();
                    stack = (prop == null) ? ItemStack.EMPTY : ItemRail.getRailItem(prop);
                }
            }
        } else if (this.workbenchType == 1 && this.isCreativeMode) {
            ResourceStateRail prop = this.getProperty();
            stack = (prop == null) ? ItemStack.EMPTY : ItemRail.getRailItem(prop);
        }

        this.setItemToSampleSlot(stack);
    }

    private void setItemToSampleSlot(ItemStack stack) {
        this.sample.setItem(0, stack);
        this.detectAndSendChanges();
    }

    /**
     * Guiでクラフト開始ボタンを押すと呼ばれる
     */
    public void startCrafting() {
        this.consumeItemsInCraftMatrix();
    }

    /**
     * アイテム消費<br>
     * 本来はSlotWorkBench.onPickupFromSlot()で行う
     */
    private void consumeItemsInCraftMatrix() {
        for (int i = 0; i < this.craftMatrix.getContainerSize(); ++i) {
            this.decrSlotItem(this.craftMatrix, i);
        }

        for (int i = 0; i < this.invBallast.getContainerSize(); ++i) {
            this.decrSlotItem(this.invBallast, i);
        }
    }

    private void decrSlotItem(CraftingContainer inventory, int slotNum) {
        ItemStack itemInSlot = inventory.getItem(slotNum);
        if (itemInSlot.isEmpty()) {
            return;
        }

        inventory.removeItem(slotNum, 1);

        // 1.12 Item#hasContainerItem / getContainerItem = 1.20 crafting remaining item
        if (itemInSlot.getItem().hasCraftingRemainingItem()) {
            ItemStack itemstack2 = new ItemStack(itemInSlot.getItem().getCraftingRemainingItem());

            if (!itemstack2.isEmpty() && itemstack2.isDamageableItem() && itemstack2.getDamageValue() > itemstack2.getMaxDamage()) {
                // 1.12 posted PlayerDestroyItemEvent (Forge) here
                return;
            }

            if (!this.thePlayer.getInventory().add(itemstack2)) {
                if (inventory.getItem(slotNum).isEmpty()) {
                    inventory.setItem(slotNum, itemstack2);
                } else {
                    this.thePlayer.drop(itemstack2, false);
                }
            }
        }
    }

    private ResourceStateRail getProperty() {
        ItemStack stack = this.invBallast.getItem(0);
        Block block = stack.isEmpty() ? Blocks.AIR : Block.byItem(stack.getItem());
        int damage = stack.isEmpty() ? 0 : ItemUtil.getMetadata(stack);

        if (!this.thePlayer.getAbilities().instabuild) {
            for (int i = 0; i < this.invBallast.getContainerSize(); ++i) {
                ItemStack stack2 = this.invBallast.getItem(i);
                if (stack2.isEmpty()) {
                    block = Blocks.AIR;
                    break;
                }

                Block block2 = Block.byItem(stack2.getItem());
                if (block2 != block || ItemUtil.getMetadata(stack2) != damage) {
                    block = Blocks.AIR;
                    break;
                }
            }
        }

        String name = this.modelName;
        if (block != null && name != null) {
            ResourceStateRail state = new ResourceStateRail(RTMResource.RAIL, null);
            state.setResourceName(name);
            state.setBlock(block, damage);
            state.setHeight(this.railHeight);
            return state;
        }
        return null;
    }

    @Override
    public void addListener(IContainerListener crafting) {
        super.addListener(crafting);
        crafting.sendWindowProperty(this, 0, this.workBench.getCraftingTime());
    }

    @Override
    public void detectAndSendChanges() {
        if (this.workBench.getCraftingTime() == TileEntityTrainWorkBench.Max_CraftingTime && !this.getSampeItem().isEmpty()) {
            this.craftResult.setItem(0, this.getSampeItem().copy());
            if (this.workbenchType == 0 || !this.isCreativeMode) {
                this.sample.setItem(0, ItemStack.EMPTY);
            }
        }

        super.detectAndSendChanges();

        for (int i = 0; i < this.listeners.size(); ++i) {
            IContainerListener icrafting = this.listeners.get(i);

            if (this.lastCraftingTime != this.workBench.getCraftingTime()) {
                icrafting.sendWindowProperty(this, 0, this.workBench.getCraftingTime());
            }
        }

        this.lastCraftingTime = this.workBench.getCraftingTime();
    }

    @Override
    @Environment(EnvType.CLIENT)
    public void updateProgressBar(int par1, int par2) {
        if (par1 == 0) {
            this.workBench.setCraftingTime(par2);
        }
    }

    @Override
    public void onContainerClosed(Player player) {
        super.onContainerClosed(player);

        this.workBench.writeItemsToTile(this.craftMatrix, this.invBallast);
        this.workBench.setChanged();

        if (!player.level().isClientSide && !this.getResultItem().isEmpty()) {
            player.spawnAtLocation(this.getResultItem(), 0.5F);
        }
    }

    @Override
    public boolean canInteractWith(Player player) {
        // 1.12 Entity#getDistanceSq(BlockPos): to the block's corner
        return this.worldObj.getBlockState(this.workBench.getBlockPos()).getBlock() != RTMBlock.trainWorkBench ? false
                : player.distanceToSqr(this.workBench.getBlockPos().getX(), this.workBench.getBlockPos().getY(), this.workBench.getBlockPos().getZ()) <= 64.0D;
    }

    @Override
    public ItemStack transferStackInSlot(Player player, int slotIndex) {
        ItemStack itemstack = ItemStack.EMPTY;
        Slot slot = (Slot) this.inventorySlots.get(slotIndex);

        if (slot != null && slot.hasItem()) {
            ItemStack itemstack1 = slot.getItem();
            itemstack = itemstack1.copy();

            //0 完成品:0, 見本:1, クラフト:2~26, プレーヤ:27~35 + 36~62
            //1 完成品:0, 見本:1, クラフト:2~26, プレーヤ:27~35, 道床:36~40
            if (slotIndex == 0) {
                int index = (this.workbenchType == 1) ? 35 : 62;
                if (!this.mergeItemStack(itemstack1, 27, index, true)) {
                    return ItemStack.EMPTY;
                }

                slot.onQuickCraft(itemstack1, itemstack);
            } else if (this.workbenchType == 0 && slotIndex >= 36 && slotIndex < 63)//9*3
            {
                if (!this.mergeItemStack(itemstack1, 27, 35, false))//9*1
                {
                    return ItemStack.EMPTY;
                }
            } else if (this.workbenchType == 0 && slotIndex >= 27 && slotIndex < 36)//9*1
            {
                if (!this.mergeItemStack(itemstack1, 36, 62, false))//9*3
                {
                    return ItemStack.EMPTY;
                }
            } else if (!this.mergeItemStack(itemstack1, 27, 35, false))//9*1
            {
                return ItemStack.EMPTY;
            }

            if (itemstack1.getCount() == 0) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }

            if (itemstack1.getCount() == itemstack.getCount()) {
                return ItemStack.EMPTY;
            }

            slot.onTake(player, itemstack1);
        }

        return itemstack;
    }

    @Override
    public boolean canMergeSlot(ItemStack stack, Slot slot) {
        return slot.container != this.craftResult && super.canMergeSlot(stack, slot);
    }

    /** port (security, user decision 2026-11-14): the work bench this container belongs to ("StartCrafting" check) */
    public TileEntityTrainWorkBench getWorkBench() {
        return this.workBench;
    }

    public ItemStack getSampeItem() {
        return this.sample.getItem(0);
    }

    public ItemStack getResultItem() {
        return this.craftResult.getItem(0);
    }

    public void setRailProp(String name, float h) {
        this.modelName = name;
        this.railHeight = h;
        this.onCraftMatrixChanged(this.craftMatrix);
    }
}
