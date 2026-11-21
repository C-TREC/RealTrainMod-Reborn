package tw.com.c_trec.rtmr.gui;

import jp.ngt.rtm.gui.GuiVehicleControlPanel;
import jp.ngt.rtm.gui.TabTrainControlPanel;

import tw.com.c_trec.rtmr.compat.gui.FontRenderer;
import tw.com.c_trec.rtmr.compat.gui.GuiButton;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.entity.player.Player;

import java.util.function.Supplier;

/**
 * port addition (extension point for add-ons): the content of an add-on tab of the train control panel
 * ({@link GuiVehicleControlPanel}). An add-on creates its tab on the client ({@link #register}); the panel shows it
 * after RTM's own tabs with the hotbar slots (as RTM's non-inventory tabs) and hands the buttons, drawing, ticks and
 * the mouse wheel to the content. Without registered tabs the panel is unchanged.
 * <p>
 * Button ids: use 10000 and above (RTM's own buttons use lower ids; 300 / 301 are the door buttons on every tab).
 */
@Environment(EnvType.CLIENT)
public interface TrainControlPanelTab {
    /** first button id free for add-on tabs */
    int FIRST_BUTTON_ID = 10000;

    /**
     * creates an add-on tab (after RTM's tabs) whose content comes from the factory, a new instance every time the tab
     * is selected. {@code label} is shown as a translation key; the texture is the panel background (176 x 166, e.g.
     * RTM's "rtm:textures/gui/tab_setting.png").
     */
    static TabTrainControlPanel register(String label, net.minecraft.world.item.Item icon, net.minecraft.resources.ResourceLocation texture,
                                         Supplier<? extends TrainControlPanelTab> factory) {
        TabTrainControlPanel tab = new TabTrainControlPanel(label, icon, texture);
        GuiVehicleControlPanel.registerTabContent(tab, factory);
        return tab;
    }

    /** the tab was selected (or {@link Context#reinit}): add the buttons (the button list is empty) */
    void init(Context ctx);

    /** a button was clicked; true = handled (RTM ignores it) */
    default boolean actionPerformed(Context ctx, GuiButton button) {
        return false;
    }

    /** foreground layer: the pose is translated to the panel's top left corner (mouse coordinates are the screen's) */
    default void drawForeground(Context ctx, int mouseX, int mouseY) {
    }

    /** every client tick while the tab is shown */
    default void tick(Context ctx) {
    }

    /** mouse wheel (delta +1 up / -1 down); true = handled */
    default boolean mouseScrolled(Context ctx, int mouseX, int mouseY, int delta) {
        return false;
    }

    /** what the panel offers to an add-on tab */
    interface Context {
        /** panel left / top on the screen */
        int left();

        int top();

        /** panel size */
        int width();

        int height();

        /** the train the panel was opened for */
        EntityTrainBase train();

        Player player();

        FontRenderer font();

        /** adds a button (screen coordinates) and returns it */
        <T extends GuiButton> T addButton(T button);

        /** clears the buttons and calls {@link #init} again (the door buttons are kept) */
        void reinit();
    }
}
