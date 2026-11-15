package jp.ngt.rtm.rail.ext;

/**
 * port addition: entrypoint {@value ExternalRails#ENTRYPOINT} of an add-on mod's fabric.mod.json. RTM calls it once
 * from its own main initializer (RTMCore#onInitialize), after RTM's blocks, items, entities and commands are set up
 * and before the pack commands are registered, on the main thread. The add-on registers its
 * {@link ExternalRailProvider} there ({@link ExternalRails#register}) and its own events / commands.
 */
@FunctionalInterface
public interface RailExtensionInitializer {
    void onInitializeRailExtension();
}
