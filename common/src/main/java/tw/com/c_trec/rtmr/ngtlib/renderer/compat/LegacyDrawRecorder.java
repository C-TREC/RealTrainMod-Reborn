package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.ShaderInstance;
import org.joml.Matrix4d;
import org.joml.Matrix4f;

/**
 * records what one pack script call draws through
 * {@link LegacyGL} and draws the same again later without running the script (tw.com.c_trec.rtmr.render.RailScriptThrottle:
 * the renderRailDynamic script of distant rail cores).
 * <p>
 * A record is the sequence of draws the call made, each with the mesh (a display-list / static mesh, never immediate
 * geometry), its mesh flags, the whole fixed-function state ({@code LegacyGL.State}: colour, lightmap coordinates,
 * textures, blend / depth / cull / alpha ...), the legacy modelview and the texture matrix it was drawn with; plus the
 * state, matrices and stack depths before the call and after it. A replay sets that state / modelview before each draw
 * and calls the same {@code LegacyGL.draw} the display-list replay calls (so the draws take the same fast path /
 * batching), then leaves the state the call left. The modelview is replayed as recorded when the camera is the same as
 * when it was recorded (same start matrix, same block offset: bit for bit the same draws); after a camera move it is the
 * recorded transform relative to the start matrix (computed in double), under the current start matrix and offset.
 * <p>
 * Nothing is recorded (the call is run every time) when the call does anything a record cannot hold: immediate geometry
 * (glBegin / Tessellator: the streamed storage is reused), a display list compiled or deleted, GL use outside LegacyGL's
 * draw path (any GlStateManager call that is not LegacyGL's own: vanilla rendering, texture parameters, raw GL calls RTM
 * reports), a nested legacy section, vanilla state restore, a shader change, GL_SELECT picking, a legacy projection,
 * point lights / lightmap texgen (eye space, camera dependent), glLineWidth, a pack texture still loading, the stacks or
 * matrix mode not as they were before the call, or an error in the script. A replay is refused (and the caller runs
 * the script) when the state / stacks before it are not those of the record, a mesh was closed since (pack reload, list recompiled), or the
 * shader changed. Render thread only.
 */
@Environment(EnvType.CLIENT)
public final class LegacyDrawRecorder {
    private LegacyDrawRecorder() {
    }

    /** why a call could not be recorded ({@link #fail}) */
    public static final int F_TRANSIENT = 0, F_GL = 1, F_LIST = 2, F_SECTION = 3, F_SELECT = 4, F_STATE = 5, F_STACK = 6,
            F_ERROR = 7, F_SIZE = 8, F_START = 9, F_VOLATILE = 10;

    /** bumped by a shader change (records of an older one are not replayed) */
    static int epoch;
    /** the capture in progress, null = none */
    static Record cap;

    /** a recording is running (an outer record - retained renderer - takes the draws of nested callers) */
    public static boolean capturing() {
        return cap != null;
    }
    private static int capFail = -1;
    /**
     * what the hooks called from pack scripts ({@link #volatileInput}, {@link #inputRead}, {@link #tickRead},
     * {@link #wheelsRead}) note, written without checking for a capture: a script the JIT compiled while nothing was
     * recorded has a capture branch pruned there, and once recording starts every call would trap back into the
     * interpreter for good. {@code strictFail}: {@link #F_VOLATILE} during a strict capture, otherwise -1
     */
    private static int strictFail = -1;
    private static boolean inputFlag, tickFlag, wheelsFlag;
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
        /**
         * the call read the wheel rotation (EntityVehicleBase#getWheelRotationR / L: a steam engine's rods, wheels drawn
         * with the body): while the wheels turn it draws differently every frame and runs instead of being replayed
         */
        public boolean readsWheels;
        /**
         * the call read the vehicle's tick counter (EntityPartsRenderer#getTick: fans, wipers, blinking lamps animated by
         * the tick): it draws the same for all frames of one tick and differently in the next, so a record of it holds
         * for the tick it was made in only (VehicleRenderCache puts the tick into the signature)
         */
        public boolean readsTick;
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
        /**
         * the texture bound when the call began is what the renderer before it left bound (it
         * depends on the drawing order). A call that binds its own before any draw / texture parameter / read of the
         * binding ({@link #texLive}: not {@link #texRead}) draws the same with any: the input binding is not compared and a
         * replay keeps the one of now (and leaves its own when it bound one, {@link #texSet}). Block entity records also
         * leave the current normal live this way ({@link #normalLive}, as vehicle records). glPopAttrib does not give a
         * binding back (LegacyGL#popAttrib). -Drtm.perf.liveinputs=false: compared like every other input
         */
        boolean texRead, texSet, texLive;
        /** per glPushAttrib made by the call (up to 64 deep): the normal was set by then */
        long normalPushed;
        int normalDepth;
        /** RawMeshCache entries of the immediate geometry the call drew (kept alive by replays) */
        java.util.ArrayList<Object> raw;
        /** the runs of this record baked into single meshes (ReplayBake), null = none */
        ReplayBake.Baked baked;
        int replays;
        boolean bakeTried;
        /** SectionStore: the record waits to be baked into its region with others (no bake of its own meanwhile) */
        public boolean regionBound;
        /**
         * glTexParameteri calls of the call (TexParams), 4 ints each: index of the draw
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

    /**
     * {@link #begin(double, double, double, boolean)}; {@code strict} (retained renderer): a call reading inputs that change
     * on their own (time, camera, shared data) is not recordable, see {@link #volatileInput}
     */
    public static boolean begin(double x, double y, double z, boolean eyeLive, boolean strict) {
        if (LegacyGL.farTap != null) return false; // the far view takes the draws (a record of them would hold none)
        if (cap != null) {
            fail(F_START);
            return false;
        }
        LegacyGL.State s = LegacyGL.state;
        if (LegacyGL.shader == null || LegacyGL.beginDepth == 0 || LegacyGL.selectMode || LegacyGL.isRecording()
                || LegacyGL.customProjection() || (!eyeLive && (s.lightGen || s.pointLights != 0)) || LegacyGL.batchSuppress > 0
                || (!RenderPerf.iristhrottle && IrisCompat.loaded() && IrisCompat.isShaderPackInUse())) {
            return false;
        }
        Record r = new Record();
        r.eyeLive = eyeLive;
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
        strictFail = strict ? F_VOLATILE : -1;
        inputFlag = tickFlag = wheelsFlag = false;
        return true;
    }

