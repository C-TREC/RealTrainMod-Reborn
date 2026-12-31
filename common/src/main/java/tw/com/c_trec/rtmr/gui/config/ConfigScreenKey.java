package tw.com.c_trec.rtmr.gui.config;

import com.mojang.blaze3d.platform.InputConstants;
import dev.architectury.event.events.client.ClientTickEvent;
import dev.architectury.registry.client.keymappings.KeyMappingRegistry;
import jp.ngt.rtm.event.RTMKeyHandlerClient;
import jp.ngt.rtm.gui.RTMConfigGuiFactory;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.KeyMapping;

/** opens the RTM config screen while playing (category RTM, unbound by default) */
@Environment(EnvType.CLIENT)
public final class ConfigScreenKey {
    public static final KeyMapping KEY_CONFIG = new KeyMapping("key.rtm.config", InputConstants.UNKNOWN.getValue(), RTMKeyHandlerClient.CATG_RTM);

    private ConfigScreenKey() {
    }

    public static void register() {
        KeyMappingRegistry.register(KEY_CONFIG);
        ClientTickEvent.CLIENT_POST.register(mc -> {
            while (KEY_CONFIG.consumeClick()) {
                if (mc.screen == null) {
                    mc.setScreen(RTMConfigGuiFactory.createConfigGui(null));
                }
            }
        });
    }
}
