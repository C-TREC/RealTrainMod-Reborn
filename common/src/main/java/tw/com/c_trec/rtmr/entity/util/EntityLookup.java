package tw.com.c_trec.rtmr.entity.util;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

import java.util.UUID;

/**
 * port: 1.12 code searched {@code world.loadedEntityList} for an entity; 1.20 keeps loaded entities in the level
 * entity storage (server: by UUID; client: the rendered entity list).
 */
public final class EntityLookup {
    private EntityLookup() {
    }

    public static Entity findLoaded(Level world, UUID uuid) {
        if (world instanceof ServerLevel) {
            return ((ServerLevel) world).getEntity(uuid);
        } else if (world != null && world.isClientSide) {
            return ClientEntityLookup.findLoaded(world, uuid);
        }
        return null;
    }
}
