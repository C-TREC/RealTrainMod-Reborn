package tw.com.c_trec.rtmr.compat.pack;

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
        // 1.20.1: one open(id) (1.20.3 split it into openPrimary / openFull, both returned the bridge)
        Pack.ResourcesSupplier supplier = id -> resources();
        Pack pack = Pack.readMetaAndCreate(RTMPackResources.ID, Component.literal("RTM add-on packs"), true, supplier,
                PackType.CLIENT_RESOURCES, Pack.Position.TOP, PackSource.BUILT_IN);
        if (pack != null) {
            consumer.accept(pack);
        }
    }
}
