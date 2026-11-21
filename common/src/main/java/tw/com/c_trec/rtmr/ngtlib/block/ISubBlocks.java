package tw.com.c_trec.rtmr.ngtlib.block;

import net.minecraft.core.NonNullList;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

/** 1.12.2 {@code Block#getSubBlocks}: the stacks the block's item shows in its creative tab. */
public interface ISubBlocks {
    void getSubBlocks(CreativeModeTab tab, NonNullList<ItemStack> list);
}
