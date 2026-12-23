package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.util.Collection;
import java.util.List;

/**
 * Switches of the render-path optimizations for high-poly models. None of them changes the picture. All default on,
 * and each can be turned off with {@code -Drtm.perf.<name>=false} for comparison; /rtmrender (RenderDiag) flips them
 * at run time ({@link #apply}). Arena, merge and compactlists are decided when a list is compiled, so they only
 * apply to lists compiled after the switch.
 * Exception: "railthrottle" (tw.com.c_trec.rtmr.render.RailScriptThrottle, distant rail scripts replayed) is only a
 * name here. It, crossbatch and instanced get their values from rtm.cfg (RenderConfig).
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
     * would clip all of their primitives); under Iris shader programs only in the main pass ({@link #iriscull}). Scripts
     * still run.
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
     * per screen of such geometry come out different. Not part of {@link #NAMES} (-Drtm.perf.mergebake=true).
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

    /**
     * LegacyGL, with {@link #batch}: where multi draw indirect / ARB_shader_draw_parameters are missing (macOS: OpenGL
     * 4.1 on Metal), batched draws use instanced draws that read their per-draw records from a uniform buffer by
     * gl_InstanceID (LegacyGL.Batch). Not used where multi draw indirect works.
     * Config: Render/instancedBatchFallback (RenderConfig); -Drtm.perf.instanced at start-up overrides it.
     */
    public static boolean instanced = prop("instanced");

    /**
     * with {@link #instanced} on: the fallback draws different meshes in one glMultiDrawArrays /
     * glMultiDrawElementsBaseVertex call, the vertex shader finding the record of its draw by gl_VertexID (LegacyGL.Batch,
     * multi draw fallback; runs of one mesh stay instanced calls); off = one instanced call per draw except runs.
     * Needs glMultiDraw* and gl_VertexID with first / base vertex (checked once); otherwise the
     * instanced fallback. {@code -Drtm.perf.multidraw=false}
     */
    public static boolean multidraw = prop("multidraw");

    /**
     * diagnostics: the instanced fallback also on a GPU that has multi draw indirect, to compare the two paths (pixel
     * comparison, call counts) on a capable GPU; -Drtm.perf.forceInstanced=true. Not an rtm.cfg option
     */
    public static boolean forceInstanced = Boolean.getBoolean("rtm.perf.forceInstanced");

    /**
     * LegacyGL, with {@link #batch}: opaque batched draws of a block entity stay pending past the end of its legacy
     * section, so the draws of the following block entities with the same state go into the same indirect calls
     * (recorded order kept; drawn before anything else touches GL and at the end of the block entity pass).
     * Config: Render/crossBlockEntityBatching (RenderConfig); -Drtm.perf.crossbatch at start-up overrides it.
     */
    public static boolean crossbatch = prop("crossbatch");

    /**
     * with {@link #crossbatch}: pending opaque draws are grouped by state / textures (one indirect call per group) instead
     * of drawn whenever the next block entity uses other textures; changes the order between opaque draws of different
     * groups (only depth ties can differ). Config: Render/groupBlockEntityDrawsByState (RenderConfig, which sets it at
     * start-up); -Drtm.perf.crossgroup overrides it
     */
    public static boolean crossgroup;

    /**
     * Iris shader pack in use: the Iris program applied by the last draw of a block entity section stays applied for the
     * next block entity section when nothing else touched GL in between (LegacyGL#irisCarry); same draws and uniforms,
     * one full ExtendedShader apply / clear (framebuffer binds) per run of RTM block entities instead of per block entity
     */
    public static boolean iriscarry = prop("iriscarry");

    /**
     * Iris shader pack in use: distant rail scripts are replayed as without one (tw.com.c_trec.rtmr.render.RailScriptThrottle,
     * LegacyDrawRecorder; the replayed draws take the Iris programs like the script's own)
     */
    public static boolean iristhrottle = prop("iristhrottle");

    /**
     * Iris shader pack in use: immediate tessellator geometry drawn again with the same input reuses the mesh built for it
     * (tw.com.c_trec.rtmr.ngtlib.renderer.compat.RawMeshCache) instead of splitting / building / uploading it every frame
     */
    public static boolean iriscache = prop("iriscache");

    /**
     * Vehicle sections in the level's entity loop carry like block entity sections (Iris program with
     * {@link #iriscarry}, opaque pending batch with {@link #crossbatch}); LegacyGL#beginEntityPass
     */
    public static boolean vehiclecarry = prop("vehiclecarry");

    /** draws with lightmap texgen (vehicle light gradient) / point lights take the fast path and batching (LegacyGL#fastLightingEqual) */
    public static boolean texgenfast = prop("texgenfast");

    /**
     * with {@link #cull}, the frustum test also under Iris shader programs, in the main pass only
     * (LegacyGL#irisMainPassOutside; the shadow pass draws everything)
     */
    public static boolean iriscull = prop("iriscull");

    /**
     * a replayed record (LegacyDrawRecorder) draws each run of consecutive draws with the same state from one mesh, the
     * run's vertices baked into the frame of the record's start (ReplayBake)
     */
    public static boolean replaybake = prop("replaybake");

    /** the switches {@link #apply} sets, in the order /rtmrender lists them (RenderDiag) */
    public static final List<String> NAMES = List.of("arena", "drawpath", "cull", "stream", "uniforms", "merge", "compactlists", "applyonce", "modelcache", "railsamples", "railgeom", "fastdraw", "batch", "multidraw", "crossbatch", "railthrottle", "iriscarry", "iristhrottle", "iriscache", "trainreplay", "vehiclecarry", "texgenfast", "railnear", "iriscull", "replaybake");

    /** every switch of {@link #NAMES} on except those in {@code off}; an unknown name throws IllegalArgumentException */
    public static void apply(Collection<String> off) {
        for (String n : NAMES) set(n, true);
        for (String n : off) set(n, false);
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
            // rail map samples of the render thread (not a render-path class; -Drtm.perf.railsamples=false)
            case "railsamples" -> tw.com.c_trec.rtmr.rail.RailSampleMemo.enabled = on;
            // static rail geometry kept per rail core (-Drtm.perf.railgeom=false)
            case "railgeom" -> tw.com.c_trec.rtmr.render.RailGeometryCache.enabled = on;
            case "fastdraw" -> fastdraw = on;
            case "batch" -> batch = on;
            case "multidraw" -> multidraw = on;
            case "crossbatch" -> crossbatch = on;
            case "iriscarry" -> iriscarry = on;
            case "iristhrottle" -> iristhrottle = on;
            case "iriscache" -> iriscache = on;
            case "vehiclecarry" -> vehiclecarry = on;
            case "texgenfast" -> texgenfast = on;
            case "iriscull" -> iriscull = on;
            case "replaybake" -> replaybake = on;
            // distant rail scripts replayed (rtm.cfg Render, -Drtm.perf.railthrottle=false)
            case "railthrottle" -> tw.com.c_trec.rtmr.render.RailScriptThrottle.enabled = on;
            // vehicle bodies drawn from records (VehicleRenderCache, -Drtm.perf.trainreplay=false)
            case "trainreplay" -> tw.com.c_trec.rtmr.render.VehicleRenderCache.enabled = on;
            // near rail scripts replayed while they draw the same (rtm.cfg Render/replayUnchangedModels)
            case "railnear" -> tw.com.c_trec.rtmr.render.RailScriptThrottle.nearReplay = on;
            default -> throw new IllegalArgumentException("unknown optimization " + name);
        }
    }
}
