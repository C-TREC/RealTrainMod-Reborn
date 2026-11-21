package tw.com.c_trec.rtmr.forge;

import dev.architectury.platform.forge.EventBuses;
import tw.com.c_trec.rtmr.platform.forge.ForgePlatformEvents;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

/**
 * Forge mod "rtm". Runs the common initializers in the order of the Fabric "main" entrypoint (RTMCore, RTMConfig, MCTE,
 * AppleExtended AppleLib), then on the client the "client" ones (RTMForgeClient), as tw.com.c_trec.rtmr.fabric.RTMFabric /
 * RTMFabricClient do. Registry entries go through Architectury (DeferredRegister: Forge's RegisterEvent).
 */
@Mod("rtm")
public final class RTMForge {
    public RTMForge() {
        // Architectury needs the mod bus before any of its registries / events are used
        EventBuses.registerModEventBus("rtm", FMLJavaModLoadingContext.get().getModEventBus());
        ForgeFluids.register(FMLJavaModLoadingContext.get().getModEventBus());
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> RTMForgeClient::registerConfigScreen);
        // Fabric runs the "main" entrypoints of all mods one after another on the game's main thread, then the "client"
        // ones the same way; FML constructs the mods in parallel on worker threads. The RTM init therefore runs as
        // FMLConstructModEvent work: on the main thread once every mod is constructed, before the register events.
        net.minecraftforge.fml.ModContainer container = net.minecraftforge.fml.ModLoadingContext.get().getActiveContainer();
        FMLJavaModLoadingContext.get().getModEventBus().addListener((net.minecraftforge.fml.event.lifecycle.FMLConstructModEvent e) -> e.enqueueWork(() -> {
            net.minecraftforge.fml.ModLoadingContext.get().setActiveContainer(container);
            try {
                init();
            } finally {
                net.minecraftforge.fml.ModLoadingContext.get().setActiveContainer(null);
            }
        }));
    }

    private static void init() {
        tw.com.c_trec.rtmr.devtest.DevExitGuard.start();
        ForgePlatformEvents.register();
        // RTM creates and registers its blocks / items / entity types / ... during its init and uses them right away
        // (recipes, Block#asItem, pack script fields), as in 1.12 (GameRegistry in preInit) and on Fabric: the registries
        // are opened for the RTM init (tw.com.c_trec.rtmr.platform.RtmRegistry registers at once) and closed again after it.
        Runnable closeRegistries = openRegistries();
        try {
            new jp.ngt.rtm.RTMCore().onInitialize();
            new jp.ngt.rtm.RTMConfig().onInitialize();
            new jp.ngt.mcte.MCTE().onInitialize();
            new jp.apple.appleextended.AppleLib().onInitialize();
        } catch (Throwable t) {
            jp.ngt.rtm.RTMCore.LOGGER.error("RTM init failed", t);
            throw t;
        } finally {
            closeRegistries.run();
        }
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> RTMForgeClient::init);
        // dev-only: runServer -PrtmAll -> the first step of the self-test chain (the later ones: DevExitGuard)
        tw.com.c_trec.rtmr.devtest.DevServerChain.begin();
    }

    /** unfreezes the vanilla registries (Forge registry + vanilla wrapper); the result freezes them again */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Runnable openRegistries() {
        java.util.List<Runnable> close = new java.util.ArrayList<>();
        for (net.minecraft.core.Registry<?> r : net.minecraft.core.registries.BuiltInRegistries.REGISTRY) {
            net.minecraft.resources.ResourceLocation key = ((net.minecraft.core.Registry) net.minecraft.core.registries.BuiltInRegistries.REGISTRY).getKey(r);
            net.minecraftforge.registries.ForgeRegistry<?> fr = key == null ? null : net.minecraftforge.registries.RegistryManager.ACTIVE.getRegistry(key);
            if (fr != null && fr.isLocked()) {
                fr.unfreeze();
                close.add(fr::freeze);
            }
            if (r instanceof net.minecraft.core.MappedRegistry<?> m) {
                m.unfreeze();
                close.add(() -> {
                    try {
                        m.freeze();
                    } catch (IllegalStateException e) {
                        jp.ngt.rtm.RTMCore.LOGGER.error("[forge] {}: unregistered intrusive holders {}", key, unregisteredHolders(m));
                        throw e;
                    }
                });
            }
        }
        return () -> close.forEach(Runnable::run);
    }

    private static String unregisteredHolders(net.minecraft.core.MappedRegistry<?> m) {
        try {
            for (Class<?> c = m.getClass(); c != null; c = c.getSuperclass()) {
                for (java.lang.reflect.Field f : c.getDeclaredFields()) {
                    if (f.getName().equals("unregisteredIntrusiveHolders")) {
                        f.setAccessible(true);
                        Object map = f.get(m);
                        if (map instanceof java.util.Map<?, ?> mm) {
                            StringBuilder sb = new StringBuilder();
                            mm.keySet().forEach(k -> sb.append(k.getClass().getName()).append(' '));
                            return sb.toString();
                        }
                    }
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            return e.toString();
        }
        return "?";
    }
}
