package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/**
 * Switches of the render-path optimizations for high-poly models. None of them changes the picture; all default on,
 * each can be turned off with {@code -Drtm.perf.<name>=false} for comparison (ListMergeSelfTest compares the lists
 * compiled with and without merge / compactlists), and the high-poly benchmark
 * (tw.com.c_trec.rtmr.client.bench.HighPolyBench) flips them at run time ({@link #applyMode}); arena, merge and compactlists
 * are decided when a list is compiled, so they only apply to lists compiled after the switch.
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

    /**
     * display lists: consecutive draws of the same render state and modelview (nothing between them but state sets that
     * change nothing and push / pop pairs) are uploaded as one arena mesh when the list is compiled
     * ({@link ListCompiler}); decided when a list is compiled, needs {@link #arena}
     */
    public static boolean merge = prop("merge");

    /**
     * with {@link #merge}: also merge across list-local modelview operations that map normals exactly (translation,
     * uniform scale, axis permutation / mirroring), the vertices baked into the frame of the first draw. Off by
     * default: the baked positions are rounded differently from the GPU's matrix product, a few edge / depth-tie pixels
     * per screen of such geometry come out different. Not part of {@link #applyMode} (-Drtm.perf.mergebake=true).
     */
    public static boolean mergebake = Boolean.getBoolean("rtm.perf.mergebake");

    /**
     * display lists replay from op-code / operand arrays instead of one lambda per recorded call, without the state
     * sets that are provably redundant within the list ({@link ListCompiler}); decided when a list is compiled
     */
    public static boolean compactlists = prop("compactlists");

    /**
     * LegacyGL: a legacy section (one per block entity) starts without a full ShaderInstance#apply when no other shader was
     * applied since the last one (the program is rebound and the sampler textures rebound; uniforms only where changed)
     */
    public static boolean applyonce = prop("applyonce");

    /**
     * PolygonModel#renderAll outside a display list (wire sections, ...) recorded into a display list once per model and
     * replayed ({@link ModelListCache}); decided per draw
     */
    public static boolean modelcache = prop("modelcache");

    /**
     * LegacyGL: a draw whose uniform inputs other than the modelview, normal matrix, lightmap coordinates and light
     * directions equal those of the last full draw sets and uploads only those (LegacyGL#fastDraw); same values uploaded
     */
    public static boolean fastdraw = prop("fastdraw");

    /**
     * LegacyGL: fast-path draws collected per legacy section and drawn in order by glMultiDraw*Indirect (LegacyGL.Batch);
     * only used when OpenGL 4.3 and ARB_shader_draw_parameters are there and the twin program builds
     */
    public static boolean batch = prop("batch");

    private static final String[] NAMES = {"arena", "drawpath", "cull", "stream", "uniforms", "merge", "compactlists", "applyonce", "modelcache", "railsamples", "railgeom", "fastdraw", "batch"};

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
            case "merge" -> merge = on;
            case "compactlists" -> compactlists = on;
            case "applyonce" -> applyonce = on;
            case "modelcache" -> modelcache = on;
            // port (perf): rail map samples of the render thread (not a render-path class; -Drtm.perf.railsamples=false)
            case "railsamples" -> tw.com.c_trec.rtmr.rail.RailSampleMemo.enabled = on;
            // port (perf): static rail geometry kept per rail core (-Drtm.perf.railgeom=false)
            case "railgeom" -> tw.com.c_trec.rtmr.render.RailGeometryCache.enabled = on;
            case "fastdraw" -> fastdraw = on;
            case "batch" -> batch = on;
            default -> throw new IllegalArgumentException("unknown optimization " + name);
        }
    }
}
