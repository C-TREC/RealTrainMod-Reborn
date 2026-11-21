package tw.com.c_trec.rtmr.client;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import jp.ngt.rtm.gui.RTMConfigGuiFactory;

/**
 * KaizPatchX behavior (user decision 2026-11-11): K registered its config screen as the Forge mod list "Config" button
 * (guiFactory = RTMConfigGuiFactory); on Fabric that button is Mod Menu's ("modmenu" entrypoint, only loaded when
 * Mod Menu is installed; compile-only dependency).
 */
public class RTMModMenu implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return RTMConfigGuiFactory::createConfigGui;
    }
}
