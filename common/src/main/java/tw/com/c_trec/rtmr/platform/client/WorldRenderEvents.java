package tw.com.c_trec.rtmr.platform.client;

import tw.com.c_trec.rtmr.platform.PlatformEvent;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/**
 * Points of LevelRenderer#renderLevel (Fabric: the WorldRenderEvents of the same names, which the 1.20.4 port used;
 * Forge in phase 2: RenderLevelStageEvent stages at the same places).
 */
@Environment(EnvType.CLIENT)
public final class WorldRenderEvents {
    /** before anything of the level is drawn */
    public static final PlatformEvent<Listener> START = new PlatformEvent<>();
    /** after the camera / frustum setup, before the terrain */
    public static final PlatformEvent<Listener> AFTER_SETUP = new PlatformEvent<>();
    /** after the entities and block entities */
    public static final PlatformEvent<Listener> AFTER_ENTITIES = new PlatformEvent<>();
    /** after the translucent terrain and particles */
    public static final PlatformEvent<Listener> AFTER_TRANSLUCENT = new PlatformEvent<>();
    /** after the level, before the clouds / weather end (Fabric LAST) */
    public static final PlatformEvent<Listener> LAST = new PlatformEvent<>();
    /** at the end of renderLevel */
    public static final PlatformEvent<Listener> END = new PlatformEvent<>();

    private WorldRenderEvents() {
    }

    @FunctionalInterface
    public interface Listener {
        void onRender(WorldRenderContext context);
    }
}
