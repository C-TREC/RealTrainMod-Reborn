package tw.com.c_trec.rtmr.mixin;

import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 1.12 {@code Container#windowId} was assigned after construction (Forge openGui); containers built on a vanilla menu
 * with a fixed id (ContainerTrainControlPanel = 1.12 ContainerPlayer = 1.20 InventoryMenu, id 0) get their window id
 * this way.
 */
@Mixin(AbstractContainerMenu.class)
public interface AbstractContainerMenuAccessor {
    @Mutable
    @Accessor("containerId")
    void rtm$setContainerId(int id);
}
