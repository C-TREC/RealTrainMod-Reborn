package tw.com.c_trec.rtmr.gui.config;

import jp.ngt.rtm.RTMConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.resources.language.I18n;
import tw.com.c_trec.rtmr.train.DriverHeight;
import tw.com.c_trec.rtmr.train.controller.ControllerBindings;

import java.util.Locale;
import java.util.Set;

/**
 * The groups of the RTM config screen, in the order they are listed. Only the screen is sorted this way: config/rtm.cfg
 * keeps its own categories, so files of older versions stay valid.
 */
@Environment(EnvType.CLIENT)
public enum ConfigGroup {
    CONTROLS(Set.of(RTMConfig.NEW_MODEL_SCREEN_KEY, DriverHeight.CONFIG_KEY, ControllerBindings.CONFIG_KEY, "jumpDoorKeys",
            "showControlSource", "controlSourceDetail"), Set.of()),
    VISUAL(Set.of("snowOnRoadbed", "snowFadeDistance", "smoothVehicleAnimation", "do smoothing", "vehicleLightGradient",
            "distantHorizonsFarView"), Set.of()),
    OPTIMIZATION(Set.of(), Set.of("render")),
    PACKS(Set.of("preloadTextures"), Set.of("modelpack", "script")),
    TRAINS(Set.of("dismountInPlace", "formationToolMaxCars"), Set.of("train")),
    RAILS(Set.of("connector search range"), Set.of("rail")),
    SOUND(Set.of(), Set.of("sound")),
    SERVER(Set.of("vehicleMovementBatching", "dataMapSkipUnchangedSync", "distantHorizonsFarTrainRange"), Set.of("server", "serverpacks")),
    COMPATIBILITY(Set.of("offThreadBlockEntityFix", RTMConfig.PROJECT_RED_WIRE_FIX_KEY), Set.of("legacy")),
    OTHER(Set.of(), Set.of()),
    FIX_RTM("config/fix-rtm.cfg"),
    APPLE_EXTENDED("config/appleextended.cfg");

    /** the file the options of the group are kept in */
    public final String file;
    /** options of the group by name, whatever their category in config/rtm.cfg */
    public final Set<String> names;
    /** categories of config/rtm.cfg whose options belong here unless another group names them */
    private final Set<String> categories;

    ConfigGroup(Set<String> names, Set<String> categories) {
        this.file = "config/rtm.cfg";
        this.names = names;
        this.categories = categories;
    }

    ConfigGroup(String file) {
        this.file = file;
        this.names = Set.of();
        this.categories = Set.of();
    }

    /** the group of an option of config/rtm.cfg */
    public static ConfigGroup of(String category, String name) {
        for (ConfigGroup g : values()) {
            if (g.names.contains(name)) return g;
        }
        for (ConfigGroup g : values()) {
            if (g.categories.contains(category)) return g;
        }
        return OTHER;
    }

    public String title() {
        return I18n.get("rtm.config.group." + this.name().toLowerCase(Locale.ROOT));
    }
}
