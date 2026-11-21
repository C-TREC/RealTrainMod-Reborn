package tw.com.c_trec.rtmr.mixin.client;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 1.12 GuiContainer drew and clicked the slots of its {@code inventorySlots} field, which GUIs could replace
 * (GuiRTMWorkBench shows its client-only recipe container on pages 1 / 2); 1.20 uses the final {@code menu} field.
 */
@Mixin(AbstractContainerScreen.class)
public interface AbstractContainerScreenAccessor {
    @Mutable
    @Accessor("menu")
    void rtm$setMenu(AbstractContainerMenu menu);
}
