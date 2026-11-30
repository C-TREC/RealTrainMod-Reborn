/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.apple.appleextended.config;

import tw.com.c_trec.rtmr.compat.config.LegacyConfiguration;

import java.io.File;

/**
 * config/appleextended.cfg (Forge's suggested configuration file of mod id "appleextended"), same categories, names,
 * defaults, ranges and comments as 1.12. port: Forge {@code Configuration} is {@link LegacyConfiguration} (same text
 * format, so a 1.12 file is read as is); the Forge getInt / getFloat / getBoolean helpers with their comment suffixes
 * and range clamping are reproduced below ({@link #getInt}, {@link #getFloat}, {@link #getBoolean}).
 */
public class AppleConfig {
    public static final String CATEGORY_CONTROL = "control";
    public static final String CATEGORY_SECURITY = "security";
    public static final String CATEGORY_SOUND = "sound";
    public static final String CATEGORY_SOUND_RANGE = "sound_range";
    public static final String CATEGORY_RENDER = "render";

    public static float runningSoundRange = 16.0F;
    public static float crossingSoundRange = 64.0F;
    public static float hornSoundRange = 16.0F;

    public static int notchRepeatInterval = 1;
    /** port (user decision 2026-11-28): off by default (1.12: on); a config file that already has the key keeps its value */
    public static boolean enableBlockChangeLog = false;

    public static boolean enableJointSound = true;
    public static boolean enableNotchSound = true;

    public static boolean enableCantCamera = true;
    /** read, but KaizPatchX behavior (user decision 2026-11-11, item 3): the port has no per-car light gradient */
    public static boolean enableSmoothLight = true;

    private static LegacyConfiguration config;

    public static LegacyConfiguration getConfig() {
        return config;
    }

    public static void init(File file) {
        config = new LegacyConfiguration(file);
        sync(true);
    }

    public static void sync(boolean load) {
        LegacyConfiguration cfg = config;
        if (cfg == null) {
            return;
        }
        try {
            if (load) {
                cfg.load();
            }
            notchRepeatInterval = getInt(cfg, "notchRepeatInterval", CATEGORY_CONTROL, 1, 1, 20, "Interval for A/D notch repeat (ticks)");
            enableBlockChangeLog = getBoolean(cfg,
                    "enableBlockChangeLog",
                    CATEGORY_SECURITY,
                    false,
                    "Enable or disable the block change logger (AppleLib/log)"
            );
            enableJointSound = getBoolean(cfg, "enableJointSound", CATEGORY_SOUND, true, "Whether to enable RTM standard joint sounds");
            enableNotchSound = getBoolean(cfg, "enableNotchSound", CATEGORY_SOUND, true, "Whether to enable the RTM standard notch operation sound");

            runningSoundRange = getFloat(cfg, "runningSoundRange", CATEGORY_SOUND_RANGE,
                    16.0F, 1.0F, 1024.0F, "Set the range in which sound can be heard.");
            crossingSoundRange = getFloat(cfg, "crossingSoundRange", CATEGORY_SOUND_RANGE,
                    64.0F, 1.0F, 1024.0F, "Set the range in which sound can be heard.");
            hornSoundRange = getFloat(cfg, "hornSoundRange", CATEGORY_SOUND_RANGE,
                    16.0F, 1.0F, 1024.0F, "Set the range in which sound can be heard.");
            enableCantCamera = getBoolean(cfg, "enableCantCamera", CATEGORY_RENDER, true,
                    "Tilt the player's view along with the train's cant");
            enableSmoothLight = getBoolean(cfg, "enableSmoothLight", CATEGORY_RENDER, true,
                    "Smooth the per-car brightness gradient between blocks");
            // port (user decision 2026-11-28): the car body sway was removed; its option is dropped from old files
            cfg.getCategory(CATEGORY_RENDER).remove("enableBodySway");
            // port: the block change logger starts once the option is on (game start or the config screen)
            jp.apple.appleextended.log.AppleLogger.init();

        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            // port: LegacyConfiguration has no hasChanged(); Forge saved when a property was created or its comment /
            // value changed (first start, after the GUI changed a value). Rewriting identical content is harmless.
            cfg.save();
        }
    }

    /** Forge 1.12 Configuration#getInt(name, category, default, min, max, comment): "I:" property, clamped */
    static int getInt(LegacyConfiguration cfg, String name, String category, int defaultValue, int minValue, int maxValue, String comment) {
        LegacyConfiguration.Property prop = cfg.get(category, name, defaultValue);
        prop.setComment(comment + " [range: " + minValue + " ~ " + maxValue + ", default: " + defaultValue + "]");
        int v = prop.getInt();
        return v < minValue ? minValue : (v > maxValue ? maxValue : v);
    }

    /** Forge 1.12 Configuration#getFloat: an "S:" (string) property parsed as float, clamped; the default on errors */
    static float getFloat(LegacyConfiguration cfg, String name, String category, float defaultValue, float minValue, float maxValue, String comment) {
        LegacyConfiguration.Property prop = cfg.get(category, name, Float.toString(defaultValue));
        prop.setComment(comment + " [range: " + minValue + " ~ " + maxValue + ", default: " + defaultValue + "]");
        try {
            float f = Float.parseFloat(prop.getString());
            return Math.max(minValue, Math.min(maxValue, f));
        } catch (Exception e) {
            jp.ngt.rtm.RTMCore.LOGGER.error("Failed to get float for {}/{}", name, category, e);
        }
        return defaultValue;
    }

    /** Forge 1.12 Configuration#getBoolean(name, category, default, comment) */
    static boolean getBoolean(LegacyConfiguration cfg, String name, String category, boolean defaultValue, String comment) {
        LegacyConfiguration.Property prop = cfg.get(category, name, defaultValue);
        prop.setComment(comment + " [default: " + defaultValue + "]");
        return prop.getBoolean();
    }
}