    /** ends the recording started by {@link #begin}: the record, or null when the call could not be recorded */
    public static Record end(boolean callOk) {
        Record r = cap;
        cap = null;
        strictFail = -1;
        if (r == null) return null;
        r.readsInput = inputFlag;
        r.readsTick = tickFlag;
        r.readsWheels = wheelsFlag;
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
        if (capFail >= 0) return null;
        r.out = LegacyGL.state.copy();
        if (r.lightSplit < 0) r.lightSplit = r.n;
        r.lightLive = r.eyeLive && !r.lightPopped;
        r.normalLive = (r.eyeLive || LIVE_INPUTS) && !r.normalRead && !r.normalPopped;
        r.texLive = LIVE_INPUTS && !r.texRead;
        r.lastBX = OpenGlHelper.lastBrightnessX;
        r.lastBY = OpenGlHelper.lastBrightnessY;
        r.shadeModel = GL11.shadeModel;
        r.texEnvMode = GL11.texEnvMode;
        return r;
    }

    /**
     * the call being recorded reads an input that changes on its own - world or system
     * time, the camera, the renderer-wide data map, a tick counter - or has a side effect (particles, sounds): a strict
     * capture (block entities) is not recorded, so the call keeps running every frame as in 1.12. Captures that replay
     * on purpose with a recheck interval (vehicles, distant rails) are not affected.
     */
    public static void volatileInput() {
        capFail = Math.max(capFail, strictFail);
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

    /** block entity records leave the current normal / bound texture they do not read live (Record#texLive) */
    static final boolean LIVE_INPUTS = !"false".equals(System.getProperty("rtm.perf.liveinputs"));

    /** the call being recorded binds a texture (see Record#texLive) */
    static void textureSet() {
        Record r = cap;
        if (r != null) r.texSet = true;
    }

    /** the call being recorded reads the texture binding (see Record#texLive) */
    static void textureRead() {
        Record r = cap;
        if (r != null && !r.texSet) r.texRead = true;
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
        inputFlag = true;
        capFail = Math.max(capFail, strictFail);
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
        wheelsFlag = true;
    }

    /** the call being recorded reads the tick counter of the entity it draws (see Record#readsTick) */
    public static void tickRead() {
        tickFlag = true;
    }

    /** the call being recorded did something a record cannot hold */
    static void fail(int why) {
        if (cap != null && capFail < 0) capFail = why;
    }

    /**
     * {@link #fail}({@link #F_GL}): GL use outside LegacyGL's draw path; {@code what} names the GL call (null = the
     * caller's caller)
     */
    static void failGl(String what) {
        if (cap == null || capFail >= 0) return;
        capFail = F_GL;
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
        if (!r.texSet && r.in != null && r.in.texture == tex) r.texRead = true; // the texture the renderer before it left bound
        if (r.texHoist) {
            // a draw before it with that texture, or another value of the same parameter: made in its place only
            // or the texture that was bound when the call began (a script changing whatever the renderer before it left
            // bound): which texture that is depends on what was drawn before, which a region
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
        if (!r.texSet) r.texRead = true; // drawn with the texture bound before the call (see Record#texLive)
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
        if (r.shader != LegacyGL.shader || r.epochAt != epoch) return false;
        if (LegacyGL.MODELVIEW.size() != r.mvDepth || LegacyGL.PROJECTION.size() != r.projDepth
                || LegacyGL.TEXTURE.size() != r.texDepth || LegacyGL.ATTRIB_STACK.size() != r.attribDepth
                || LegacyGL.matrixMode != r.matrixMode || LegacyGL.beginDepth != r.beginDepth || LegacyGL.selectMode
                || LegacyGL.isRecording() || LegacyGL.batchSuppress > 0 || !LegacyGL.TEXTURE.peek().equals(r.texIn)) {
            return false;
        }
        if (!inputFits(r, LegacyGL.state)) return false;
        if (r.raw != null) RawMeshCache.touch(r.raw, System.nanoTime());
        int n = r.n;
        for (int i = 0; i < n; ++i) {
            if (!r.mesh[i].live()) return false;
        }
        if (RenderPerf.replaybake) {
            ReplayBake.Baked b = r.baked;
            if (b != null && !b.live()) {
                ReplayBake.free(b);
                r.baked = b = null;
            }
            if (b == null && !r.bakeTried && !r.regionBound && (r.texOpN == 0 || r.texHoist) && ++r.replays >= ReplayBake.MIN_REPLAYS && ReplayBake.mayBake()) {
                r.bakeTried = true;
                r.baked = b = ReplayBake.bake(r, n, r.mesh, r.flags, r.st, r.tex);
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
                    applyState(r, live, s, i < r.lightSplit, r.normalLive, false);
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
            applyState(r, live, r.out, r.lightSplit == r.n, r.normalLive && !r.normalSet, r.texLive && !r.texSet);
            lineWidthOut(r.out);
            if (!r.lightLive || r.lightSplit < r.n) {
                OpenGlHelper.lastBrightnessX = r.lastBX;
                OpenGlHelper.lastBrightnessY = r.lastBY;
            }
            GL11.shadeModel = r.shadeModel;
            GL11.texEnvMode = r.texEnvMode;
        }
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

    /**
     * {@link #replay} of a record with a bake (state and stacks checked): per op the state / texture matrix as recorded
     * and the modelview {@link #replay} gives its (first) draw - the same matrix bit for bit, so the run's vertices
     * (unchanged copies) land where the recorded draws do
     */
    private static void replayBaked(Record r, ReplayBake.Baked b, double x, double y, double z) {
        b.lastUsed = ReplayBake.passNanos;
        Matrix4f top = LegacyGL.MODELVIEW.peek();
        Matrix4f texTop = LegacyGL.TEXTURE.peek();
        boolean exact = top.equals(r.start) && x == r.x && y == r.y && z == r.z;
        if (!exact) {
            if (r.rel == null) relative(r);
            TMP_C.set(top).translate(x - r.x, y - r.y, z - r.z);
        }
        TMP_START.set(top);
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
                    applyState(r, live, s, b.first[k] < r.lightSplit, r.normalLive, false);
                    applied = s;
                }
                if (t != appliedTex) {
                    texTop.set(t);
                    appliedTex = t;
                }
                // a baked run: the modelview of its first draw, whose draws all had that one (ReplayBake#bake)
                int i = b.first[k];
                if (exact) {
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
            applyState(r, live, r.out, r.lightSplit == r.n, r.normalLive && !r.normalSet, r.texLive && !r.texSet);
            lineWidthOut(r.out);
            if (!r.lightLive || r.lightSplit < r.n) {
                OpenGlHelper.lastBrightnessX = r.lastBX;
                OpenGlHelper.lastBrightnessY = r.lastBY;
            }
            GL11.shadeModel = r.shadeModel;
            GL11.texEnvMode = r.texEnvMode;
        }
    }

    /**
     * {@code next} replaces {@code prev} (the caller keeps only {@code next}): when both draw the same ({@code sameOut},
     * {@link #sameOutput}) the bake of {@code prev} serves {@code next}, otherwise it is freed
     */
    public static void supersede(Record prev, Record next, boolean sameOut) {
        supersede(prev, next, sameOut, 0);
    }

    /** {@code kind}: 0 rails, 1 vehicles and block entities */
    public static void supersede(Record prev, Record next, boolean sameOut, int kind) {
        if (prev == null || prev == next) return;
        ReplayBake.Baked b = prev.baked;
        if (b == null) {
            // a record found not bakeable: the equal one that replaces it is not planned again
            if (prev.bakeTried && sameOut && next != null) next.bakeTried = true;
            return;
        }
        prev.baked = null;
        if (next != null && next.baked == null && b.live() && prev.shader == next.shader && prev.epochAt == next.epochAt
                && prev.eyeLive == next.eyeLive && sameBakeInput(b, next)) {
            next.baked = b;
            next.bakeTried = true;
            ReplayBake.own(next, b);
        } else {
            ReplayBake.free(b);
        }
    }

    /**
     * {@code r} draws what bake {@code b} was made from: the same meshes, mesh flags, states and texture matrices, and
     * the draws of each baked run still under one modelview (it is drawn under the one of its first draw in {@code r},
     * ReplayBake#bake), not split by its own Record#lightSplit. The modelviews themselves may differ from the baked
     * record's (the camera moved, a rail script translates by the camera-relative offset): the run's vertices are the
     * recorded ones, not moved. The states before / after the call do not matter (a replay takes them from its own record).
     */
    private static boolean sameBakeInput(ReplayBake.Baked b, Record r) {
        int n = b.srcN;
        if (r.n != n) return false;
        for (int i = 0; i < n; ++i) {
            if (r.mesh[i] != b.srcMesh[i] || r.flags[i] != b.srcFlags[i] || !r.tex[i].equals(b.srcTex[i])) return false;
            LegacyGL.State sa = b.srcSt[i], sb = r.st[i];
            if (sa != sb && (r.eyeLive ? !sa.sameExceptEye(sb) : !sa.sameKeep(sb, r.normalLive, false))) return false;
        }
        for (int k = 0; k < b.ops; ++k) {
            int first = b.first[k];
            for (int j = first + 1, end = b.end[k]; j < end; ++j) {
                if (j == r.lightSplit || !ReplayBake.sameModelview(r, first, j)) return false;
            }
        }
        return true;
    }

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
        return r.eyeLive ? now.sameLive(r.in, r.lightLive, r.normalLive, r.texLive) : now.sameKeep(r.in, r.normalLive, r.texLive);
    }

    /**
     * the recorded state {@code s} made current, the live fields of a vehicle record kept: the lightmap coordinates
     * ({@code liveLight}: a draw before Record#lightSplit), the current normal ({@code liveNormal})
     */
    private static void applyState(Record r, LegacyGL.State live, LegacyGL.State s, boolean liveLight, boolean liveNormal, boolean liveTex) {
        if (r.eyeLive) live.setLive(s, r.lightLive && liveLight, liveNormal, liveTex);
        else if (liveNormal || liveTex) live.setKeep(s, liveNormal, liveTex);
        else live.set(s);
    }

    /** two recorded states the same (vehicle mode: but the live fields, see {@link #applyState}) */
    private static boolean sameState(Record r, LegacyGL.State a, LegacyGL.State b, boolean liveLight, boolean liveNormal, boolean liveTex) {
        return r.eyeLive ? a.sameLive(b, r.lightLive && liveLight, liveNormal, liveTex) : a.sameKeep(b, liveNormal, liveTex);
    }


    /**
     * the two records were made under the same start matrix and block offset: their replays (at any camera) compute the
     * same modelviews for the same recorded ones, bit for bit - coplanar faces of both get the same depth
     */
    public static boolean sameStart(Record a, Record b) {
        return a.start.equals(b.start) && a.x == b.x && a.y == b.y && a.z == b.z;
    }

    public static boolean sameOutput(Record a, Record b) {
        if (a == null || b == null || a.n != b.n || a.eyeLive != b.eyeLive || a.lightLive != b.lightLive || a.lightSplit != b.lightSplit || a.normalLive != b.normalLive || a.normalSet != b.normalSet || a.texLive != b.texLive || a.texSet != b.texSet || a.shader != b.shader || a.epochAt != b.epochAt
                || ((!a.lightLive || a.lightSplit < a.n) && (a.lastBX != b.lastBX || a.lastBY != b.lastBY)) || a.shadeModel != b.shadeModel || a.texEnvMode != b.texEnvMode
                || !a.texIn.equals(b.texIn) || !sameTexOps(a, b)) {
            return false;
        }
        if (!sameState(a, a.out, b.out, a.lightSplit == a.n, a.normalLive && !a.normalSet, a.texLive && !a.texSet)) return false;
        if (!sameState(a, a.in, b.in, true, a.normalLive, a.texLive)) return false;
        int n = a.n;
        for (int i = 0; i < n; ++i) {
            if (a.mesh[i] != b.mesh[i] || a.flags[i] != b.flags[i] || !a.tex[i].equals(b.tex[i])) return false;
            LegacyGL.State sa = a.st[i], sb = b.st[i];
            if (sa != sb && !sameState(a, sa, sb, i < a.lightSplit, a.normalLive, false)) return false;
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
}
