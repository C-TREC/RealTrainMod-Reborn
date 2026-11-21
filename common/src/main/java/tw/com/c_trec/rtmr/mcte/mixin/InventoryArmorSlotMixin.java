package tw.com.c_trec.rtmr.mcte.mixin;

import jp.ngt.mcte.item.ItemMiniature;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 1.12 Forge SlotArmor#isItemValid asked Item#isValidArmor; the 1.20 player armor slot (InventoryMenu$1) only accepts
 * the one slot of Mob#getEquipmentSlotForItem. The MCTE miniature goes in the head or chest slot
 * (ItemMiniature#isValidArmor). Inventory slot 39 = head, 38 = chest.
 */
@Mixin(targets = "net.minecraft.world.inventory.InventoryMenu$1")
public abstract class InventoryArmorSlotMixin {
    @Inject(method = "mayPlace(Lnet/minecraft/world/item/ItemStack;)Z", at = @At("HEAD"), cancellable = true)
    private void mcte$miniature(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (stack.getItem() instanceof ItemMiniature miniature) {
            int index = ((Slot) (Object) this).getContainerSlot();
            EquipmentSlot slot = index == 39 ? EquipmentSlot.HEAD : (index == 38 ? EquipmentSlot.CHEST : (index == 37 ? EquipmentSlot.LEGS : EquipmentSlot.FEET));
            if (miniature.isValidArmor(stack, slot, null)) {
                cir.setReturnValue(true);
            }
        }
    }
}
