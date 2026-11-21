package tw.com.c_trec.rtmr.entity.util;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

import java.util.UUID;

@Environment(EnvType.CLIENT)
final class ClientEntityLookup {
    private ClientEntityLookup() {
    }

    static Entity findLoaded(Level world, UUID uuid) {
        if (world instanceof ClientLevel) {
            for (Entity entity : ((ClientLevel) world).entitiesForRendering()) {
                if (uuid.equals(entity.getUUID())) {
                    return entity;
                }
            }
        }
        return null;
    }
}
