/// Copyright (c) 2020 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.asm.config

import com.anatawa12.fixRtm.Loggers
import tw.com.c_trec.rtmr.compat.config.LegacyConfiguration
import dev.architectury.platform.Platform

object MainConfig {
    // port: Loader.instance().configDir -> the Fabric config dir (same "config/fix-rtm.cfg");
    //  Forge Configuration -> ForgeConfiguration below over LegacyConfiguration (same file format)
    private val configFile = Platform.getConfigFolder().resolve("fix-rtm.cfg").toFile()
    private val config = ForgeConfiguration(LegacyConfiguration(configFile))

    private const val categoryFixRTM = "fixrtm"
    private const val categoryModelLoading = "model_loading"
    private const val categoryBetterRtm = "better_rtm"
    private const val categoryBetterNgtLib = "better_ngtlib"

    @JvmField
    val modelPackLoadSpeed: ModelPackLoadSpeed

    init {
        val modelPackLoadSpeedInt = config.getInt(
            "modelPackLoadSpeed", categoryModelLoading,
            // port (user decision 2026-11-13): default MultiThreaded (1.12 fixRTM: WorkStealing = every logical processor,
            // which made the PC sluggish while loading). Only a new or missing key gets it; a saved value is kept.
            ModelPackLoadSpeed.MultiThreaded.configValue,
            ModelPackLoadSpeed.minValue(),
            ModelPackLoadSpeed.maxValue(),
            ModelPackLoadSpeed.computeComment())

        val multiThreadConstructEnabledProp = config.getCategory(categoryModelLoading).remove("multiThreadConstructEnabled")
        if (multiThreadConstructEnabledProp != null) {
            @Suppress("SimplifyBooleanWithConstants")
            if (multiThreadConstructEnabledProp.getBoolean() == false) {
                config.getCategory(categoryModelLoading)
                    .get("modelPackLoadSpeed")!!
                    .set(ModelPackLoadSpeed.UseOriginal.configValue.toString())
            }
        }

        modelPackLoadSpeed = ModelPackLoadSpeed.byValue(modelPackLoadSpeedInt)
    }

    @JvmField
    val multiThreadModelConstructEnabled = config.getBoolean(
        "multiThreadConstructEnabled", categoryModelLoading,
        true,
        "constructs models using a thread with a number of logical cores")

    @JvmField
    val cachedPolygonModel = config.getBoolean(
        "cachedPolygonModelEnabled", categoryModelLoading,
        true,
        "caches obj, mqo model.")

    private val scriptingModeStr = config.getString(
        "scriptingMode", categoryModelLoading,
        "use-default",
        "scripting mode. the value is one of the list below:\n" +
                "cache-with-sai      : the fastest mode but not stable. some script may make error.\n" +
                "better-with-nashorn : same runtime as RTM but a little faster than RTM.\n" +
                "use-rtm-normal      : same as RTM. this is the slowest mode.\n" +
                "use-default         : use default mode. currently use-rtm-normal.\n" +
                // port: the RTMR notes (restart; what the modes measured in this port, PORTING.md "腳本模式 sai")
                "cache-with-rhino is another name of cache-with-sai. Takes effect after restarting the game.\n" +
                "In RTMR: better-with-nashorn and cache-with-sai use less memory and load packs faster than use-rtm-normal;\n" +
                "cache-with-sai (scripts compiled to Java classes, cached in fixrtm-cache/script-compiled-class) runs\n" +
                "drawing scripts 2 to 3 times slower than Nashorn. Failing scripts are reported in the log and skipped.\n")

    /**
     * port: the scriptingMode property for the RTM config screen (a cycle button of these values, restart required);
     * see [save]
     */
    @JvmStatic
    val scriptingModeProperty: LegacyConfiguration.Property = config.getCategory(categoryModelLoading).get("scriptingMode")!!
        .setValidValues(arrayOf(ScriptingMode.defaultConfigValue, "use-rtm-normal", "better-with-nashorn", "cache-with-sai"))
        .setRequiresMcRestart(true)

