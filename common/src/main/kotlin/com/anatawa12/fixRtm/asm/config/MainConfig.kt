/// Copyright (c) 2020 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.asm.config

import com.anatawa12.fixRtm.Loggers
import tw.com.c_trec.rtmr.compat.config.LegacyConfiguration
import dev.architectury.platform.Platform
import java.util.Collections

object MainConfig {
    // Loader.instance().configDir -> the Fabric config dir (same "config/fix-rtm.cfg");
    //  Forge Configuration -> ForgeConfiguration below over LegacyConfiguration (same file format)
    private val configFile = Platform.getConfigFolder().resolve("fix-rtm.cfg").toFile()
    private val config = ForgeConfiguration(LegacyConfiguration(configFile))

    private const val categoryFixRTM = "fixrtm"
    private const val categoryModelLoading = "model_loading"
    private const val categoryBetterRtm = "better_rtm"
    private const val categoryBetterNgtLib = "better_ngtlib"

    /** the rows of the RTM config screen, in the order of this file */
    private val screenProperties = ArrayList<LegacyConfiguration.Property>()

    /** each takes the value of an option that can change while the game runs from its property */
    private val rereads = ArrayList<() -> Unit>()

    /** an option the config screen changes while the game runs: [set] gets the new value in [applyScreenChanges] */
    private fun liveBoolean(name: String, category: String, defaultValue: Boolean, comment: String, set: (Boolean) -> Unit): Boolean {
        val prop = config.booleanProperty(name, category, defaultValue, comment)
        screenProperties += prop
        rereads += { set(prop.boolean) }
        return prop.boolean
    }

    /** an option that is only used while the game starts: the config screen marks it as needing a restart */
    private fun startupBoolean(name: String, category: String, defaultValue: Boolean, comment: String): Boolean {
        val prop = config.booleanProperty(name, category, defaultValue, comment).setRequiresMcRestart(true)
        screenProperties += prop
        return prop.boolean
    }

    /** used by the next load of the model packs (ExModelPackConstructThread keeps the value it starts with) */
    @JvmField
    @Volatile
    var modelPackLoadSpeed: ModelPackLoadSpeed

    init {
        val modelPackLoadSpeedProp = config.intProperty(
            "modelPackLoadSpeed", categoryModelLoading,
            // default MultiThreaded (1.12 fixRTM: WorkStealing = every logical processor,
            // which made the PC sluggish while loading). Only a new or missing key gets it; a saved value is kept.
            ModelPackLoadSpeed.MultiThreaded.configValue,
            ModelPackLoadSpeed.minValue(),
            ModelPackLoadSpeed.maxValue(),
            ModelPackLoadSpeed.computeComment())
            .setValidValues(ModelPackLoadSpeed.configValues())
        val read = {
            ModelPackLoadSpeed.byValue(config.intValue(modelPackLoadSpeedProp,
                ModelPackLoadSpeed.minValue(), ModelPackLoadSpeed.maxValue()))
        }
        val modelPackLoadSpeedAtStart = read()

        val multiThreadConstructEnabledProp = config.getCategory(categoryModelLoading).remove("multiThreadConstructEnabled")
        if (multiThreadConstructEnabledProp != null) {
            @Suppress("SimplifyBooleanWithConstants")
            if (multiThreadConstructEnabledProp.getBoolean() == false) {
                config.getCategory(categoryModelLoading)
                    .get("modelPackLoadSpeed")!!
                    .set(ModelPackLoadSpeed.UseOriginal.configValue.toString())
            }
        }

        modelPackLoadSpeed = modelPackLoadSpeedAtStart
        screenProperties += modelPackLoadSpeedProp
        rereads += { modelPackLoadSpeed = read() }
    }

    @JvmField
    val multiThreadModelConstructEnabled = config.getBoolean(
        "multiThreadConstructEnabled", categoryModelLoading,
        true,
        "constructs models using a thread with a number of logical cores")

    @JvmField
    @Volatile
    var cachedPolygonModel: Boolean = liveBoolean(
        "cachedPolygonModelEnabled", categoryModelLoading,
        true,
        "caches obj, mqo model.") { cachedPolygonModel = it }

