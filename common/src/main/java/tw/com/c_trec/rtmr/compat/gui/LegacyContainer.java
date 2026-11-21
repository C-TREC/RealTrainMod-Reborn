package tw.com.c_trec.rtmr.compat.gui;

import jp.ngt.rtm.RTMCore;
import net.minecraft.core.NonNullList;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.12 {@code net.minecraft.inventory.Container} on a 1.20 {@link AbstractContainerMenu}.
 * <ul>
 *   <li>The window id is taken at construction from {@link LegacyGuiHandler#currentWindowId()} (1.20 menus need it
 *       in the constructor; Forge assigned it right after the GUI handler returned): containers built by a GUI
 *       handler during openGui get the id of that window, others 0 as in 1.12.</li>
 *   <li>1.12 names call the 1.20 machinery and the 1.20 hooks call the 1.12 names, so RTM overrides keep working:
 *       canInteractWith = stillValid, transferStackInSlot = quickMoveStack, detectAndSendChanges = broadcastChanges,
 *       onContainerClosed = removed, slotClick = clicked, canMergeSlot = canTakeItemForPickAll,
 *       onCraftMatrixChanged = slotsChanged, updateProgressBar = setData.</li>
 *   <li>{@link #listeners}: the server player of the window (window properties, as SPacketWindowProperty).</li>
 * </ul>
 */
public abstract class LegacyContainer extends AbstractContainerMenu {
    /** 1.12 inventorySlots: the vanilla slot list itself */
    public final List<Slot> inventorySlots;
    /** 1.12 windowId */
    public final int windowId;
    protected final List<IContainerListener> listeners = new ArrayList<>();

    protected LegacyContainer() {
        super(null, LegacyGuiHandler.currentWindowId());
        this.inventorySlots = this.slots;
        this.windowId = this.containerId;
    }

    protected Slot addSlotToContainer(Slot slotIn) {
        return this.addSlot(slotIn);
    }

    public abstract boolean canInteractWith(Player playerIn);

    @Override
    public boolean stillValid(Player player) {
        return this.canInteractWith(player);
    }

    /**
     * 1.12 default. port: 1.12 returned the slot's stack here, which made a shift click on a container without its
     * own transferStackInSlot loop forever in slotClick; this returns EMPTY instead (nothing moves either way).
     */
    public ItemStack transferStackInSlot(Player playerIn, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack stack = this.transferStackInSlot(player, index);
        if (stack == null) {
            // 1.12: a null result made slotClick throw a NullPointerException (logged by the network handler)
            RTMCore.LOGGER.warn("[gui] {}.transferStackInSlot returned null (1.12 NullPointerException, ignored)", this.getClass().getName());
            return ItemStack.EMPTY;
        }
        return stack;
    }

    public void detectAndSendChanges() {
        super.broadcastChanges();
    }

    @Override
    public void broadcastChanges() {
        this.detectAndSendChanges();
    }

    /**
     * 1.12 Container#onContainerClosed: the item held on the cursor is dropped (1.20 puts it back into the inventory).
     */
    public void onContainerClosed(Player playerIn) {
        ItemStack carried = this.getCarried();
        if (!carried.isEmpty()) {
            if (!playerIn.level().isClientSide) {
                playerIn.drop(carried, false);
            }
            this.setCarried(ItemStack.EMPTY);
        }
        super.removed(playerIn);
    }

    @Override
    public void removed(Player player) {
        this.onContainerClosed(player);
    }

    public ItemStack slotClick(int slotId, int dragType, ClickType clickTypeIn, Player player) {
        super.clicked(slotId, dragType, clickTypeIn, player);
        return ItemStack.EMPTY;
    }

    @Override
    public void clicked(int slotId, int button, ClickType type, Player player) {
        this.slotClick(slotId, button, type, player);
    }

    protected boolean mergeItemStack(ItemStack stack, int startIndex, int endIndex, boolean reverseDirection) {
        return this.moveItemStackTo(stack, startIndex, endIndex, reverseDirection);
    }

    public boolean canMergeSlot(ItemStack stack, Slot slotIn) {
        return super.canTakeItemForPickAll(stack, slotIn);
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return this.canMergeSlot(stack, slot);
    }

    public boolean canDragIntoSlot(Slot slotIn) {
        return super.canDragTo(slotIn);
    }

    @Override
    public boolean canDragTo(Slot slot) {
        return this.canDragIntoSlot(slot);
    }

    public void onCraftMatrixChanged(Container inventoryIn) {
        super.slotsChanged(inventoryIn);
    }

    @Override
    public void slotsChanged(Container container) {
        this.onCraftMatrixChanged(container);
    }

    public NonNullList<ItemStack> getInventory() {
        return this.getItems();
    }

    public void putStackInSlot(int slotID, ItemStack stack) {
        this.getSlot(slotID).set(stack);
    }

    /**
     * 1.12 GUIs may replace the client container's slot list (GuiVehicleControlPanel tabs); a slot update for an index
     * the list does not have threw IndexOutOfBoundsException in 1.12 (logged by the network handler).
     */
    @Override
    public void setItem(int slotId, int stateId, ItemStack stack) {
        if (slotId < 0 || slotId >= this.slots.size()) {
            RTMCore.LOGGER.debug("[gui] slot update {} for {} slots (1.12 IndexOutOfBoundsException, ignored)", slotId, this.slots.size());
            return;
        }
        super.setItem(slotId, stateId, stack);
    }

    @Override
    public void initializeContents(int stateId, List<ItemStack> items, ItemStack carried) {
        if (items.size() > this.slots.size()) {
            RTMCore.LOGGER.debug("[gui] {} items for {} slots (1.12 IndexOutOfBoundsException after the first slots)", items.size(), this.slots.size());
            items = items.subList(0, this.slots.size());
        }
        super.initializeContents(stateId, items, carried);
    }

    public void addListener(IContainerListener listener) {
        if (this.listeners.contains(listener)) {
            throw new IllegalArgumentException("Listener already listening");
        }
        this.listeners.add(listener);
        this.detectAndSendChanges();
    }

    public void removeListener(IContainerListener listener) {
        this.listeners.remove(listener);
    }

    /** 1.12 client side of a window property */
    public void updateProgressBar(int id, int data) {
    }

    @Override
    public void setData(int id, int data) {
        this.updateProgressBar(id, data);
    }
}
