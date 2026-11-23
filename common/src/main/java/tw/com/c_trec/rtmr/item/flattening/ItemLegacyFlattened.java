package tw.com.c_trec.rtmr.item.flattening;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The item under an old flattened id ({@code rtm:installed_object}, {@code rtm:material}, ...; user decision Q2): kept
 * registered as a safety net for stacks that got past the load hook (other mods' item formats, ItemStack.CODEC).
 * Not in a creative tab; shows the name of the item it stands for; becomes that item in a player's inventory.
 */
public class ItemLegacyFlattened extends Item {
    public final ItemFlattening.Family family;

    public ItemLegacyFlattened(ItemFlattening.Family family) {
        super(new Item.Properties());
        this.family = family;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!level.isClientSide && entity instanceof Player player) {
            ItemFlattening.convertInInventory(stack, player);
        }
    }

    @Override
    public Component getName(ItemStack stack) {
        ItemStack c = ItemFlattening.convertStack(stack);
        return c != stack ? c.getHoverName() : super.getName(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> list, TooltipFlag flag) {
        list.add(Component.translatable("tooltip.rtm.legacy_item", this.family.legacyId).withStyle(ChatFormatting.GRAY));
    }
}