    private val scriptingModeStr = config.getString(
        "scriptingMode", categoryModelLoading,
        "use-default",
        "scripting mode. the value is one of the list below:\n" +
                "cache-with-sai      : the fastest mode but not stable. some script may make error.\n" +
                "better-with-nashorn : same runtime as RTM but a little faster than RTM.\n" +
                "use-rtm-normal      : same as RTM. this is the slowest mode.\n" +
                "use-default         : use default mode. currently ${ScriptingMode.default.configValues[0]}.\n" +
                // RTMR notes (restart; how the modes compare, PORTING.md "腳本模式 sai")
                "cache-with-rhino is another name of cache-with-sai. Takes effect after restarting the game.\n" +
                "In RTMR: better-with-nashorn and cache-with-sai use less memory and load packs faster than use-rtm-normal;\n" +
                "cache-with-sai (scripts compiled to Java classes, cached in fixrtm-cache/script-compiled-class) runs\n" +
                "drawing scripts 2 to 3 times slower than Nashorn. Failing scripts are reported in the log and skipped.\n")

    init {
        // on the config screen: a cycle button of these values; the script caches of a mode are loaded at start-up
        screenProperties += config.getCategory(categoryModelLoading).get("scriptingMode")!!
            .setValidValues(arrayOf(ScriptingMode.defaultConfigValue, "use-rtm-normal", "better-with-nashorn", "cache-with-sai"))
            .setRequiresMcRestart(true)
    }

    val scriptingMode: ScriptingMode

    init {
        // -Dfixrtm.scriptingMode=<value> overrides the value for this run (not saved), so A/B runs of the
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
    @Volatile
    var reduceConstructModelLog: Boolean = liveBoolean(
        "reduceConstructModelLog", categoryModelLoading,
        true,
        "reduce 'Construct Model' and 'Registr resource' logs.") { reduceConstructModelLog = it }

    @JvmField
    @Volatile
    var dummyModelPackEnabled: Boolean = liveBoolean(
        "dummyModelPackEnabled", categoryBetterRtm,
        true,
        "use dummy ModelPack generated by fixRTM for not loaded models") { dummyModelPackEnabled = it }

    @JvmField
    @Volatile
    var markerDistanceMoreRealPosition: Boolean = liveBoolean(
        "markerDistancesMoreRealPosition", categoryBetterRtm,
        true,
        "shows distance signs of marker at more real position") { markerDistanceMoreRealPosition = it }

    @JvmField
    @Volatile
    var changeTestTrainTextureEnabled: Boolean = liveBoolean(
        "changeTestTrainTexture", categoryBetterRtm,
        true,
        "change texture for test train to make easy to identify test train and electric train") { changeTestTrainTextureEnabled = it }

    @JvmField
    @Volatile
    var addModelPackInformationInAllCrashReports: Boolean
    init {
        val comment = "adds model pack information about all models in compressed format in all crash reports. " +
                "This may make your crash report very fat."
        val defaultValue = false

        val prop = config.get(categoryBetterRtm, "addModelPackInformationInAllCrashReports", false)
        // prop.languageKey (Forge config GUI only) has no counterpart here.
        // 1.12 behaviour kept: Forge does not read comments back from the file, so prop.comment is null after loading
        // and this option is reset to its default on every start.
        if (prop.comment == null || !prop.comment.endsWith("[default: $defaultValue]"))
            prop.set(defaultValue.toString())
        prop.comment = "$comment [default: $defaultValue]"
        addModelPackInformationInAllCrashReports = prop.getBoolean()
        screenProperties += prop
        rereads += { addModelPackInformationInAllCrashReports = prop.getBoolean() }
    }

    @JvmField
    val useThreadLocalProperties = startupBoolean(
        "useThreadLocalProperties", categoryBetterRtm,
        true,
        "fix compatibility problem with CustomNPCs using ThreadLocalProperties. " +
                "ThreadLocalProperties is not stable enough so this fix is optional.")

    @JvmField
    @Volatile
    var allowPlacingVehiclesOnProtectedRail: Boolean = liveBoolean(
        "allowPlacingVehiclesOnProtectedRail", categoryBetterRtm,
        true,
        "allow placing vehicles on protected rail") { allowPlacingVehiclesOnProtectedRail = it }

    @JvmField
    @Volatile
    var showRailLength: Boolean = liveBoolean(
        "showRailLength", categoryBetterRtm,
        true,
        "Show current length of rail at the center of path") { showRailLength = it }

    @JvmField
    @Volatile
    var mergeMarker: Boolean = liveBoolean(
        "mergeMarker", categoryBetterRtm,
        true,
        "Merge diagonal and axis aligned marker to one marker.\n" +
                "Actually, this just changes registered item in creative tab to merged marker.\n" +
                "Regardless this flag, both unmerged & merged marker item is exist.\n" +
                "You can change this flag regardless server setting.") { mergeMarker = it }

    @JvmField
    @Volatile
    var actionPartsImprovements: Boolean = liveBoolean(
            "actionPartsImprovements", categoryBetterRtm,
            true,
            "Improvements for Action Parts. This includes:\n" +
                    "  - Deny clicking far action parts.") { actionPartsImprovements = it }

    @JvmField
    @Volatile
    var addAllowAllPermissionEnabled: Boolean = liveBoolean(
        "addAllowAllPermission", categoryBetterNgtLib,
        true,
        "adds a permission meaning all permissions are approved") { addAllowAllPermissionEnabled = it }

    @JvmField
    @Volatile
    var addNegativePermissionEnabled: Boolean = liveBoolean(
        "addNegativePermission", categoryBetterNgtLib,
        true,
        "adds permissions to disallow some permission. this overrides op and 'fixrtm.all_permit'.") { addNegativePermissionEnabled = it }

    @JvmField
    @Volatile
    var expandPlayableSoundCount: Boolean = liveBoolean(
        "expandPlayableSoundCount", categoryFixRTM,
        true,
        "expands the count of playable sound count at the same time. this may cause compatibility issue with Immersive Vehicles.") { expandPlayableSoundCount = it }

    init {
        if (config.hasChanged()) {
            config.save()
        }
    }

    /** the options of config/fix-rtm.cfg as rows of the RTM config screen */
    @JvmStatic
    fun configScreenRows(): List<LegacyConfiguration.Property> = Collections.unmodifiableList(screenProperties)

    /**
     * Done on the config screen: writes config/fix-rtm.cfg, and the options that are not only used while the game
     * starts take their new values
     */
    @JvmStatic
    fun applyScreenChanges() {
        rereads.forEach { it() }
        config.save()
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

            // the same Nashorn as RTM's own mode, with one engine per thread in place of one per script: every
            //  script still gets its own global, and a script that many models share is compiled once
            val default = BetterWithNashorn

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
            fun configValues() = values().map { it.configValue }.sorted().map { it.toString() }.toTypedArray()
            fun computeComment() = values()
                .sortedBy { it.configValue }
                .joinToString("") { "${it.configValue}: ${it.description}\n" }
        }
    }
}

