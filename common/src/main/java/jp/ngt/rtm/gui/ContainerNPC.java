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

import com.mojang.datafixers.util.Pair;
import tw.com.c_trec.rtmr.compat.gui.LegacyContainer;
import jp.ngt.rtm.entity.npc.EntityNPC;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class ContainerNPC extends LegacyContainer {
    private static final int INV_ROW = 3;
    private static final int INV_COL = 9;
    private static final int INV_SIZE = INV_ROW * INV_COL;

    private Player player;
    private EntityNPC npc;

    public ContainerNPC(Player pPlayer, EntityNPC pNPC) {
        this.player = pPlayer;
        this.npc = pNPC;

        int y = 84 + (18 * 3) + 4;

        //Playerインベントリ上段
        for (int i = 0; i < 3; ++i) {
            for (int j = 0; j < 9; ++j) {
                int index = (j + i * 9) + 9;
                this.addSlotToContainer(new Slot(pPlayer.getInventory(), index, 8 + j * 18, y));
            }
            y += 18;
        }

        y += 4;

        //Playerインベントリ下段
        for (int i = 0; i < 9; ++i) {
            this.addSlotToContainer(new Slot(pPlayer.getInventory(), i, 8 + i * 18, y));
        }

        //NPCインベントリArmor、上:靴~下:ヘルム
        for (int i = 0; i < 4; ++i) {
            int index = i + INV_SIZE;
            this.addSlotToContainer(new SlotNPCArmor(pNPC.inventory, index, 8, 8 + i * 18, i));
        }

        //NPCインベントリ
        for (int i = 0; i < INV_ROW; ++i) {
            for (int j = 0; j < INV_COL; ++j) {
                int index = j + i * INV_COL;
                this.addSlotToContainer(new Slot(pNPC.inventory, index, 8 + j * 18, 84 + i * 18));
            }
        }
    }

    public EntityNPC getNpc() {
        return this.npc;
    }

    @Override
    public ItemStack transferStackInSlot(Player playerIn, int index)//チェストの処理と同じ
    {
        ItemStack itemstack = ItemStack.EMPTY;
        Slot slot = this.inventorySlots.get(index);

        if (slot != null && slot.hasItem()) {
            ItemStack slotItem = slot.getItem();
            itemstack = slotItem.copy();

            if (index < INV_SIZE) {
                if (!this.mergeItemStack(slotItem, INV_SIZE, this.inventorySlots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else if (!this.mergeItemStack(slotItem, 0, INV_SIZE, false)) {
                return ItemStack.EMPTY;
            }

            if (slotItem.isEmpty()) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
        }

        return itemstack;
    }

    @Override
    public boolean canInteractWith(Player player) {
        return player.distanceToSqr(this.npc) < 64.0D;
    }

    public class SlotNPCArmor extends Slot {
        private static final ResourceLocation[] EMPTY_SLOT_NAMES = {InventoryMenu.EMPTY_ARMOR_SLOT_BOOTS,
                InventoryMenu.EMPTY_ARMOR_SLOT_LEGGINGS, InventoryMenu.EMPTY_ARMOR_SLOT_CHESTPLATE, InventoryMenu.EMPTY_ARMOR_SLOT_HELMET};

        private final int index;

        public SlotNPCArmor(Container inventoryIn, int index, int xPosition, int yPosition, int armorIndex) {
            super(inventoryIn, index, xPosition, yPosition);
            this.index = armorIndex;
        }

        /** 1.12 getSlotStackLimit */
        @Override
        public int getMaxStackSize() {
            return 1;
        }

        /** 1.12 isItemValid (Forge Item#isValidArmor: the item's equipment slot) */
        @Override
        public boolean mayPlace(ItemStack item) {
            if (item == null) return false;
            EquipmentSlot slot;
            switch (this.index) {
                case 0:
                    slot = EquipmentSlot.FEET;
                    break;
                case 1:
                    slot = EquipmentSlot.LEGS;
                    break;
                case 2:
                    slot = EquipmentSlot.CHEST;
                    break;
                case 3:
                    slot = EquipmentSlot.HEAD;
                    break;
                default:
                    slot = EquipmentSlot.HEAD;
            }
            return LivingEntity.getEquipmentSlotForItem(item) == slot;
        }

        /** 1.12 getSlotTexture (ItemArmor.EMPTY_SLOT_NAMES) */
        @Override
        @Environment(EnvType.CLIENT)
        public Pair<ResourceLocation, ResourceLocation> getNoItemIcon() {
            return Pair.of(InventoryMenu.BLOCK_ATLAS, EMPTY_SLOT_NAMES[this.index]);
        }
    }
}