    /** port: writes config/fix-rtm.cfg (the config screen changed [scriptingModeProperty]) */
    @JvmStatic
    fun save() = config.save()

    val scriptingMode: ScriptingMode

    init {
        // port (dev): -Dfixrtm.scriptingMode=<value> overrides the value for this run (not saved), so A/B runs of the
        //  script runtimes share one config folder
        val modeStr = (System.getProperty("fixrtm.scriptingMode") ?: scriptingModeStr).lowercase()
        var scriptingMode = ScriptingMode.getByConfigValue(modeStr)
        if (scriptingMode == null) {
            if (modeStr == ScriptingMode.defaultConfigValue) {
                scriptingMode = ScriptingMode.default
            } else {
                Loggers.getLogger("Config").fatal("your scriptingMode is not valid so we use default.")
                scriptingMode = ScriptingMode.default
            }
        }
        this.scriptingMode = scriptingMode
    }

    @JvmField
    val useOurScripting = scriptingMode != ScriptingMode.UseRtmNormal

    @JvmField
    val reduceConstructModelLog = config.getBoolean(
        "reduceConstructModelLog", categoryModelLoading,
        true,
        "reduce 'Construct Model' and 'Registr resource' logs.")

    @JvmField
    val dummyModelPackEnabled = config.getBoolean(
        "dummyModelPackEnabled", categoryBetterRtm,
        true,
        "use dummy ModelPack generated by fixRTM for not loaded models")

    @JvmField
    val markerDistanceMoreRealPosition = config.getBoolean(
        "markerDistancesMoreRealPosition", categoryBetterRtm,
        true,
        "shows distance signs of marker at more real position")

    @JvmField
    val changeTestTrainTextureEnabled = config.getBoolean(
        "changeTestTrainTexture", categoryBetterRtm,
        true,
        "change texture for test train to make easy to identify test train and electric train")

    @JvmField
    val addModelPackInformationInAllCrashReports: Boolean
    init {
        val comment = "adds model pack information about all models in compressed format in all crash reports. " +
                "This may make your crash report very fat."
        val defaultValue = false

        val prop = config.get(categoryBetterRtm, "addModelPackInformationInAllCrashReports", false)
        // port: prop.languageKey (Forge config GUI only) has no counterpart here.
        // 1.12 behaviour kept: Forge does not read comments back from the file, so prop.comment is null after loading
        // and this option is reset to its default on every start.
        if (prop.comment == null || !prop.comment.endsWith("[default: $defaultValue]"))
            prop.set(defaultValue.toString())
        prop.comment = "$comment [default: $defaultValue]"
        addModelPackInformationInAllCrashReports = prop.getBoolean()
    }

    @JvmField
    val useThreadLocalProperties = config.getBoolean(
        "useThreadLocalProperties", categoryBetterRtm,
        true,
        "fix compatibility problem with CustomNPCs using ThreadLocalProperties. " +
                "ThreadLocalProperties is not stable enough so this fix is optional.")

    @JvmField
    val allowPlacingVehiclesOnProtectedRail = config.getBoolean(
        "allowPlacingVehiclesOnProtectedRail", categoryBetterRtm,
        true,
        "allow placing vehicles on protected rail")

    @JvmField
    val showRailLength = config.getBoolean(
        "showRailLength", categoryBetterRtm,
        true,
        "Show current length of rail at the center of path")

    @JvmField
    val mergeMarker = config.getBoolean(
        "mergeMarker", categoryBetterRtm,
        true,
        "Merge diagonal and axis aligned marker to one marker.\n" +
                "Actually, this just changes registered item in creative tab to merged marker.\n" +
                "Regardless this flag, both unmerged & merged marker item is exist.\n" +
                "You can change this flag regardless server setting.")

    @JvmField
    val actionPartsImprovements = config.getBoolean(
            "actionPartsImprovements", categoryBetterRtm,
            true,
            "Improvements for Action Parts. This includes:\n" +
                    "  - Deny clicking far action parts.")

