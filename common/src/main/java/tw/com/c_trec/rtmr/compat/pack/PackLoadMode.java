package tw.com.c_trec.rtmr.compat.pack;

import java.util.Locale;

/**
 * port addition (user decision 2026-11-13): where RTM add-on packs are loaded from, config {@code ModelPack/packLoadMode}
 * in config/rtm.cfg.
 * <ul>
 *   <li>{@link #MODS}: exactly the 1.12 / fixRTM behaviour, every zip / jar / folder in mods/ (and
 *       jar-mods-cache) is a pack.</li>
 *   <li>{@link #RESOURCEPACKS} (default since 0.3.0-beta, user decision 2026-11-30): packs are the zip / jar files and folders directly in {@code <gameDir>/resourcepacks/rtm/};
 *       only the ones enabled in config/rtm_modelpacks.json load, in that order (see {@link PackSelection}); packs in mods/
 *       are ignored. RTM's built-in content always loads.</li>
 * </ul>
 */
public enum PackLoadMode {
    MODS("mods"),
    RESOURCEPACKS("resourcepacks");

    public static final String[] CONFIG_VALUES = {MODS.configValue, RESOURCEPACKS.configValue};

    public final String configValue;

    PackLoadMode(String configValue) {
        this.configValue = configValue;
    }

    /** "mods" reads as {@link #MODS}; anything else (unknown, empty) as {@link #RESOURCEPACKS}, the default */
    public static PackLoadMode fromConfig(String value) {
        if (value != null && value.trim().toLowerCase(Locale.ROOT).equals(MODS.configValue)) {
            return MODS;
        }
        return RESOURCEPACKS;
    }

    /** the mode in effect for loading; set from the config by RTMConfig#syncConfig */
    private static volatile PackLoadMode current = RESOURCEPACKS;

    public static PackLoadMode current() {
        return current;
    }

    /** @return the previous mode */
    public static PackLoadMode setFromConfig(PackLoadMode mode) {
        PackLoadMode old = current;
        current = mode;
        return old;
    }
}
