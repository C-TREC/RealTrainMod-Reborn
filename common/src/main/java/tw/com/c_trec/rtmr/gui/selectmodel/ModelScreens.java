package tw.com.c_trec.rtmr.gui.selectmodel;

import jp.ngt.rtm.RTMConfig;
import jp.ngt.rtm.gui.GuiSelectModel;
import jp.ngt.rtm.gui.GuiSelectRailModel;
import jp.ngt.rtm.modelpack.IResourceSelector;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.level.Level;
import tw.com.c_trec.rtmr.compat.gui.GuiScreen;

/**
 * Which model screen opens. RTM's own (GuiSelectModel) unless rtm.cfg's
 * Model / newModelScreen asks for RTMR's redesigned one ({@link ModelSelectScreen}).
 */
@Environment(EnvType.CLIENT)
public final class ModelScreens {
    private ModelScreens() {
    }

    public static GuiScreen select(Level world, IResourceSelector selector) {
        return RTMConfig.newModelScreen ? new ModelSelectScreen(world, selector) : new GuiSelectModel(world, selector);
    }

    /** the rail's screen (with "Disable Auto Split") */
    public static GuiScreen selectRail(Level world, IResourceSelector selector) {
        return RTMConfig.newModelScreen ? new RailSelectScreen(world, selector) : new GuiSelectRailModel(world, selector);
    }
}
