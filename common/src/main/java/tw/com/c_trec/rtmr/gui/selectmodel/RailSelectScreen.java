/*
 *
 *  * KaizPatchX
 *  *
 *  * Original code (c) 2021 Kaiz_JP and other contributors.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): rewritten in Java and ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is derived from KaizPatchX (RTM 1.7.10), which is licensed under the GNU Lesser General
 *  * Public License version 3 (with the Original RTM Author Exception).
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package tw.com.c_trec.rtmr.gui.selectmodel;

import jp.ngt.rtm.modelpack.IResourceSelector;
import jp.ngt.rtm.modelpack.state.ResourceState;
import jp.ngt.rtm.modelpack.state.ResourceStateRail;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;

/**
 * KaizPatchX behavior: K {@code RailSelectScreen} (Kotlin): the rail item's model selection
 * with a "Disable Auto Split" check box (ResourceStateRail#autoSplit, the "AutoSplit" NBT key AppleExtended already
 * reads), applied when a model is picked. RTMR: the check box is in the model screen's settings drawer and is also
 * applied when the screen closes.
 */
@Environment(EnvType.CLIENT)
public class RailSelectScreen extends ModelSelectScreen {
    private Checkbox disableAutoSplitButton;
    /** the check box as the screen opened, and whether the player clicked it */
    private boolean initialChecked;
    private boolean autoSplitClicked;
    /** the check box's state across a rebuild of the screen (window resized) */
    private Boolean checked;

    public RailSelectScreen(Level world, IResourceSelector selector) {
        super(world, selector);
        this.initialChecked = !this.isSelectedItemAutoSplitEnabled();
    }

    @Override
    protected void addExtraSettings(WidgetGroup group, int w) {
        boolean on = this.checked != null ? this.checked : this.initialChecked;
        this.disableAutoSplitButton = group.add(new Checkbox(0, 0, w, 20, Component.translatable("rtmr.selectmodel.disable_auto_split"), on) {
            @Override
            public void onPress() {
                super.onPress();
                RailSelectScreen.this.autoSplitClicked = true;
                RailSelectScreen.this.checked = this.selected();
                RailSelectScreen.this.markChanged();
            }
        });
    }

    @Override
    protected int placeExtraSettings(int x, int y) {
        this.disableAutoSplitButton.setX(x);
        this.disableAutoSplitButton.setY(y);
        return y + 20;
    }

    @Override
    protected boolean saveData(ResourceState state) {
        // K applyRailOptions (also run before a model button's action): the item's AutoSplit from the check box.
        // stored as the player's choice only when they used the check box; otherwise
        // the item keeps what it had (its choice, or none: the Rail/disableAutoSplitByDefault setting). The same
        // value as K when the box was not touched (it showed the item's value).
        if (state instanceof ResourceStateRail rail
                && (this.autoSplitClicked || this.disableAutoSplitButton.selected() != this.initialChecked)) {
            rail.setAutoSplit(!this.disableAutoSplitButton.selected());
        }
        return super.saveData(state);
    }

    private boolean isSelectedItemAutoSplitEnabled() {
        ResourceState state = this.selector.getResourceState();
        return !(state instanceof ResourceStateRail) || ((ResourceStateRail) state).autoSplit;
    }
}
