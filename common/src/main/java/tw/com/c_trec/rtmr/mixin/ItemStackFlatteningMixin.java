package tw.com.c_trec.rtmr.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import tw.com.c_trec.rtmr.item.flattening.ItemFlattening;

/**
 * Item flattening load hook (docs/ItemFlattening.md 3.2): every saved item stack (player inventories, containers, item
 * entities, item frames, hotbar.nbt, RTM tile entities that use ItemStack.of) is read through ItemStack#of; a stack of an
 * old flattened id gets its new id here (ItemFlattening#convertStackTag: a copy, other compounds untouched).
 * Fabric and Forge: the refmap maps "of" (Forge production: SRG m_41712_).
 */
@Mixin(ItemStack.class)
public abstract class ItemStackFlatteningMixin {
    @ModifyVariable(method = "of(Lnet/minecraft/nbt/CompoundTag;)Lnet/minecraft/world/item/ItemStack;", at = @At("HEAD"), argsOnly = true)
    private static CompoundTag rtm$flattenLegacyId(CompoundTag tag) {
        return ItemFlattening.convertStackTag(tag);
    }
}