    @JvmField
    val addAllowAllPermissionEnabled = config.getBoolean(
        "addAllowAllPermission", categoryBetterNgtLib,
        true,
        "adds a permission meaning all permissions are approved")

    @JvmField
    val addNegativePermissionEnabled = config.getBoolean(
        "addNegativePermission", categoryBetterNgtLib,
        true,
        "adds permissions to disallow some permission. this overrides op and 'fixrtm.all_permit'.")

    @JvmField
    val expandPlayableSoundCount = config.getBoolean(
        "expandPlayableSoundCount", categoryFixRTM,
        true,
        "expands the count of playable sound count at the same time. this may cause compatibility issue with Immersive Vehicles.")

    init {
        if (config.hasChanged()) {
            config.save()
        }
    }

    enum class ScriptingMode(vararg val configValues: String) {
        CacheWithSai("cache-with-sai", "cache-with-rhino"),
        BetterWithNashorn("better-with-nashorn"),
        UseRtmNormal("use-rtm-normal"),
        ;

        companion object {
            private val byConfigValue = values()
                .flatMap { it.configValues.map { k -> k to it } }
                .toMap()

            fun getByConfigValue(value: String) = byConfigValue[value]

            val default = UseRtmNormal

            const val defaultConfigValue = "use-default"
        }
    }

    enum class ModelPackLoadSpeed(val configValue: Int, val description: String) {
        UseOriginal(0, "Slowest; Use Original"),
        SingleThreaded(1, "Slow; Single thread"),
        MultiThreaded(2, "Faster; use one of third of your processor; Default"),
        WorkStealing(3, "Fastest; use all processors"),
        ;
        companion object {
            private val byValue = values().associateBy { it.configValue }
            fun byValue(value: Int) = byValue[value] ?: error("invalid or unsupported loading speed")
            fun minValue() = values().minByOrNull { it.configValue }!!.configValue
            fun maxValue() = values().maxByOrNull { it.configValue }!!.configValue
            fun computeComment() = values()
                .sortedBy { it.configValue }
                .joinToString("") { "${it.configValue}: ${it.description}\n" }
        }
    }
}

/**
 * port: the getters of Forge 1.12 `net.minecraftforge.common.config.Configuration` that MainConfig uses, with the
 * same comment suffixes, clamping and fallback rules, over [LegacyConfiguration] (same file format).
 */
internal class ForgeConfiguration(private val cfg: LegacyConfiguration) {
    init {
        cfg.load()
    }

    fun getCategory(name: String): LegacyConfiguration.Category = cfg.getCategory(name)

    fun get(category: String, key: String, defaultValue: Boolean): LegacyConfiguration.Property =
        cfg.get(category, key, defaultValue)

    fun getInt(name: String, category: String, defaultValue: Int, minValue: Int, maxValue: Int, comment: String): Int {
        val prop = cfg.get(category, name, defaultValue)
        prop.comment = "$comment [range: $minValue ~ $maxValue, default: $defaultValue]"
        // port (dev): -Dfixrtm.<name>=N overrides the value for this run (not saved), e.g. the load benchmark constructs
        // model sets in a fixed order with modelPackLoadSpeed=1 so two builds can be compared exactly
        Integer.getInteger("fixrtm.$name")?.let { return it }
        val value = prop.int
        return if (value < minValue) minValue else if (value > maxValue) maxValue else value
    }

    fun getBoolean(name: String, category: String, defaultValue: Boolean, comment: String): Boolean {
        val prop = cfg.get(category, name, defaultValue)
        prop.comment = "$comment [default: $defaultValue]"
        return prop.boolean
    }

    fun getString(name: String, category: String, defaultValue: String, comment: String): String {
        val prop = cfg.get(category, name, defaultValue)
        prop.comment = "$comment [default: $defaultValue]"
        return prop.string
    }

    /**
     * Forge saved when a property was created or changed (always on the first start: the properties are new).
     * port: LegacyConfiguration does not track changes; saving an unchanged config writes the same text again.
     */
    fun hasChanged(): Boolean = true

    fun save() = cfg.save()
}
