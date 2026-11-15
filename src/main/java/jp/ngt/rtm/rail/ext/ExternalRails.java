package jp.ngt.rtm.rail.ext;

import jp.ngt.rtm.RTMCore;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;

/**
 * port addition: the one {@link ExternalRailProvider} of this run. Exactly one provider can be registered: the
 * hooks are fallbacks with a defined order against the RTM lookup, and two providers answering for the same spot
 * would need an order between them that nothing defines. A second registration is refused (logged, returns false).
 * <p>
 * The hot paths (EntityBogie#getRail every tick) read {@link #provider()} once and take the unchanged RTM path when
 * it is null: one static volatile read, no other cost without an add-on.
 */
public final class ExternalRails {
    /** fabric.mod.json entrypoint key of {@link RailExtensionInitializer}s */
    public static final String ENTRYPOINT = "rtm:rail_ext";

    private static volatile ExternalRailProvider provider;
    private static String providerOwner;

    private ExternalRails() {
    }

    /** the registered provider, null without one */
    public static ExternalRailProvider provider() {
        return provider;
    }

    /** registers the provider of this run; false (and logged) when one is already registered */
    public static synchronized boolean register(String owner, ExternalRailProvider p) {
        if (p == null) {
            throw new NullPointerException("provider");
        }
        if (provider != null) {
            RTMCore.LOGGER.error("[RTM] external rail provider of {} refused: {} already registered one", owner, providerOwner);
            return false;
        }
        providerOwner = owner;
        provider = p;
        return true;
    }

    /** RTMCore#onInitialize: runs the add-ons' {@value #ENTRYPOINT} entrypoints (in mod load order) */
    public static void initEntrypoints() {
        for (EntrypointContainer<RailExtensionInitializer> c : FabricLoader.getInstance()
                .getEntrypointContainers(ENTRYPOINT, RailExtensionInitializer.class)) {
            c.getEntrypoint().onInitializeRailExtension();
        }
    }
}
