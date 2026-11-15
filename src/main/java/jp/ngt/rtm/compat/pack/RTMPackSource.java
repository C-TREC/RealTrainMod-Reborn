package jp.ngt.rtm.compat.pack;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;

import java.util.function.Consumer;

/** Adds {@link RTMPackResources} as an always-enabled client resource pack. */
@Environment(EnvType.CLIENT)
public final class RTMPackSource {
    private static RTMPackResources resources;

    private RTMPackSource() {
    }

    public static synchronized RTMPackResources resources() {
        if (resources == null) {
            resources = new RTMPackResources();
        }
        return resources;
    }

    /**
     * port (pack manager): builds the bridge again from the current pack list (after FIXFileLoader#rescan); the next
     * resource reload uses it.
     *
     * @return the previous bridge (null if none was built yet)
     */
    public static synchronized RTMPackResources rebuild() {
        RTMPackResources old = resources;
        resources = new RTMPackResources();
        return old;
    }

    public static void addTo(Consumer<Pack> consumer) {
        Pack.ResourcesSupplier supplier = new Pack.ResourcesSupplier() {
            @Override
            public PackResources openPrimary(String id) {
                return resources();
            }

            @Override
            public PackResources openFull(String id, Pack.Info info) {
                return resources();
            }
        };
        Pack pack = Pack.readMetaAndCreate(RTMPackResources.ID, Component.literal("RTM add-on packs"), true, supplier,
                PackType.CLIENT_RESOURCES, Pack.Position.TOP, PackSource.BUILT_IN);
        if (pack != null) {
            consumer.accept(pack);
        }
    }
}
