package tw.com.c_trec.rtmr.ngtlib.item;

import net.minecraft.core.NonNullList;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

/**
 * 1.12.2 {@code Item#getSubItems(CreativeTabs, NonNullList)}. Implementations check
 * {@code NGTRegHandler.isInCreativeTab(item, tab)} like 1.12 {@code isInCreativeTab(tab)}.
 */
public interface ICreativeSubItems {
    void getSubItems(CreativeModeTab tab, NonNullList<ItemStack> list);
}
