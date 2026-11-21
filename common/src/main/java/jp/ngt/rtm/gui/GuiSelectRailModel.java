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

    public GuiSelectRailModel(Level world, IResourceSelector selector) {
        super(world, selector);
    }

    @Override
    public void initGui() {
        super.initGui();
        this.disableAutoSplitButton = new GuiCheckBox(AUTO_SPLIT_BUTTON_ID, this.width - 205, 55, "Disable Auto Split",
                !this.isSelectedItemAutoSplitEnabled());
        this.buttonList.add(this.disableAutoSplitButton);
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == AUTO_SPLIT_BUTTON_ID) return;
        super.actionPerformed(button);
    }

    @Override
    protected boolean saveData(ResourceState state) {
        // K applyRailOptions (also run before a model button's action): the item's AutoSplit from the check box
        if (state instanceof ResourceStateRail) {
            ((ResourceStateRail) state).autoSplit = !this.disableAutoSplitButton.isChecked();
        }
        return super.saveData(state);
    }

    private boolean isSelectedItemAutoSplitEnabled() {
        ResourceState state = this.selector.getResourceState();
        return !(state instanceof ResourceStateRail) || ((ResourceStateRail) state).autoSplit;
    }
}
