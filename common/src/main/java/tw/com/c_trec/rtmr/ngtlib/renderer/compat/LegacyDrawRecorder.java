package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4d;
import org.joml.Matrix4f;

/**
 * port (perf, user decision 2026-11-30, "C" of the switch render work): records what one pack script call draws through
 * {@link LegacyGL} and draws the same again later without running the script (tw.com.c_trec.rtmr.render.RailScriptThrottle:
 * the renderRailDynamic script of distant rail cores).
 * <p>
 * A record is the sequence of draws the call made, each with the mesh (a display-list / static mesh, never immediate
 * geometry), its mesh flags, the whole fixed-function state ({@code LegacyGL.State}: colour, lightmap coordinates,
 * textures, blend / depth / cull / alpha ...), the legacy modelview and the texture matrix it was drawn with; plus the
 * state, matrices and stack depths before the call and after it. A replay sets that state / modelview before each draw
 * and calls the same {@code LegacyGL.draw} the display-list replay calls (so the draws take the fast path / batching as
 * before), then leaves the state the call left. The modelview is replayed as recorded when the camera is the same as when
 * it was recorded (same start matrix, same block offset: bit for bit the same draws); after a camera move it is the
 * recorded transform relative to the start matrix (computed in double), under the current start matrix and offset.
 * <p>
 * Nothing is recorded (the call is run every time) when the call does anything a record cannot hold: immediate geometry
 * (glBegin / Tessellator: the streamed storage is reused), a display list compiled or deleted, GL use outside LegacyGL's
 * draw path (any GlStateManager call that is not LegacyGL's own: vanilla rendering, texture parameters, raw GL calls RTM
 * reports), a nested legacy section, vanilla state restore, a shader change, GL_SELECT picking, a legacy projection,
 * point lights / lightmap texgen (eye space, camera dependent), glLineWidth, a pack texture still loading, the stacks or
 * matrix mode not as before, or an error in the script. A replay is refused (and the caller runs the script) when the
 * state / stacks before it are not those of the record, a mesh was closed since (pack reload, list recompiled), or the
 * shader changed. Render thread only.
 */
@Environment(EnvType.CLIENT)
public final class LegacyDrawRecorder {
    private LegacyDrawRecorder() {
    }

    /** failure reasons (statistics) */
    public static final int F_TRANSIENT = 0, F_GL = 1, F_LIST = 2, F_SECTION = 3, F_SELECT = 4, F_STATE = 5, F_STACK = 6,
            F_ERROR = 7, F_SIZE = 8, F_START = 9, F_VOLATILE = 10;
    public static final long[] FAILS = new long[11];
    /** replays refused: 0 state before, 1 stacks / matrix mode / section, 2 mesh closed, 3 shader / epoch */
    public static final long[] REFUSED = new long[4];
    public static long RECORDED, REPLAYED, REPLAYED_DRAWS, MOVED_REPLAYS;
    /** replayed draws put straight into the pending batch behind the previous one (LegacyGL#appendLikeTail) */
    public static long LANE_DRAWS;

    /** bumped by a shader change (records of an older one are not replayed) */
    static int epoch;
    /** the capture in progress, null = none */
    static Record cap;

    /** a recording is running (an outer record - retained renderer - takes the draws of nested callers) */
    public static boolean capturing() {
        return cap != null;
    }
    private static int capFail = -1;
    private static final int MAX_DRAWS = 16384;

    /** one recorded call */
    public static final class Record {
        // before the call
        LegacyGL.State in;
        final Matrix4f start = new Matrix4f(), texIn = new Matrix4f();
        double x, y, z;
        int mvDepth, projDepth, texDepth, attribDepth, matrixMode, beginDepth, epochAt;
        ShaderInstance shader;
        // draws
        int n;
        GpuMesh[] mesh = new GpuMesh[32];
        int[] flags = new int[32];
        LegacyGL.State[] st = new LegacyGL.State[32];
        Matrix4f[] tex = new Matrix4f[32];
        float[] mv = new float[16 * 32];
        /**
         * JOML properties of each modelview (Matrix4f#properties: which shortcut its own math takes, e.g. the normal
         * matrix of an orthonormal matrix is its rotation part, otherwise the inverse transpose): put back with it
         */
        int[] props = new int[32];
        /** the modelview of each draw relative to {@link #start} (double), made on the first replay after a camera move */
        double[] rel;
        // after the call
        LegacyGL.State out;
        float lastBX, lastBY;
        int shadeModel, texEnvMode;
        /**
         * vehicle mode (tw.com.c_trec.rtmr.render.VehicleRenderCache): the camera-dependent state (lightmap texgen planes,
         * point light positions, set by the vehicle renderer before the call from the camera of the moment) is not part
         * of the record - the call must not change it, a replay keeps the live one
         */
        boolean eyeLive;
        /** strict capture (retained renderer): inputs that change on their own (time, camera, shared data) are not recordable */
        boolean strict;
        /**
         * the call read the wheel rotation (EntityVehicleBase#getWheelRotationR / L: a steam engine's rods, wheels drawn
         * with the body): while the wheels turn it draws differently every frame and runs instead of being replayed
         */
        public boolean readsWheels;
        /**
         * the call read the mouse or the keyboard (LWJGL2 Mouse / Keyboard of the compat layer): a script that does its own
         * picking / clicking in its render function (ND5-0072: engine hood doors, start buttons, sliding cab windows) must
         * run every frame as in 1.12 - a replay would not see the click. Also set for a call writing texture pixels
         * ({@link #pixelsWritten})
         */
        public boolean readsInput;
        /**
         * P2 T2, vehicle records ({@link #eyeLive}): the lightmap coordinates are a constant attribute of each draw (not in
         * the vertices). The draws before the call first set them itself ({@link #lightSplit}: LegacyGL#lightmapState -
         * OpenGlHelper.setLightmapTextureCoords, a display list doing it -; n = never) used the ones the renderer set
         * before the call, the light where the vehicle is: a replay draws them with the coordinates of now, as the call
         * would ({@link #lightLive}), the later ones as recorded. Not when the call popped an attribute set after setting
         * them (the coordinates it got back are the recorded input's): then all as recorded, the input compared too.
         */
        int lightSplit = -1;
        boolean lightPopped, lightLive;
        /**
         * vehicle records: the current normal the call got is used only by geometry without normals of its own (glBegin /
         * tessellator meshes take it when made, glGetFloat reads it); a call that did not read it before setting one
         * itself ({@link #normalLive}) draws the same with any - its model parts carry their own normals: the input
         * normal is not compared, a replay keeps the normal of now (and leaves the recorded one when the call set one,
         * {@link #normalSet}). A glPopAttrib gives back the normal of its push (set or still the input then).
         */
        boolean normalRead, normalSet, normalPopped, normalLive;
        /** per glPushAttrib made by the call (up to 64 deep): the normal was set by then */
        long normalPushed;
        int normalDepth;
        /** RawMeshCache entries of the immediate geometry the call drew (kept alive by replays) */
        java.util.ArrayList<Object> raw;
        /** port (perf, RenderPerf.replaybake): the runs of this record baked into single meshes (ReplayBake), null = none */
        ReplayBake.Baked baked;
        int replays;
        boolean bakeTried;
        /** SectionStore: the record waits to be baked into its region with others (no bake of its own meanwhile) */
        public boolean regionBound;
        /**
         * port (perf, retained renderer P0): glTexParameteri calls of the call (TexParams), 4 ints each: index of the draw
         * they came before (n = after the last), texture, pname, value; null = none
         */
        int[] texOps;
        int texOpN;
        /**
         * the texture parameter calls can all be made before the first draw (bakes, regions): one value per texture and
         * parameter, and no draw before a call samples its texture
         */
        boolean texHoist = true;

