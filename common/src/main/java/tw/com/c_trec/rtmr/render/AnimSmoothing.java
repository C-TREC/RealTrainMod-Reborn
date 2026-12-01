package tw.com.c_trec.rtmr.render;

/**
 * port (user decision 2026-12-01): RTM vehicles advance their animation values (doors, pantographs, wheels, seats,
 * rollsign) once per game tick, in whole steps, and model scripts draw them as they are, so these animations move 20
 * times a second whatever the frame rate. While the level is being rendered, the render thread reads them interpolated
 * between the last two ticks (the frame's partial tick); every other reader - game logic, server, tick-time scripts,
 * saving - gets the tick values as before. The end positions are exact (both ticks equal there). rtm.cfg
 * Render/smoothVehicleAnimation (default on). No client classes here: the vehicle getters (common code) read it.
 */
public final class AnimSmoothing {
    private AnimSmoothing() {
    }

    /** rtm.cfg Render/smoothVehicleAnimation, -Drtm.perf.animsmooth */
    public static volatile boolean enabled = !"false".equals(System.getProperty("rtm.perf.animsmooth"));
    /** the partial tick of the level being rendered, NaN outside it */
    private static float partialTick = Float.NaN;
    private static Thread renderThread;

    /** LevelRenderer#renderLevel start (render thread) */
    public static void beginLevel(float pt) {
        renderThread = Thread.currentThread();
        partialTick = enabled ? pt : Float.NaN;
    }

    /** LevelRenderer#renderLevel end */
    public static void endLevel() {
        partialTick = Float.NaN;
    }

    /** the partial tick to interpolate with on this thread now, NaN = use the tick values */
    public static float pt() {
        float pt = partialTick;
        return pt == pt && Thread.currentThread() == renderThread ? pt : Float.NaN;
    }

    public static float lerp(float prev, float cur) {
        float pt = pt();
        return pt == pt && prev != cur ? prev + (cur - prev) * pt : cur;
    }

    /** an angle in degrees (wheel rotation, kept in -360..360 by %): the short way round */
    public static float lerpAngle(float prev, float cur) {
        float pt = pt();
        if (!(pt == pt) || prev == cur) return cur;
        float d = cur - prev;
        if (d > 180.0F) d -= 360.0F;
        else if (d < -180.0F) d += 360.0F;
        return prev + d * pt;
    }
}
