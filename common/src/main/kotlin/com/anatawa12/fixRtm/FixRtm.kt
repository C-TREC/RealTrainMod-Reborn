/// Copyright (c) 2019 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm


import com.anatawa12.fixRtm.asm.config.MainConfig
import com.anatawa12.fixRtm.crash.RTMAllModelPackInfoCrashCallable
import com.anatawa12.fixRtm.crash.RTMSmallModelPackInfoCrashCallable
import com.anatawa12.fixRtm.io.FIXFileLoader
import tw.com.c_trec.rtmr.fixrtm.scripting.loadFIXScriptUtil
import com.anatawa12.fixRtm.scripting.nashorn.CompiledImportedScriptCache
import com.anatawa12.fixRtm.scripting.sai.ExecutedScriptCache
import tw.com.c_trec.rtmr.fixrtm.utils.ICrashCallable
import com.anatawa12.fixRtm.utils.ThreadLocalProperties
import net.fabricmc.api.EnvType
import net.fabricmc.api.Environment
import tw.com.c_trec.rtmr.platform.event.ServerPlayConnectionEvents
import dev.architectury.networking.NetworkManager
import dev.architectury.platform.Platform
import net.minecraft.ChatFormatting
import net.minecraft.CrashReport
import net.minecraft.ReportedException
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import java.util.concurrent.atomic.AtomicReference

/**
 * fixRTM's `@Mod` object. Here: the Forge lifecycle events are plain methods called by RTMCore / RTMClient in the
 * 1.12 order (fixRTM depends on RTM, so its preInit runs after RTM's; construction runs before every preInit).
 */
object FixRtm {
    const val MODID = "fix-rtm"

    /** 1.12: the version from mcmod.info; here: the version of this mod */
    val VERSION: String
        get() = Platform.getOptionalMod("rtm").map { it.version }.orElse("")

    private var crashCallableRegistered = false

    /**
     * the crash callable registered in [construct] (here: read by tw.com.c_trec.rtmr.mixin.fixrtm.CrashReportMixin).
     * Which of the two it is follows the option, so the config screen can change it for the next report.
     */
    @JvmStatic
    val crashCallable: ICrashCallable?
        get() = when {
            !crashCallableRegistered -> null
            MainConfig.addModelPackInformationInAllCrashReports -> RTMAllModelPackInfoCrashCallable
            else -> RTMSmallModelPackInfoCrashCallable
        }

    private var constructed = false

    /** 1.12 `@Mod.EventHandler construct(FMLConstructionEvent)` */
    fun construct() {
        if (constructed) return
        constructed = true
        FIXFileLoader.load() // init
        // ImageIO.scanForPlugins() loaded the bundled webp-imageio; not bundled (no pack uses .webp), see PORTING.md
        crashCallableRegistered = true
        if (MainConfig.useThreadLocalProperties)
            System.setProperties(ThreadLocalProperties().apply { putAll(System.getProperties()) })
        // Launch.classLoader.addClassLoaderExclusion("jdk.nashorn.") - no launchwrapper on Fabric
        when (MainConfig.scriptingMode) {
            MainConfig.ScriptingMode.CacheWithSai -> {
                loadFIXScriptUtil()// init
                ExecutedScriptCache.load()// init
            }
            MainConfig.ScriptingMode.BetterWithNashorn -> {
                CompiledImportedScriptCache.load() // load
            }
            MainConfig.ScriptingMode.UseRtmNormal -> {
                // nop
            }
        }
    }

    /** 1.12 `@Mod.EventHandler preInit` + the registry events (common side) */
    fun preInit() {
        // DummyModelPackManager.registerDummyClass(...) x15: in DummyModelPackManager's initializer (same set)
        DummyModelPackManager.javaClass
        // MinecraftForge.EVENT_BUS.register(ThreadUtil): tick hooks in RTMCore / RTMClient
        // NetworkHandler.init(): RTMCore; NetworkRegistry.registerGuiHandler(this, GuiHandler()): RTMCore
        // PermissionManager.registerBuiltinPermissions(): called by RTMCore registerBlock / registerItem
        // (RegistryEvent.Register)
        TestBlock.register()
        // onPlayerLoggedIn (PlayerEvent.PlayerLoggedInEvent)
        ServerPlayConnectionEvents.JOIN.register { handler, _, _ -> onPlayerLoggedIn(handler.player) }
    }

    /** 1.12 preInit (client part), `init` (client: registerGenerators) and `registerModel` (ModelRegistryEvent) */
    @Environment(EnvType.CLIENT)
    fun initClient() {
        // expandPlayableSoundCount: tw.com.c_trec.rtmr.mixin.fixrtm.client.SoundLibraryMixin (SoundSystemConfig in 1.12)
        registerGenerators()
        TestBlock.registerRenderer()
        // DummyModelObject.init(): nothing to set up (here: textures are bound by location)
    }

    private val thrownMarker = CrashReport("", Throwable())
    private val crashReportHolder = AtomicReference<CrashReport?>(null)

    fun reportCrash(report: CrashReport) {
        // fail if after crashing other thread
        crashReportHolder.compareAndSet(null, report)
    }

    /** was a Forge TickEvent.ServerTickEvent subscriber; called from Fabric ServerTickEvents by RTMCore. */
    fun onServerTick() {
        val report = crashReportHolder.get()
        if (report === null) return
        if (report === thrownMarker) return
        crashReportHolder.set(thrownMarker)
        throw ReportedException(report)
    }

    @Environment(EnvType.CLIENT)
    fun registerGenerators() {
        // 1.12 added GeneratedResourcePack to Minecraft.defaultResourcePacks; the generated files are served by
        //  tw.com.c_trec.rtmr.compat.pack.RTMPackResources (see GeneratedResourcePack.getGeneratedFile)
        com.anatawa12.fixRtm.rtm.modelpack.modelset.dummies.GeneratedResourcePack.registerTestTrainTexture()
    }
    //assets/rtm/models/item/item_train_127.json
    //                       item_train_fixrtm_test

    /** 1.12 `onPlayerLoggedIn` */
    private fun onPlayerLoggedIn(player: net.minecraft.server.level.ServerPlayer) {
        if (!player.hasFixRTM) {
            player.sendSystemMessage(Component.literal("In this server, fixRTM is enabled. " +
                    "It's recommended to use fixRTM even on client.")
                .withStyle(ChatFormatting.YELLOW))
        }
    }

    /** the channel of [com.anatawa12.fixRtm.network.NetworkHandler] (SimpleNetworkWrapper "fix-rtm") */
    internal val networkChannel = ResourceLocation(MODID, "main")

    internal fun canSendFixRtm(player: net.minecraft.server.level.ServerPlayer) =
        NetworkManager.canPlayerReceive(player, networkChannel)
}