        /** draws in the record */
        public int draws() {
            return this.n;
        }
    }

    /**
     * starts recording the draws of a call about to be made with the block offset {@code x, y, z} (camera-relative
     * position the call gets); false = this call cannot be recorded (then {@link #end} is not called)
     */
    public static boolean begin(double x, double y, double z) {
        return begin(x, y, z, false);
    }

    /**
     * {@link #begin(double, double, double)}; {@code eyeLive}: vehicle mode (see Record#eyeLive), lightmap texgen and
     * point lights allowed (immediate tessellator geometry as well, through RawMeshCache)
     */
    public static boolean begin(double x, double y, double z, boolean eyeLive) {
        return begin(x, y, z, eyeLive, false);
    }

    /** {@link #begin(double, double, double, boolean)}; {@code strict}: see Record#strict, {@link #volatileInput} */
    public static boolean begin(double x, double y, double z, boolean eyeLive, boolean strict) {
        if (cap != null) {
            fail(F_START);
            return false;
        }
        LegacyGL.State s = LegacyGL.state;
        if (LegacyGL.shader == null || LegacyGL.beginDepth == 0 || LegacyGL.selectMode || LegacyGL.isRecording()
                || LegacyGL.customProjection() || (!eyeLive && (s.lightGen || s.pointLights != 0)) || LegacyGL.batchSuppress > 0
                || (!RenderPerf.iristhrottle && IrisCompat.loaded() && IrisCompat.isShaderPackInUse())) {
            FAILS[F_START]++;
            return false;
        }
        Record r = new Record();
        r.eyeLive = eyeLive;
        r.strict = strict;
        r.in = s.copy();
        r.start.set(LegacyGL.MODELVIEW.peek());
        r.texIn.set(LegacyGL.TEXTURE.peek());
        r.x = x;
        r.y = y;
        r.z = z;
        r.mvDepth = LegacyGL.MODELVIEW.size();
        r.projDepth = LegacyGL.PROJECTION.size();
        r.texDepth = LegacyGL.TEXTURE.size();
        r.attribDepth = LegacyGL.ATTRIB_STACK.size();
        r.matrixMode = LegacyGL.matrixMode;
        r.beginDepth = LegacyGL.beginDepth;
        r.shader = LegacyGL.shader;
        r.epochAt = epoch;
        cap = r;
        capFail = -1;
        return true;
    }

    /** ends the recording started by {@link #begin}: the record, or null when the call could not be recorded */
    public static Record end(boolean callOk) {
        Record r = cap;
        cap = null;
        if (r == null) return null;
        if (!callOk && capFail < 0) capFail = F_ERROR;
        if (capFail < 0) {
            LegacyGL.State s = LegacyGL.state;
            if (r.eyeLive ? !s.eyeSame(r.in) : (s.lightGen || s.pointLights != 0)) {
                capFail = F_STATE;
            } else if (LegacyGL.MODELVIEW.size() != r.mvDepth || LegacyGL.PROJECTION.size() != r.projDepth
                    || LegacyGL.TEXTURE.size() != r.texDepth || LegacyGL.ATTRIB_STACK.size() != r.attribDepth
                    || LegacyGL.matrixMode != r.matrixMode || LegacyGL.beginDepth != r.beginDepth
                    || !LegacyGL.MODELVIEW.peek().equals(r.start) || !LegacyGL.TEXTURE.peek().equals(r.texIn)
                    || r.shader != LegacyGL.shader || r.epochAt != epoch) {
                capFail = F_STACK;
            }
        }
        if (capFail >= 0) {
            FAILS[capFail]++;
            return null;
        }
        r.out = LegacyGL.state.copy();
        if (r.lightSplit < 0) r.lightSplit = r.n;
        r.lightLive = r.eyeLive && !r.lightPopped;
        r.normalLive = r.eyeLive && !r.normalRead && !r.normalPopped;
        r.lastBX = OpenGlHelper.lastBrightnessX;
        r.lastBY = OpenGlHelper.lastBrightnessY;
        r.shadeModel = GL11.shadeModel;
        r.texEnvMode = GL11.texEnvMode;
        RECORDED++;
        return r;
    }

