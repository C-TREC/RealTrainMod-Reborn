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

package jp.ngt.rtm.gui;

import tw.com.c_trec.rtmr.compat.gui.GuiButton;
import tw.com.c_trec.rtmr.compat.gui.GuiCheckBox;
import jp.ngt.rtm.modelpack.IResourceSelector;
import jp.ngt.rtm.modelpack.state.ResourceState;
import jp.ngt.rtm.modelpack.state.ResourceStateRail;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.level.Level;

/**
 * KaizPatchX behavior (user decision 2026-11-11): K {@code GuiSelectRailModel} (Kotlin): the rail item's model selection
 * with a "Disable Auto Split" check box (ResourceStateRail#autoSplit, the "AutoSplit" NBT key AppleExtended already
 * reads), applied when a model is picked.
 */
@Environment(EnvType.CLIENT)
public class GuiSelectRailModel extends GuiSelectModel {
    private static final int AUTO_SPLIT_BUTTON_ID = 10002;
    private GuiCheckBox disableAutoSplitButton;
    /** port (user decision 2026-11-28): the check box as the screen opened, and whether the player clicked it */
    private boolean initialChecked;
    private boolean autoSplitClicked;

    public GuiSelectRailModel(Level world, IResourceSelector selector) {
        super(world, selector);
    }

    @Override
    public void initGui() {
        super.initGui();
        this.initialChecked = !this.isSelectedItemAutoSplitEnabled();
        this.disableAutoSplitButton = new GuiCheckBox(AUTO_SPLIT_BUTTON_ID, this.width - 205, 55, "Disable Auto Split",
                this.initialChecked);
        this.buttonList.add(this.disableAutoSplitButton);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == AUTO_SPLIT_BUTTON_ID) {
            this.autoSplitClicked = true;
            return;
        }
        super.actionPerformed(button);
    }

    @Override
    protected boolean saveData(ResourceState state) {
        // K applyRailOptions (also run before a model button's action): the item's AutoSplit from the check box.
        // port (user decision 2026-11-28): stored as the player's choice only when they used the check box; otherwise
        // the item keeps what it had (its choice, or none: the Rail/disableAutoSplitByDefault setting). The same
        // value as K when the box was not touched (it showed the item's value).
        if (state instanceof ResourceStateRail rail
                && (this.autoSplitClicked || this.disableAutoSplitButton.isChecked() != this.initialChecked)) {
            rail.setAutoSplit(!this.disableAutoSplitButton.isChecked());
        }
        return super.saveData(state);
    }

    private boolean isSelectedItemAutoSplitEnabled() {
        ResourceState state = this.selector.getResourceState();
        return !(state instanceof ResourceStateRail) || ((ResourceStateRail) state).autoSplit;
    }
}
