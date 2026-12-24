package tw.com.c_trec.rtmr.client;

import com.anatawa12.fixRtm.asm.config.MainConfig;
import com.anatawa12.fixRtm.rtm.modelpack.modelset.dummies.GeneratedResourcePack;
import jp.ngt.rtm.CreativeTabRTM;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;

/**
 * fixRTM's options (config/fix-rtm.cfg) changed on the RTM config screen: besides the values themselves, what the
 * client set up from an old value is set up again, so that no option but the start-up ones waits for a restart.
 */
@Environment(EnvType.CLIENT)
public final class FixRtmConfigClient {
    private FixRtmConfigClient() {
    }

    /** Done on the config screen */
    public static void apply() {
        boolean sounds = MainConfig.expandPlayableSoundCount;
        boolean testTrainTexture = MainConfig.changeTestTrainTextureEnabled;
        boolean mergeMarker = MainConfig.mergeMarker;
        MainConfig.applyScreenChanges();
        Minecraft mc = Minecraft.getInstance();
        if (sounds != MainConfig.expandPlayableSoundCount) {
            // the channel pools are sized when the sound engine starts (SoundLibraryMixin)
            mc.getSoundManager().reload();
        }
        if (testTrainTexture != MainConfig.changeTestTrainTextureEnabled) {
            GeneratedResourcePack.INSTANCE.registerTestTrainTexture();
        }
        if (mergeMarker != MainConfig.mergeMarker && mc.player != null) {
            relistMarkers(mc, mc.player);
        }
    }

    /**
     * the creative tabs keep their item lists until the world or the player's rights change: the tab of the markers
     * and the search tab, which copies the other tabs, are listed again. Tabs never opened are listed when they are.
     */
    private static void relistMarkers(Minecraft mc, LocalPlayer player) {
        if (CreativeTabRTM.RAILWAY.getDisplayItems().isEmpty()) {
            return;
        }
        CreativeModeTab.ItemDisplayParameters parameters = new CreativeModeTab.ItemDisplayParameters(
                player.connection.enabledFeatures(),
                mc.options.operatorItemsTab().get() && player.canUseGameMasterBlocks(),
                player.level().registryAccess());
        CreativeTabRTM.RAILWAY.buildContents(parameters);
        CreativeModeTabs.searchTab().buildContents(parameters);
    }
}
