package tw.com.c_trec.rtmr.compat.gui;

import net.minecraft.world.inventory.AbstractContainerMenu;

/**
 * 1.12 {@code IContainerListener} subset used by RTM containers ({@code Container#listeners}): window properties.
 * On 1.20 the server player of a container is the only listener ({@link LegacyContainer}).
 */
public interface IContainerListener {
    void sendWindowProperty(AbstractContainerMenu containerIn, int varToUpdate, int newValue);
}