    /**
     * port (perf, retained renderer P1): the call being recorded reads an input that changes on its own - world or system
     * time, the camera, the renderer-wide data map, a tick counter - or has a side effect (particles, sounds): a strict
     * capture (block entities) is not recorded, so the call keeps running every frame as in 1.12. Captures that replay
     * on purpose with a recheck interval (vehicles, distant rails) are not affected.
     */
    public static void volatileInput() {
        Record r = cap;
        if (r != null && r.strict && capFail < 0) capFail = F_VOLATILE;
    }

    /** the call being recorded sets the lightmap coordinates (see Record#lightSplit); vehicle mode only: a block entity record
     * keeps all its lightmap inputs (a split there would only break its bake runs) */
    static void lightSet() {
        Record r = cap;
        if (r != null && r.eyeLive && r.lightSplit < 0) r.lightSplit = r.n;
    }

    /** the call being recorded popped an attribute set (see Record#lightSplit, #normalLive) */
    static void attribPopped() {
        Record r = cap;
        if (r == null) return;
        if (r.lightSplit >= 0) r.lightPopped = true;
        // the normal is the one of the push again: set by the call or still the input, as it was then
        if (r.normalDepth > 0 && r.normalDepth <= 64) {
            --r.normalDepth;
            r.normalSet = (r.normalPushed >>> r.normalDepth & 1L) != 0L;
        } else if (r.normalDepth > 64) {
            --r.normalDepth;
            r.normalPopped = true;
        } else if (r.normalSet) {
            r.normalPopped = true; // (a set pushed before the call)
        }
    }

    /** the call being recorded pushed an attribute set (see Record#normalLive) */
    static void attribPushed() {
        Record r = cap;
        if (r == null) return;
        if (r.normalDepth < 64) r.normalPushed = r.normalSet ? r.normalPushed | 1L << r.normalDepth : r.normalPushed & ~(1L << r.normalDepth);
        r.normalDepth++;
    }

    /** dev (VehicleRenderCache verify): the legacy state now, for {@link #restoreLive} after a dry run that changed it */
    public static Object[] saveLive() {
        return new Object[]{LegacyGL.state.copy(), OpenGlHelper.lastBrightnessX, OpenGlHelper.lastBrightnessY, GL11.shadeModel, GL11.texEnvMode};
    }

    public static void restoreLive(Object[] s) {
        LegacyGL.state.set((LegacyGL.State) s[0]);
        OpenGlHelper.lastBrightnessX = (Float) s[1];
        OpenGlHelper.lastBrightnessY = (Float) s[2];
        GL11.shadeModel = (Integer) s[3];
        GL11.texEnvMode = (Integer) s[4];
    }

    /** the call being recorded reads the current normal (see Record#normalLive) */
    static void normalRead() {
        Record r = cap;
        if (r != null && !r.normalSet) r.normalRead = true;
    }

    /** the call being recorded sets the current normal (see Record#normalLive) */
    static void normalSet() {
        Record r = cap;
        if (r != null) r.normalSet = true;
    }

    /**
     * the call being recorded reads the mouse or the keyboard (see Record#readsInput); a strict capture (block entities) is
     * not recorded at all
     */
    public static void inputRead() {
        Record r = cap;
        if (r == null) return;
        r.readsInput = true;
        if (r.strict && capFail < 0) capFail = F_VOLATILE;
    }

    /**
     * the call being recorded wrote pixels of a texture (GL11#glTexImage2D / glTexSubImage2D: a screen the script draws
     * itself, SHM 05C02 cab CCTV / TV / LCD, refreshed when the script decides): it runs every frame as in 1.12, like a
     * call reading input (Record#readsInput) - a replay would not write them; a strict capture is not recorded
     */
    public static void pixelsWritten() {
        inputRead();
    }

    /**
     * the call being recorded draws a picture monitor whose picture changes by itself: one not loaded yet (1.12 loads it
     * again next frame: a 404 or no connection now can show the picture later) or an animated GIF (frame by the clock,
     * uploaded every frame). It runs every frame as in 1.12, like a call reading input; a strict capture is not recorded
     */
    public static void mediaChanging() {
        inputRead();
    }

    /** the call being recorded reads the wheel rotation (see Record#readsWheels) */
    public static void wheelsRead() {
        Record r = cap;
        if (r != null) r.readsWheels = true;
    }

    /** the call being recorded did something a record cannot hold */
    static void fail(int why) {
        if (cap != null && capFail < 0) capFail = why;
    }

    /**
     * {@link #fail}({@link #F_GL}): GL use outside LegacyGL's draw path. The first one of a capture is counted per call
     * site ({@link #glSites}: the GL call and the first frame outside the GL layers - the pack script, RTM's renderer)
     */
    static void failGl(String what) {
        if (cap == null || capFail >= 0) return;
        capFail = F_GL;
        try {
            String site = glSite(what);
            synchronized (GL_SITES) {
                if (GL_SITES.size() < 128 || GL_SITES.containsKey(site)) GL_SITES.merge(site, 1L, Long::sum);
            }
        } catch (Throwable ignored) {
            // diagnostics only
        }
    }