/**
 * the getters of Forge 1.12 `net.minecraftforge.common.config.Configuration` that MainConfig uses, with the
 * same comment suffixes, clamping and fallback rules, over [LegacyConfiguration] (same file format).
 */
internal class ForgeConfiguration(private val cfg: LegacyConfiguration) {
    init {
        cfg.load()
    }

    fun getCategory(name: String): LegacyConfiguration.Category = cfg.getCategory(name)

    fun get(category: String, key: String, defaultValue: Boolean): LegacyConfiguration.Property =
        cfg.get(category, key, defaultValue)

    /** the property of Forge's getInt; its value is read with [intValue] */
    fun intProperty(name: String, category: String, defaultValue: Int, minValue: Int, maxValue: Int, comment: String): LegacyConfiguration.Property {
        val prop = cfg.get(category, name, defaultValue)
        prop.comment = "$comment [range: $minValue ~ $maxValue, default: $defaultValue]"
        return prop
    }

    fun intValue(prop: LegacyConfiguration.Property, minValue: Int, maxValue: Int): Int {
        // -Dfixrtm.<name>=N overrides the value for this run (not saved), e.g. modelPackLoadSpeed=1 constructs
        // model sets in a fixed order so that two builds can be compared exactly
        Integer.getInteger("fixrtm.${prop.name}")?.let { return it }
        val value = prop.int
        return if (value < minValue) minValue else if (value > maxValue) maxValue else value
    }

    /** the property of Forge's getBoolean */
    fun booleanProperty(name: String, category: String, defaultValue: Boolean, comment: String): LegacyConfiguration.Property {
        val prop = cfg.get(category, name, defaultValue)
        prop.comment = "$comment [default: $defaultValue]"
        return prop
    }

    fun getBoolean(name: String, category: String, defaultValue: Boolean, comment: String): Boolean =
        booleanProperty(name, category, defaultValue, comment).boolean

    fun getString(name: String, category: String, defaultValue: String, comment: String): String {
        val prop = cfg.get(category, name, defaultValue)
        prop.comment = "$comment [default: $defaultValue]"
        return prop.string
    }

    /**
     * Forge saved when a property was created or changed (always on the first start: the properties are new).
     * LegacyConfiguration does not track changes; saving an unchanged config writes the same text again.
     */
    fun hasChanged(): Boolean = true

    fun save() = cfg.save()
}
