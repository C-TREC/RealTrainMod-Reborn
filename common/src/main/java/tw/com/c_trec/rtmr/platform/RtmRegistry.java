package tw.com.c_trec.rtmr.platform;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

/**
 * Every RTM registry entry goes through here: registered at once, in call order (Registry#register, as the 1.20.4
 * port and 1.12 GameRegistry did), on Fabric and on Forge. The objects are created by the caller (RTM keeps them in
 * public static fields that pack scripts read).
 */
public final class RtmRegistry {
    private RtmRegistry() {
    }

    public static <T, E extends T> E register(ResourceKey<Registry<T>> registry, ResourceLocation id, E entry) {
        @SuppressWarnings("unchecked")
        Registry<T> r = (Registry<T>) net.minecraft.core.registries.BuiltInRegistries.REGISTRY.get(registry.location());
        if (r == null) {
            throw new IllegalArgumentException("no registry " + registry);
        }
        // at once, in call order (Architectury's Fabric registrar does the same); RTM's init uses the entries right away
        // (item stacks for its recipes, Block#asItem, ...). Forge: into the Forge registry (Forge locks vanilla's
        // Registry#register), kept open during the RTM init by the loader glue (tw.com.c_trec.rtmr.forge.RTMForge), as Forge did
        // for 1.12 GameRegistry registrations in preInit.
        RtmPlatform.register(r, id, entry);
        return entry;
    }

    /**
     * vanilla Items#registerBlock: the block's item under the block's id, and Item.BY_BLOCK (Block#asItem). Forge fills
     * BY_BLOCK itself when the item is registered (its BlockItem#getBlock needs the block registered first).
     */
    public static <E extends net.minecraft.world.item.BlockItem> E registerBlockItem(ResourceLocation blockId, E item) {
        register(net.minecraft.core.registries.Registries.ITEM, blockId, item);
        if (!dev.architectury.platform.Platform.isForge()) {
            item.registerBlocks(net.minecraft.world.item.Item.BY_BLOCK, item);
        }
        return item;
    }
}
