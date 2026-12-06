package tw.com.c_trec.rtmr.compat.script.shim;

import net.minecraft.world.level.Level;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 1.12 / 1.7.10 World#provider for pack scripts: the dimension number (overworld 0, nether -1, end 1; another
 * dimension gets a number from its name), whether it has sky light, and the Forge weather renderer.
 */
public final class LegacyWorldProvider {
    /** 1.7.10 WorldProvider#dimensionId */
    public final int dimensionId;
    public final int field_76574_g;
    /** 1.7.10 WorldProvider#hasNoSky */
    public final boolean hasNoSky;
    public final boolean field_76576_e;
    private final String name;
    private final Level level;

    /**
     * per world: the Forge weather renderer a script set (an IRenderHandler: LegacyRenderHandler) that draws rain and
     * snow in place of vanilla (LegacyWeatherRender). 1.12 kept it in the world's provider: gone with the world.
     */
    private static final Map<Level, Object> WEATHER_RENDERERS = Collections.synchronizedMap(new WeakHashMap<>());

    private LegacyWorldProvider(Level level) {
        this.level = level;
        var key = level.dimension();
        int id;
        if (key == Level.OVERWORLD) id = 0;
        else if (key == Level.NETHER) id = -1;
        else if (key == Level.END) id = 1;
        else id = 2 + Math.floorMod(key.location().toString().hashCode(), 1 << 20);
        this.dimensionId = id;
        this.field_76574_g = id;
        this.hasNoSky = !level.dimensionType().hasSkyLight();
        this.field_76576_e = this.hasNoSky;
        this.name = key.location().getPath();
    }

    public static LegacyWorldProvider of(Level level) {
        return level == null ? null : new LegacyWorldProvider(level);
    }

    public int getDimension() {
        return this.dimensionId;
    }

    public int func_186058_p() {
        return this.dimensionId;
    }

    public String getDimensionName() {
        return this.name;
    }

    public String func_80007_l() {
        return this.name;
    }

    public boolean isSurfaceWorld() {
        return this.dimensionId == 0;
    }

    public boolean func_76569_d() {
        return this.dimensionId == 0;
    }

    /** Forge WorldProvider#getWeatherRenderer */
    public Object getWeatherRenderer() {
        return WEATHER_RENDERERS.get(this.level);
    }

    /** Forge WorldProvider#setWeatherRenderer (null: vanilla rain and snow again) */
    public void setWeatherRenderer(Object renderer) {
        if (renderer == null) WEATHER_RENDERERS.remove(this.level);
        else WEATHER_RENDERERS.put(this.level, renderer);
    }

    /** the weather renderer set for {@code level}, null = none */
    public static Object weatherRenderer(Level level) {
        return level == null ? null : WEATHER_RENDERERS.get(level);
    }

    /** removes the weather renderer of {@code level} if it is still {@code renderer} */
    public static void removeWeatherRenderer(Level level, Object renderer) {
        if (level != null) WEATHER_RENDERERS.remove(level, renderer);
    }
}
