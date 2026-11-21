package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/**
 * Switches of the render-path optimizations for high-poly models. None of them changes the picture; all default on,
 * each can be turned off with {@code -Drtm.perf.<name>=false} for comparison, and the high-poly benchmark
 * (tw.com.c_trec.rtmr.client.bench.HighPolyBench) flips them at run time ({@link #applyMode}) to measure / screenshot both paths
 * in one session.
 */
@Environment(EnvType.CLIENT)
public final class RenderPerf {
    private RenderPerf() {
    }

    private static boolean prop(String name) {
        return !"false".equals(System.getProperty("rtm.perf." + name));
    }

    /** display-list geometry in shared arena buffers ({@link LegacyMeshArena}); decided when a list is compiled */
    public static boolean arena = prop("arena");
    /** benchmark only: compile display lists into both forms so {@link #arena} can be switched at run time */
    static final boolean DUAL = Boolean.getBoolean("rtm.perf.dual");

    /** cheaper per-draw bookkeeping in LegacyGL (list table, cached uniforms, sampler binds only when changed) */
    public static boolean drawpath = prop("drawpath");

    /**
     * display-list / static meshes whose bounding box is completely outside the view frustum are not submitted (the GPU
     * would clip all of their primitives); legacy_gl only, not under Iris shader programs. Scripts still run as before.
     */
    public static boolean cull = prop("cull");

    /** immediate geometry (glBegin/glEnd, Tessellator) appended to a streaming buffer ({@link LegacyMeshArena#stream}) */
    public static boolean stream = prop("stream");

    /**
     * legacy_gl uniforms of the bound program tracked by index instead of an identity map, and a uniform that was not
     * set since its last upload (Uniform dirty flag) is not compared (rail scripts: thousands of small draws per frame)
     */
    public static boolean uniforms = prop("uniforms");

    private static final String[] NAMES = {"arena", "drawpath", "cull", "stream", "uniforms"};

    /**
     * benchmark mode: "base" = every optimization off (the code path before them), "opt" = all on (defaults),
     * "opt-NAME" = all but NAME, "only-NAME" = only NAME
     */
    public static void applyMode(String mode) {
        boolean all = !mode.startsWith("base") && !mode.startsWith("only-");
        for (String n : NAMES) set(n, all);
        if (mode.startsWith("opt-")) for (String n : mode.substring(4).split("[+]")) set(n, false);
        if (mode.startsWith("only-")) set(mode.substring(5), true);
    }

    private static void set(String name, boolean on) {
        switch (name) {
            case "arena" -> arena = on;
            case "drawpath" -> drawpath = on;
            case "cull" -> cull = on;
            case "stream" -> stream = on;
            case "uniforms" -> uniforms = on;
            default -> throw new IllegalArgumentException("unknown optimization " + name);
        }
    }
}
