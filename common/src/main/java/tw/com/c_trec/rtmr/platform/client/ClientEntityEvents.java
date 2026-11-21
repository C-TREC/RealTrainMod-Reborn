package tw.com.c_trec.rtmr.platform.client;

import tw.com.c_trec.rtmr.platform.PlatformEvent;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;

/** an entity was loaded into a client level (Fabric: ClientEntityEvents.ENTITY_LOAD) */
@Environment(EnvType.CLIENT)
public final class ClientEntityEvents {
    public static final PlatformEvent<Load> ENTITY_LOAD = new PlatformEvent<>();

    private ClientEntityEvents() {
    }

    @FunctionalInterface
    public interface Load {
        void onLoad(Entity entity, ClientLevel world);
    }
}
