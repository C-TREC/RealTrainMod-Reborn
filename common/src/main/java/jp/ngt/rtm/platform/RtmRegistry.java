package jp.ngt.rtm.platform;

import com.google.common.base.Suppliers;
import dev.architectury.registry.registries.RegistrarManager;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Supplier;

/**
 * Every RTM registry entry goes through here (Architectury Registrar). Fabric registers at once, in call order, as
 * Registry#register did; Forge (phase 2) collects the entries for its RegisterEvent. The objects are created by the
 * caller (RTM keeps them in public static fields that pack scripts read).
 */
public final class RtmRegistry {
    private static final Supplier<RegistrarManager> MANAGER = Suppliers.memoize(() -> RegistrarManager.get("rtm"));

    private RtmRegistry() {
    }

    public static <T, E extends T> E register(ResourceKey<Registry<T>> registry, ResourceLocation id, E entry) {
        MANAGER.get().get(registry).register(id, () -> entry);
        return entry;
    }
}