    private static final java.util.HashMap<String, Long> GL_SITES = new java.util.HashMap<>();

    private static String glSite(String what) {
        String[] out = new String[3];
        if (what != null) out[0] = what;
        StackWalker.getInstance().walk(s -> {
            s.limit(64).forEach(f -> {
                String c = f.getClassName();
                if (out[0] == null && c.startsWith("com.mojang.blaze3d.platform.GlStateManager") && !f.getMethodName().startsWith("handler$")) out[0] = "GlStateManager." + f.getMethodName();
                if (c.startsWith("tw.com.c_trec.rtmr.ngtlib.renderer.compat.") || c.startsWith("tw.com.c_trec.rtmr.mixin.")
                        || c.startsWith("com.mojang.blaze3d.") || c.startsWith("org.lwjgl.") || c.startsWith("java.")
                        || c.startsWith("jdk.internal.") || (c.contains(".nashorn.") && !c.contains(".scripts."))) {
                    return;
                }
                if (out[0] == null) out[0] = f.getClassName() + "." + f.getMethodName();
                if (c.contains(".scripts.")) {
                    if (out[2] == null) out[2] = f.getFileName() + ":" + f.getLineNumber() + " " + f.getMethodName();
                } else if (out[1] == null) {
                    out[1] = c.substring(c.lastIndexOf('.') + 1) + "." + f.getMethodName() + ":" + f.getLineNumber();
                }
            });
            return null;
        });
        return out[0] + (out[2] != null ? " @ script " + out[2] : "") + (out[1] != null ? " @ " + out[1] : "");
    }

