package tw.com.c_trec.rtmr.platform.event;

import tw.com.c_trec.rtmr.platform.PlatformEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

/** an entity was loaded into / unloaded from a server level (Fabric: ServerEntityEvents) */
public final class ServerEntityEvents {
    public static final PlatformEvent<Load> ENTITY_LOAD = new PlatformEvent<>();
    public static final PlatformEvent<Unload> ENTITY_UNLOAD = new PlatformEvent<>();

    private ServerEntityEvents() {
    }

    @FunctionalInterface
    public interface Load {
        void onLoad(Entity entity, ServerLevel world);
    }

    @FunctionalInterface
    public interface Unload {
        void onUnload(Entity entity, ServerLevel world);
    }
}