    /** the call sites of {@link #failGl} most counted, most first (diagnostics log) */
    public static String glSites(int max) {
        java.util.List<java.util.Map.Entry<String, Long>> l;
        synchronized (GL_SITES) {
            l = new java.util.ArrayList<>(GL_SITES.entrySet());
        }
        l.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < Math.min(max, l.size()); ++i) sb.append(i == 0 ? "" : "; ").append(l.get(i).getValue()).append("x ").append(l.get(i).getKey());
        return sb.append(']').toString();
    }

    /** LegacyGL#texParameter (TexParams) while recording: kept in the record, made again by replays in its place */
    static void onTexParam(int tex, int pname, int param) {
        Record r = cap;
        if (r == null || capFail >= 0) return;
        int k = r.texOpN * 4;
        if (r.texOps == null) r.texOps = new int[16];
        else if (k == r.texOps.length) r.texOps = java.util.Arrays.copyOf(r.texOps, k * 2);
        r.texOps[k] = r.n;
        r.texOps[k + 1] = tex;
        r.texOps[k + 2] = pname;
        r.texOps[k + 3] = param;
        r.texOpN++;
        if (r.texHoist) {
            // a draw before it with that texture, or another value of the same parameter: made in its place only
            // or the texture that was bound when the call began (a script changing whatever the renderer before it left
            // bound, stress bench 2026-12-05): which texture that is depends on what was drawn before, which a region
            // changes; replays (same state before the call) apply it in place
            if (r.in != null && r.in.texture == tex) r.texHoist = false;
            for (int i = 0; i < r.n && r.texHoist; ++i) {
                if (r.st[i].texture == tex) r.texHoist = false;
            }
            for (int j = 0; j < k && r.texHoist; j += 4) {
                if (r.texOps[j + 1] == tex && r.texOps[j + 2] == pname && r.texOps[j + 3] != param) r.texHoist = false;
            }
        }
    }

    /** the texture parameter calls of {@code r} before draw {@code i} ({@code i == n}: after the last) */
    private static void texOps(Record r, int i) {
        int[] o = r.texOps;
        for (int j = 0, m = r.texOpN * 4; j < m; j += 4) {
            if (o[j] == i) TexParams.apply(o[j + 1], o[j + 2], o[j + 3]);
        }
    }

    /** every texture parameter call of {@code r} (hoistable: bakes, regions) */
    static void texOpsAll(Record r) {
        int[] o = r.texOps;
        for (int j = 0, m = r.texOpN * 4; j < m; j += 4) TexParams.apply(o[j + 1], o[j + 2], o[j + 3]);
    }

    private static boolean sameTexOps(Record a, Record b) {
        if (a.texOpN != b.texOpN) return false;
        return a.texOpN == 0 || java.util.Arrays.equals(a.texOps, 0, a.texOpN * 4, b.texOps, 0, b.texOpN * 4);
    }

    /** RenderSystem's line width after a replay: the one the call left (glLineWidth goes there as well) */
    static void lineWidthOut(LegacyGL.State out) {
        if (com.mojang.blaze3d.systems.RenderSystem.getShaderLineWidth() != out.lineWidth) com.mojang.blaze3d.systems.RenderSystem.lineWidth(out.lineWidth);
    }

    /** LegacyGL#draw while recording: the draw as it is about to be made */
    /**
     * set around a recorded call whose draws are already on screen from a region (RetainedCache: the recheck of a pass 1
     * overlay baked into its region): its draws are recorded and not made
     */
    public static boolean dry;

    static void onDraw(GpuMesh vb, int meshFlags) {
        Record r = cap;
        if (capFail >= 0) return;
        LegacyGL.State s = LegacyGL.state;
        if (vb == LegacyGL.immediateMesh || LegacyMeshArena.streamed(vb)) {
            capFail = F_TRANSIENT;
            return;
        }
        if (LegacyGL.beginDepth != r.beginDepth || LegacyGL.selectMode || LegacyGL.customProjection()) {
            capFail = F_SECTION;
            return;
        }
        if ((r.eyeLive ? !s.eyeSame(r.in) : (s.lightGen || s.pointLights != 0))
                || (s.texture2D && s.texture == LegacyGL.placeholderTexture && s.texture >= 0)) {
            capFail = F_STATE;
            return;
        }
        int i = r.n;
        if (i == MAX_DRAWS) {
            capFail = F_SIZE;
            return;
        }
        if (i == r.mesh.length) {
            int m = i * 2;
            r.mesh = java.util.Arrays.copyOf(r.mesh, m);
            r.flags = java.util.Arrays.copyOf(r.flags, m);
            r.st = java.util.Arrays.copyOf(r.st, m);
            r.tex = java.util.Arrays.copyOf(r.tex, m);
            r.mv = java.util.Arrays.copyOf(r.mv, m * 16);
            r.props = java.util.Arrays.copyOf(r.props, m);
        }
        r.mesh[i] = vb;
        r.flags[i] = meshFlags;
        LegacyGL.State prev = i > 0 ? r.st[i - 1] : null;
        r.st[i] = prev != null && prev.same(s) ? prev : s.copy();
        Matrix4f t = LegacyGL.TEXTURE.peek();
        Matrix4f prevT = i > 0 ? r.tex[i - 1] : r.texIn;
        r.tex[i] = prevT.equals(t) ? prevT : new Matrix4f(t);
        Matrix4f m = LegacyGL.MODELVIEW.peek();
        m.get(r.mv, i * 16);
        r.props[i] = m.properties();
        r.n = i + 1;
    }

    private static final Matrix4f TMP_START = new Matrix4f();
    private static final Matrix4d TMP_C = new Matrix4d(), TMP_D = new Matrix4d(), TMP_INV = new Matrix4d();

    /**
     * draws {@code r} again as the recorded call would, with the block offset {@code x, y, z} of now; false (nothing
     * drawn, nothing changed) when the record does not fit the current state: run the call instead
     */
    public static boolean replay(Record r, double x, double y, double z) {
        if (cap != null) return false;
        if (r.shader != LegacyGL.shader || r.epochAt != epoch) {
            REFUSED[3]++;
            return false;
        }
        if (LegacyGL.MODELVIEW.size() != r.mvDepth || LegacyGL.PROJECTION.size() != r.projDepth
                || LegacyGL.TEXTURE.size() != r.texDepth || LegacyGL.ATTRIB_STACK.size() != r.attribDepth
                || LegacyGL.matrixMode != r.matrixMode || LegacyGL.beginDepth != r.beginDepth || LegacyGL.selectMode
                || LegacyGL.isRecording() || LegacyGL.batchSuppress > 0 || !LegacyGL.TEXTURE.peek().equals(r.texIn)) {
            REFUSED[1]++;
            return false;
        }
        if (!inputFits(r, LegacyGL.state)) {
            REFUSED[0]++;
            return false;
        }
        if (r.raw != null) RawMeshCache.touch(r.raw, System.nanoTime());
        int n = r.n;
        for (int i = 0; i < n; ++i) {
            if (!r.mesh[i].live()) {
                REFUSED[2]++;
                return false;
            }
        }
        if (RenderPerf.replaybake) {
            ReplayBake.Baked b = r.baked;
            if (b != null && !b.live()) {
                ReplayBake.free(b);
                r.baked = b = null;
            }
            if (b == null && !r.bakeTried && !r.regionBound && (r.texOpN == 0 || r.texHoist) && ++r.replays >= ReplayBake.MIN_REPLAYS && ReplayBake.mayBake()) {
                r.bakeTried = true;
                if (r.rel == null) relative(r);
                r.baked = b = ReplayBake.bake(r, r.x, r.y, r.z, n, r.mesh, r.flags, r.st, r.tex, r.rel);
            }
            if (b != null) {
                replayBaked(r, b, x, y, z);
                return true;
            }
        }
        Matrix4f top = LegacyGL.MODELVIEW.peek();
        Matrix4f texTop = LegacyGL.TEXTURE.peek();
        boolean exact = top.equals(r.start) && x == r.x && y == r.y && z == r.z;
        if (!exact) {
            if (r.rel == null) relative(r);
            // C = start(now) * T(offset(now) - offset(recorded)): the recorded transforms are relative to the recorded start
            TMP_C.set(top).translate(x - r.x, y - r.y, z - r.z);
            MOVED_REPLAYS++;
        }
        TMP_START.set(top);
        LegacyGL.State live = LegacyGL.state;
        LegacyGL.State applied = null;
        Matrix4f appliedTex = r.texIn;
        // the draw of this replay the pending batch ends with, its state / texture matrix, the batch size after it
        GpuMesh tail = null;
        LegacyGL.State tailState = null;
        Matrix4f tailTex = null;
        int tailCount = -1;
        try {
            for (int i = 0; i < n; ++i) {
                if (r.texOpN != 0) {
                    texOps(r, i);
                    tail = null;
                }
                LegacyGL.State s = r.st[i];
                Matrix4f t = r.tex[i];
                if (i == r.lightSplit) applied = null; // (light-live up to here, see Record#lightSplit)
                boolean likeTail = tail != null && s == tailState && t == tailTex && s == applied && t == appliedTex;
                if (s != applied) {
                    applyState(r, live, s, i < r.lightSplit, r.normalLive);
                    applied = s;
                }
                if (t != appliedTex) {
                    texTop.set(t);
                    appliedTex = t;
                }
                if (exact) {
                    top.set(r.mv, i * 16).assume(r.props[i]);
                } else {
                    TMP_D.set(r.rel, i * 16);
                    TMP_C.mul(TMP_D, TMP_D);
                    // (identity / translation-only cannot hold for another camera rotation)
                    top.set(TMP_D).assume(r.props[i] & ~(org.joml.Matrix4fc.PROPERTY_IDENTITY | org.joml.Matrix4fc.PROPERTY_TRANSLATION));
                }
                GpuMesh m = r.mesh[i];
                if (likeTail && LegacyGL.appendLikeTail(m, tail, tailCount)) {
                    LANE_DRAWS++;
                    if (LegacyGL.Batch.count != tailCount) {
                        tail = m;
                        tailCount = LegacyGL.Batch.count;
                    }
                    continue;
                }
                int before = LegacyGL.Batch.count;
                LegacyGL.draw(m, r.flags[i]);
                if (LegacyGL.Batch.count == before + 1 && LegacyGL.Batch.endsWith(m)) {
                    tail = m;
                    tailState = s;
                    tailTex = t;
                    tailCount = before + 1;
                } else {
                    tail = null;
                }
            }
            if (r.texOpN != 0) texOps(r, n);
        } finally {
            top.set(TMP_START);
            texTop.set(r.texIn);
            applyState(r, live, r.out, r.lightSplit == r.n, r.normalLive && !r.normalSet);
            lineWidthOut(r.out);
            if (!r.lightLive || r.lightSplit < r.n) {
                OpenGlHelper.lastBrightnessX = r.lastBX;
                OpenGlHelper.lastBrightnessY = r.lastBY;
            }
            GL11.shadeModel = r.shadeModel;
            GL11.texEnvMode = r.texEnvMode;
        }
        REPLAYED++;
        REPLAYED_DRAWS += n;
        return true;
    }

    /**
     * frees the replay bake of {@code r} (a region holds its geometry now and draws it): the bake would keep a second copy
     * of the vertices in video memory; replayed on its own again later, it is baked again
     */
    public static void dropBake(Record r) {
        if (r == null || r.baked == null) return;
        ReplayBake.free(r.baked);
        r.baked = null;
        r.bakeTried = false;
        r.replays = 0;
    }

    /** replays drawn from bakes, draws they made (statistics) */
    public static long BAKED_REPLAYS, BAKED_REPLAY_DRAWS;
    private static final Matrix4d TMP_BASE = new Matrix4d();
    private static final Matrix4d TMP_C2 = new Matrix4d();

    /**
     * {@link #replay} of a record with a bake (state and stacks checked): per op the state / texture matrix as recorded,
     * a baked run under the start modelview of now (the start matrix, moved by the block offset when the camera moved),
     * a recorded draw under its own modelview as {@link #replay} sets it
     */
    private static void replayBaked(Record r, ReplayBake.Baked b, double x, double y, double z) {
        b.lastUsed = ReplayBake.passNanos;
        Matrix4f top = LegacyGL.MODELVIEW.peek();
        Matrix4f texTop = LegacyGL.TEXTURE.peek();
        boolean exact = top.equals(r.start) && x == r.x && y == r.y && z == r.z;
        if (!exact) {
            if (r.rel == null) relative(r);
            TMP_C.set(top).translate(x - r.x, y - r.y, z - r.z);
            MOVED_REPLAYS++;
        }
        TMP_START.set(top);
        // baked runs: their vertices are relative to the start of the record they were baked from (offset b.ox ..)
        TMP_C2.set(top);
        if (x != b.ox || y != b.oy || z != b.oz) TMP_C2.translate(x - b.ox, y - b.oy, z - b.oz);
        LegacyGL.State live = LegacyGL.state;
        LegacyGL.State applied = null;
        Matrix4f appliedTex = r.texIn;
        try {
            if (r.texOpN != 0) texOpsAll(r);
            for (int k = 0, ops = b.ops; k < ops; ++k) {
                LegacyGL.State s = b.st[k];
                Matrix4f t = b.tex[k];
                if (b.first[k] == r.lightSplit) applied = null;
                if (s != applied) {
                    applyState(r, live, s, b.first[k] < r.lightSplit, r.normalLive);
                    applied = s;
                }
                if (t != appliedTex) {
                    texTop.set(t);
                    appliedTex = t;
                }
                int i = b.orig[k];
                if (i < 0) {
                    double[] bs = b.base;
                    int o = k * 9;
                    TMP_BASE.set(bs[o], bs[o + 1], bs[o + 2], 0.0D, bs[o + 3], bs[o + 4], bs[o + 5], 0.0D, bs[o + 6], bs[o + 7], bs[o + 8], 0.0D, 0.0D, 0.0D, 0.0D, 1.0D);
                    TMP_C2.mul(TMP_BASE, TMP_D);
                    top.set(TMP_D);
                } else if (exact) {
                    top.set(r.mv, i * 16).assume(r.props[i]);
                } else {
                    TMP_D.set(r.rel, i * 16);
                    TMP_C.mul(TMP_D, TMP_D);
                    top.set(TMP_D).assume(r.props[i] & ~(org.joml.Matrix4fc.PROPERTY_IDENTITY | org.joml.Matrix4fc.PROPERTY_TRANSLATION));
                }
                LegacyGL.draw(b.mesh[k], b.flags[k]);
            }
        } finally {
            top.set(TMP_START);
            texTop.set(r.texIn);
            applyState(r, live, r.out, r.lightSplit == r.n, r.normalLive && !r.normalSet);
            lineWidthOut(r.out);
            if (!r.lightLive || r.lightSplit < r.n) {
                OpenGlHelper.lastBrightnessX = r.lastBX;
                OpenGlHelper.lastBrightnessY = r.lastBY;
            }
            GL11.shadeModel = r.shadeModel;
            GL11.texEnvMode = r.texEnvMode;
        }
        REPLAYED++;
        REPLAYED_DRAWS += r.n;
        BAKED_REPLAYS++;
        BAKED_REPLAY_DRAWS += b.ops;
    }

    /**
     * {@code next} replaces {@code prev} (the caller keeps only {@code next}): when both draw the same ({@code sameOut},
     * {@link #sameOutput}) the bake of {@code prev} serves {@code next}, otherwise it is freed
     */
    public static void supersede(Record prev, Record next, boolean sameOut) {
        supersede(prev, next, sameOut, 0);
    }

    /** {@code kind}: statistics only (0 rails, 1 vehicles) */
    public static void supersede(Record prev, Record next, boolean sameOut, int kind) {
        int sk = kind * 4;
        if (prev == null || prev == next) return;
        ReplayBake.Baked b = prev.baked;
        if (b == null) {
            // a record found not bakeable: the equal one that replaces it is not planned again
            if (prev.bakeTried && sameOut && next != null) next.bakeTried = true;
            SUPERSEDED[sk]++;
            return;
        }
        prev.baked = null;
        if (next != null && next.baked == null && b.live() && prev.shader == next.shader && prev.epochAt == next.epochAt
                && prev.eyeLive == next.eyeLive && sameBakeInput(b, next)) {
            next.baked = b;
            next.bakeTried = true;
            ReplayBake.own(next, b);
            SUPERSEDED[sk + 1]++;
        } else {
            ReplayBake.free(b);
            SUPERSEDED[sk + (sameOut ? 3 : 2)]++;
        }
    }

    /** baked runs stay within this of the recorded modelviews relative to the start (blocks; matrix elements) */
    private static final double BAKE_REL_EPS = 1.0E-4D;

    /**
     * {@code r} draws what bake {@code b} was made from: the same meshes, mesh flags, states and texture matrices, and
     * modelviews relative to the start within {@link #BAKE_REL_EPS} once the block offset is taken out (a rail script
     * translates by the camera-relative offset it gets first, so its relative modelviews move with the camera; replays
     * put the offset of now in front: Record#x .., Baked#ox ..). The states before / after the call do not matter (a
     * replay takes them from its own record).
     */
    private static boolean sameBakeInput(ReplayBake.Baked b, Record r) {
        int n = b.srcN;
        if (r.n != n) return false;
        for (int i = 0; i < n; ++i) {
            if (r.mesh[i] != b.srcMesh[i] || r.flags[i] != b.srcFlags[i] || !r.tex[i].equals(b.srcTex[i])) return false;
            LegacyGL.State sa = b.srcSt[i], sb = r.st[i];
            if (sa != sb && (r.eyeLive ? !sa.sameExceptEye(sb) : !sa.same(sb))) return false;
        }
        if (r.rel == null) relative(r);
        double[] a = b.srcRel, c = r.rel;
        double dx = r.x - b.ox, dy = r.y - b.oy, dz = r.z - b.oz;
        for (int i = 0; i < n; ++i) {
            int o = i * 16;
            for (int k = 0; k < 12; ++k) {
                if (Math.abs(a[o + k] - c[o + k]) > BAKE_REL_EPS) return false;
            }
            if (Math.abs(a[o + 12] + dx - c[o + 12]) > BAKE_REL_EPS || Math.abs(a[o + 13] + dy - c[o + 13]) > BAKE_REL_EPS
                    || Math.abs(a[o + 14] + dz - c[o + 14]) > BAKE_REL_EPS || Math.abs(a[o + 15] - c[o + 15]) > BAKE_REL_EPS) {
                return false;
            }
        }
        return true;
    }

    /** supersede statistics: 0 no bake, 1 bake taken over, 2 bake freed (other output), 3 bake freed (other cause) */
    public static final long[] SUPERSEDED = new long[8];

    /** inverse(start) * modelview of every draw, in double */
    static void relative(Record r) {
        int n = r.n;
        double[] rel = new double[Math.max(16, n * 16)];
        TMP_INV.set(r.start).invert();
        Matrix4f m = new Matrix4f();
        for (int i = 0; i < n; ++i) {
            m.set(r.mv, i * 16);
            TMP_D.set(m);
            TMP_INV.mul(TMP_D, TMP_D);
            TMP_D.get(rel, i * 16);
        }
        r.rel = rel;
    }

    /**
     * a capture in progress (a vehicle body, or a block entity such as a PIDS or a sign drawn with NGTTessellator):
     * immediate tessellator geometry is drawn through RawMeshCache's static meshes (LegacyGL#drawRaw) so that the call
     * stays recordable (it failed as F_TRANSIENT before for block entities)
     */
    static boolean wantsRawMesh() {
        return cap != null && capFail < 0;
    }

    /** LegacyGL#drawRaw while capturing: the RawMeshCache entry of the mesh drawn (kept alive by replays) */
    static void keepRaw(Object entry) {
        Record r = cap;
        if (r == null || entry == null) return;
        if (r.raw == null) r.raw = new java.util.ArrayList<>(2);
        r.raw.add(entry);
    }

    private static final double REL_EPS = 1.0E-4D;

    /**
     * the two records draw the same: the same meshes with the same flags, states, texture matrices and modelviews
     * relative to their start matrix (bit for bit when both were made with the same start matrix, else within
     * {@link #REL_EPS}), and leave the same state (vehicle mode: camera-dependent fields not compared)
     */
    /**
     * the state now fits the record (vehicle mode: but the camera-dependent fields and the fields the record leaves
     * live - the lightmap coordinates, see Record#lightSplit, the current normal, Record#normalLive)
     */
    private static boolean inputFits(Record r, LegacyGL.State now) {
        return r.eyeLive ? now.sameLive(r.in, r.lightLive, r.normalLive) : now.same(r.in);
    }

    /**
     * the recorded state {@code s} made current, the live fields of a vehicle record kept: the lightmap coordinates
     * ({@code liveLight}: a draw before Record#lightSplit), the current normal ({@code liveNormal})
     */
    private static void applyState(Record r, LegacyGL.State live, LegacyGL.State s, boolean liveLight, boolean liveNormal) {
        if (r.eyeLive) live.setLive(s, r.lightLive && liveLight, liveNormal); else live.set(s);
    }

    /** two recorded states the same (vehicle mode: but the live fields, see {@link #applyState}) */
    private static boolean sameState(Record r, LegacyGL.State a, LegacyGL.State b, boolean liveLight, boolean liveNormal) {
        return r.eyeLive ? a.sameLive(b, r.lightLive && liveLight, liveNormal) : a.same(b);
    }


    public static boolean sameOutput(Record a, Record b) {
        if (a == null || b == null || a.n != b.n || a.eyeLive != b.eyeLive || a.lightLive != b.lightLive || a.lightSplit != b.lightSplit || a.normalLive != b.normalLive || a.normalSet != b.normalSet || a.shader != b.shader || a.epochAt != b.epochAt
                || ((!a.lightLive || a.lightSplit < a.n) && (a.lastBX != b.lastBX || a.lastBY != b.lastBY)) || a.shadeModel != b.shadeModel || a.texEnvMode != b.texEnvMode
                || !a.texIn.equals(b.texIn) || !sameTexOps(a, b)) {
            return false;
        }
        if (!sameState(a, a.out, b.out, a.lightSplit == a.n, a.normalLive && !a.normalSet)) return false;
        if (!sameState(a, a.in, b.in, true, a.normalLive)) return false;
        int n = a.n;
        for (int i = 0; i < n; ++i) {
            if (a.mesh[i] != b.mesh[i] || a.flags[i] != b.flags[i] || !a.tex[i].equals(b.tex[i])) return false;
            LegacyGL.State sa = a.st[i], sb = b.st[i];
            if (sa != sb && !sameState(a, sa, sb, i < a.lightSplit, a.normalLive)) return false;
        }
        if (a.start.equals(b.start) && a.x == b.x && a.y == b.y && a.z == b.z) {
            boolean bits = true;
            for (int i = 0, m = n * 16; i < m && bits; ++i) {
                bits = Float.floatToRawIntBits(a.mv[i]) == Float.floatToRawIntBits(b.mv[i]);
            }
            // vehicle mode: a last-bit difference (float math of the moment) is held to REL_EPS like a moved record
            if (bits || !a.eyeLive) return bits;
        }
        if (a.rel == null) relative(a);
        if (b.rel == null) relative(b);
        // the transforms relative to the start still hold the block offset of their record (a block entity drawn at its
        // camera-relative position): taken out as a replay puts it back (start(now) * T(offset(now) - offset(recorded))).
        // The modelviews are recorded in float: the tolerance is no finer than their resolution (a draw whose own transform
        // carries a large translation, e.g. IronFrame01, is only exact to ~1E-3 in float; REL_EPS alone made it differ on
        // every frame)
        double dx = b.x - a.x, dy = b.y - a.y, dz = b.z - a.z;
        double eps = REL_EPS;
        for (int i = 0, m = n * 16; i < m; ++i) {
            int k = i & 15;
            if (k == 0) eps = Math.max(REL_EPS, 2.0D * Math.ulp(Math.max(maxTranslation(a.mv, i), maxTranslation(b.mv, i))));
            double d = k == 12 ? dx : k == 13 ? dy : k == 14 ? dz : 0.0D;
            if (Math.abs(a.rel[i] + d - b.rel[i]) > eps) return false;
        }
        return true;
    }

    /** the largest translation component of the modelview at {@code o} (float) */
    private static float maxTranslation(float[] mv, int o) {
        return Math.max(Math.abs(mv[o + 12]), Math.max(Math.abs(mv[o + 13]), Math.abs(mv[o + 14])));
    }

    /** bake statistics per frame over {@code n} frames (benchmark / diagnostics log) */
    public static String bakeStats(double n) {
        return String.format(java.util.Locale.ROOT, "on=%s replays=%.1f draws=%.1f bakes=%d bakeMs=%.2f runDraws=%d skipped=%d MB=%.1f superseded=%s",
                RenderPerf.replaybake, BAKED_REPLAYS / n, BAKED_REPLAY_DRAWS / n, ReplayBake.BAKES, ReplayBake.BAKE_NANOS / 1.0E6D,
                ReplayBake.BAKED_RUN_DRAWS, ReplayBake.BAKE_SKIPPED, ReplayBake.bytes / 1048576.0D, java.util.Arrays.toString(SUPERSEDED));
    }

    public static void resetBakeStats() {
        BAKED_REPLAYS = BAKED_REPLAY_DRAWS = 0L;
    }

    public static void resetStats() {
        java.util.Arrays.fill(FAILS, 0L);
        java.util.Arrays.fill(REFUSED, 0L);
        RECORDED = REPLAYED = REPLAYED_DRAWS = MOVED_REPLAYS = LANE_DRAWS = 0L;
    }
}
