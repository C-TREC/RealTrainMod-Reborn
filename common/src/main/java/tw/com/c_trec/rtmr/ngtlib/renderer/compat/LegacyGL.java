package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.OverlayTexture;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import tw.com.c_trec.rtmr.render.gpu.GpuBuffers;
import tw.com.c_trec.rtmr.render.gpu.GpuCaps;
import tw.com.c_trec.rtmr.render.gpu.GpuDraw;
import tw.com.c_trec.rtmr.render.gpu.GpuProbes;
import tw.com.c_trec.rtmr.render.gpu.GpuPrograms;
import tw.com.c_trec.rtmr.render.gpu.GpuState;
import tw.com.c_trec.rtmr.render.gpu.GpuTextures;
import tw.com.c_trec.rtmr.render.gpu.GpuVertexArrays;

import java.nio.FloatBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import tw.com.c_trec.rtmr.ngtlib.renderer.compat.ListCompiler.Rec;

/**
 * Emulation of the OpenGL 1.x fixed-function subset that RTM / NGTLib and add-on pack scripts use,
 * on top of the 1.20.4 core-profile renderer.
 * <ul>
 *   <li>Matrix stacks (modelview / texture / projection) are kept here; the modelview base is the pose handed in
 *       by the vanilla renderer through {@link #begin(Matrix4f)}.</li>
 *   <li>Display lists are recorded as op lists; their geometry becomes GPU {@link VertexBuffer}s, so replaying a list
 *       costs about the same as glCallList did.</li>
 *   <li>Geometry is drawn with the {@code rtm:legacy_gl} shader which reproduces texture/colour/lighting/lightmap/
 *       alpha-test/fog behaviour of the old pipeline.</li>
 * </ul>
 * Render thread only.
 */
@Environment(EnvType.CLIENT)
public final class LegacyGL {
    private LegacyGL() {
    }

    // ---------------------------------------------------------------- shader

    static ShaderInstance shader;

    public static void setShader(ShaderInstance s) {
        flushBatch();
        // port (perf, LegacyDrawRecorder): recorded draws name the shader / textures of their time
        LegacyDrawRecorder.epoch++;
        if (LegacyDrawRecorder.cap != null) LegacyDrawRecorder.fail(LegacyDrawRecorder.F_SECTION);
        if (appliedShader != null && tw.com.c_trec.rtmr.mixin.client.ShaderInstanceAccessor.rtm$getLastProgramId() == appliedShader.getId()) {
            appliedShader.clear(); // shader reload: do not leave a deleted program current (see drawBound)
        }
        appliedShader = null;
        fastShader = null;
        shader = s;
    }

    // ---------------------------------------------------------------- matrices

    static final Deque<Matrix4f> MODELVIEW = new ArrayDeque<>();
    static final Deque<Matrix4f> TEXTURE = new ArrayDeque<>();
    static final Deque<Matrix4f> PROJECTION = new ArrayDeque<>();
    static Deque<Matrix4f> current = MODELVIEW;
    static int matrixMode = GL11.GL_MODELVIEW;
    /** true while a vanilla-supplied base is active; outside of it the stack still works but draws use identity */
    static int beginDepth;
    /** per section: vanilla normal matrix x inverse(normal matrix of the section pose); see begin(pose, normal) */
    static final Deque<Matrix3f> NORMAL_FIX = new ArrayDeque<>();
    private static final Matrix3f NO_NORMAL_FIX = new Matrix3f();

    static {
        MODELVIEW.push(new Matrix4f());
        TEXTURE.push(new Matrix4f());
        PROJECTION.push(new Matrix4f());
    }

    /**
     * Start a legacy render section. {@code pose} is the vanilla PoseStack pose at the point where the old code
     * would have been called (camera-relative, like 1.12.2's GL modelview inside entity renderers).
     */
    public static void begin(Matrix4f pose) {
        begin(pose, false);
    }

    /**
     * {@link #begin(Matrix4f)} with the normal matrix of the vanilla PoseStack entry. In 1.20 the two can disagree:
     * GuiGraphics#renderItem flips y with {@code mulPoseMatrix(scaling(1, -1, 1))}, which changes the pose but not the
     * normal matrix, and the GUI item lights (Lighting#setupFor3DItems) are set for that normal matrix. A legacy
     * normal matrix taken from the pose alone (1.12 GL: inverse transpose of the modelview, flip included, with the
     * 1.12 GUI lights set for it) then lights an item icon upside down: top faces dark. With this the section's
     * normals are those of the vanilla entry times the legacy GL transforms made inside the section, as vanilla item
     * models are lit. Item / block entity renderers pass {@code poseStack.last().normal()}.
     */
    public static void begin(Matrix4f pose, Matrix3f vanillaNormal) {
        begin(pose, false);
        Matrix3f poseNormal = pose.normal(new Matrix3f());
        if (Math.abs(poseNormal.determinant()) > 1.0E-12F) {
            NORMAL_FIX.pop();
            NORMAL_FIX.push(new Matrix3f(vanillaNormal).mul(poseNormal.invert()));
        }
    }

    /**
     * the normal matrix of the legacy modelview {@code mv} of the current section (GL: its inverse transpose),
     * corrected to the vanilla normal matrix of the section (see {@link #begin(Matrix4f, Matrix3f)})
     */
    public static Matrix3f normalMatrix(Matrix4f mv, Matrix3f dest) {
        mv.normal(dest);
        Matrix3f fix = NORMAL_FIX.peek();
        if (fix != null && fix != NO_NORMAL_FIX) {
            fix.mul(dest, dest);
        }
        return dest;
    }

    /**
     * {@link #begin(Matrix4f)}; {@code crossBatch}: a block entity section of the level's block entity pass
     * (TileEntitySpecialRenderer, followed by {@link #end()} and {@link #restoreVanillaState()}) whose opaque batched
     * draws may stay pending past its end and take in those of the next sections ({@link RenderPerf#crossbatch})
     */
    public static void begin(Matrix4f pose, boolean crossBatch) {
        RegionBake.applyPendingOut(); // port (perf, T4): the state the covered calls before this one left
        if (LegacyDrawRecorder.cap != null) LegacyDrawRecorder.fail(LegacyDrawRecorder.F_SECTION); // nested section
        // pending draws carried over from the previous block entity section stay pending (see Batch)
        if (!(crossBatch && beginDepth == 0 && Batch.carried && canCarry())) flushBatch(3);
        if (beginDepth == 0) {
            crossSection = crossBatch;
            resetProjectionBase();
        }
        beginDepth++;
        // another renderer may have switched the GL program without telling vanilla (Sodium terrain: glUseProgram 0),
        // so the first draw of every section applies the shader in full (or, crossbatch, goes into the pending batch:
        // that draws with a program it binds itself)
        // port (perf, RenderPerf.iriscarry): the Iris program the previous block entity section left applied stays in
        // use for the next one when nothing but RTM ran in between (any other GL call ends the carry, onExternalGl)
        if (irisCarry && !(crossBatch && beginDepth == 1 && carryPass())) endIrisCarry();
        if (!irisCarry) irisInSection = false;
        appliedInSection = false;
        if (!keepFastInputs()) fastShader = null;
        MODELVIEW.push(new Matrix4f(pose));
        NORMAL_FIX.push(NO_NORMAL_FIX);
        if (beginDepth == 1) {
            LegacyMeshArena.currentVao = -1; // unknown: other renderers bind vertex arrays with raw GL calls
            depthClamp = RenderPerf.cull && GpuState.isEnabled(0x864F /* GL_DEPTH_CLAMP */);
            // 1.12: vanilla (RenderHelper.enableStandardItemLighting) turned GL_LIGHT0/1 on before the entity / tile
            // entity passes, and the custom point lights are always switched off again by their callers
            state.light0 = true;
            state.light1 = true;
            state.pointLights = 0;
            // port (perf, fix): their positions / colours as well - every caller sets them again before it turns a
            // light on (RenderUtil#enableCustomLighting); left over, the positions (stored in eye space, a car's
            // interior lights) made the GL state of every later renderer depend on the camera, so the rail script
            // replay saw a different state before each frame while the camera moved and refused every replay
            java.util.Arrays.fill(state.pointPos, 0.0F);
            java.util.Arrays.fill(state.pointSpec, 0.0F);
            // 1.12: vanilla turned the fog on again for every world pass (EntityRenderer#setupFog); a glDisable(GL_FOG)
            // of 1.12 code (SuperRailBuilderX's tool GUI drawn from its entity renderer) lasts until then
            state.fog = true;
        }
    }

    public static void end() {
        if (LegacyDrawRecorder.cap != null) LegacyDrawRecorder.fail(LegacyDrawRecorder.F_SECTION);
        // crossbatch: opaque pending draws of a block entity section are carried past its end
        boolean carry = crossSection && beginDepth == 1 && Batch.count != 0 && Batch.opaque() && canCarry();
        boolean crossWas = crossSection && beginDepth == 1;
        if (!carry) flushBatch(4);
        MODELVIEW.pop();
        if (MODELVIEW.isEmpty()) {
            MODELVIEW.push(new Matrix4f());
        }
        if (!NORMAL_FIX.isEmpty()) {
            NORMAL_FIX.pop();
        }
        beginDepth = Math.max(0, beginDepth - 1);
        if (!keepFastInputs()) fastShader = null;
        if (beginDepth == 0) {
            resetProjectionBase();
            crossSection = false;
            if (carry) {
                // the flush puts back what restoreVanillaState leaves (Batch.flush)
                Batch.carried = true;
                ownGl++;
                try {
                    releaseVao();
                } finally {
                    ownGl--;
                }
            } else {
                ownGl++; // not a foreign GL call (keeps an Iris carry, see below)
                try {
                    releaseVao();
                } finally {
                    ownGl--;
                }
            }
            if (crossWas && irisCanCarry()) {
                irisCarry = true;
            } else {
                clearIris();
            }
        }
    }

    // ---------------------------------------------------------------- Iris program carried across block entity sections

    /**
     * port (perf, RenderPerf.iriscarry): the Iris program applied by the last draw of a block entity section is left
     * applied (no ExtendedShader#clear) when the section ends, so that the next block entity section of the same pass
     * draws through the fast path of {@link #drawIris} instead of a full apply (Iris framebuffer bind, all Iris uniforms /
     * samplers / images) plus a clear (main framebuffer bind) per block entity. Ends (clear as before) at the first GL
     * call that is not RTM's own (GlStateManagerBatchMixin -> onExternalGl), when a section of another kind begins, when
     * the next draw is not an Iris draw, and when the block entity pass ends.
     */
    private static boolean irisCarry;

    private static boolean irisCanCarry() {
        return RenderPerf.iriscarry && carryPass() && carryPassIris() && irisApplied != null && irisInSection
                && recording == null && !selectMode && IrisCompat.lastApplied() == irisApplied;
    }

    /**
     * port (fix, retained renderer): a block entity section in which a region was baked (vertex buffers read back and
     * uploaded) does not carry the Iris program on: later block entities drew with stale state (stress bench 2026-12-05,
     * sign boards too bright at night under Complementary with regions on); the next draw applies its program in full
     */
    public static void endIrisCarryHere() {
        irisInSection = false;
    }

    private static void endIrisCarry() {
        irisCarry = false;
        irisInSection = false;
        clearIris();
    }

    // ---------------------------------------------------------------- cross-section batching (RenderPerf.crossbatch)

    /** the outermost legacy section is a block entity section that may carry its batched draws (begin(pose, true)) */
    private static boolean crossSection;
    /** inside the level's block entity pass (LevelRendererBlockEntityPassMixin), Iris shader pack in use then */
    private static boolean blockEntityPass, blockEntityPassIris;

    /** a shader pack was in use at the start of the last entity / block entity pass (ReplayBake: its memory limit) */
    static boolean shaderPackPasses() {
        return blockEntityPassIris || entityPassIris;
    }
    /** draws added to the pending batch by a section that had not applied the shader itself (statistics) */
    public static long CROSS_DRAWS;

    /** the recorded fast-path inputs survive section boundaries (the cross-section route of fastDraw compares them) */
    private static boolean keepFastInputs() {
        return RenderPerf.crossbatch && RenderPerf.batch;
    }

    /** pending opaque draws may stay pending past a block entity section end */
    private static boolean canCarry() {
        return RenderPerf.crossbatch && RenderPerf.batch && RenderPerf.fastdraw && carryPass() && !carryPassIris()
                && recording == null && !selectMode && batchSuppress == 0;
    }

    /**
     * port (perf, user decision 2026-12-01, C1): inside the level's entity loop (profiler "entities" to its end) the
     * vehicle sections of RTM (RenderVehicleBase, begin(pose, true)) carry like block entity sections: the Iris program
     * (iriscarry) or the opaque pending batch (crossbatch) stays for the next vehicle; any other GL call ends it as in
     * the block entity pass (RenderPerf.vehiclecarry)
     */
    private static boolean entityPass, entityPassIris;

    /** inside a pass whose sections may carry (block entity loop or entity loop) */
    private static boolean carryPass() {
        return blockEntityPass || entityPass;
    }

    /** the carrying pass draws through an Iris shader pack */
    private static boolean carryPassIris() {
        return blockEntityPass ? blockEntityPassIris : entityPassIris;
    }

    /**
     * port (fix, 2026-12-02): the vertex format Iris gives NEW_ENTITY meshes when they are built (IrisCompat#extendsEntityFormat),
     * 0 vanilla / 1 Iris extended. Static meshes keep the format of the moment they were built: after a shader pack was
     * turned off in game the meshes built with it stayed in the Iris format (not arena eligible: no batching, every draw on
     * its own, 45 -> 21-30 fps in a friend's log), after one was turned on the vanilla ones lack the attributes the pack
     * reads (tangents for normal / PBR maps). A change rebuilds them as a resource reload does.
     */
    private static int meshFormat;
    public static int MESH_FORMAT_CHANGES;

    /** everything built is rebuilt at the start of the next level pass (an option decided at list compilation changed) */
    public static void requestMeshRebuild() {
        meshFormat = -1;
    }

    /** the bakes of replayed records are freed (RenderPerf.replaybake turned off); render thread */
    public static void freeReplayBakes() {
        if (RenderSystem.isOnRenderThread()) ReplayBake.freeAll();
    }

    /** start of a level pass: everything built with the other vertex format is rebuilt on its next use */
    private static void checkMeshFormat() {
        ReplayBake.beginPass();
        int now = IrisCompat.extendsEntityFormat() ? 1 : 0;
        if (now == meshFormat) return;
        meshFormat = now;
        MESH_FORMAT_CHANGES++;
        flushBatch();
        ReplayBake.freeAll();
        RegionBake.freeAll();
        // NGT display lists (models, rails, script lists): marked for recompilation as on a resource reload
        jp.ngt.ngtlib.renderer.GLHelper.initGLList();
        ModelListCache.clear();
        RawMeshCache.clear();
        // records name meshes of the old format: not replayed, made again
        LegacyDrawRecorder.epoch++;
    }

    /** LevelRenderer#renderLevel: the entity loop starts (profiler "entities") */
    public static void beginEntityPass() {
        checkMeshFormat();
        if (irisCarry) endIrisCarry();
        flushBatch(6);
        entityPass = RenderPerf.vehiclecarry;
        entityPassIris = IrisCompat.loaded() && IrisCompat.isShaderPackInUse();
    }

    /** LevelRenderer#renderLevel: the entity loop is over (before its endLastBatch, and renderLevel's end) */
    public static void endEntityPass() {
        if (!entityPass) return;
        if (irisCarry) endIrisCarry();
        entityPass = false;
        flushBatch(6);
    }

    /** level block entity passes begun (a level rendered twice in a frame begins two) */
    public static long blockEntityPasses;

    /** LevelRenderer#renderLevel: the block entity loop starts (profiler "blockentities") */
    public static void beginBlockEntityPass() {
        blockEntityPasses++;
        checkMeshFormat();
        if (irisCarry) endIrisCarry();
        flushBatch(6);
        blockEntityPass = true;
        blockEntityPassIris = IrisCompat.loaded() && IrisCompat.isShaderPackInUse();
    }

    /** LevelRenderer#renderLevel: the block entity loop is over (profiler "destroyProgress", and renderLevel's end) */
    public static void endBlockEntityPass() {
        if (irisCarry) endIrisCarry();
        blockEntityPass = false;
        flushBatch(6);
    }

    public static Matrix4f modelView() {
        return MODELVIEW.peek();
    }

    public static void matrixMode(int mode) {
        if (recording != null && rec(Rec.i(ListCompiler.MATRIX_MODE, mode))) return;
        matrixMode = mode;
        current = switch (mode) {
            case GL11.GL_TEXTURE -> TEXTURE;
            case GL11.GL_PROJECTION -> PROJECTION;
            default -> MODELVIEW;
        };
    }

    public static int getMatrixMode() {
        return matrixMode;
    }

    public static void pushMatrix() {
        if (recording != null && rec(Rec.of(ListCompiler.PUSH))) return;
        current.push(new Matrix4f(current.peek()));
    }

    public static void popMatrix() {
        if (recording != null && rec(Rec.of(ListCompiler.POP))) return;
        if (current.size() > 1) {
            current.pop();
        }
    }

    public static void loadIdentity() {
        if (recording != null && rec(Rec.of(ListCompiler.IDENTITY))) return;
        touchProjectionBase(true);
        current.peek().identity();
    }

    public static void translate(float x, float y, float z) {
        if (recording != null && rec(Rec.f(ListCompiler.TRANSLATE, x, y, z))) return;
        touchProjectionBase(false);
        current.peek().translate(x, y, z);
    }

    public static void rotate(float angleDeg, float x, float y, float z) {
        if (recording != null && rec(Rec.f(ListCompiler.ROTATE, angleDeg, x, y, z))) return;
        float len = (float) Math.sqrt(x * x + y * y + z * z);
        if (len == 0.0F) return;
        touchProjectionBase(false);
        current.peek().rotate((float) Math.toRadians(angleDeg), x / len, y / len, z / len);
    }

    public static void scale(float x, float y, float z) {
        if (recording != null && rec(Rec.f(ListCompiler.SCALE, x, y, z))) return;
        touchProjectionBase(false);
        current.peek().scale(x, y, z);
    }

    public static void multMatrix(FloatBuffer m) {
        Matrix4f mat = new Matrix4f().set(m.duplicate());
        if (recording != null && rec(new Rec(ListCompiler.MULT, null, null, new Object[]{mat}))) return;
        applyMult(mat);
    }

    public static void loadMatrix(FloatBuffer m) {
        Matrix4f mat = new Matrix4f().set(m.duplicate());
        if (recording != null && rec(new Rec(ListCompiler.LOAD, null, null, new Object[]{mat}))) return;
        applyLoad(mat);
    }

    public static void ortho(double l, double r, double b, double t, double n, double f) {
        if (recording != null && rec(Rec.f(ListCompiler.ORTHO, (float) l, (float) r, (float) b, (float) t, (float) n, (float) f))) return;
        touchProjectionBase(false);
        current.peek().ortho((float) l, (float) r, (float) b, (float) t, (float) n, (float) f);
    }

    private static void applyMult(Matrix4f mat) {
        touchProjectionBase(false);
        current.peek().mul(mat);
    }

    private static void applyLoad(Matrix4f mat) {
        touchProjectionBase(true);
        current.peek().set(mat);
        // vanilla's projection loaded back (what glGetFloat(GL_PROJECTION_MATRIX) gave): follow vanilla again
        if (projectionSet && current == PROJECTION && PROJECTION.size() == 1 && mat.equals(RenderSystem.getProjectionMatrix())) {
            projectionSet = false;
        }
    }

    /**
     * port: the base entry of the projection stack stands for vanilla's projection (RenderSystem), so 1.12 code that
     * pushes and sets its own projection is drawn with it (see {@link #customProjection}). 1.12 code may also change the
     * current projection without a push and load the saved one back afterwards: SuperRailBuilderX draws its tool GUI from
     * the tool's entity renderer with glMatrixMode(GL_PROJECTION) + glLoadIdentity + glOrtho, restored with glLoadMatrix
     * of what glGetFloat(GL_PROJECTION_MATRIX) gave ("projection / texture stacks can already be full inside RTM's
     * renderer"). Such a change made the base entry the projection until vanilla's is loaded back or the legacy
     * section ends; before, it was ignored (the GUI was drawn in the world's perspective, culled: never visible).
     */
    static boolean projectionSet;

    /** a projection of the 1.12 code is current (instead of vanilla's): pushed, or the base entry changed */
    public static boolean customProjection() {
        return PROJECTION.size() > 1 || projectionSet;
    }

    /** the current legacy projection (the code's own, else vanilla's) */
    public static Matrix4f projection() {
        return customProjection() ? PROJECTION.peek() : RenderSystem.getProjectionMatrix();
    }

    /** before a matrix operation: on the base projection entry, it now holds the code's own projection */
    private static void touchProjectionBase(boolean replaces) {
        if (current == PROJECTION && PROJECTION.size() == 1 && !projectionSet) {
            projectionSet = true;
            // 1.12: an operation on the current projection multiplies onto vanilla's
            if (!replaces) PROJECTION.peek().set(RenderSystem.getProjectionMatrix());
        }
    }

    /** the base projection entry follows vanilla again (a legacy section ends) */
    private static void resetProjectionBase() {
        if (projectionSet) {
            projectionSet = false;
            PROJECTION.peekLast().identity(); // the base entry (push = addFirst)
        }
    }

    /** glGetFloat(GL_MODELVIEW_MATRIX / GL_PROJECTION_MATRIX / GL_TEXTURE_MATRIX, buf) */
    public static boolean getMatrix(int pname, FloatBuffer out) {
        Matrix4f m = switch (pname) {
            case GL11.GL_MODELVIEW_MATRIX -> MODELVIEW.peek();
            case GL11.GL_PROJECTION_MATRIX -> customProjection() ? PROJECTION.peek() : RenderSystem.getProjectionMatrix();
            case GL11.GL_TEXTURE_MATRIX -> TEXTURE.peek();
            default -> null;
        };
        if (m == null) return false;
        m.get(out.position(), out);
        return true;
    }

    // ---------------------------------------------------------------- state

    static final class State {
        float r = 1, g = 1, b = 1, a = 1;
        boolean texture2D = true;
        boolean lighting;
        /** GL_FOG: false = no fog on the legacy draws (1.12 glDisable(GL_FOG)); true = vanilla's fog uniforms */
        boolean fog = true;
        boolean blend;
        int blendSrc = GL11.GL_SRC_ALPHA, blendDst = GL11.GL_ONE_MINUS_SRC_ALPHA;
        boolean cull = true;
        /** port (perf): glCullFace (GL_BACK / GL_FRONT / GL_FRONT_AND_BACK), applied with the draws like the other state */
        int cullFace = GL11.GL_BACK;
        /**
         * port (perf): glLineWidth. The legacy draws do not use it (core profile); kept for glGetFloat(GL_LINE_WIDTH) and
         * RenderSystem#lineWidth (put back by a replay)
         */
        float lineWidth = 1.0F;
        /** port (perf): core capabilities kept in the state (bits of {@link #stateCapBit}) */
        int caps;
        boolean alphaTest = true;
        float alphaRef = 0.1F;
        int alphaFunc = 0; // shader code, see alphaFuncCode
        /** glAlphaFunc as given, for glGetInteger(GL_ALPHA_TEST_FUNC) / glGetFloat(GL_ALPHA_TEST_REF) */
        int alphaFuncGL = GL11.GL_GREATER;
        float alphaRefGL = 0.1F;
        boolean depthTest = true;
        boolean depthMask = true;
        int depthFunc = GL11.GL_LEQUAL;
        boolean polygonOffset;
        float offsetFactor, offsetUnits;
        boolean colorR = true, colorG = true, colorB = true, colorA = true;
        int lightU = 240, lightV = 240;
        boolean lightmapTex = true;
        /** GL_TEXTURE_GEN_S/T (GL_EYE_LINEAR) on the lightmap unit: eye-space planes, see lightmapTexGen */
        boolean lightGen;
        final org.joml.Vector4f lightGenS = new org.joml.Vector4f(), lightGenT = new org.joml.Vector4f();
        /**
         * lightmap table mode (with lightGen): lightGenS gives a position along the table (0 .. lightTableCount - 1),
         * the lightmap coordinates come from lightTableU / V there, linear between neighbouring entries (see
         * {@link #lightmapTexGenTable})
         */
        int lightTableCount;
        final float[] lightTableU = new float[LIGHT_TABLE_MAX], lightTableV = new float[LIGHT_TABLE_MAX];
        int texture = -1;
        /** GL_LIGHT0 / GL_LIGHT1 (the two MC directional lights; on at the start of every legacy section) */
        boolean light0 = true, light1 = true;
        /** GL_LIGHT4..7 enabled (bit i = GL_LIGHT4 + i): the point lights of RenderUtil#enableCustomLighting */
        int pointLights;
        /** per point light: eye-space position (xyz) and specular colour (rgb), see {@link #pointLight} */
        final float[] pointPos = new float[12], pointSpec = new float[12];
        /**
         * GL current normal (object space, GL default 0, 0, 1): glNormal3f, and the last vertex normal of a draw that had
         * per-vertex normals (in 1.12 a draw from a normal array left its last normal current). Vertices without a normal
         * of their own (NGTTessellator / glBegin without setNormal / glNormal3f) are lit with it, as in 1.12.
         */
        float nx, ny, nz = 1.0F;

        State copy() {
            State s = new State();
            s.set(this);
            return s;
        }

        /** port (perf, LegacyDrawRecorder): every field of {@code o} into this one */
        void set(State o) {
            State s = this;
            float r = o.r, g = o.g, b = o.b, a = o.a;
            boolean texture2D = o.texture2D, lighting = o.lighting, fog = o.fog, blend = o.blend, cull = o.cull, alphaTest = o.alphaTest;
            int cullFace = o.cullFace, caps = o.caps;
            float lineWidth = o.lineWidth;
            int blendSrc = o.blendSrc, blendDst = o.blendDst, alphaFunc = o.alphaFunc, alphaFuncGL = o.alphaFuncGL;
            float alphaRef = o.alphaRef, alphaRefGL = o.alphaRefGL;
            boolean depthTest = o.depthTest, depthMask = o.depthMask, polygonOffset = o.polygonOffset;
            int depthFunc = o.depthFunc;
            float offsetFactor = o.offsetFactor, offsetUnits = o.offsetUnits;
            boolean colorR = o.colorR, colorG = o.colorG, colorB = o.colorB, colorA = o.colorA;
            int lightU = o.lightU, lightV = o.lightV, texture = o.texture;
            boolean lightmapTex = o.lightmapTex, lightGen = o.lightGen;
            org.joml.Vector4f lightGenS = o.lightGenS, lightGenT = o.lightGenT;
            int lightTableCount = o.lightTableCount;
            float[] lightTableU = o.lightTableU, lightTableV = o.lightTableV;
            boolean light0 = o.light0, light1 = o.light1;
            int pointLights = o.pointLights;
            float[] pointPos = o.pointPos, pointSpec = o.pointSpec;
            float nx = o.nx, ny = o.ny, nz = o.nz;
            s.r = r; s.g = g; s.b = b; s.a = a;
            s.texture2D = texture2D; s.lighting = lighting; s.fog = fog;
            s.blend = blend; s.blendSrc = blendSrc; s.blendDst = blendDst;
            s.cullFace = cullFace; s.lineWidth = lineWidth; s.caps = caps;
            s.cull = cull; s.alphaTest = alphaTest; s.alphaRef = alphaRef; s.alphaFunc = alphaFunc;
            s.alphaFuncGL = alphaFuncGL; s.alphaRefGL = alphaRefGL;
            s.depthTest = depthTest; s.depthMask = depthMask; s.depthFunc = depthFunc;
            s.polygonOffset = polygonOffset; s.offsetFactor = offsetFactor; s.offsetUnits = offsetUnits;
            s.colorR = colorR; s.colorG = colorG; s.colorB = colorB; s.colorA = colorA;
            s.lightU = lightU; s.lightV = lightV; s.lightmapTex = lightmapTex; s.texture = texture;
            s.lightGen = lightGen; s.lightGenS.set(lightGenS); s.lightGenT.set(lightGenT);
            s.lightTableCount = lightTableCount;
            System.arraycopy(lightTableU, 0, s.lightTableU, 0, LIGHT_TABLE_MAX);
            System.arraycopy(lightTableV, 0, s.lightTableV, 0, LIGHT_TABLE_MAX);
            s.light0 = light0; s.light1 = light1; s.pointLights = pointLights;
            System.arraycopy(pointPos, 0, s.pointPos, 0, 12);
            System.arraycopy(pointSpec, 0, s.pointSpec, 0, 12);
            s.nx = nx; s.ny = ny; s.nz = nz;
        }

        /** port (perf, LegacyDrawRecorder): every field equal to {@code o}'s (floats bit for bit) */
        boolean same(State o) {
            return this.sameExceptEye(o) && this.eyeSame(o);
        }

        /**
         * port (perf, vehicle render replay): the fields a vehicle call gets from its renderer and does not change itself -
         * the camera-dependent lightmap texgen planes and point light positions (stored in eye space), and the light
         * gradient table (the light sampled along the vehicle where it is now; lightmapTexGenTable fails a capture) - equal
         * to {@code o}'s
         */
        boolean eyeSame(State o) {
            return lightGenS.equals(o.lightGenS) && lightGenT.equals(o.lightGenT) && java.util.Arrays.equals(pointPos, o.pointPos)
                    && lightTableCount == o.lightTableCount && java.util.Arrays.equals(lightTableU, o.lightTableU)
                    && java.util.Arrays.equals(lightTableV, o.lightTableV);
        }

        private static final float[] KEEP_POINT = new float[12], KEEP_TU = new float[LIGHT_TABLE_MAX], KEEP_TV = new float[LIGHT_TABLE_MAX];

        /** {@link #set} keeping this state's camera-dependent fields (see {@link #eyeSame}) */
        void setExceptEye(State o) {
            float sx = lightGenS.x, sy = lightGenS.y, sz = lightGenS.z, sw = lightGenS.w;
            float tx = lightGenT.x, ty = lightGenT.y, tz = lightGenT.z, tw = lightGenT.w;
            float[] pp = KEEP_POINT, tu = KEEP_TU, tv = KEEP_TV; // (render thread)
            System.arraycopy(pointPos, 0, pp, 0, 12);
            System.arraycopy(lightTableU, 0, tu, 0, LIGHT_TABLE_MAX);
            System.arraycopy(lightTableV, 0, tv, 0, LIGHT_TABLE_MAX);
            int tc = lightTableCount;
            this.set(o);
            lightGenS.set(sx, sy, sz, sw);
            lightGenT.set(tx, ty, tz, tw);
            System.arraycopy(pp, 0, pointPos, 0, 12);
            System.arraycopy(tu, 0, lightTableU, 0, LIGHT_TABLE_MAX);
            System.arraycopy(tv, 0, lightTableV, 0, LIGHT_TABLE_MAX);
            lightTableCount = tc;
        }

        /**
         * {@link #setExceptEye}, also keeping this state's lightmap coordinates ({@code light}) / current normal
         * ({@code normal}): the fields a vehicle record leaves live (LegacyDrawRecorder.Record#lightSplit, #normalLive)
         */
        void setLive(State o, boolean light, boolean normal) {
            int u = this.lightU, v = this.lightV;
            float x = this.nx, y = this.ny, z = this.nz;
            this.setExceptEye(o);
            if (light) {
                this.lightU = u;
                this.lightV = v;
            }
            if (normal) {
                this.nx = x;
                this.ny = y;
                this.nz = z;
            }
        }

        /** {@link #sameExceptEye} but for the lightmap coordinates ({@code light}) / current normal ({@code normal}) */
        boolean sameLive(State o, boolean light, boolean normal) {
            int u = this.lightU, v = this.lightV;
            float x = this.nx, y = this.ny, z = this.nz;
            if (light) {
                this.lightU = o.lightU;
                this.lightV = o.lightV;
            }
            if (normal) {
                this.nx = o.nx;
                this.ny = o.ny;
                this.nz = o.nz;
            }
            try {
                return this.sameExceptEye(o);
            } finally {
                this.lightU = u;
                this.lightV = v;
                this.nx = x;
                this.ny = y;
                this.nz = z;
            }
        }

        /** {@link #same} except the camera-dependent fields (see {@link #eyeSame}) */
        boolean sameExceptEye(State o) {
            return fe(r, o.r) && fe(g, o.g) && fe(b, o.b) && fe(a, o.a)
                    && texture2D == o.texture2D && lighting == o.lighting && fog == o.fog && blend == o.blend && blendSrc == o.blendSrc
                    && blendDst == o.blendDst && cull == o.cull && cullFace == o.cullFace && fe(lineWidth, o.lineWidth) && caps == o.caps && alphaTest == o.alphaTest && fe(alphaRef, o.alphaRef)
                    && alphaFunc == o.alphaFunc && alphaFuncGL == o.alphaFuncGL && fe(alphaRefGL, o.alphaRefGL)
                    && depthTest == o.depthTest && depthMask == o.depthMask && depthFunc == o.depthFunc
                    && polygonOffset == o.polygonOffset && fe(offsetFactor, o.offsetFactor) && fe(offsetUnits, o.offsetUnits)
                    && colorR == o.colorR && colorG == o.colorG && colorB == o.colorB && colorA == o.colorA
                    && lightU == o.lightU && lightV == o.lightV && lightmapTex == o.lightmapTex && texture == o.texture
                    && lightGen == o.lightGen && light0 == o.light0 && light1 == o.light1
                    && pointLights == o.pointLights
                    && java.util.Arrays.equals(pointSpec, o.pointSpec) && fe(nx, o.nx) && fe(ny, o.ny) && fe(nz, o.nz);
        }

        private static boolean fe(float x, float y) {
            return Float.floatToRawIntBits(x) == Float.floatToRawIntBits(y);
        }
    }

    static State state = new State();
    static final Deque<State> ATTRIB_STACK = new ArrayDeque<>();

    /**
     * A separate fixed-function state with the defaults of {@link State}. GUI sections ({@code jp.ngt.rtm.compat.gui})
     * keep their own state across frames (1.12 GL state persisted between GUI frames) without leaking into the
     * world-render state.
     */
    public static Object newState() {
        return new State();
    }

    /** makes {@code s} (from {@link #newState()}) current and returns the previous state */
    public static Object swapState(Object s) {
        State old = state;
        state = (State) s;
        return old;
    }

    /** GL_DEPTH_TEST of the current legacy state */
    public static boolean depthTestEnabled() {
        return state.depthTest;
    }

    public static void color(float r, float g, float b, float a) {
        if (recording != null && rec(Rec.f(ListCompiler.COLOR, r, g, b, a))) return;
        state.r = r;
        state.g = g;
        state.b = b;
        state.a = a;
    }

    public static float[] getColor() {
        return new float[]{state.r, state.g, state.b, state.a};
    }

    /** glNormal3f outside glBegin / glEnd: the GL current normal (recorded into a display list being compiled) */
    public static void normal(float x, float y, float z) {
        if (recording != null && rec(Rec.f(ListCompiler.NORMAL, x, y, z))) return;
        currentNormal(x, y, z);
    }

    /** the GL current normal, for glGetFloat(GL_CURRENT_NORMAL) */
    public static float[] getNormal() {
        LegacyDrawRecorder.normalRead(); // port (perf): see LegacyDrawRecorder.Record#normalLive
        return new float[]{state.nx, state.ny, state.nz};
    }

    /** a drawn mesh with per-vertex normals leaves its last normal current (as 1.12 GL did after a normal-array draw) */
    private static void currentNormal(float x, float y, float z) {
        LegacyDrawRecorder.normalSet(); // port (perf): see LegacyDrawRecorder.Record#normalLive
        state.nx = x;
        state.ny = y;
        state.nz = z;
    }

    /** glEnable / glDisable. Returns false for capabilities this layer does not track (caller may pass them to GL). */
    public static boolean setCapability(int cap, boolean on) {
        if (!isTracked(cap)) return false;
        if (recording != null && rec(Rec.i(ListCompiler.CAP, cap, on ? 1 : 0))) return true;
        switch (cap) {
            case GL11.GL_TEXTURE_2D -> state.texture2D = on;
            case GL11.GL_LIGHTING -> state.lighting = on;
            case GL11.GL_FOG -> state.fog = on;
            case GL11.GL_BLEND -> state.blend = on;
            case GL11.GL_CULL_FACE -> state.cull = on;
            case GL11.GL_ALPHA_TEST -> state.alphaTest = on;
            case GL11.GL_DEPTH_TEST -> state.depthTest = on;
            case GL11.GL_POLYGON_OFFSET_FILL -> state.polygonOffset = on;
            case GL11.GL_LIGHT0 -> state.light0 = on;
            case GL11.GL_LIGHT1 -> state.light1 = on;
            case GL11.GL_LIGHT4, GL11.GL_LIGHT5, GL11.GL_LIGHT6, GL11.GL_LIGHT7 -> {
                int bit = 1 << (cap - GL11.GL_LIGHT4);
                state.pointLights = on ? (state.pointLights | bit) : (state.pointLights & ~bit);
            }
            default -> {
                // GL_LIGHT0/1, GL_COLOR_MATERIAL, GL_NORMALIZE, GL_RESCALE_NORMAL: implied by the shader
            }
        }
        return true;
    }

    private static boolean isTracked(int cap) {
        return switch (cap) {
            case GL11.GL_TEXTURE_2D, GL11.GL_LIGHTING, GL11.GL_BLEND, GL11.GL_CULL_FACE, GL11.GL_ALPHA_TEST,
                    GL11.GL_DEPTH_TEST, GL11.GL_POLYGON_OFFSET_FILL, GL11.GL_LIGHT0, GL11.GL_LIGHT1,
                    GL11.GL_LIGHT4, GL11.GL_LIGHT5, GL11.GL_LIGHT6, GL11.GL_LIGHT7,
                    GL11.GL_COLOR_MATERIAL, GL11.GL_NORMALIZE, 0x803A /* GL_RESCALE_NORMAL */, GL11.GL_FOG -> true;
            default -> false;
        };
    }

    public static boolean isEnabled(int cap) {
        return switch (cap) {
            case GL11.GL_TEXTURE_2D -> state.texture2D;
            case GL11.GL_LIGHTING -> state.lighting;
            case GL11.GL_FOG -> state.fog;
            case GL11.GL_BLEND -> state.blend;
            case GL11.GL_CULL_FACE -> state.cull;
            case GL11.GL_ALPHA_TEST -> state.alphaTest;
            case GL11.GL_DEPTH_TEST -> state.depthTest;
            case GL11.GL_POLYGON_OFFSET_FILL -> state.polygonOffset;
            case GL11.GL_LIGHT0 -> state.light0;
            case GL11.GL_LIGHT1 -> state.light1;
            case GL11.GL_LIGHT4, GL11.GL_LIGHT5, GL11.GL_LIGHT6, GL11.GL_LIGHT7 -> (state.pointLights & (1 << (cap - GL11.GL_LIGHT4))) != 0;
            default -> stateCapBit(cap) != 0 ? (state.caps & stateCapBit(cap)) != 0
                    : isCoreCapability(cap) ? GpuState.isEnabled(cap) : OTHER_CAPS.contains(cap);
        };
    }

    /**
     * port (perf, retained renderer P0): core capabilities packs switch around their parts that the legacy state keeps
     * (State#caps, bit of each), applied with the draws like blend or cull: LINE_SMOOTH, POLYGON_SMOOTH,
     * POLYGON_OFFSET_LINE / POINT, COLOR_LOGIC_OP, SAMPLE_ALPHA_TO_COVERAGE. 0 = not one of them.
     */
    static int stateCapBit(int cap) {
        return switch (cap) {
            case 0x0B20 /* LINE_SMOOTH */ -> 1;
            case 0x0B41 /* POLYGON_SMOOTH */ -> 2;
            case 0x2A02 /* POLYGON_OFFSET_LINE */ -> 4;
            case 0x2A01 /* POLYGON_OFFSET_POINT */ -> 8;
            case 0x0BF2 /* COLOR_LOGIC_OP */ -> 16;
            case 0x809E /* SAMPLE_ALPHA_TO_COVERAGE */ -> 32;
            default -> 0;
        };
    }

    private static final int[] STATE_CAPS = {0x0B20, 0x0B41, 0x2A02, 0x2A01, 0x0BF2, 0x809E};
    /** State#caps as GL has them (LegacyGL turned them on / off; vanilla never uses them: all off) */
    private static int glCaps;

    /** GL to the capabilities of {@code caps} (State#caps) */
    static void applyCaps(int caps) {
        int d = caps ^ glCaps;
        if (d == 0) return;
        glCaps = caps;
        for (int i = 0; i < STATE_CAPS.length; ++i) {
            if ((d & (1 << i)) != 0) {
                if ((caps & (1 << i)) != 0) GpuState.enable(STATE_CAPS[i]);
                else GpuState.disable(STATE_CAPS[i]);
            }
        }
    }

    /**
     * glEnable / glDisable of a capability {@link #setCapability} does not track. A capability the core profile knows
     * goes to GL as before. Anything else (fixed-function only: GL_LIGHT2.., GL_TEXTURE_GEN_*, GL_LINE_STIPPLE ...,
     * or no capability at all, e.g. 0) would be rejected by the core profile with GL_INVALID_ENUM and change nothing,
     * so it is only remembered for {@link #isEnabled} and no GL call is made.
     */
    public static void setOtherCapability(int cap, boolean on) {
        int bit = stateCapBit(cap);
        if (bit != 0) {
            if (on) state.caps |= bit;
            else state.caps &= ~bit;
        } else if (isCoreCapability(cap)) {
            onExternalGl("glEnable/glDisable 0x" + Integer.toHexString(cap));
            if (on) {
                GpuState.enable(cap);
            } else {
                GpuState.disable(cap);
            }
        } else if (on) {
            OTHER_CAPS.add(cap);
        } else {
            OTHER_CAPS.remove(cap);
        }
    }

    private static final java.util.Set<Integer> OTHER_CAPS = new java.util.HashSet<>();

    /** glEnable capabilities valid in the OpenGL 3.2+ core profile Minecraft runs on (and later core versions) */
    private static boolean isCoreCapability(int cap) {
        if (cap >= 0x3000 && cap <= 0x3007) return true; // GL_CLIP_DISTANCE0..7 (= GL_CLIP_PLANE0..)
        return switch (cap) {
            case 0x0BE2 /* BLEND */, 0x0BF2 /* COLOR_LOGIC_OP */, 0x0B44 /* CULL_FACE */, 0x0B71 /* DEPTH_TEST */,
                    0x0BD0 /* DITHER */, 0x0B20 /* LINE_SMOOTH */, 0x0B41 /* POLYGON_SMOOTH */,
                    0x8037 /* POLYGON_OFFSET_FILL */, 0x2A02 /* POLYGON_OFFSET_LINE */, 0x2A01 /* POLYGON_OFFSET_POINT */,
                    0x0C11 /* SCISSOR_TEST */, 0x0B90 /* STENCIL_TEST */, 0x809D /* MULTISAMPLE */,
                    0x809E /* SAMPLE_ALPHA_TO_COVERAGE */, 0x809F /* SAMPLE_ALPHA_TO_ONE */, 0x80A0 /* SAMPLE_COVERAGE */,
                    0x8DB9 /* FRAMEBUFFER_SRGB */, 0x8F9D /* PRIMITIVE_RESTART */, 0x864F /* DEPTH_CLAMP */,
                    0x884F /* TEXTURE_CUBE_MAP_SEAMLESS */, 0x8642 /* PROGRAM_POINT_SIZE */, 0x8C89 /* RASTERIZER_DISCARD */,
                    0x8E51 /* SAMPLE_MASK */, 0x8C36 /* SAMPLE_SHADING */, 0x8D69 /* PRIMITIVE_RESTART_FIXED_INDEX */,
                    0x92E0 /* DEBUG_OUTPUT */, 0x8242 /* DEBUG_OUTPUT_SYNCHRONOUS */ -> true;
            default -> false;
        };
    }

    /** glGetInteger(GL_ALPHA_TEST_FUNC) of the legacy state */
    public static int alphaFuncGL() {
        return state.alphaFuncGL;
    }

    /** glGetFloat(GL_ALPHA_TEST_REF) of the legacy state */
    public static float alphaRefGL() {
        return state.alphaRefGL;
    }

    /** glGetBoolean(GL_DEPTH_WRITEMASK) of the legacy state (glDepthMask) */
    public static boolean depthMaskGL() {
        return state.depthMask;
    }

    /** glGetBoolean(GL_COLOR_WRITEMASK) component 0..3 (r, g, b, a) of the legacy state (glColorMask) */
    public static boolean colorMaskGL(int component) {
        return switch (component) {
            case 0 -> state.colorR;
            case 1 -> state.colorG;
            case 2 -> state.colorB;
            default -> state.colorA;
        };
    }

    /** GL_MODELVIEW / PROJECTION / TEXTURE_STACK_DEPTH */
    public static int stackDepth(int mode) {
        return switch (mode) {
            case GL11.GL_TEXTURE -> TEXTURE.size();
            case GL11.GL_PROJECTION -> PROJECTION.size();
            default -> MODELVIEW.size();
        };
    }

    /** GL_ATTRIB_STACK_DEPTH */
    public static int attribStackDepth() {
        return ATTRIB_STACK.size();
    }

    /**
     * port: the stack depths, the matrix mode and whether a display list is being recorded, before a pack script draws
     * ({@link #restore}: after it threw part way, with pushes left unpopped)
     */
    public static int[] snapshot() {
        return new int[]{MODELVIEW.size(), PROJECTION.size(), TEXTURE.size(), ATTRIB_STACK.size(), matrixMode, recording != null ? 1 : 0};
    }

    /** port: back to a {@link #snapshot}: a display list the script began is ended, the stacks popped to their depth */
    public static void restore(int[] s) {
        if (s[5] == 0 && recording != null) endList();
        while (MODELVIEW.size() > s[0] && MODELVIEW.size() > 1) MODELVIEW.pop();
        while (PROJECTION.size() > s[1] && PROJECTION.size() > 1) PROJECTION.pop();
        while (TEXTURE.size() > s[2] && TEXTURE.size() > 1) TEXTURE.pop();
        while (ATTRIB_STACK.size() > s[3]) popAttrib();
        matrixMode(s[4]);
    }

    /** glTexParameteri on the texture the legacy state has bound (1.12: the texture bound to GL_TEXTURE_2D) */
    public static void texParameter(int target, int pname, int param) {
        if (recording != null && rec(Rec.i(ListCompiler.TEXPARAM, target, pname, param))) return;
        int tex = state.texture >= 0 ? state.texture : RenderSystem.getShaderTexture(0);
        if (tex == placeholderTexture && tex >= 0 && target == GL11.GL_TEXTURE_2D) {
            // port (async pack textures): applied to the pack texture once it is loaded, not to the shared placeholder
            if (LegacyDrawRecorder.cap != null) LegacyDrawRecorder.failGl("glTexParameteri (texture loading)");
            if (placeholderTexParameter != null) placeholderTexParameter.accept(pname, param);
            return;
        }
        if (target == GL11.GL_TEXTURE_2D && tex > 0 && TexParams.direct()) {
            // port (perf): set without binding (direct state access), skipped when the texture has it already: part of a
            // record (replayed in its place), no flush / Iris program change unless the value changes
            if (LegacyDrawRecorder.cap != null) LegacyDrawRecorder.onTexParam(tex, pname, param);
            TexParams.apply(tex, pname, param);
            return;
        }
        if (LegacyDrawRecorder.cap != null) LegacyDrawRecorder.failGl("glTexParameteri");
        GpuTextures.bind(tex);
        GpuTextures.parameterOn(target, pname, param);
    }

    /** GL's face culling mode as LegacyGL last set it (vanilla never changes it: GL_BACK) */
    private static int glCullFace = GL11.GL_BACK;

    /** glCullFace of a draw (raw GL: no GlStateManager call, the pending batch is not flushed for it) */
    static void cullFace(int mode) {
        if (mode != glCullFace) {
            glCullFace = mode;
            GpuState.cullFace(mode);
        }
    }

    /** glCullFace (1.12): part of the legacy state, applied with the draws */
    public static void setCullFace(int mode) {
        state.cullFace = mode;
    }

    /** glLineWidth (1.12): kept in the legacy state; the vanilla line width (RenderSystem) follows it as before */
    public static void setLineWidth(float width) {
        state.lineWidth = width;
        RenderSystem.lineWidth(width);
    }

    /** glGetFloat(GL_LINE_WIDTH) of the legacy state */
    public static float lineWidthGL() {
        return state.lineWidth;
    }

    /** glGetInteger(GL_CULL_FACE_MODE) of the legacy state */
    public static int cullFaceGL() {
        return state.cullFace;
    }

    public static void blendFunc(int src, int dst) {
        if (recording != null && rec(Rec.i(ListCompiler.BLEND_FUNC, src, dst))) return;
        state.blendSrc = src;
        state.blendDst = dst;
    }

    public static void alphaFunc(int func, float ref) {
        if (recording != null && rec(new Rec(ListCompiler.ALPHA_FUNC, new int[]{func}, new float[]{ref}, null))) return;
        state.alphaRef = (func == GL11.GL_ALWAYS) ? -1.0F : ref;
        state.alphaFunc = alphaFuncCode(func);
        state.alphaFuncGL = func;
        state.alphaRefGL = ref;
    }

    /** glAlphaFunc comparison as the legacy_gl shader code (GL_ALWAYS: GREATER with ref -1) */
    private static int alphaFuncCode(int func) {
        return switch (func) {
            case GL11.GL_GEQUAL -> 1;
            case GL11.GL_EQUAL -> 2;
            case GL11.GL_LESS -> 3;
            case GL11.GL_LEQUAL -> 4;
            case GL11.GL_NOTEQUAL -> 5;
            case GL11.GL_NEVER -> 6;
            default -> 0;
        };
    }

    public static void depthMask(boolean flag) {
        if (recording != null && rec(Rec.i(ListCompiler.DEPTH_MASK, flag ? 1 : 0))) return;
        state.depthMask = flag;
    }

    public static void depthFunc(int func) {
        if (recording != null && rec(Rec.i(ListCompiler.DEPTH_FUNC, func))) return;
        state.depthFunc = func;
    }

    public static void polygonOffset(float factor, float units) {
        if (recording != null && rec(Rec.f(ListCompiler.POLY_OFFSET, factor, units))) return;
        state.offsetFactor = factor;
        state.offsetUnits = units;
    }

    public static void colorMask(boolean r, boolean g, boolean b, boolean a) {
        if (recording != null && rec(Rec.i(ListCompiler.COLOR_MASK, (r ? 1 : 0) | (g ? 2 : 0) | (b ? 4 : 0) | (a ? 8 : 0)))) return;
        state.colorR = r;
        state.colorG = g;
        state.colorB = b;
        state.colorA = a;
    }

    /**
     * 1.12 EntityRenderer#enableLightmap / disableLightmap (GL_TEXTURE_2D of the lightmap texture unit): without the
     * lightmap texture the fixed-function fragment was not darkened by the lightmap
     */
    public static void setLightmapEnabled(boolean on) {
        if (recording != null && rec(Rec.i(ListCompiler.LIGHTMAP_ENABLED, on ? 1 : 0))) return;
        state.lightmapTex = on;
    }

    /** OpenGlHelper.setLightmapTextureCoords(lightmapTexUnit, u, v) */
    public static void lightmap(float u, float v) {
        // 1.12 OpenGlHelper.lastBrightnessX/Y: a Java-side mirror of the last call (also while compiling a list, not
        // on list replay)
        OpenGlHelper.lastBrightnessX = u;
        OpenGlHelper.lastBrightnessY = v;
        lightmapState(u, v);
        // inside glBegin/glEnd it is also a per-vertex attribute (GL current texture coordinate of the lightmap unit)
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11.immediateLightmap(((int) v << 16) | ((int) u & 0xFFFF));
    }

    private static void lightmapState(float u, float v) {
        if (recording != null && rec(Rec.f(ListCompiler.LIGHTMAP_STATE, u, v))) return;
        LegacyDrawRecorder.lightSet(); // port (perf): see LegacyDrawRecorder.Record#lightSplit
        state.lightU = (int) u;
        state.lightV = (int) v;
    }

    /**
     * glEnable / glDisable(GL_TEXTURE_GEN_S and GL_TEXTURE_GEN_T) on the lightmap texture unit (AppleExtended
     * RenderVehicleBase light gradient: the lightmap coordinates come from {@link #lightmapTexGenPlane} instead of
     * the current lightmap coordinates / per-vertex brightness)
     */
    /**
     * glLight(GL_LIGHT4 + index, GL_POSITION, (x, y, z, 1)) + glLight(.., GL_SPECULAR, (r, g, b, 1)) as set by 1.12
     * RenderUtil#enableCustomLighting (diffuse 0.7, ambient 0.2, gold material specular / shininess 51.2: constants of
     * the legacy_gl shader). As in GL the position is stored in eye coordinates (current modelview at the call).
     * The light still has to be enabled (glEnable(GL_LIGHT4 + index)).
     */
    public static void pointLight(int index, float x, float y, float z, float r, float g, float b) {
        if (LegacyDrawRecorder.cap != null) LegacyDrawRecorder.fail(LegacyDrawRecorder.F_STATE); // eye space: camera dependent
        if (index < 0 || index > 3) return;
        if (recording != null && rec(new Rec(ListCompiler.POINT_LIGHT, new int[]{index}, new float[]{x, y, z, r, g, b}, null))) return;
        org.joml.Vector4f p = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(MODELVIEW.peek()).transform(new org.joml.Vector4f(x, y, z, 1.0F));
        state.pointPos[index * 3] = p.x;
        state.pointPos[index * 3 + 1] = p.y;
        state.pointPos[index * 3 + 2] = p.z;
        state.pointSpec[index * 3] = r;
        state.pointSpec[index * 3 + 1] = g;
        state.pointSpec[index * 3 + 2] = b;
    }

    /** test hook: GL_LIGHT0/1 and point light enable bits as uploaded to the shader (LegacyLightMask) */
    public static int lightMask() {
        return (state.light0 ? 1 : 0) | (state.light1 ? 2 : 0) | (state.pointLights << 2);
    }

    public static void lightmapTexGen(boolean on) {
        if (recording != null && rec(Rec.i(ListCompiler.TEXGEN, on ? 1 : 0))) return;
        state.lightGen = on; // the table (if any) stays: GLHelper suspends / resumes the gradient with this
    }

    /**
     * port (perf, fix): the end of a vehicle light gradient (not a GLHelper suspend): the texgen off and its planes and
     * table cleared. Nothing reads them again before the next gradient sets new ones (only RTM's vehicle renderer
     * turns the texgen on, always through {@link #lightmapTexGenTable} / {@link #lightmapTexGenPlane}). Left over, the
     * planes - stored in eye space - made the GL state of every later renderer depend on the camera, so the rail
     * script replay saw a different state before each frame while the camera moved and refused every replay.
     */
    public static void endLightmapTexGen() {
        lightmapTexGen(false);
        if (state.lightGen) return; // recorded into a display list, not applied
        state.lightGenS.set(0.0F, 0.0F, 0.0F, 0.0F);
        state.lightGenT.set(0.0F, 0.0F, 0.0F, 0.0F);
        state.lightTableCount = 0;
        java.util.Arrays.fill(state.lightTableU, 0.0F);
        java.util.Arrays.fill(state.lightTableV, 0.0F);
    }

    /** entries of {@link #lightmapTexGenTable} (the size of the LegacyGenTableU / V uniforms) */
    public static final int LIGHT_TABLE_MAX = 16;

    /**
     * Lightmap coordinates from a table along one axis (vehicle light gradient sampled at several points): the object
     * plane (a, b, c, d) gives the position in the table (entry i at i, stored in eye coordinates like
     * {@link #lightmapTexGenPlane}); between two entries the coordinates are linear, outside the table they are the
     * first / last entry. u / v in lightmap units (0..240), {@code n} entries (2 .. LIGHT_TABLE_MAX). Turns the
     * texgen on; {@code lightmapTexGen(false)} ends it.
     */
    public static void lightmapTexGenTable(float a, float b, float c, float d, float[] u, float[] v, int n) {
        if (LegacyDrawRecorder.cap != null) LegacyDrawRecorder.fail(LegacyDrawRecorder.F_STATE);
        float[] cu = java.util.Arrays.copyOf(u, LIGHT_TABLE_MAX), cv = java.util.Arrays.copyOf(v, LIGHT_TABLE_MAX);
        int count = Math.max(2, Math.min(n, LIGHT_TABLE_MAX));
        if (recording != null && rec(new Rec(ListCompiler.TEXGEN_TABLE, new int[]{count}, new float[]{a, b, c, d}, new Object[]{cu, cv}))) return;
        org.joml.Vector4f p = new Matrix4f(MODELVIEW.peek()).invert().transpose().transform(new org.joml.Vector4f(a, b, c, d));
        state.lightGenS.set(p);
        state.lightGenT.set(0.0F, 0.0F, 0.0F, 0.0F);
        System.arraycopy(cu, 0, state.lightTableU, 0, LIGHT_TABLE_MAX);
        System.arraycopy(cv, 0, state.lightTableV, 0, LIGHT_TABLE_MAX);
        state.lightTableCount = count;
        state.lightGen = true;
    }

    /**
     * glTexGeni(coord, GL_TEXTURE_GEN_MODE, GL_EYE_LINEAR) + glTexGen(coord, GL_EYE_PLANE, (a, b, c, d)) on the
     * lightmap unit, coord GL_S (u) or GL_T (v), in lightmap units (0..240) like setLightmapTextureCoords. As in GL the
     * plane is given in object coordinates and stored in eye coordinates (times the inverse of the current modelview).
     */
    public static void lightmapTexGenPlane(int coord, float a, float b, float c, float d) {
        if (LegacyDrawRecorder.cap != null) LegacyDrawRecorder.fail(LegacyDrawRecorder.F_STATE);
        if (recording != null && rec(new Rec(ListCompiler.TEXGEN_PLANE, new int[]{coord}, new float[]{a, b, c, d}, null))) return;
        // p_eye = p_obj * M^-1 (row vector) = (M^-1)^T p_obj
        org.joml.Vector4f p = new Matrix4f(MODELVIEW.peek()).invert().transpose().transform(new org.joml.Vector4f(a, b, c, d));
        (coord == GL11.GL_S ? state.lightGenS : state.lightGenT).set(p);
        state.lightTableCount = 0; // plane mode
    }

    /** the lightmap texgen is on (a vehicle light gradient, see RenderVehicleBase) */
    public static boolean lightmapTexGenOn() {
        return state.lightGen;
    }

    /** test hook: the lightmap texture unit is on (setLightmapEnabled) */
    public static boolean lightmapEnabled() {
        return state.lightmapTex;
    }

    /** current lightmap coordinates as a 1.20 packed light value */
    public static int packedLight() {
        return (state.lightV << 16) | state.lightU;
    }

    public static void bindTexture(int glId) {
        if (recording != null && rec(Rec.i(ListCompiler.BIND_TEX, glId))) return;
        state.texture = glId;
    }

    /**
     * port (async pack textures): binds the id {@code glId} gives when executed. In a display list it is evaluated at
     * replay (a pack texture that was still loading when the list was compiled is bound once it is loaded).
     */
    public static void bindTexture(java.util.function.IntSupplier glId) {
        if (recording != null && rec(new Rec(ListCompiler.BIND_TEX_SUPPLIER, null, null, new Object[]{glId}))) return;
        state.texture = glId.getAsInt();
    }

    /** port (async pack textures): GL id of the placeholder bound for a pack texture still loading, -1 = none yet */
    public static int placeholderTexture = -1;
    /** glTexParameteri while the placeholder is bound: handed to the texture it stands in for */
    public static TexParameterSink placeholderTexParameter;
    static long PLACEHOLDER_SKIPPED;

    public interface TexParameterSink {
        void accept(int pname, int param);
    }

    /** meshes not drawn so far because their texture was still loading */
    public static long placeholderSkipped() {
        return PLACEHOLDER_SKIPPED;
    }

    public static int boundTexture() {
        return state.texture;
    }

    public static void pushAttrib() {
        if (recording != null && rec(Rec.of(ListCompiler.PUSH_ATTRIB))) return;
        ATTRIB_STACK.push(state.copy());
        LegacyDrawRecorder.attribPushed(); // port (perf): see LegacyDrawRecorder.Record#normalLive
    }

    public static void popAttrib() {
        if (recording != null && rec(Rec.of(ListCompiler.POP_ATTRIB))) return;
        if (!ATTRIB_STACK.isEmpty()) {
            State keepTex = state;
            state = ATTRIB_STACK.pop();
            LegacyDrawRecorder.attribPopped(); // port (perf): see LegacyDrawRecorder.Record#lightSplit
            state.texture = keepTex.texture; // texture binding is not part of GL_ENABLE/CURRENT/LIGHTING bits
        }
    }

    // ---------------------------------------------------------------- display lists

    interface Op {
        void run();
    }

    /** one compiled form of a display list */
    private static final class Variant {
        /** op codes ({@link RenderPerf#compactlists}), null if not built */
        ListCompiler.Program compact;
        /** one lambda per op (the form before compactlists), null if not built */
        Op[] lambdas;
        /** unmerged ops for a call in another matrix mode than GL_MODELVIEW ({@link ListCompiler}), null if not needed */
        ListCompiler.Program fallback;
    }

    private static final class DisplayList {
        /** ops recorded while the list is compiled ({@link ListCompiler}) */
        List<Rec> rec = new ArrayList<>();
        /** vertices of recorded draws waiting for the end of the list (merging), null if none */
        ListCompiler.Store store;
        /** the list without / with merged draws (one of the two: merged when the list had draws left pending); null = empty */
        Variant plain, merged;
        final List<GpuMesh> buffers = new ArrayList<>();

        void free() {
            this.buffers.forEach(GpuMesh::close);
            this.buffers.clear();
            this.rec = new ArrayList<>();
            this.store = null;
            this.plain = null;
            this.merged = null;
        }
    }

    private static final Map<Integer, DisplayList> LISTS = new HashMap<>();
    /**
     * the same lists by id for ids below its length (display list ids are handed out sequentially): callList is made
     * for every part, material and pass each frame (tens of thousands of calls with high-poly trains, most of them
     * on lists that are empty for the current material), a boxed HashMap lookup each was measurable
     */
    private static DisplayList[] listTable = new DisplayList[1024];
    private static final int LIST_TABLE_MAX = 1 << 22;
    public static int CALL_LISTS;

    private static void putList(int id, DisplayList list) {
        LISTS.put(id, list);
        if (id > 0 && id < LIST_TABLE_MAX) {
            if (id >= listTable.length) {
                listTable = java.util.Arrays.copyOf(listTable, Math.min(LIST_TABLE_MAX, Integer.highestOneBit(id) << 1));
            }
            listTable[id] = list;
        }
    }

    private static DisplayList removeList(int id) {
        if (id > 0 && id < listTable.length) listTable[id] = null;
        return LISTS.remove(id);
    }

    private static DisplayList getList(int id) {
        if (RenderPerf.drawpath && id > 0 && id < listTable.length) return listTable[id];
        return LISTS.get(id);
    }
    private static int nextListId = 1;
    private static DisplayList recording;
    private static int recordingId;
    private static boolean compileAndExecute;

    /** appends {@code r} to the list being compiled; true if the caller must not execute it (GL_COMPILE) */
    private static boolean rec(Rec r) {
        recording.rec.add(r);
        return !compileAndExecute;
    }

    public static int genLists(int range) {
        int first = nextListId;
        nextListId += range;
        for (int i = 0; i < range; i++) {
            putList(first + i, new DisplayList());
        }
        return first;
    }

    /** port (pack manager): number of live display lists (leak checks) */
    public static int listCount() {
        return LISTS.size();
    }

    public static boolean isList(int id) {
        return getList(id) != null;
    }

    public static void newList(int id, int mode) {
        flushBatch();
        if (LegacyDrawRecorder.cap != null) LegacyDrawRecorder.fail(LegacyDrawRecorder.F_LIST);
        // a glNewList while compiling another list (a GL error): that list keeps what was recorded so far
        if (recording != null) endList();
        DisplayList list = getList(id);
        if (list == null) {
            list = new DisplayList();
            putList(id, list);
        }
        list.free();
        recording = list;
        recordingId = id;
        compileAndExecute = (mode == GL11.GL_COMPILE_AND_EXECUTE);
    }

    public static void endList() {
        flushBatch();
        DisplayList list = recording;
        int id = recordingId;
        recording = null;
        recordingId = 0;
        compileAndExecute = false;
        if (list != null) finish(list, id);
    }

    /** list compile statistics ({@link ListCompiler}) */
    public static String listStats() {
        return ListCompiler.stats();
    }

    /** glEndList: the recorded ops in their replay form(s), see {@link ListCompiler} */
    private static void finish(DisplayList list, int id) {
        List<Rec> ops = list.rec;
        ListCompiler.Store store = list.store;
        list.rec = new ArrayList<>();
        list.store = null;
        if (getList(id) != list) {
            // deleted while it was compiled
            list.free();
            return;
        }
        ListCompiler.lists++;
        ListCompiler.recordedOps += ops.size();
        ListCompiler.recordedDraws += countDraws(ops);
        List<Rec> reduced = RenderPerf.compactlists ? ListCompiler.reduce(ops) : ops;
        boolean merge = store != null; // draws are only left pending with RenderPerf.merge (see Mesh#end)
        ListCompiler.Merged m = ListCompiler.merge(reduced, store, list.buffers, merge, true);
        List<Rec> kept = m.ops;
        Variant v = new Variant();
        if (RenderPerf.compactlists) {
            v.compact = ListCompiler.Program.of(m.ops);
        } else {
            v.lambdas = lambdas(m.ops);
        }
        if (m.fallback != null) v.fallback = ListCompiler.Program.of(m.fallback);
        if (merge) {
            list.merged = v;
        } else {
            list.plain = v;
        }
        ListCompiler.keptOps += kept.size();
        ListCompiler.keptDraws += countDraws(kept);
    }

    private static int countDraws(List<Rec> ops) {
        int n = 0;
        for (Rec r : ops) if (r.code == ListCompiler.DRAW || r.code == ListCompiler.STATIC_DRAW || r.code == ListCompiler.SUB_DRAW) n++;
        return n;
    }

    public static boolean isRecording() {
        return recording != null;
    }

    public static void callList(int id) {
        CALL_LISTS++;
        DisplayList list = getList(id);
        if (list == null) return;
        if (recording != null) {
            recording.rec.add(Rec.i(ListCompiler.CALL_LIST, id));
            if (!compileAndExecute) return;
        }
        if (recording != null && recordingId == id) return; // self call while compiling
        Variant v = list.merged != null ? list.merged : list.plain; // a list has one of the two
        if (v == null) return;
        // port (perf, C3): a list with nothing in it (a Parts list of a material the part does not use) does nothing
        if (v.fallback == null && (v.compact != null ? v.compact.code.length == 0 : v.lambdas != null && v.lambdas.length == 0)) return;
        if (v.fallback != null && matrixMode != GL11.GL_MODELVIEW) {
            // merged across matrix ops that go to another stack in this call
            run(v.fallback);
        } else if (v.compact != null) { // a variant has one of compact / lambdas
            run(v.compact);
        } else {
            for (Op op : v.lambdas) {
                op.run();
            }
        }
    }

    /**
     * Replays a compact list: the same calls as the recorded lambdas made (the public methods, which record into a list
     * being compiled with GL_COMPILE_AND_EXECUTE as before; matrix multiply / load and draws directly).
     */
    static void run(ListCompiler.Program p) {
        final int[] c = p.code;
        final float[] f = p.f;
        final Object[] o = p.o;
        int ci = 0, fi = 0, oi = 0;
        while (ci < c.length) {
            switch (c[ci++]) {
                case ListCompiler.MATRIX_MODE -> matrixMode(c[ci++]);
                case ListCompiler.PUSH -> pushMatrix();
                case ListCompiler.POP -> popMatrix();
                case ListCompiler.IDENTITY -> loadIdentity();
                case ListCompiler.TRANSLATE -> {
                    translate(f[fi], f[fi + 1], f[fi + 2]);
                    fi += 3;
                }
                case ListCompiler.ROTATE -> {
                    rotate(f[fi], f[fi + 1], f[fi + 2], f[fi + 3]);
                    fi += 4;
                }
                case ListCompiler.SCALE -> {
                    scale(f[fi], f[fi + 1], f[fi + 2]);
                    fi += 3;
                }
                case ListCompiler.MULT -> applyMult((Matrix4f) o[oi++]);
                case ListCompiler.LOAD -> applyLoad((Matrix4f) o[oi++]);
                case ListCompiler.ORTHO -> {
                    ortho(f[fi], f[fi + 1], f[fi + 2], f[fi + 3], f[fi + 4], f[fi + 5]);
                    fi += 6;
                }
                case ListCompiler.COLOR -> {
                    color(f[fi], f[fi + 1], f[fi + 2], f[fi + 3]);
                    fi += 4;
                }
                case ListCompiler.NORMAL -> {
                    normal(f[fi], f[fi + 1], f[fi + 2]);
                    fi += 3;
                }
                case ListCompiler.CAP -> {
                    setCapability(c[ci], c[ci + 1] != 0);
                    ci += 2;
                }
                case ListCompiler.TEXPARAM -> {
                    texParameter(c[ci], c[ci + 1], c[ci + 2]);
                    ci += 3;
                }
                case ListCompiler.BLEND_FUNC -> {
                    blendFunc(c[ci], c[ci + 1]);
                    ci += 2;
                }
                case ListCompiler.ALPHA_FUNC -> alphaFunc(c[ci++], f[fi++]);
                case ListCompiler.DEPTH_MASK -> depthMask(c[ci++] != 0);
                case ListCompiler.DEPTH_FUNC -> depthFunc(c[ci++]);
                case ListCompiler.POLY_OFFSET -> {
                    polygonOffset(f[fi], f[fi + 1]);
                    fi += 2;
                }
                case ListCompiler.COLOR_MASK -> {
                    int m = c[ci++];
                    colorMask((m & 1) != 0, (m & 2) != 0, (m & 4) != 0, (m & 8) != 0);
                }
                case ListCompiler.LIGHTMAP_ENABLED -> setLightmapEnabled(c[ci++] != 0);
                case ListCompiler.LIGHTMAP_STATE -> {
                    lightmapState(f[fi], f[fi + 1]);
                    fi += 2;
                }
                case ListCompiler.POINT_LIGHT -> {
                    pointLight(c[ci++], f[fi], f[fi + 1], f[fi + 2], f[fi + 3], f[fi + 4], f[fi + 5]);
                    fi += 6;
                }
                case ListCompiler.TEXGEN -> lightmapTexGen(c[ci++] != 0);
                case ListCompiler.TEXGEN_TABLE -> {
                    lightmapTexGenTable(f[fi], f[fi + 1], f[fi + 2], f[fi + 3], (float[]) o[oi], (float[]) o[oi + 1], c[ci++]);
                    fi += 4;
                    oi += 2;
                }
                case ListCompiler.TEXGEN_PLANE -> {
                    lightmapTexGenPlane(c[ci++], f[fi], f[fi + 1], f[fi + 2], f[fi + 3]);
                    fi += 4;
                }
                case ListCompiler.BIND_TEX -> bindTexture(c[ci++]);
                case ListCompiler.BIND_TEX_SUPPLIER -> bindTexture((java.util.function.IntSupplier) o[oi++]);
                case ListCompiler.PUSH_ATTRIB -> pushAttrib();
                case ListCompiler.POP_ATTRIB -> popAttrib();
                case ListCompiler.CALL_LIST -> callList(c[ci++]);
                case ListCompiler.DRAW -> {
                    int flags = c[ci++];
                    boolean n = c[ci++] != 0;
                    draw((GpuMesh) o[oi++], flags);
                    if (n) {
                        currentNormal(f[fi], f[fi + 1], f[fi + 2]);
                        fi += 3;
                    }
                }
                case ListCompiler.STATIC_DRAW -> ((StaticMesh) o[oi++]).drawRecorded();
                case ListCompiler.SUB_DRAW -> {
                    int flags = c[ci++];
                    boolean n = c[ci++] != 0;
                    drawPart((GpuMesh) o[oi], flags, (Matrix4f) o[oi + 1]);
                    oi += 2;
                    if (n) {
                        currentNormal(f[fi], f[fi + 1], f[fi + 2]);
                        fi += 3;
                    }
                }
                default -> throw new IllegalStateException("display list op " + c[ci - 1]);
            }
        }
    }

    private static Op[] lambdas(List<Rec> ops) {
        Op[] out = new Op[ops.size()];
        for (int k = 0; k < out.length; ++k) out[k] = lambda(ops.get(k));
        return out;
    }

    /** {@code r} as the lambda recorded before {@link ListCompiler} (the same call as {@link #run} makes) */
    private static Op lambda(Rec r) {
        final int[] i = r.i;
        final float[] f = r.f;
        final Object[] o = r.o;
        return switch (r.code) {
            case ListCompiler.MATRIX_MODE -> () -> matrixMode(i[0]);
            case ListCompiler.PUSH -> LegacyGL::pushMatrix;
            case ListCompiler.POP -> LegacyGL::popMatrix;
            case ListCompiler.IDENTITY -> LegacyGL::loadIdentity;
            case ListCompiler.TRANSLATE -> () -> translate(f[0], f[1], f[2]);
            case ListCompiler.ROTATE -> () -> rotate(f[0], f[1], f[2], f[3]);
            case ListCompiler.SCALE -> () -> scale(f[0], f[1], f[2]);
            case ListCompiler.MULT -> {
                Matrix4f m = (Matrix4f) o[0];
                yield () -> applyMult(m);
            }
            case ListCompiler.LOAD -> {
                Matrix4f m = (Matrix4f) o[0];
                yield () -> applyLoad(m);
            }
            case ListCompiler.ORTHO -> () -> ortho(f[0], f[1], f[2], f[3], f[4], f[5]);
            case ListCompiler.COLOR -> () -> color(f[0], f[1], f[2], f[3]);
            case ListCompiler.NORMAL -> () -> normal(f[0], f[1], f[2]);
            case ListCompiler.CAP -> () -> setCapability(i[0], i[1] != 0);
            case ListCompiler.TEXPARAM -> () -> texParameter(i[0], i[1], i[2]);
            case ListCompiler.BLEND_FUNC -> () -> blendFunc(i[0], i[1]);
            case ListCompiler.ALPHA_FUNC -> () -> alphaFunc(i[0], f[0]);
            case ListCompiler.DEPTH_MASK -> () -> depthMask(i[0] != 0);
            case ListCompiler.DEPTH_FUNC -> () -> depthFunc(i[0]);
            case ListCompiler.POLY_OFFSET -> () -> polygonOffset(f[0], f[1]);
            case ListCompiler.COLOR_MASK -> () -> colorMask((i[0] & 1) != 0, (i[0] & 2) != 0, (i[0] & 4) != 0, (i[0] & 8) != 0);
            case ListCompiler.LIGHTMAP_ENABLED -> () -> setLightmapEnabled(i[0] != 0);
            case ListCompiler.LIGHTMAP_STATE -> () -> lightmapState(f[0], f[1]);
            case ListCompiler.POINT_LIGHT -> () -> pointLight(i[0], f[0], f[1], f[2], f[3], f[4], f[5]);
            case ListCompiler.TEXGEN -> () -> lightmapTexGen(i[0] != 0);
            case ListCompiler.TEXGEN_TABLE -> () -> lightmapTexGenTable(f[0], f[1], f[2], f[3], (float[]) o[0], (float[]) o[1], i[0]);
            case ListCompiler.TEXGEN_PLANE -> () -> lightmapTexGenPlane(i[0], f[0], f[1], f[2], f[3]);
            case ListCompiler.BIND_TEX -> () -> bindTexture(i[0]);
            case ListCompiler.BIND_TEX_SUPPLIER -> {
                java.util.function.IntSupplier s = (java.util.function.IntSupplier) o[0];
                yield () -> bindTexture(s);
            }
            case ListCompiler.PUSH_ATTRIB -> LegacyGL::pushAttrib;
            case ListCompiler.POP_ATTRIB -> LegacyGL::popAttrib;
            case ListCompiler.CALL_LIST -> () -> callList(i[0]);
            case ListCompiler.DRAW -> {
                GpuMesh m = (GpuMesh) o[0];
                int flags = i[0];
                yield f != null ? () -> {
                    draw(m, flags);
                    currentNormal(f[0], f[1], f[2]);
                } : () -> draw(m, flags);
            }
            case ListCompiler.STATIC_DRAW -> ((StaticMesh) o[0])::drawRecorded;
            case ListCompiler.SUB_DRAW -> {
                GpuMesh m = (GpuMesh) o[0];
                Matrix4f undo = (Matrix4f) o[1];
                int flags = i[0];
                yield () -> {
                    drawPart(m, flags, undo);
                    if (f != null) currentNormal(f[0], f[1], f[2]);
                };
            }
            default -> throw new IllegalStateException("display list op " + r.code);
        };
    }

    /**
     * fallback of a merged list ({@link ListCompiler}): {@code part} of a merged mesh, its vertices baked with a
     * transform that {@code undo} (null = none) takes back
     */
    private static void drawPart(GpuMesh part, int flags, Matrix4f undo) {
        if (undo == null) {
            draw(part, flags);
            return;
        }
        Matrix4f top = MODELVIEW.peek();
        Matrix4f saved = new Matrix4f(top);
        top.mul(undo);
        try {
            draw(part, flags);
        } finally {
            top.set(saved);
        }
    }

    public static void deleteLists(int first, int range) {
        flushBatch();
        if (LegacyDrawRecorder.cap != null) LegacyDrawRecorder.fail(LegacyDrawRecorder.F_LIST);
        for (int i = 0; i < range; i++) {
            DisplayList list = removeList(first + i);
            if (list != null) list.free();
        }
    }

    // ---------------------------------------------------------------- geometry

    /** Iris loaded: split large legacy faces (see Mesh#emitQuad) */
    static final boolean SUBDIVIDE = IrisCompat.loaded() && !Boolean.getBoolean("rtm.iris.noSubdivide");
    static final float SUBDIVIDE_LEN = Float.parseFloat(System.getProperty("rtm.iris.subdivideLength", "1.0"));
    static final int SUBDIVIDE_MAX = 64;
    private static final BufferBuilder BUILDER = new BufferBuilder(0x200000);
    private static VertexBuffer immediateBuffer;
    static GpuMesh immediateMesh;

    /** display-list geometry: a range of the shared arena (RenderPerf.arena), else its own VertexBuffer */
    private static GpuMesh uploadStatic(BufferBuilder.RenderedBuffer rendered) {
        GpuMesh arena = RenderPerf.arena ? LegacyMeshArena.upload(rendered, true) : null;
        return arena != null ? arena : uploadVb(rendered);
    }

    private static GpuMesh uploadVb(BufferBuilder.RenderedBuffer rendered) {
        float[] bounds = GpuMesh.boundsOf(rendered);
        BufferBuilder.DrawState ds = rendered.drawState();
        VertexBuffer vb = new VertexBuffer(VertexBuffer.Usage.STATIC);
        vb.bind();
        vb.upload(rendered);
        VertexBuffer.unbind();
        return new GpuMesh.Vb(vb, bounds, ds);
    }

    /**
     * Collected vertex data of one glBegin/glEnd or tessellator draw. Vertex attributes follow the old GL
     * "current value" semantics: the last colour/uv/normal/brightness set applies to following vertices.
     */
    public static final class Mesh {
        private final VertexFormat.Mode mode;
        private boolean hasColor, hasLight;
        private float u, v;
        private int cr = 255, cg = 255, cb = 255, ca = 255;
        private float nx, ny, nz;
        /** a normal was given (glNormal3f / setNormal / normal pointer): its last value becomes the current normal */
        private boolean hasNormal;
        private int light;
        private int count;

        private final int glMode;
        /** GL_SELECT: object-space positions instead of a GPU buffer */
        private float[] selVerts;
        /** large faces are split (see {@link #emitQuad}) */
        private final boolean subdivide;

        Mesh(int glMode) {
            this(glMode, false);
        }

        /**
         * {@code drawNow}: the caller ends the mesh with {@link #end()} (glBegin / glEnd, tessellator draws), so outside
         * display-list compilation it is drawn once, in the pass that built it. Such a mesh is split only in the Iris
         * shadow pass: the split is for faces rasterized into the distorted shadow map, the main pass draws the same
         * picture without it. port (perf, fix 2026-12-05): every immediate face was split while Iris was merely loaded
         * (shader pack on or off), up to 64 x 64 pieces per face rebuilt every frame: a lit SearchLight01 beam (33
         * triangles 256 blocks long) became ~400k vertices per light per frame, 4 lights 570 -> 10 fps. Meshes that are
         * kept (display lists, endStatic) can be drawn in any later pass and are split as before.
         */
        Mesh(int glMode, boolean drawNow) {
            this.subdivide = SUBDIVIDE && (!drawNow || recording != null || IrisCompat.isShadowPass());
            this.mode = toMode(glMode);
            this.glMode = glMode;
            // vertices before / without a normal of their own take the current normal (was a fixed 0, 1, 0: NGTTessellator
            // draws without setNormal, e.g. RenderBasicWire.js, were lit as if facing straight up, full white)
            this.nx = state.nx;
            this.ny = state.ny;
            this.nz = state.nz;
            // GL compiles display lists the same in GL_SELECT render mode (glNewList records, the render mode only
            // applies to executed commands): geometry of a list compiled during a picking pass (Parts compiles its
            // list on first use, which for a model with ActionParts is the PICK pass of material 0) must be recorded,
            // not consumed by the hit test - that left material 0 of such models invisible
            if (selectMode && recording == null) {
                this.selVerts = new float[48];
            } else {
                BUILDER.begin(this.mode, DefaultVertexFormat.NEW_ENTITY);
            }
        }

        public Mesh tex(float u, float v) {
            this.u = u;
            this.v = v;
            return this;
        }

        public Mesh color(int r, int g, int b, int a) {
            this.cr = r;
            this.cg = g;
            this.cb = b;
            this.ca = a;
            this.hasColor = true;
            return this;
        }

        public Mesh normal(float x, float y, float z) {
            this.nx = x;
            this.ny = y;
            this.nz = z;
            this.hasNormal = true;
            return this;
        }

        /** packed sky<<16 | block lightmap value, as Tessellator.setBrightness */
        public Mesh brightness(int packed) {
            this.light = packed;
            this.hasLight = true;
            return this;
        }

        /** initial per-vertex light without switching the mesh to per-vertex lighting */
        Mesh currentLight(int packed) {
            if (!this.hasLight) this.light = packed;
            return this;
        }

        public Mesh vertex(double x, double y, double z) {
            if (!this.hasNormal) LegacyDrawRecorder.normalRead(); // port (perf): takes the current normal, see LegacyDrawRecorder.Record#normalLive
            if (this.selVerts != null) {
                if (this.count * 3 + 3 > this.selVerts.length) {
                    this.selVerts = java.util.Arrays.copyOf(this.selVerts, this.selVerts.length * 2);
                }
                this.selVerts[this.count * 3] = (float) x;
                this.selVerts[this.count * 3 + 1] = (float) y;
                this.selVerts[this.count * 3 + 2] = (float) z;
                this.count++;
                return this;
            }
            this.count++;
            int prim = this.subdivide ? (this.mode == VertexFormat.Mode.QUADS ? 4 : this.mode == VertexFormat.Mode.TRIANGLES ? 3 : 0) : 0;
            if (prim != 0) {
                float[] p = this.prim[this.primCount];
                p[0] = (float) x; p[1] = (float) y; p[2] = (float) z; p[3] = this.u; p[4] = this.v;
                p[5] = this.cr; p[6] = this.cg; p[7] = this.cb; p[8] = this.ca;
                p[9] = this.nx; p[10] = this.ny; p[11] = this.nz;
                p[12] = this.light & 0xFFFF; p[13] = this.light >>> 16;
                if (++this.primCount == prim) {
                    this.primCount = 0;
                    if (prim == 4) emitQuad();
                    else emitTriangle();
                }
                return this;
            }
            // port (perf): the same bytes as the element chain below, in one call (LegacyVertexSink)
            if (!((LegacyVertexSink) BUILDER).rtm$vertexNewEntity((float) x, (float) y, (float) z, this.cr, this.cg, this.cb, this.ca,
                    this.u, this.v, OverlayTexture.NO_OVERLAY, this.light, this.nx, this.ny, this.nz)) {
                BUILDER.vertex(x, y, z).color(this.cr, this.cg, this.cb, this.ca).uv(this.u, this.v)
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(this.light).normal(this.nx, this.ny, this.nz).endVertex();
            }
            return this;
        }

        // ---- Iris: subdivision of large faces
        // Shader packs distort the shadow map per vertex (Complementary, BSL, ...: xy / (|xy| * bias + 1 - bias)); the
        // rasterizer interpolates linearly between the distorted vertices, so a long edge (a 20 m car side made of one
        // quad) lands bent and displaced in the shadow map while the receivers look it up at the exactly distorted
        // position: curved shadows detached from the car, light leaking under it. Vanilla geometry is made of block-sized
        // faces; with Iris loaded, legacy quads / triangles are split into pieces of at most SUBDIVIDE_LEN object units
        // (meshes drawn now: in the shadow pass only, see Mesh(int, boolean)).
        private final float[][] prim = new float[4][14];
        private int primCount;
        private static final float[] TMP_C = new float[14], TMP_D = new float[14];

        private static float dist(float[] a, float[] b) {
            float dx = a[0] - b[0], dy = a[1] - b[1], dz = a[2] - b[2];
            return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        }

        private static int pieces(float len) {
            return Math.max(1, Math.min(SUBDIVIDE_MAX, (int) Math.ceil(len / SUBDIVIDE_LEN - 1.0E-3F)));
        }

        private static void lerp(float[] a, float[] b, float t, float[] out) {
            for (int k = 0; k < 14; ++k) out[k] = a[k] + (b[k] - a[k]) * t;
        }

        private static void put(float[] p) {
            float nl = (float) Math.sqrt(p[9] * p[9] + p[10] * p[10] + p[11] * p[11]);
            if (nl < 1.0E-6F) nl = 1.0F;
            int r = Math.round(p[5]), g = Math.round(p[6]), b = Math.round(p[7]), a = Math.round(p[8]);
            int light = Math.round(p[12]) | Math.round(p[13]) << 16;
            if (!((LegacyVertexSink) BUILDER).rtm$vertexNewEntity(p[0], p[1], p[2], r, g, b, a, p[3], p[4], OverlayTexture.NO_OVERLAY, light,
                    p[9] / nl, p[10] / nl, p[11] / nl)) {
                BUILDER.vertex(p[0], p[1], p[2]).color(r, g, b, a).uv(p[3], p[4])
                        .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(p[9] / nl, p[10] / nl, p[11] / nl).endVertex();
            }
        }

        /** bilinear point (s along 0-1 / 3-2, t along 0-3 / 1-2) of the pending quad */
        private void quadPoint(float s, float t, float[] out) {
            lerp(this.prim[0], this.prim[1], s, TMP_C);
            lerp(this.prim[3], this.prim[2], s, TMP_D);
            lerp(TMP_C, TMP_D, t, out);
        }

        private void emitQuad() {
            float[][] q = this.prim;
            int n = pieces(Math.max(dist(q[0], q[1]), dist(q[3], q[2])));
            int m = pieces(Math.max(dist(q[1], q[2]), dist(q[0], q[3])));
            if (n == 1 && m == 1) {
                for (int k = 0; k < 4; ++k) put(q[k]);
                return;
            }
            float[] v = new float[14];
            for (int j = 0; j < m; ++j) {
                float t0 = (float) j / m, t1 = (float) (j + 1) / m;
                for (int i = 0; i < n; ++i) {
                    float s0 = (float) i / n, s1 = (float) (i + 1) / n;
                    quadPoint(s0, t0, v); put(v);
                    quadPoint(s1, t0, v); put(v);
                    quadPoint(s1, t1, v); put(v);
                    quadPoint(s0, t1, v); put(v);
                }
            }
            this.extra += n * m * 4 - 4;
        }

        /** barycentric grid point v0 + (v1 - v0) i / n + (v2 - v0) j / n */
        private void triPoint(int i, int j, int n, float[] out) {
            float a = (float) i / n, b = (float) j / n;
            float[] p0 = this.prim[0], p1 = this.prim[1], p2 = this.prim[2];
            for (int k = 0; k < 14; ++k) out[k] = p0[k] + (p1[k] - p0[k]) * a + (p2[k] - p0[k]) * b;
        }

        private void emitTriangle() {
            float[][] q = this.prim;
            int n = pieces(Math.max(dist(q[0], q[1]), Math.max(dist(q[1], q[2]), dist(q[2], q[0]))));
            if (n == 1) {
                for (int k = 0; k < 3; ++k) put(q[k]);
                return;
            }
            float[] v = new float[14];
            for (int j = 0; j < n; ++j) {
                for (int i = 0; i + j < n; ++i) {
                    triPoint(i, j, n, v); put(v);
                    triPoint(i + 1, j, n, v); put(v);
                    triPoint(i, j + 1, n, v); put(v);
                    if (i + j + 1 < n) {
                        triPoint(i + 1, j, n, v); put(v);
                        triPoint(i + 1, j + 1, n, v); put(v);
                        triPoint(i, j + 1, n, v); put(v);
                    }
                }
            }
            this.extra += n * n * 3 - 3;
        }

        /** vertices added by subdivision (statistics) */
        private int extra;

        /** glEnd / Tessellator.draw: draws now, or stores in the display list being compiled */
        public void end() {
            if (this.selVerts != null) {
                selectTest(this.glMode, this.selVerts, this.count);
                return;
            }
            BufferBuilder.RenderedBuffer rendered = BUILDER.end();
            if (this.count == 0 || !validCount(this.mode, this.count)) {
                rendered.release();
                return;
            }
            int flags = (this.hasColor ? 8 : 0) | (this.hasLight ? 2 : 0);
            boolean setsNormal = this.hasNormal;
            float lx = this.nx, ly = this.ny, lz = this.nz;
            if (recording != null) {
                float[] normal = setsNormal ? new float[]{lx, ly, lz} : null;
                BufferBuilder.DrawState ds = rendered.drawState();
                if (!compileAndExecute && RenderPerf.merge && RenderPerf.arena
                        && ds.format() == DefaultVertexFormat.NEW_ENTITY && !ds.indexOnly() && ds.sequentialIndex()
                        && ListCompiler.mergeable(ds.mode(), ds.vertexCount())
                        && rendered.vertexBuffer().remaining() == ds.vertexCount() * ListCompiler.STRIDE) {
                    // uploaded when the list ends, merged with neighbouring draws where possible (ListCompiler)
                    if (recording.store == null) recording.store = new ListCompiler.Store();
                    ListCompiler.Pending p = recording.store.add(rendered.vertexBuffer(), ds.vertexCount(), ds.mode());
                    rendered.release();
                    recording.rec.add(Rec.draw(p, flags, normal));
                    return;
                }
                GpuMesh gm = uploadStatic(rendered);
                recording.buffers.add(gm);
                recording.rec.add(Rec.draw(gm, flags, normal));
                if (!compileAndExecute) return;
                draw(gm, flags);
                if (setsNormal) currentNormal(lx, ly, lz);
                return;
            }
            if (setsNormal) currentNormal(lx, ly, lz); // the draw below does not read it
            if (RenderPerf.stream) {
                GpuMesh streamed = LegacyMeshArena.stream(rendered);
                if (streamed != null) {
                    draw(streamed, flags);
                    return;
                }
            }
            if (immediateBuffer == null) {
                immediateBuffer = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
                immediateMesh = new GpuMesh.Vb(immediateBuffer);
            }
            immediateBuffer.bind();
            immediateBuffer.upload(rendered);
            VertexBuffer.unbind();
            draw(immediateMesh, flags);
        }

        /**
         * Finish the mesh into a GPU buffer owned by the caller instead of drawing it (client vertex arrays / VBOs
         * that are uploaded once and drawn every frame). Returns null when there is nothing to draw.
         */
        public StaticMesh endStatic() {
            if (this.selVerts != null) {
                return null;
            }
            BufferBuilder.RenderedBuffer rendered = BUILDER.end();
            if (this.count == 0 || !validCount(this.mode, this.count)) {
                rendered.release();
                return null;
            }
            float[] bounds = GpuMesh.boundsOf(rendered);
            // port (perf, retained renderer P0): cached immediate geometry keeps its vertices on the CPU for the bakes
            java.nio.ByteBuffer cpu = null;
            if (keepCpuCopy) {
                java.nio.ByteBuffer v = rendered.vertexBuffer();
                cpu = java.nio.ByteBuffer.allocateDirect(v.remaining()).order(java.nio.ByteOrder.nativeOrder());
                cpu.put(v.duplicate()).flip();
            }
            // port (perf): in the shared arena where it fits (one vertex array, batchable), else its own vertex buffer
            GpuMesh gm = RenderPerf.arena ? LegacyMeshArena.upload(rendered, true) : null;
            if (gm == null) {
                BufferBuilder.DrawState vds = rendered.drawState();
                VertexBuffer vb = new VertexBuffer(VertexBuffer.Usage.STATIC);
                vb.bind();
                vb.upload(rendered);
                VertexBuffer.unbind();
                gm = new GpuMesh.Vb(vb, bounds, vds);
            }
            if (cpu != null) GpuMesh.keepVertices(gm, cpu);
            return new StaticMesh(gm, (this.hasColor ? 8 : 0) | (this.hasLight ? 2 : 0),
                    this.hasNormal ? new float[]{this.nx, this.ny, this.nz} : null);
        }
    }

    /** Geometry uploaded once by {@link Mesh#endStatic()}; drawn with the fixed-function state current at draw time. */
    public static final class StaticMesh {
        private final GpuMesh buffer;
        private final int flags;
        /** last vertex normal (made current when drawn), null = the mesh has no normals */
        private final float[] lastNormal;
        private boolean closed;

        StaticMesh(GpuMesh buffer, int flags, float[] lastNormal) {
            this.buffer = buffer;
            this.flags = flags;
            this.lastNormal = lastNormal;
        }

        /** like glDrawArrays from client arrays: executes now, or is recorded into the display list being compiled */
        public void draw() {
            if (this.closed) return;
            if (recording != null) {
                recording.rec.add(new Rec(ListCompiler.STATIC_DRAW, null, null, new Object[]{this}));
                if (!compileAndExecute) return;
            }
            LegacyGL.draw(this.buffer, this.flags);
            if (this.lastNormal != null) currentNormal(this.lastNormal[0], this.lastNormal[1], this.lastNormal[2]);
        }

        /** the draw as recorded into a display list (skipped once closed) */
        void drawRecorded() {
            if (!this.closed) {
                LegacyGL.draw(this.buffer, this.flags);
                if (this.lastNormal != null) currentNormal(this.lastNormal[0], this.lastNormal[1], this.lastNormal[2]);
            }
        }

        public boolean isClosed() {
            return this.closed;
        }

        /** frees the GPU buffer (render thread); display lists that recorded a draw of it then skip it */
        public void close() {
            if (!this.closed) {
                this.closed = true;
                this.buffer.close();
            }
        }
    }

    /**
     * Feeds NGTLib/1.7.10-Tessellator style raw vertex data (8 ints per vertex: xyz floats, uv floats, RGBA bytes,
     * normal bytes, lightmap shorts) into a new {@link Mesh}. Attributes whose flag is false are not supplied, so the
     * mesh falls back to the GL "current" value (glColor, uniform lightmap), as the old client-array draws did.
     */
    public static Mesh meshFromRaw(int glMode, int[] raw, int vertexCount, boolean hasTexture, boolean hasColor,
                                   boolean hasNormals, boolean hasBrightness) {
        return meshFromRaw(glMode, raw, vertexCount, hasTexture, hasColor, hasNormals, hasBrightness, false);
    }

    /** {@link #meshFromRaw}; {@code drawNow}: the caller ends the mesh with {@link Mesh#end()} (see Mesh(int, boolean)) */
    public static Mesh meshFromRaw(int glMode, int[] raw, int vertexCount, boolean hasTexture, boolean hasColor,
                                   boolean hasNormals, boolean hasBrightness, boolean drawNow) {
        Mesh mesh = new Mesh(glMode, drawNow);
        for (int i = 0; i < vertexCount; i++) {
            int o = i << 3;
            if (hasTexture) {
                mesh.tex(Float.intBitsToFloat(raw[o + 3]), Float.intBitsToFloat(raw[o + 4]));
            }
            if (hasColor) {
                int c = raw[o + 5];
                if (java.nio.ByteOrder.nativeOrder() == java.nio.ByteOrder.LITTLE_ENDIAN) {
                    mesh.color(c & 0xFF, (c >> 8) & 0xFF, (c >> 16) & 0xFF, (c >>> 24) & 0xFF);
                } else {
                    mesh.color((c >>> 24) & 0xFF, (c >> 16) & 0xFF, (c >> 8) & 0xFF, c & 0xFF);
                }
            }
            if (hasNormals) {
                int n = raw[o + 6];
                // signed byte normals written as (int) (n * 127)
                mesh.normal((byte) n / 127.0F, (byte) (n >> 8) / 127.0F, (byte) (n >> 16) / 127.0F);
            }
            if (hasBrightness) {
                // two GL_SHORTs (block, sky); same packing as BufferBuilder.uv2(int)
                mesh.brightness(raw[o + 7]);
            }
            mesh.vertex(Float.intBitsToFloat(raw[o]), Float.intBitsToFloat(raw[o + 1]), Float.intBitsToFloat(raw[o + 2]));
        }
        return mesh;
    }

    /**
     * NGTTessellator#draw: {@code meshFromRaw(...).end()}; while an Iris shader pack draws the level, an input drawn
     * before reuses the mesh built for it (RawMeshCache, RenderPerf.iriscache): the same LegacyGL.draw with the same
     * mesh flags, the current normal set from the mesh afterwards, as end() does
     */
    /** Mesh#endStatic keeps a CPU copy of the vertices (GpuMesh#keepVertices) */
    private static boolean keepCpuCopy;

    public static void drawRaw(int glMode, int[] raw, int vertexCount, boolean hasTexture, boolean hasColor,
                               boolean hasNormals, boolean hasBrightness) {
        // port (perf, vehicle render replay): a vehicle body call being recorded draws its immediate geometry as cached
        // static meshes too (the record keeps them), so that it stays recordable
        boolean capture = LegacyDrawRecorder.wantsRawMesh();
        if ((capture || (RenderPerf.iriscache && IrisCompat.pick(state.blend) != null)) && recording == null && !selectMode && shader != null) {
            int attr = (hasTexture ? 1 : 0) | (hasColor ? 2 : 0) | (hasNormals ? 4 : 0) | (hasBrightness ? 8 : 0);
            // a mesh without normals of its own starts from the current normal (Mesh constructor)
            float nx = hasNormals ? 0.0F : state.nx, ny = hasNormals ? 0.0F : state.ny, nz = hasNormals ? 0.0F : state.nz;
            if (!hasNormals) LegacyDrawRecorder.normalRead(); // port (perf): see LegacyDrawRecorder.Record#normalLive
            long now = System.nanoTime();
            Object c = RawMeshCache.lookup(glMode, raw, vertexCount, attr, nx, ny, nz, now);
            // capture: build the static mesh at the first sight already (the second lookup returns the new entry)
            if (capture && c == null && RawMeshCache.last != null) c = RawMeshCache.lookup(glMode, raw, vertexCount, attr, nx, ny, nz, now);
            if (capture) LegacyDrawRecorder.keepRaw(RawMeshCache.last);
            if (c instanceof StaticMesh cached) {
                cached.draw();
                return;
            }
            Mesh mesh = meshFromRaw(glMode, raw, vertexCount, hasTexture, hasColor, hasNormals, hasBrightness, c == null);
            if (c != null) {
                keepCpuCopy = true;
                StaticMesh built;
                try {
                    built = mesh.endStatic();
                } finally {
                    keepCpuCopy = false;
                }
                if (built != null) {
                    RawMeshCache.store(c, built);
                    built.draw();
                }
                return;
            }
            mesh.end();
            return;
        }
        meshFromRaw(glMode, raw, vertexCount, hasTexture, hasColor, hasNormals, hasBrightness, true).end();
    }

    public static Mesh begin(int glMode) {
        return new Mesh(glMode);
    }

    /** {@link #begin} of a mesh the caller ends with {@link Mesh#end()} (glBegin / glEnd, the 1.12 Tessellator) */
    public static Mesh beginImmediate(int glMode) {
        return new Mesh(glMode, true);
    }

    private static boolean validCount(VertexFormat.Mode mode, int count) {
        return switch (mode) {
            case QUADS -> count % 4 == 0;
            case TRIANGLES -> count % 3 == 0;
            case DEBUG_LINES, LINES -> count % 2 == 0;
            case TRIANGLE_STRIP, TRIANGLE_FAN -> count >= 3;
            default -> count >= 2;
        };
    }

    static VertexFormat.Mode toMode(int glMode) {
        return switch (glMode) {
            case GL11.GL_QUADS -> VertexFormat.Mode.QUADS;
            case GL11.GL_TRIANGLES -> VertexFormat.Mode.TRIANGLES;
            case GL11.GL_TRIANGLE_STRIP, GL11.GL_QUAD_STRIP -> VertexFormat.Mode.TRIANGLE_STRIP; // same vertex order
            case GL11.GL_TRIANGLE_FAN, GL11.GL_POLYGON -> VertexFormat.Mode.TRIANGLE_FAN;
            case GL11.GL_LINES -> VertexFormat.Mode.DEBUG_LINES;
            case GL11.GL_LINE_STRIP, GL11.GL_LINE_LOOP -> VertexFormat.Mode.DEBUG_LINE_STRIP;
            default -> VertexFormat.Mode.QUADS;
        };
    }

    private static final Matrix4f TMP_MV = new Matrix4f();
    private static final Matrix3f TMP_NORMAL = new Matrix3f();
    private static final Matrix4f TMP_GEN_MAT = new Matrix4f();
    private static final org.joml.Vector4f TMP_GEN = new org.joml.Vector4f();

    public static int DRAW_CALLS, NO_SHADER;
    /** legacy draws of the last level pass (dev statistics, see LegacyTranslucentPass) */
    public static int LAST_FRAME_DRAWS;
    public static int CULLED;
    private static final Matrix4f TMP_MVP = new Matrix4f();
    /** GL_DEPTH_CLAMP at the start of the current legacy section (then the near / far planes do not clip) */
    private static boolean depthClamp;

    /**
     * true when the object-space box {@code b} (GpuMesh#bounds) lies completely outside one plane of the clip volume
     * of ProjMat * ModelViewMat as LegacyGL#drawBound sets them (TMP_MV), with a margin for rounding. Only filled
     * primitives have bounds: lines / points can be wider than their geometry.
     */
    private static boolean outsideFrustum(float[] b) {
        return outsideFrustum(b, 1.0E-3F);
    }

    /** draws an Iris program left out as outside the main view (statistics) */
    public static int IRIS_CULLED;
    /**
     * margin of the frustum test under an Iris program, in clip units per |w| (5 % of the half screen beyond each edge):
     * shader packs move vertices a little in their vertex shaders (temporal anti-aliasing jitter, about one pixel)
     */
    private static final float IRIS_CULL_MARGIN = 0.05F;

    /**
     * port (perf, user decision 2026-12-02): under an Iris program the frustum test is made in the main (gbuffers) pass
     * only, with the projection / modelview the draw uploads (drawIris: TMP_MV, RenderSystem projection). The shadow pass
     * draws everything as before: the shadow map covers what lies around the player whatever the camera looks at, and
     * packs distort its coordinates in their shadow vertex shaders. A mesh outside the camera's view gives no pixel of
     * its own in the main pass, its shadow comes from the shadow pass.
     */
    private static boolean irisMainPassOutside(float[] b) {
        return b != null && RenderPerf.iriscull && !IrisCompat.isShadowPass() && outsideFrustum(b, IRIS_CULL_MARGIN);
    }

    private static boolean outsideFrustum(float[] b, float margin) {
        if (b == null) return false;
        Matrix4f m = TMP_MVP.set(RenderSystem.getProjectionMatrix()).mul(TMP_MV);
        int all = depthClamp ? 0x0F : 0x3F;
        for (int i = 0; i < 8 && all != 0; ++i) {
            float x = (i & 1) == 0 ? b[0] : b[3], y = (i & 2) == 0 ? b[1] : b[4], z = (i & 4) == 0 ? b[2] : b[5];
            float cx = m.m00() * x + m.m10() * y + m.m20() * z + m.m30();
            float cy = m.m01() * x + m.m11() * y + m.m21() * z + m.m31();
            float cz = m.m02() * x + m.m12() * y + m.m22() * z + m.m32();
            float cw = m.m03() * x + m.m13() * y + m.m23() * z + m.m33();
            float e = margin * (Math.abs(cw) + 1.0F);
            int out = (cx + cw < -e ? 1 : 0) | (cx - cw > e ? 2 : 0) | (cy + cw < -e ? 4 : 0) | (cy - cw > e ? 8 : 0)
                    | (cz + cw < -e ? 16 : 0) | (cz - cw > e ? 32 : 0);
            all &= out;
        }
        return all != 0;
    }

    private static final float[] PREV_COLOR = new float[4];
    private static final int U_NORMAL = 0, U_TEXMAT = 1, U_LIGHTUV = 2, U_FLAGS = 3, U_GENS = 4, U_GENT = 5, U_LIGHTMASK = 6,
            U_ALPHAREF = 7, U_ALPHAFUNC = 8, U_IVIEWROT = 9, U_POINTPOS = 10, U_POINTSPEC = 14, U_TABLEU = 18, U_TABLEV = 19,
            U_TABLECOUNT = 20;
    private static final String[] U_NAMES = {"LegacyNormalMat", "TextureMat", "LegacyLightUV", "LegacyFlags", "LegacyGenS",
            "LegacyGenT", "LegacyLightMask", "LegacyAlphaRef", "LegacyAlphaFunc", "IViewRotMat", "LegacyPointPos0",
            "LegacyPointPos1", "LegacyPointPos2", "LegacyPointPos3", "LegacyPointSpec0", "LegacyPointSpec1",
            "LegacyPointSpec2", "LegacyPointSpec3", "LegacyGenTableU", "LegacyGenTableV", "LegacyGenTableCount"};
    private static final Matrix4f TMP_TABLE = new Matrix4f();
    private static final com.mojang.blaze3d.shaders.AbstractUniform[] U_CACHE = new com.mojang.blaze3d.shaders.AbstractUniform[U_NAMES.length];
    private static ShaderInstance uCacheShader;

    /** legacy_gl uniform by index: looked up by name once per shader instance (RenderPerf.drawpath) */
    private static com.mojang.blaze3d.shaders.AbstractUniform u(int i) {
        if (!RenderPerf.drawpath) return shader.safeGetUniform(U_NAMES[i]);
        if (uCacheShader != shader) {
            for (int k = 0; k < U_NAMES.length; ++k) U_CACHE[k] = shader.safeGetUniform(U_NAMES[k]);
            uCacheShader = shader;
        }
        return U_CACHE[i];
    }

    /** statistics of the shared mesh arena (benchmark log) */
    public static String arenaStats() {
        return LegacyMeshArena.stats();
    }

    private static long profT0;

    /**
     * port (perf, LegacyDrawRecorder replay): {@code vb} drawn with exactly the inputs of {@code tail}, the draw this
     * replay added to the pending batch last (same fixed-function state, texture matrix, shader, textures; nothing else
     * ran in between, the batch still ends with it after {@code tailCount} draws), only the legacy modelview differs:
     * draw() would take the same fast-path route into the same batch key, so the draw is put there directly (frustum
     * test and the per-draw values as draw() computes them). False = not that case: use draw().
     */
    static boolean appendLikeTail(GpuMesh vb, GpuMesh tail, int tailCount) {
        if (tail == null || Batch.count != tailCount || Batch.cur == 0 || Batch.meshes[Batch.cur - 1] != tail
                || Batch.count >= Batch.MAX || selectMode || shader == null || customProjection() || beginDepth == 0
                || !RenderPerf.batch || !LegacyMeshArena.batchable(vb) || LegacyMeshArena.chunkOf(vb) != Batch.kChunk) {
            return false;
        }
        DRAW_CALLS++;
        if (RenderProfiler.ON) profT0 = System.nanoTime();
        Matrix4f legacyMv = MODELVIEW.peek();
        TMP_MV.set(RenderSystem.getModelViewMatrix()).mul(legacyMv);
        if (RenderPerf.cull && outsideFrustum(vb.bounds())) {
            CULLED++;
            return true;
        }
        normalMatrix(legacyMv, TMP_NORMAL);
        // (C2) the texgen planes of this draw, as fastDraw computes them
        if (state.lightGen) {
            TMP_GEN_MAT.set(legacyMv).transpose();
            TMP_GEN_MAT.transform(FAST_GS.set(state.lightGenS));
            TMP_GEN_MAT.transform(FAST_GT.set(state.lightGenT));
        } else {
            FAST_GS.set(0.0F, 0.0F, 0.0F, 0.0F);
            FAST_GT.set(0.0F, 0.0F, 0.0F, 0.0F);
        }
        if (Batch.lastCross) {
            CROSS_DRAWS++;
        } else {
            FAST_DRAWS++;
        }
        Batch.append(vb, state, Batch.lastCross);
        return true;
    }

    static void draw(GpuMesh vb, int meshFlags) {
        if (LegacyDrawRecorder.cap != null) {
            LegacyDrawRecorder.onDraw(vb, meshFlags); // port (perf): a script being recorded
            if (LegacyDrawRecorder.dry) return; // recorded only: a region draws it (RetainedCache, pass 1 overlays)
        }
        // the pending batched draws first when this draw applies another fixed-function state (or does not draw)
        if (Batch.count != 0 && (selectMode || shader == null || (!Batch.accepts(state) && !Batch.grouping(state)))) Batch.flush(0);
        ownGl++;
        try {
            draw0(vb, meshFlags);
        } finally {
            ownGl--;
        }
    }

    private static void draw0(GpuMesh vb, int meshFlags) {
        DRAW_CALLS++;
        if (RenderProfiler.ON) profT0 = System.nanoTime();
        if (beginDepth == 0) LegacyMeshArena.currentVao = -1; // outside a legacy section: always bind
        if (selectMode) {
            // port (limitation): GPU-only geometry (display lists, static meshes) is neither drawn nor hit-tested while
            //  picking; RTM picks with immediate geometry only (marker anchors, in-world InternalGUI buttons)
            return;
        }
        if (shader == null) {
            NO_SHADER++;
            return;
        }
        State s = state;

        // fixed-function state -> RenderSystem
        if (s.blend) {
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(s.blendSrc, s.blendDst);
        } else {
            RenderSystem.disableBlend();
        }
        if (s.depthTest) {
            RenderSystem.enableDepthTest();
        } else {
            RenderSystem.disableDepthTest();
        }
        RenderSystem.depthFunc(s.depthFunc);
        RenderSystem.depthMask(s.depthMask);
        if (s.cull) {
            RenderSystem.enableCull();
            cullFace(s.cullFace);
        } else {
            RenderSystem.disableCull();
        }
        applyCaps(s.caps);
        if (s.polygonOffset) {
            RenderSystem.enablePolygonOffset();
            RenderSystem.polygonOffset(s.offsetFactor, s.offsetUnits);
        }
        RenderSystem.colorMask(s.colorR, s.colorG, s.colorB, s.colorA);
        if (s.texture >= 0) {
            RenderSystem.setShaderTexture(0, s.texture);
        }
        // LightTexture#turnOnLightLayer binds the lightmap on the active unit and sets its filter on every call; once
        // the lightmap is the shader texture 2 again (it stays so for a whole pass) that repeats nothing
        if (lightmapTexId == -1 || RenderSystem.getShaderTexture(2) != lightmapTexId) {
            Minecraft.getInstance().gameRenderer.lightTexture().turnOnLightLayer();
            lightmapTexId = RenderSystem.getShaderTexture(2);
        }

        float[] prevColor;
        if (RenderPerf.drawpath) {
            prevColor = PREV_COLOR;
            System.arraycopy(RenderSystem.getShaderColor(), 0, prevColor, 0, 4);
        } else {
            prevColor = RenderSystem.getShaderColor().clone();
        }
        RenderSystem.setShaderColor(s.r, s.g, s.b, s.a);

        Matrix4f legacyMv = MODELVIEW.peek();
        if (customProjection()) {
            // a legacy projection is active (glMatrixMode(GL_PROJECTION) + glLoadIdentity/gluPerspective/glOrtho, e.g.
            // the 1.12 model preview of the model selection GUI): 1.12 code that sets its own projection also owns
            // the whole modelview (it usually glLoadIdentity()s it), so the vanilla RenderSystem modelview
            // (the GUI's z translation) is not applied on top
            TMP_MV.set(legacyMv);
        } else {
            TMP_MV.set(RenderSystem.getModelViewMatrix()).mul(legacyMv);
        }
        ShaderInstance irisShader = customProjection() ? null : IrisCompat.pick(s.blend);
        // port (async pack textures): with the placeholder of a pack texture still loading bound, the mesh is left out for
        // those frames, the same way as a culled one
        boolean placeholder = s.texture2D && s.texture == placeholderTexture && placeholderTexture >= 0;
        boolean culled = !placeholder && RenderPerf.cull && beginDepth > 0 && !customProjection()
                && (irisShader == null ? outsideFrustum(vb.bounds(), 1.0E-3F) : irisMainPassOutside(vb.bounds()));
        if (culled && irisShader != null) {
            // port (perf, 2026-12-02): the Iris program keeps its applied state for the next draw (no clearIris)
            CULLED++;
            IRIS_CULLED++;
            RenderSystem.setShaderColor(prevColor[0], prevColor[1], prevColor[2], prevColor[3]);
            if (s.polygonOffset) {
                RenderSystem.polygonOffset(0.0F, 0.0F);
                RenderSystem.disablePolygonOffset();
            }
            RenderSystem.colorMask(true, true, true, true);
            return;
        }
        if (placeholder || culled) {
            // every vertex of the mesh is outside one clip plane: the GPU would clip all of its primitives, so nothing of
            // it reaches the screen; skip the uniform uploads and the draw call (the fixed-function state above is set
            // as for a drawn mesh, and restored below as after one)
            if (placeholder) {
                PLACEHOLDER_SKIPPED++;
            } else {
                CULLED++;
            }
            clearIris();
            RenderSystem.setShaderColor(prevColor[0], prevColor[1], prevColor[2], prevColor[3]);
            if (s.polygonOffset) {
                RenderSystem.polygonOffset(0.0F, 0.0F);
                RenderSystem.disablePolygonOffset();
            }
            RenderSystem.colorMask(true, true, true, true);
            return;
        }
        if (irisShader != null) {
            flushBatch();
            drawIris(vb, meshFlags, s, irisShader);
            RenderSystem.setShaderColor(prevColor[0], prevColor[1], prevColor[2], prevColor[3]);
            if (s.polygonOffset) {
                RenderSystem.polygonOffset(0.0F, 0.0F);
                RenderSystem.disablePolygonOffset();
            }
            RenderSystem.colorMask(true, true, true, true);
            return;
        }
        clearIris();
        int flagsV = meshFlags | (s.lighting ? 1 : 0) | (s.texture2D ? 4 : 0) | (s.lightmapTex ? 0 : 16) | (s.lightGen ? 32 : 0) | (s.fog ? 0 : 64);
        int maskV = (s.light0 ? 1 : 0) | (s.light1 ? 2 : 0) | (s.pointLights << 2);
        float alphaRefV = s.alphaTest ? s.alphaRef : -1.0F;
        int alphaFuncV = s.alphaTest ? s.alphaFunc : 0;
        if (fastDraw(vb, s, legacyMv, flagsV, maskV, alphaRefV, alphaFuncV)) {
            RenderSystem.setShaderColor(prevColor[0], prevColor[1], prevColor[2], prevColor[3]);
            if (s.polygonOffset) {
                RenderSystem.polygonOffset(0.0F, 0.0F);
                RenderSystem.disablePolygonOffset();
            }
            RenderSystem.colorMask(true, true, true, true);
            return;
        }
        flushBatch(7);
        normalMatrix(legacyMv, TMP_NORMAL);
        u(U_NORMAL).set(TMP_NORMAL);
        u(U_TEXMAT).set(TEXTURE.peek());
        u(U_LIGHTUV).set(s.lightU, s.lightV);
        u(U_FLAGS).set(flagsV);
        if (s.lightGen) {
            // eye plane back to the object space of this draw: p_obj = p_eye * M = M^T p_eye
            TMP_GEN_MAT.set(legacyMv).transpose();
            u(U_GENS).set(TMP_GEN_MAT.transform(TMP_GEN.set(s.lightGenS)));
            u(U_GENT).set(TMP_GEN_MAT.transform(TMP_GEN.set(s.lightGenT)));
            // table entries as a column-major mat4 each (entry i = m[i / 4][i % 4])
            u(U_TABLECOUNT).set(s.lightTableCount);
            if (s.lightTableCount > 0) {
                u(U_TABLEU).set(TMP_TABLE.set(s.lightTableU));
                u(U_TABLEV).set(TMP_TABLE.set(s.lightTableV));
            }
        }
        u(U_LIGHTMASK).set(maskV);
        if (s.pointLights != 0 && s.lighting) {
            for (int i = 0; i < 4; ++i) {
                if ((s.pointLights & (1 << i)) != 0) {
                    u(U_POINTPOS + i).set(s.pointPos[i * 3], s.pointPos[i * 3 + 1], s.pointPos[i * 3 + 2]);
                    u(U_POINTSPEC + i).set(s.pointSpec[i * 3], s.pointSpec[i * 3 + 1], s.pointSpec[i * 3 + 2]);
                }
            }
        }
        u(U_ALPHAREF).set(alphaRefV);
        u(U_ALPHAFUNC).set(alphaFuncV);
        u(U_IVIEWROT).set(RenderSystem.getInverseViewRotationMatrix());

        Matrix4f proj = customProjection() ? PROJECTION.peek() : RenderSystem.getProjectionMatrix();
        vb.bind();
        if (RenderProfiler.ON) {
            long t = System.nanoTime();
            RenderProfiler.SUB[5] += t - profT0;
            profT0 = t;
        }
        drawBound(vb, TMP_MV, proj, shader);
        if (beginDepth > 0) {
            vaoBound = true; // unbound when the legacy section ends (releaseVao): saves a glBindVertexArray(0) per draw
        } else {
            VertexBuffer.unbind();
        }
        recordFast(s, flagsV, maskV, alphaRefV, alphaFuncV);

        RenderSystem.setShaderColor(prevColor[0], prevColor[1], prevColor[2], prevColor[3]);
        if (s.polygonOffset) {
            RenderSystem.polygonOffset(0.0F, 0.0F);
            RenderSystem.disablePolygonOffset();
        }
        RenderSystem.colorMask(true, true, true, true);
    }


    public static int IRIS_DRAWS;

    /**
     * Draw with an Iris gbuffers / shadow program (see {@link IrisCompat}). The vertex buffer keeps object-space
     * normals; the program's normal matrix is derived from ModelViewMat (ExtendedShader#apply), which here carries the
     * whole legacy transform. The uniform lightmap of the legacy state replaces the per-vertex UV2 of meshes without
     * their own brightness (display lists replayed under other light) as a constant vertex attribute.
     */
    public static int IRIS_FAST_DRAWS;
    /** first draws of a block entity section that used the program carried from the previous section (statistics) */
    public static int IRIS_CARRIED;
    /** ModelViewMatInverse / NormalMat of the Iris program last looked up (fast path: no name lookup per draw) */
    private static ShaderInstance irisUShader;
    private static com.mojang.blaze3d.shaders.Uniform irisUInv, irisUNrm;
    /** values the applied Iris program holds (valid while irisApplied / irisInSection) */
    private static final Matrix4f IRIS_LAST_PROJ = new Matrix4f(), IRIS_LAST_TEXMAT = new Matrix4f();
    /**
     * port (perf, T3): the modelview the applied program got last (ModelViewMat and, derived from it, ModelViewMatInverse
     * / NormalMat), valid for {@link #irisMvShader}: consecutive draws with the same matrix (parts of a model drawn without
     * a transform between them) upload and invert nothing
     */
    private static final Matrix4f IRIS_LAST_MV = new Matrix4f();
    private static ShaderInstance irisMvShader;
    /** fast path draws whose modelview uniforms were already right (statistics) */
    public static long IRIS_MV_SKIPS;
    private static final float[] IRIS_LAST_COLOR = new float[4];
    private static int irisLastTex0 = -1, irisTexEpoch;
    /** the pipeline's normal / specular texture when the program was last applied in full (IrisPbr#currentPbr) */
    private static long irisLastPbr;
    private static com.mojang.blaze3d.platform.NativeImage whiteImage;
    private static net.minecraft.client.renderer.texture.DynamicTexture whiteTexture;

    /** GL_TEXTURE_2D off: the Iris programs always sample their albedo texture, give them a white one */
    private static int whiteTexture() {
        if (whiteTexture == null) {
            whiteImage = new com.mojang.blaze3d.platform.NativeImage(1, 1, false);
            whiteImage.setPixelRGBA(0, 0, 0xFFFFFFFF);
            whiteTexture = new net.minecraft.client.renderer.texture.DynamicTexture(whiteImage);
            whiteTexture.upload();
        }
        return whiteTexture.getId();
    }
    /** the Iris program applied by the last {@link #drawIris} and not cleared yet ({@link #clearIris}) */
    private static ShaderInstance irisApplied;
    private static float irisAppliedRef;
    /** false until drawIris applied a program in full in the current begin() section */
    private static boolean irisInSection;
    private static final Matrix4f TMP_IRIS_INV = new Matrix4f();
    private static final Matrix3f TMP_IRIS_NRM = new Matrix3f();

    /** ExtendedShader#clear (framebuffer, blend override, Iris uniform / sampler tracking) once a section ends */
    static void clearIris() {
        irisCarry = false;
        irisMvShader = null;
        if (irisApplied != null) {
            if (IrisCompat.lastApplied() == irisApplied) irisApplied.clear();
            irisApplied = null;
        }
    }

    private static void drawIris(GpuMesh vb, int meshFlags, State s, ShaderInstance sh) {
        // port (perf, T1): per-draw time split, RenderProfiler.IRIS
        long prof0 = RenderProfiler.ON ? System.nanoTime() : 0L, prof1 = 0L, prof2 = 0L;
        IRIS_DRAWS++;
        if (irisCarry) {
            irisCarry = false; // the carried program is in use by this section now (its own end decides again)
            IRIS_CARRIED++;
            if (RenderProfiler.ON) RenderProfiler.IRIS[6]++;
        }
        fastShader = null;
        int prevTex0 = -1;
        if (!s.texture2D) {
            prevTex0 = RenderSystem.getShaderTexture(0);
            RenderSystem.setShaderTexture(0, whiteTexture());
        }
        RenderSystem.setTextureMatrix(TEXTURE.peek());
        Matrix4f proj = RenderSystem.getProjectionMatrix();
        vb.bind();
        boolean constLight = (meshFlags & 2) == 0;
        if (constLight) {
            // NEW_ENTITY element 4 = UV2 (VertexFormat#setupBufferState enables attribute i for element i)
            GpuVertexArrays.disableAttribute(4);
            int u = s.lightmapTex ? s.lightU : 240, v = s.lightmapTex ? s.lightV : 240;
            GpuVertexArrays.constantInt2(4, u, v);
        }
        // VertexBuffer#_drawWithShader, with the legacy alpha test as the program's (GREATER) alpha reference
        if (sh.MODEL_VIEW_MATRIX != null) sh.MODEL_VIEW_MATRIX.set(TMP_MV);
        if (sh.PROJECTION_MATRIX != null) sh.PROJECTION_MATRIX.set(proj);
        if (sh.COLOR_MODULATOR != null) sh.COLOR_MODULATOR.set(RenderSystem.getShaderColor());
        if (sh.TEXTURE_MATRIX != null) sh.TEXTURE_MATRIX.set(RenderSystem.getTextureMatrix());
        float ref;
        if (!s.alphaTest) ref = -1.0F;
        else if (s.alphaFunc == 0) ref = s.alphaRef;
        else if (s.alphaFunc == 1 || s.alphaFunc == 2) ref = s.alphaRef - 0.5F / 255.0F; // GEQUAL / EQUAL (1.0 = opaque only)
        else ref = Float.NaN;
        // port (fix, PBR): another albedo texture may come with other normal / specular maps, which only a full apply binds
        int fastTex0 = RenderSystem.getShaderTexture(0);
        if (irisApplied == sh && irisInSection && Float.compare(ref, irisAppliedRef) == 0
                && IrisCompat.lastApplied() == sh && (fastTex0 == irisLastTex0 || IrisPbr.currentPbr() == irisLastPbr)) {
            // program, framebuffer, Iris uniforms / samplers / images still set by the last full apply() of this section:
            // only the per-draw values (ExtendedShader#apply derives ModelViewMatInverse / NormalMat from ModelViewMat)
            IRIS_FAST_DRAWS++;
            if (RenderProfiler.ON) prof1 = System.nanoTime();
            if (sh.MODEL_VIEW_MATRIX != null && irisMvShader == sh && TMP_MV.equals(IRIS_LAST_MV)) {
                IRIS_MV_SKIPS++; // the program holds this modelview and its inverse / normal matrix already
            } else if (sh.MODEL_VIEW_MATRIX != null) {
                IRIS_LAST_MV.set(TMP_MV);
                irisMvShader = sh;
                sh.MODEL_VIEW_MATRIX.upload();
                if (irisUShader != sh) {
                    irisUInv = sh.getUniform("ModelViewMatInverse");
                    irisUNrm = sh.getUniform("NormalMat");
                    irisUShader = sh;
                }
                com.mojang.blaze3d.shaders.Uniform inv = irisUInv;
                com.mojang.blaze3d.shaders.Uniform nrm = irisUNrm;
                if (inv != null || nrm != null) {
                    TMP_IRIS_INV.set(TMP_MV).invert();
                    if (inv != null) {
                        inv.set(TMP_IRIS_INV);
                        inv.upload();
                    }
                    if (nrm != null) {
                        nrm.set(TMP_IRIS_NRM.set(TMP_IRIS_INV).transpose());
                        nrm.upload();
                    }
                }
            }
            // port (perf): projection / colour / texture matrix and the albedo texture are uploaded / bound only when they
            // differ from what the program got last (uniforms are per-program GL state, unit 0 is ours since the apply)
            if (sh.PROJECTION_MATRIX != null && !proj.equals(IRIS_LAST_PROJ)) {
                sh.PROJECTION_MATRIX.upload();
                IRIS_LAST_PROJ.set(proj);
            }
            float[] col = RenderSystem.getShaderColor();
            if (sh.COLOR_MODULATOR != null && (col[0] != IRIS_LAST_COLOR[0] || col[1] != IRIS_LAST_COLOR[1]
                    || col[2] != IRIS_LAST_COLOR[2] || col[3] != IRIS_LAST_COLOR[3])) {
                sh.COLOR_MODULATOR.upload();
                System.arraycopy(col, 0, IRIS_LAST_COLOR, 0, 4);
            }
            Matrix4f texMat = RenderSystem.getTextureMatrix();
            if (sh.TEXTURE_MATRIX != null && !texMat.equals(IRIS_LAST_TEXMAT)) {
                sh.TEXTURE_MATRIX.upload();
                IRIS_LAST_TEXMAT.set(texMat);
            }
            int tex0 = RenderSystem.getShaderTexture(0);
            if (tex0 != irisLastTex0 || texEpoch != irisTexEpoch) {
                IrisCompat.bindTextureToUnit(0, tex0);
                irisLastTex0 = tex0;
                irisTexEpoch = texEpoch;
            }
            if (RenderProfiler.ON) {
                prof2 = System.nanoTime();
                RenderProfiler.IRIS[1] += prof2 - prof1;
                RenderProfiler.IRIS[4]++;
            }
        } else {
            if (RenderProfiler.ON) prof1 = System.nanoTime();
            if (sh.FOG_START != null) sh.FOG_START.set(RenderSystem.getShaderFogStart());
            if (sh.FOG_END != null) sh.FOG_END.set(RenderSystem.getShaderFogEnd());
            if (sh.FOG_COLOR != null) sh.FOG_COLOR.set(RenderSystem.getShaderFogColor());
            if (sh.FOG_SHAPE != null) sh.FOG_SHAPE.set(RenderSystem.getShaderFogShape().getIndex());
            if (sh.GAME_TIME != null) sh.GAME_TIME.set(RenderSystem.getShaderGameTime());
            RenderSystem.setupShaderLights(sh);
            for (int i = 0; i < 12; ++i) {
                sh.setSampler("Sampler" + i, RenderSystem.getShaderTexture(i));
            }
            float prevRef = IrisCompat.swapAlphaTest(sh, ref);
            sh.apply();
            IrisCompat.swapAlphaTest(sh, prevRef);
            irisApplied = sh;
            irisAppliedRef = ref;
            irisInSection = true;
            IRIS_LAST_MV.set(TMP_MV); // (apply uploaded it with the inverse / normal matrix derived from it)
            irisMvShader = sh;
            // what apply() uploaded / bound (the fast path compares against these)
            IRIS_LAST_PROJ.set(proj);
            System.arraycopy(RenderSystem.getShaderColor(), 0, IRIS_LAST_COLOR, 0, 4);
            IRIS_LAST_TEXMAT.set(RenderSystem.getTextureMatrix());
            irisLastTex0 = RenderSystem.getShaderTexture(0);
            irisLastPbr = IrisPbr.currentPbr();
            irisTexEpoch = texEpoch;
            if (RenderProfiler.ON) {
                prof2 = System.nanoTime();
                RenderProfiler.IRIS[2] += prof2 - prof1;
                RenderProfiler.IRIS[5]++;
            }
        }
        vb.draw();
        if (prevTex0 >= 0) RenderSystem.setShaderTexture(0, prevTex0);
        if (constLight) {
            vb.bind();
            GpuVertexArrays.enableAttribute(4);
        }
        RenderSystem.resetTextureMatrix();
        if (RenderProfiler.ON) {
            RenderProfiler.IRIS[0] += prof1 - prof0;
            RenderProfiler.IRIS[3] += System.nanoTime() - prof2;
            RenderProfiler.IRIS[7]++;
        }
        if (beginDepth > 0) {
            vaoBound = true;
        } else {
            VertexBuffer.unbind();
        }
    }

    // ---------------------------------------------------------------- draw fast path
    /** the shader this class applied last; its program stays bound after a draw (no ShaderInstance#clear) */
    private static ShaderInstance appliedShader;
    /** shader texture 2 set by the last LightTexture#turnOnLightLayer call made here */
    private static int lightmapTexId = -1;
    /** values last uploaded per uniform of {@link #appliedShader} (uniforms are per-program GL state) */
    private static final java.util.IdentityHashMap<com.mojang.blaze3d.shaders.Uniform, java.nio.Buffer> UPLOADED =
            new java.util.IdentityHashMap<>();
    /** the same as arrays in the order of the shader's uniform list (RenderPerf.uniforms) */
    private static com.mojang.blaze3d.shaders.Uniform[] UP_U = new com.mojang.blaze3d.shaders.Uniform[0];
    private static java.nio.Buffer[] UP_LAST = new java.nio.Buffer[0];

    /**
     * VertexBuffer#drawWithShader without the per-draw program switch: the same uniform values are set, but while the
     * legacy_gl program is still the current one (no other shader was applied since - ShaderInstance#lastProgramId)
     * only the uniforms whose values changed are uploaded, the sampler textures are rebound through the
     * GlStateManager cache, and the program is left bound (vanilla code applies its own shader before drawing).
     * Display lists replay one draw per mesh, and rail scripts replay hundreds of small lists per rail; a
     * glUseProgram + all-uniform upload + sampler rebind/unbind per draw made those views several times slower than
     * 1.12's glCallList. The result on screen is the same.
     */
    /** false until the shader was applied in full in the current begin() section (see begin) */
    private static boolean appliedInSection;
    /** the shader whose uniform values UP_U / UP_LAST hold (set by a full apply with RenderPerf.uniforms) */
    private static ShaderInstance upArraysShader;
    /** section starts with a full ShaderInstance#apply / with the light rebind of RenderPerf.applyonce (statistics) */
    public static long FULL_APPLIES, LIGHT_APPLIES;

    private static void drawBound(GpuMesh vb, Matrix4f mv, Matrix4f proj, ShaderInstance sh) {
        long profA = RenderProfiler.ON ? System.nanoTime() : 0L;
        // the uniforms VertexBuffer#_drawWithShader sets
        if (sh.MODEL_VIEW_MATRIX != null) sh.MODEL_VIEW_MATRIX.set(mv);
        if (sh.PROJECTION_MATRIX != null) sh.PROJECTION_MATRIX.set(proj);
        if (sh.INVERSE_VIEW_ROTATION_MATRIX != null) sh.INVERSE_VIEW_ROTATION_MATRIX.set(RenderSystem.getInverseViewRotationMatrix());
        if (sh.COLOR_MODULATOR != null) sh.COLOR_MODULATOR.set(RenderSystem.getShaderColor());
        if (sh.GLINT_ALPHA != null) sh.GLINT_ALPHA.set(RenderSystem.getShaderGlintAlpha());
        if (sh.FOG_START != null) sh.FOG_START.set(RenderSystem.getShaderFogStart());
        if (sh.FOG_END != null) sh.FOG_END.set(RenderSystem.getShaderFogEnd());
        if (sh.FOG_COLOR != null) sh.FOG_COLOR.set(RenderSystem.getShaderFogColor());
        if (sh.FOG_SHAPE != null) sh.FOG_SHAPE.set(RenderSystem.getShaderFogShape().getIndex());
        // legacy_gl's TextureMat is the legacy texture matrix (glMatrixMode(GL_TEXTURE): GLHelper.preMoveTexUV, pack
        // scripts such as SuperRailBuilderX's GUI icons), set by draw() (U_TEXMAT) under the uniform name of vanilla's
        // TEXTURE_MATRIX: writing RenderSystem's (identity) here replaced it on every draw of the full path
        if (sh.TEXTURE_MATRIX != null) sh.TEXTURE_MATRIX.set(sh == shader ? TEXTURE.peek() : RenderSystem.getTextureMatrix());
        if (sh.GAME_TIME != null) sh.GAME_TIME.set(RenderSystem.getShaderGameTime());
        if (sh.SCREEN_SIZE != null) {
            com.mojang.blaze3d.platform.Window window = Minecraft.getInstance().getWindow();
            sh.SCREEN_SIZE.set((float) window.getWidth(), (float) window.getHeight());
        }
        long profB = RenderProfiler.ON ? System.nanoTime() : 0L;
        RenderSystem.setupShaderLights(sh);

        tw.com.c_trec.rtmr.mixin.client.ShaderInstanceAccessor acc = (tw.com.c_trec.rtmr.mixin.client.ShaderInstanceAccessor) sh;
        if (!appliedInSection && RenderPerf.applyonce && RenderPerf.drawpath && RenderPerf.uniforms && sh == appliedShader
                && upArraysShader == sh && tw.com.c_trec.rtmr.mixin.client.ShaderInstanceAccessor.rtm$getLastProgramId() == sh.getId()
                && tw.com.c_trec.rtmr.mixin.client.ShaderInstanceAccessor.rtm$getLastAppliedShader() == sh
                && acc.rtm$getBlend().equals(tw.com.c_trec.rtmr.mixin.client.BlendModeAccessor.rtm$getLastApplied())) {
            // port (perf, RenderPerf.applyonce): a section start with no other shader applied since this one's last full
            // apply. Its uniform values (program object state, uploaded only here: UP_LAST holds them) and sampler units
            // are still the ones apply() would set, and BlendMode#apply would do nothing (it compares with equals:
            // this blend mode equals the last applied); the program is bound for real and the sampler textures are rebound as apply() does, the
            // uniforms that changed are uploaded by the comparison below
            appliedInSection = true;
            com.mojang.blaze3d.shaders.ProgramManager.glUseProgram(sh.getId());
            int[] units = samplerUnits(sh, acc);
            int active = GpuTextures.activeUnit();
            for (int j = 0; j < units.length; ++j) {
                if (units[j] >= 0) {
                    int tex = RenderSystem.getShaderTexture(units[j]);
                    RenderSystem.activeTexture(GpuTextures.UNIT0 + j);
                    RenderSystem.bindTexture(tex);
                    LAST_SAMPLER_TEX[j] = tex;
                }
            }
            GpuTextures.activeUnit(active);
            lastSamplerShader = sh;
            lastSamplerEpoch = texEpoch;
            LIGHT_APPLIES++;
        }
        if (!appliedInSection || sh != appliedShader || tw.com.c_trec.rtmr.mixin.client.ShaderInstanceAccessor.rtm$getLastProgramId() != sh.getId()) {
            appliedInSection = true;
            // ShaderInstance#apply skips glUseProgram when lastProgramId already equals this program, but Sodium unbinds
            // programs with a raw glUseProgram(0) that leaves lastProgramId stale: bind it here for real
            com.mojang.blaze3d.shaders.ProgramManager.glUseProgram(sh.getId());
            for (int i = 0; i < 12; ++i) {
                sh.setSampler("Sampler" + i, RenderSystem.getShaderTexture(i));
            }
            sh.apply(); // program, samplers, every uniform
            FULL_APPLIES++;
            lastSamplerShader = null;
            appliedShader = sh;
            upArraysShader = RenderPerf.uniforms ? sh : null;
            UPLOADED.clear();
            List<com.mojang.blaze3d.shaders.Uniform> all = acc.rtm$getUniforms();
            if (UP_U.length != all.size()) {
                UP_U = new com.mojang.blaze3d.shaders.Uniform[all.size()];
                UP_LAST = new java.nio.Buffer[all.size()];
            }
            for (int i = 0; i < UP_U.length; ++i) {
                com.mojang.blaze3d.shaders.Uniform u = all.get(i);
                if (RenderPerf.uniforms) {
                    // arrays only, reused between sections (no allocations per block entity)
                    UP_LAST[i] = UP_U[i] == u ? copyInto(u, UP_LAST[i]) : copyOf(u);
                } else {
                    UPLOADED.put(u, copyOf(u));
                }
                UP_U[i] = u;
            }
        } else if (RenderPerf.drawpath) {
            // as below, but the sampler units are only rebound when a shader texture or any texture binding changed since
            // the last draw (GlStateManagerVaoMixin counts _bindTexture / _deleteTexture), and no arrays are allocated
            rebindSamplersIfChanged(sh, acc);
            long profC = RenderProfiler.ON ? System.nanoTime() : 0L;
            if (RenderPerf.uniforms) {
                // the uniforms of the applied shader by index (no identity-map lookups); one that is not dirty was not set since
                // its last upload, so the program already holds its value
                com.mojang.blaze3d.shaders.Uniform[] us = UP_U;
                java.nio.Buffer[] lasts = UP_LAST;
                for (int i = 0; i < us.length; ++i) {
                    com.mojang.blaze3d.shaders.Uniform u = us[i];
                    if (!((tw.com.c_trec.rtmr.mixin.client.UniformAccessor) u).rtm$isDirty()) continue;
                    java.nio.Buffer last = lasts[i];
                    if (!sameValues(u, last)) {
                        u.upload();
                        lasts[i] = copyInto(u, last);
                    }
                }
                if (RenderProfiler.ON) {
                    long t = System.nanoTime();
                    RenderProfiler.SUB[8] += profB - profA;
                    RenderProfiler.SUB[9] += profC - profB;
                    RenderProfiler.SUB[10] += t - profC;
                }
            } else {
                // (RenderPerf switches change only between frames; every legacy section starts with a full apply above,
                // which refreshes both the map and the arrays)
            for (com.mojang.blaze3d.shaders.Uniform u : acc.rtm$getUniforms()) {
                java.nio.Buffer last = UPLOADED.get(u);
                if (last == null || !sameValues(u, last)) {
                    u.upload();
                    UPLOADED.put(u, copyInto(u, last));
                }
            }
            }
        } else {
            // ShaderInstance#apply binds sampler j to texture unit j
            List<String> names = acc.rtm$getSamplerNames();
            int active = GpuTextures.activeUnit();
            for (int j = 0; j < names.size(); ++j) {
                String name = names.get(j);
                if (name.startsWith("Sampler")) {
                    RenderSystem.activeTexture(GpuTextures.UNIT0 + j);
                    RenderSystem.bindTexture(RenderSystem.getShaderTexture(Integer.parseInt(name.substring(7))));
                }
            }
            GpuTextures.activeUnit(active);
            for (com.mojang.blaze3d.shaders.Uniform u : acc.rtm$getUniforms()) {
                java.nio.Buffer last = UPLOADED.get(u);
                if (last == null || !sameValues(u, last)) {
                    u.upload();
                    UPLOADED.put(u, copyOf(u));
                }
            }
        }
        long tB = RenderProfiler.ON ? System.nanoTime() : 0L;
        vb.draw();
        if (RenderProfiler.ON) {
            long t = System.nanoTime();
            RenderProfiler.SUB[6] += tB - profT0;
            RenderProfiler.SUB[7] += t - tB;
        }
    }

    /** sampler units rebound only when a shader texture or any texture binding changed since the last draw */
    private static void rebindSamplersIfChanged(ShaderInstance sh, tw.com.c_trec.rtmr.mixin.client.ShaderInstanceAccessor acc) {
        int[] units = samplerUnits(sh, acc);
        boolean same = sh == lastSamplerShader && texEpoch == lastSamplerEpoch;
        for (int j = 0; same && j < units.length; ++j) {
            if (units[j] >= 0 && RenderSystem.getShaderTexture(units[j]) != LAST_SAMPLER_TEX[j]) same = false;
        }
        if (!same) {
            int active = GpuTextures.activeUnit();
            for (int j = 0; j < units.length; ++j) {
                if (units[j] >= 0) {
                    int tex = RenderSystem.getShaderTexture(units[j]);
                    RenderSystem.activeTexture(GpuTextures.UNIT0 + j);
                    RenderSystem.bindTexture(tex);
                    LAST_SAMPLER_TEX[j] = tex;
                }
            }
            GpuTextures.activeUnit(active);
            lastSamplerShader = sh;
            lastSamplerEpoch = texEpoch;
        }
    }


    // ---------------------------------------------------------------- order-preserving draw batching (RenderPerf.batch)

    /**
     * nesting depth of LegacyGL's own GL work (a draw, a batch flush): the GlStateManager calls it makes do not flush the
     * pending batch (GlStateManagerBatchMixin)
     */
    static int ownGl;
    /** > 0 while a pack script that calls OpenGL past the GL11 emulation runs (PartsRenderer#callScript): no batching */
    public static int batchSuppress;
    public static long BATCHED_DRAWS, BATCH_FLUSHES, BATCH_CALLS, CARRIED_FLUSHES;
    /** statistics (instanced fallback of LegacyGL.Batch): calls that drew more than one instance, LegacyBase uploads */
    public static long INST_MULTI, INST_BASE_SETS;

    /**
     * GlStateManagerBatchMixin (every GlStateManager call that may change or read GL state) and the raw GL call sites of
     * RTM: the pending batched draws are drawn first, so they come before that call as they did unbatched
     */
    public static void onExternalGl() {
        onExternalGl(null);
    }

    /** {@link #onExternalGl()}; {@code what}: the call, for the diagnostics of calls that cannot be recorded (null = the caller's caller) */
    public static void onExternalGl(String what) {
        // port (perf, LegacyDrawRecorder): GL use outside LegacyGL's own draw path cannot be replayed
        if (LegacyDrawRecorder.cap != null && ownGl == 0) LegacyDrawRecorder.failGl(what);
        if (Batch.count != 0 && ownGl == 0 && RenderSystem.isOnRenderThread()) Batch.flush(2);
        // the carried Iris program is cleared before that call runs (it may expect the main framebuffer, its own blend)
        if (irisCarry && ownGl == 0 && RenderSystem.isOnRenderThread()) {
            if (RenderProfiler.ON) RenderProfiler.IRIS[8]++;
            endIrisCarry();
        }
    }

    /** draws the pending batched draws (no-op when there are none) */
    public static void flushBatch() {
        if (Batch.count != 0) Batch.flush(8);
    }

    /** flushBatch, counted under {@code why} in {@link #FLUSH_BY} */
    private static void flushBatch(int why) {
        if (Batch.count != 0) Batch.flush(why);
    }

    /**
     * statistics: batch flushes by cause - 0 next draw's state / shader differs, 1 other arena chunk / textures / full,
     * 2 GlStateManager or raw GL call, 3 section start, 4 section end, 5 vanilla state restore, 6 block entity pass
     * start / end, 7 a draw that is not batched, 8 other (shader change, display list, picking, scripts with raw GL ...)
     */
    public static final long[] FLUSH_BY = new long[9];

    /** statistics: pending draws parked for draws of another key (RenderPerf.crossgroup) */
    public static long grouped() {
        return Batch.GROUPED;
    }

    public static void groupedReset() {
        Batch.GROUPED = 0L;
    }

    /**
     * which batch path is active on this GL and why (after the first check), with the window / framebuffer size: the
     * perf / diagnostic logs (RenderProfiler, the benchmark) print it
     */
    public static String batchStatus() {
        return Batch.status() + " | " + displayInfo();
    }

    /**
     * the window size (screen coordinates) and the framebuffer size (pixels) - they differ on a Retina / HiDPI display -
     * with the content scale and the GUI scale
     */
    public static String displayInfo() {
        com.mojang.blaze3d.platform.Window w = Minecraft.getInstance().getWindow();
        float[] sx = new float[1], sy = new float[1];
        org.lwjgl.glfw.GLFW.glfwGetWindowContentScale(w.getWindow(), sx, sy);
        return "window " + w.getScreenWidth() + "x" + w.getScreenHeight() + " (screen coordinates), framebuffer " + w.getWidth() + "x"
                + w.getHeight() + " (pixels), content scale " + sx[0] + "x" + sy[0] + ", gui scale " + w.getGuiScale();
    }

    /**
     * port (perf diagnostics): once when the client has started (ClientLifecycleEvent.CLIENT_STARTED, render thread):
     * the GL renderer, the window and framebuffer size and the draw batching path this GL gets
     */
    public static void logStartup() {
        try {
            jp.ngt.ngtlib.io.NGTLog.debug("[LegacyGL] display: " + displayInfo() + "; GL " + GpuState.driverDescription());
            Batch.checkCaps();
        } catch (RuntimeException e) {
            jp.ngt.ngtlib.io.NGTLog.debug("[LegacyGL] display info failed: " + e);
        }
    }

    /**
     * port (perf, user decision 2026-11-30): draws that the fast path ({@link #fastDraw}) would make with the legacy_gl
     * program are collected per legacy section and drawn in order by glMultiDraw*Indirect with a twin program
     * ({@code legacy_gl.vsh} with ModelViewMat, LegacyNormalMat and LegacyLightUV read per draw from a uniform block
     * indexed by gl_DrawIDARB; same fragment shader, same attribute locations). Every other uniform of the twin program
     * is given the value the legacy_gl program holds (UP_LAST), the draws keep their order (one indirect command each,
     * in the recorded order) and are drawn with the fixed-function state, textures and vertex array they were recorded
     * with. Anything else that touches GL first draws the batch: a draw that cannot be batched, a section start / end,
     * a shader / state change of the next draw, GL_SELECT, display list compile / delete, Iris draws, vanilla state
     * restore, every GlStateManager call from outside this draw path, the raw GL call sites of RTM and pack scripts
     * that use OpenGL classes past GL11. Fewer than {@link #small} pending draws are drawn one by one exactly as the
     * fast path draws them. Needs multi draw indirect (OpenGL 4.3 or ARB_multi_draw_indirect + ARB_draw_indirect),
     * ARB_shader_draw_parameters and glProgramUniform (OpenGL 4.1 or ARB_separate_shader_objects) on Minecraft's 3.2 core
     * context; otherwise (and when the twin program does not build) the draws go the fast path as before.
     * {@code -Drtm.perf.batch=false} turns it off.
     * <p>
     * port (perf, macOS): instanced fallback, used only where that path is not available (no multi draw indirect / no
     * ARB_shader_draw_parameters: OpenGL 4.1 on Metal) or its twin program does not build. The same records go into the
     * same uniform buffer, bound in windows of {@link #perCall} records with glBindBufferRange; a second twin program
     * reads record {@code LegacyBase + gl_InstanceID} (core GLSL 1.50, no extension) and the draws are made in recorded
     * order with glDrawArraysInstanced / glDrawElementsInstancedBaseVertex: consecutive draws of the same mesh range
     * (repeated rail / car parts) are one call with one instance each (instances are drawn in order, as separate draws
     * would be), every other draw is one call that only sets LegacyBase - no per-draw matrix / light uploads. Needs
     * glProgramUniform (OpenGL 4.1 or ARB_separate_shader_objects) and glBindBufferRange; rtm.cfg
     * Render/instancedBatchFallback (default off since the Mac measurement, {@code -Drtm.perf.instanced=true}) turns it on. A twin program that
     * does not build (or too small uniform blocks) is logged once and that path is not used again: the draws go the fast
     * path one by one. {@code -Drtm.perf.forceInstanced=true} (dev / diagnostics only) uses it on a GPU that has multi
     * draw indirect, to compare the two.
     * <p>
     * port (perf, macOS, 2026-12-01): with that option on, the fallback draws different meshes in one call where it can
     * ({@link #drawMulti}, RenderPerf.multidraw): glMultiDrawArrays / glMultiDrawElementsBaseVertex over draws whose
     * vertex ranges do not overlap, a third twin program finding the record of its draw by gl_VertexID in the window's
     * records sorted by vertex range; runs of one range stay instanced calls. gl_VertexID including the first / base
     * vertex is checked once with transform feedback; if it does not, or that program does not build, the instanced
     * fallback above is used.
     */
    static final class Batch {
        static int count;
        private static final int REC = 160; // std140 LegacyDraw: mat4 + 3 x vec4 + ivec4 + 2 x vec4 (texgen planes, C2)
        private static final int MAX = 4096;

        /** a twin program of legacy_gl (one per batch path) and the uniform values it holds */
        private static final class Twin {
            final boolean instanced;
            /** the multi draw fallback: records found by gl_VertexID (drawMulti) */
            final boolean multi;
            /** the legacy_gl instance it was built from (null = not built) */
            ShaderInstance shader;
            int program;
            /** the program did not build: this path is not used again (logged once) */
            boolean broken;
            String error;
            com.mojang.blaze3d.shaders.Uniform[] locFor;
            int[] loc = new int[0];
            Object[] uploaded = new Object[0];
            /** instanced: location of LegacyBase and the value the program holds */
            int baseLoc = -1, base;

            Twin(boolean instanced, boolean multi) {
                this.instanced = instanced;
                this.multi = multi;
            }
        }

        private static final Twin MDI = new Twin(false, false), INST = new Twin(true, false), MD = new Twin(true, true);
        private static boolean capsChecked, mdiCaps, instCaps, mdCaps;
        private static String capsInfo = "";
        private static int binding, perCall, uboAlign, ubo, indirect;

        private static ShaderInstance kShader;
        private static Object kChunk;
        private static boolean kBlend, kDepthTest, kDepthMask, kCull, kPoly, kCR, kCG, kCB, kCA;
        private static int kSrc, kDst, kDepthFunc, kTexN, kCullFace = GL11.GL_BACK, kCaps;
        private static float kOffF, kOffU;
        private static int[] K_TEX = new int[16];

        /**
         * the pending draws of the active key (fixed-function state, shader, arena chunk, textures); {@link #count} is
         * all pending draws, of every bucket
         */
        private static int cur;

        /**
         * crossbatch grouping (RenderPerf.crossgroup): opaque pending draws of other keys, parked in buckets (one per key)
         * instead of being drawn when a draw of another key comes; the active key's draws are in the static fields.
         * {@link #flush} draws every bucket, the one of the latest draw last.
         */
        private static final class Bucket {
            ShaderInstance shader;
            Object chunk;
            boolean blend, depthTest, depthMask, cull, poly, cr, cg, cb, ca;
            int src, dst, depthFunc, texN, n, cullFace, caps;
            float offF, offU;
            int[] tex = new int[16];
            GpuMesh[] meshes = new GpuMesh[64];
            float[] mv = new float[16 * 64], nrm = new float[9 * 64], gen = new float[8 * 64];
            int[] info = new int[6 * 64];

            boolean matches(State s, ShaderInstance sh, Object c, int[] units) {
                if (shader != sh || chunk != c || blend != s.blend || src != s.blendSrc || dst != s.blendDst || depthTest != s.depthTest
                        || depthFunc != s.depthFunc || depthMask != s.depthMask || cull != s.cull || cullFace != s.cullFace || caps != s.caps || poly != s.polygonOffset
                        || Float.floatToRawIntBits(offF) != Float.floatToRawIntBits(s.offsetFactor)
                        || Float.floatToRawIntBits(offU) != Float.floatToRawIntBits(s.offsetUnits)
                        || cr != s.colorR || cg != s.colorG || cb != s.colorB || ca != s.colorA || texN != units.length) {
                    return false;
                }
                for (int j = 0; j < units.length; ++j) {
                    if ((units[j] >= 0 ? RenderSystem.getShaderTexture(units[j]) : -1) != tex[j]) return false;
                }
                return true;
            }

            /** the active key and draws into this bucket (the statics take this bucket's arrays) */
            void park() {
                shader = kShader; chunk = kChunk; blend = kBlend; depthTest = kDepthTest; depthMask = kDepthMask; cull = kCull;
                poly = kPoly; cr = kCR; cg = kCG; cb = kCB; ca = kCA; src = kSrc; dst = kDst; depthFunc = kDepthFunc; texN = kTexN; cullFace = kCullFace; caps = kCaps;
                offF = kOffF; offU = kOffU; n = cur;
                swap();
                cur = 0;
            }

            /** this bucket's key and draws back into the statics (which must hold no draws) */
            void unpark() {
                kShader = shader; kChunk = chunk; kBlend = blend; kDepthTest = depthTest; kDepthMask = depthMask; kCull = cull; kCullFace = cullFace; kCaps = caps;
                kPoly = poly; kCR = cr; kCG = cg; kCB = cb; kCA = ca; kSrc = src; kDst = dst; kDepthFunc = depthFunc; kTexN = texN;
                kOffF = offF; kOffU = offU; cur = n;
                swap();
                n = 0;
                shader = null;
                chunk = null;
            }

            private void swap() {
                int[] t = tex; tex = K_TEX; K_TEX = t;
                GpuMesh[] m = meshes; meshes = Batch.meshes; Batch.meshes = m;
                float[] f = mv; mv = Batch.mv; Batch.mv = f;
                f = nrm; nrm = Batch.nrm; Batch.nrm = f;
                f = gen; gen = Batch.gen; Batch.gen = f;
                int[] i = info; info = Batch.info; Batch.info = i;
            }
        }

        /** parked buckets with draws (crossgroup), in the order their keys first came; spare empty buckets */
        private static final List<Bucket> PARKED = new ArrayList<>(), SPARE = new ArrayList<>();
        private static final int MAX_BUCKETS = 16;
        public static long GROUPED;

        /** crossgroup: a draw of another opaque key may park the active draws instead of drawing them */
        static boolean grouping(State s) {
            return RenderPerf.crossgroup && crossSection && beginDepth == 1 && canCarry() && opaque()
                    && !s.blend && s.depthTest && s.depthMask;
        }

        /**
         * fewer pending draws than this are drawn one by one with the legacy_gl program as the fast path draws them
         * (an indirect call costs more than a few single draws)
         */
        static int small = Integer.getInteger("rtm.perf.batch.min", 16);
        /**
         * the same for the instanced fallback (its flush costs a few GL calls; each draw one by one costs up to three
         * uniform uploads and the draw)
         */
        static int smallInstanced = Integer.getInteger("rtm.perf.batch.instmin", 4);
        /** uniform block / indirect command data: rings in one buffer each, orphaned when full */
        private static final int URING = 4 << 20, CRING = 1 << 20;
        private static int uHead = URING, cHead = CRING;
        private static GpuMesh[] meshes = new GpuMesh[256];
        private static float[] mv = new float[16 * 256], nrm = new float[9 * 256], gen = new float[8 * 256];
        private static int[] info = new int[6 * 256]; // lightU, lightV, glMode, elements, first, count / indexCount
        private static java.nio.ByteBuffer ubuf = org.lwjgl.BufferUtils.createByteBuffer(REC * 256);
        private static java.nio.ByteBuffer cbuf = org.lwjgl.BufferUtils.createByteBuffer(20 * 256);
        private static int[] cStart = new int[64], cLen = new int[64], cUbo = new int[64], cCmd = new int[64];

        /** the GL capabilities of the two batch paths, once (logs the path this GL gets) */
        static void checkCaps() {
            if (capsChecked) return;
            capsChecked = true;
            GpuCaps.Batch caps = GpuCaps.batch();
            mdiCaps = caps.multiDrawIndirect() && caps.separatePrograms() && caps.drawParameters() && caps.uniformRange();
            // instanced fallback: uniform buffers, instanced draws, base vertex
            instCaps = caps.separatePrograms() && caps.uniformRange() && caps.instanced() && caps.uniformBlocks();
            // multi draw fallback: multi draws with base vertex, and transform feedback for the gl_VertexID check of the twin program
            mdCaps = instCaps && caps.multiDraw() && caps.transformFeedback();
            capsInfo = " [mdi " + caps.multiDrawIndirect() + ", sso " + caps.separatePrograms() + ", sdp " + caps.drawParameters() + ", ubo range " + caps.uniformRange()
                    + ", instanced " + caps.instanced() + ", multi draw " + caps.multiDraw() + "]";
            jp.ngt.ngtlib.io.NGTLog.debug("[LegacyGL] draw batching " + status());
        }

        /** the twin of the batch path to use now; null = none (the draws go the fast path one by one) */
        private static Twin twin() {
            checkCaps();
            if (mdiCaps && !MDI.broken && !RenderPerf.forceInstanced) return MDI;
            if (!RenderPerf.instanced) return null;
            if (mdCaps && !MD.broken && RenderPerf.multidraw) return MD;
            if (instCaps && !INST.broken) return INST;
            return null;
        }

        /** which batch path is active and why */
        static String status() {
            if (!capsChecked) return "not checked";
            String s;
            Twin t = RenderPerf.batch ? twin() : null;
            if (!RenderPerf.batch) {
                s = "off: turned off (-Drtm.perf.batch=false)";
            } else if (t == MDI) {
                s = "on: multi draw indirect" + (MDI.shader != null ? " (" + perCall + " draws per indirect call)" : " (program not built yet)");
            } else if (t == INST || t == MD) {
                String why = mdiCaps && RenderPerf.forceInstanced ? "forced by -Drtm.perf.forceInstanced"
                        : MDI.broken ? "multi draw indirect program failed: " + MDI.error : "no multi draw indirect / ARB_shader_draw_parameters";
                s = "on: " + (t == MD ? "multi draw fallback (records by gl_VertexID), " : "instanced fallback, ") + why
                        + (t.shader != null ? " (" + perCall + " records per uniform window)" : " (program not built yet)")
                        + (t == INST && MD.broken ? "; multi draw fallback failed: " + MD.error
                        : t == INST && !mdCaps ? "; no multi draw fallback (glMultiDraw* / transform feedback)"
                        : t == INST ? "; multi draw fallback turned off (-Drtm.perf.multidraw=false)" : "");
            } else if (INST.broken) {
                s = "off: instanced fallback program failed: " + INST.error + (MDI.broken ? "; multi draw indirect program failed: " + MDI.error : "");
            } else if (instCaps && !RenderPerf.instanced) {
                s = "off: " + (mdiCaps ? "instanced fallback forced but " : "no multi draw indirect and ")
                        + "the instanced fallback is turned off (rtm.cfg Render/instancedBatchFallback, -Drtm.perf.instanced)";
            } else if (MDI.broken) {
                s = "off: multi draw indirect program failed: " + MDI.error;
            } else {
                s = "off: needs ARB_multi_draw_indirect + ARB_draw_indirect (or OpenGL 4.3), ARB_shader_draw_parameters and ARB_separate_shader_objects"
                        + " (or OpenGL 4.1), or for the instanced fallback ARB_separate_shader_objects (or OpenGL 4.1) and glBindBufferRange";
            }
            return s + capsInfo;
        }

        private static boolean ready(ShaderInstance sh) {
            Twin t = twin();
            if (t == null) return false;
            return t.shader == sh || build(t, sh);
        }

        private static String text(net.minecraft.resources.ResourceLocation rl) throws java.io.IOException {
            try (java.io.BufferedReader r = Minecraft.getInstance().getResourceManager().getResourceOrThrow(rl).openAsReader()) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = r.readLine()) != null) {
                    java.util.regex.Matcher m = java.util.regex.Pattern.compile("^\\s*#moj_import\\s*<(.+)>\\s*$").matcher(line);
                    if (m.matches()) {
                        // as vanilla's GlslPreprocessor: the included file without its own #version line
                        for (String inc : text(new net.minecraft.resources.ResourceLocation("minecraft", "shaders/include/" + m.group(1))).split("\n")) {
                            if (!inc.trim().startsWith("#version")) sb.append(inc).append('\n');
                        }
                    } else {
                        sb.append(line).append('\n');
                    }
                }
                return sb.toString();
            }
        }

        private static String replaceOnce(String s, String from, String to) {
            int i = s.indexOf(from);
            if (i < 0 || s.indexOf(from, i + 1) >= 0) throw new IllegalStateException("legacy_gl.vsh: " + from.trim());
            return s.substring(0, i) + to + s.substring(i + from.length());
        }

        private static int compile(int type, String src) {
            try {
                return GpuPrograms.compile(type, src);
            } catch (GpuPrograms.CompileException e) {
                throw new IllegalStateException("compile: " + e.getMessage());
            }
        }

        /**
         * the twin program of {@code sh} (legacy_gl) for the path of {@code t}: see the class comment. On failure the path
         * is marked broken and logged (once: it is not tried again)
         */
        private static boolean build(Twin t, ShaderInstance sh) {
            if (t.program != 0) {
                GpuPrograms.delete(t.program);
                t.program = 0;
            }
            t.shader = null;
            t.locFor = null;
            try {
                int maxBlock = GpuState.maxUniformBlockSize();
                // instanced: windows of fewer records would hardly beat drawing one by one (GL guarantees 16 KB = 128)
                if (t.instanced && maxBlock / REC < 16) throw new IllegalStateException("uniform blocks too small (GL_MAX_UNIFORM_BLOCK_SIZE " + maxBlock + ")");
                perCall = Math.max(1, Math.min(512, maxBlock / REC));
                uboAlign = Math.max(1, GpuState.uniformBufferOffsetAlignment());
                binding = GpuState.maxUniformBufferBindings() - 1;
                String vsh = text(new net.minecraft.resources.ResourceLocation("rtm", "shaders/core/legacy_gl.vsh")).replace("\r\n", "\n");
                String fsh = text(new net.minecraft.resources.ResourceLocation("rtm", "shaders/core/legacy_gl.fsh")).replace("\r\n", "\n");
                // the record of the draw: gl_DrawIDARB in a multi draw indirect call; instanced: the first record of the
                // call (LegacyBase, within the bound window) + the instance (core GLSL 1.50, no extension)
                String idx;
                if (t.multi) {
                    // gl_VertexID must include the first vertex / base vertex of each draw of a multi draw call
                    GpuProbes.multiDrawVertexId();
                    idx = "legacyDrawIdx";
                } else if (t.instanced) {
                    idx = "legacyDrawIdx";
                } else {
                    vsh = replaceOnce(vsh, "#version 150\n", "#version 150\n#extension GL_ARB_shader_draw_parameters : require\n");
                    idx = "gl_DrawIDARB";
                }
                vsh = replaceOnce(vsh, "uniform mat4 ModelViewMat;\n",
                        "struct LegacyDraw { mat4 mv; vec4 n0; vec4 n1; vec4 n2; ivec4 light; vec4 genS; vec4 genT; };\n"
                                + "layout(std140) uniform LegacyDraws { LegacyDraw legacyDraws[" + perCall + "]; };\n"
                                + (t.instanced && !t.multi ? "uniform int LegacyBase;\n" : ""));
                vsh = replaceOnce(vsh, "uniform mat3 LegacyNormalMat;\n", "");
                vsh = replaceOnce(vsh, "uniform ivec2 LegacyLightUV;\n", "");
                vsh = replaceOnce(vsh, "uniform vec4 LegacyGenS;\n", "");
                vsh = replaceOnce(vsh, "uniform vec4 LegacyGenT;\n", "");
                vsh = replaceOnce(vsh, "void main() {\n", "void main() {\n"
                        // multi draw: the window's records sorted by first vertex, light.z = end vertex of the draw
                        // (exclusive), light.w = records in the window; the draw of this vertex is the first record whose
                        // range ends after gl_VertexID (ranges of one call do not overlap); an instanced call (one range,
                        // repeated) has its records in instance order
                        + (t.multi ? "    int legacyLo = 0, legacyHi = legacyDraws[0].light.w - 1;\n"
                        + "    while (legacyLo < legacyHi) {\n"
                        + "        int legacyMid = (legacyLo + legacyHi) / 2;\n"
                        + "        if (legacyDraws[legacyMid].light.z > gl_VertexID) legacyHi = legacyMid; else legacyLo = legacyMid + 1;\n"
                        + "    }\n"
                        + "    int legacyDrawIdx = legacyLo + gl_InstanceID;\n"
                        : t.instanced ? "    int legacyDrawIdx = LegacyBase + gl_InstanceID;\n" : "")
                        + "    mat4 ModelViewMat = legacyDraws[" + idx + "].mv;\n"
                        + "    mat3 LegacyNormalMat = mat3(legacyDraws[" + idx + "].n0.xyz, legacyDraws[" + idx + "].n1.xyz, legacyDraws[" + idx + "].n2.xyz);\n"
                        + "    ivec2 LegacyLightUV = legacyDraws[" + idx + "].light.xy;\n"
                        + "    vec4 LegacyGenS = legacyDraws[" + idx + "].genS;\n"
                        + "    vec4 LegacyGenT = legacyDraws[" + idx + "].genT;\n");
                int vs = compile(GpuPrograms.VERTEX, vsh);
                int fs;
                try {
                    fs = compile(GpuPrograms.FRAGMENT, fsh);
                } catch (RuntimeException e) {
                    GpuPrograms.deleteShader(vs);
                    throw e;
                }
                // the attribute locations of the legacy_gl program (ShaderInstance binds them in the order of its json)
                String[] attrs = {"Position", "Color", "UV0", "UV1", "UV2", "Normal"};
                int[] attrLoc = new int[attrs.length];
                for (int a = 0; a < attrs.length; ++a) attrLoc[a] = GpuPrograms.attributeLocation(sh.getId(), attrs[a]);
                int p;
                try {
                    p = GpuPrograms.link(vs, fs, attrs, attrLoc, true, true);
                } catch (GpuPrograms.LinkException e) {
                    throw new IllegalStateException("link: " + e.getMessage());
                }
                int block = GpuPrograms.uniformBlock(p, "LegacyDraws");
                if (block < 0) {
                    GpuPrograms.delete(p);
                    throw new IllegalStateException("no LegacyDraws block");
                }
                GpuPrograms.bindUniformBlock(p, block, binding);
                int baseLoc = -1;
                if (t.instanced && !t.multi) {
                    baseLoc = GpuPrograms.location(p, "LegacyBase");
                    if (baseLoc < 0) {
                        GpuPrograms.delete(p);
                        throw new IllegalStateException("no LegacyBase uniform");
                    }
                }
                // sampler j on texture unit j, as ShaderInstance#apply binds them
                List<String> samplers = ((tw.com.c_trec.rtmr.mixin.client.ShaderInstanceAccessor) sh).rtm$getSamplerNames();
                for (int j = 0; j < samplers.size(); ++j) {
                    int l = GpuPrograms.location(p, samplers.get(j));
                    if (l >= 0) GpuPrograms.set1iOf(p, l, j);
                }
                if (ubo == 0) ubo = GpuBuffers.createDirect();
                if (indirect == 0) indirect = GpuBuffers.createDirect();
                uHead = URING;
                cHead = CRING;
                t.program = p;
                t.baseLoc = baseLoc;
                t.base = 0;
                t.shader = sh;
                jp.ngt.ngtlib.io.NGTLog.debug("[LegacyGL] draw batching " + status());
                return true;
            } catch (Throwable e) {
                t.broken = true;
                t.error = String.valueOf(e.getMessage());
                jp.ngt.ngtlib.io.NGTLog.debug("[LegacyGL] draw batching: " + (t.multi ? "multi draw fallback" : t.instanced ? "instanced fallback" : "multi draw indirect")
                        + " twin program failed, not used: " + t.error + "; now " + status());
                return false;
            }
        }

        /** draw() of the next draw: true if the fixed-function state it applies is that of the pending draws */
        static boolean accepts(State s) {
            return shader == kShader && s.blend == kBlend && s.blendSrc == kSrc && s.blendDst == kDst
                    && s.depthTest == kDepthTest && s.depthFunc == kDepthFunc && s.depthMask == kDepthMask && s.cull == kCull && s.cullFace == kCullFace && s.caps == kCaps
                    && s.polygonOffset == kPoly && Float.floatToRawIntBits(s.offsetFactor) == Float.floatToRawIntBits(kOffF)
                    && Float.floatToRawIntBits(s.offsetUnits) == Float.floatToRawIntBits(kOffU)
                    && s.colorR == kCR && s.colorG == kCG && s.colorB == kCB && s.colorA == kCA
                    && lightmapTexId != -1 && RenderSystem.getShaderTexture(2) == lightmapTexId;
        }

        /**
         * crossbatch: the pending draws were carried past the end of a block entity section (end / restoreVanillaState
         * did not draw them); the flush puts back the state restoreVanillaState set
         */
        static boolean carried;
        /**
         * crossbatch: some pending draws were added by a section that had not applied the legacy_gl program itself (the
         * flush binds it before drawing them one by one)
         */
        private static boolean unbound;

        /** the pending draws are opaque: no blending, depth test on, depth writes on */
        static boolean opaque() {
            return !kBlend && kDepthTest && kDepthMask;
        }

        /**
         * crossbatch: a draw of a block entity section before (or without) a full-way draw of its own may go into the
         * pending batch: outermost block entity section of the block entity pass, opaque, and vanilla still has the
         * legacy_gl program as the last one applied (any other program applied since went through GlStateManager,
         * which would have drawn the pending draws first)
         */
        static boolean crossAccepts(State s, ShaderInstance sh) {
            return crossSection && beginDepth == 1 && !s.blend && s.depthTest && s.depthMask && canCarry()
                    && tw.com.c_trec.rtmr.mixin.client.ShaderInstanceAccessor.rtm$getLastProgramId() == sh.getId();
        }

        /**
         * fastDraw: the draw is recorded instead of drawn when it can be; false = draw it now (the caller first draws the
         * pending ones). {@code cross}: from a section that has not applied the program (crossAccepts)
         */
        static boolean tryAppend(GpuMesh vb, State s, ShaderInstance sh, boolean cross) {
            if (!RenderPerf.batch || batchSuppress > 0 || !LegacyMeshArena.batchable(vb) || !ready(sh)) return false;
            // the light directions of the batched draws are uniforms of the twin program: those the legacy_gl program holds
            RenderSystem.setupShaderLights(sh);
            for (int k = 3; k <= 4; ++k) {
                int i = FAST_IDX[k];
                if (i >= 0 && !sameValues(UP_U[i], UP_LAST[i])) return false;
            }
            Object chunk = LegacyMeshArena.chunkOf(vb);
            int[] units = samplerUnits(sh, (tw.com.c_trec.rtmr.mixin.client.ShaderInstanceAccessor) sh);
            if (cur != 0) {
                boolean same = chunk == kChunk && count < MAX && units.length == kTexN;
                for (int j = 0; same && j < units.length; ++j) {
                    if ((units[j] >= 0 ? RenderSystem.getShaderTexture(units[j]) : -1) != K_TEX[j]) same = false;
                }
                // (draw() has drawn the pending draws when the fixed-function state / shader differs, unless grouping)
                same = same && accepts(s);
                if (!same) {
                    if (count < MAX && grouping(s)) {
                        switchBucket(s, sh, chunk, units);
                    } else {
                        flush(1);
                    }
                }
            }
            if (cur == 0) {
                kShader = sh;
                kChunk = chunk;
                kBlend = s.blend;
                kSrc = s.blendSrc;
                kDst = s.blendDst;
                kDepthTest = s.depthTest;
                kDepthFunc = s.depthFunc;
                kDepthMask = s.depthMask;
                kCull = s.cull;
                kCullFace = s.cullFace;
                kCaps = s.caps;
                kPoly = s.polygonOffset;
                kOffF = s.offsetFactor;
                kOffU = s.offsetUnits;
                kCR = s.colorR;
                kCG = s.colorG;
                kCB = s.colorB;
                kCA = s.colorA;
                kTexN = units.length;
                for (int j = 0; j < units.length; ++j) K_TEX[j] = units[j] >= 0 ? RenderSystem.getShaderTexture(units[j]) : -1;
            }
            lastCross = cross;
            append(vb, s, cross);
            return true;
        }

        /** whether the last draw tryAppend added came through the cross-section route */
        static boolean lastCross;

        /** the pending draws (active key) end with a draw of {@code m} */
        static boolean endsWith(GpuMesh m) {
            return cur > 0 && meshes[cur - 1] == m;
        }

        /** the draw (TMP_MV, TMP_NORMAL, the lightmap coordinates of {@code s}) into the active key's pending draws */
        static void append(GpuMesh vb, State s, boolean cross) {
            int n = cur;
            if (n * 16 + 16 > mv.length) {
                mv = java.util.Arrays.copyOf(mv, mv.length * 2);
                meshes = java.util.Arrays.copyOf(meshes, meshes.length * 2);
                nrm = java.util.Arrays.copyOf(nrm, nrm.length * 2);
                gen = java.util.Arrays.copyOf(gen, gen.length * 2);
                info = java.util.Arrays.copyOf(info, info.length * 2);
            }
            meshes[n] = vb;
            TMP_MV.get(mv, n * 16);
            TMP_NORMAL.get(nrm, n * 9);
            gen[n * 8] = FAST_GS.x; gen[n * 8 + 1] = FAST_GS.y; gen[n * 8 + 2] = FAST_GS.z; gen[n * 8 + 3] = FAST_GS.w;
            gen[n * 8 + 4] = FAST_GT.x; gen[n * 8 + 5] = FAST_GT.y; gen[n * 8 + 6] = FAST_GT.z; gen[n * 8 + 7] = FAST_GT.w;
            int o = n * 6;
            info[o] = s.lightU;
            info[o + 1] = s.lightV;
            LegacyMeshArena.batchInfo(vb, info, o + 2);
            cur = n + 1;
            count++;
            if (cross) unbound = true;
            // the last pending draw is now one of this section: unbatched, the GL state after it is its own (the flush
            // leaves that), not what restoreVanillaState set after the earlier section
            carried = false;
            BATCHED_DRAWS++;
            if (RenderProfiler.ON) {
                long t = System.nanoTime();
                RenderProfiler.SUB[5] += t - profT0;
                profT0 = t;
            }
        }

        private static void syncUniforms(Twin t) {
            com.mojang.blaze3d.shaders.Uniform[] us = UP_U;
            int program = t.program;
            if (t.locFor != us || t.loc.length != us.length) {
                t.loc = new int[us.length];
                t.uploaded = new Object[us.length];
                for (int i = 0; i < us.length; ++i) t.loc[i] = GpuPrograms.location(program, us[i].getName());
                t.locFor = us;
            }
            int[] loc = t.loc;
            Object[] uploaded = t.uploaded;
            for (int i = 0; i < us.length; ++i) {
                int l = loc[i];
                if (l < 0) continue;
                java.nio.Buffer last = UP_LAST[i];
                int type = us[i].getType();
                if (last instanceof java.nio.IntBuffer ib) {
                    int[] v = ib.array();
                    if (uploaded[i] instanceof int[] u && java.util.Arrays.equals(u, v)) continue;
                    switch (type) {
                        case 0 -> GpuPrograms.setIntsOf(program, l, 1, v);
                        case 1 -> GpuPrograms.setIntsOf(program, l, 2, v);
                        case 2 -> GpuPrograms.setIntsOf(program, l, 3, v);
                        default -> GpuPrograms.setIntsOf(program, l, 4, v);
                    }
                    uploaded[i] = v.clone();
                } else if (last instanceof FloatBuffer fb) {
                    float[] v = fb.array();
                    if (uploaded[i] instanceof float[] u && java.util.Arrays.equals(u, v)) continue;
                    switch (type) {
                        case 4 -> GpuPrograms.setFloatsOf(program, l, 1, v);
                        case 5 -> GpuPrograms.setFloatsOf(program, l, 2, v);
                        case 6 -> GpuPrograms.setFloatsOf(program, l, 3, v);
                        case 7 -> GpuPrograms.setFloatsOf(program, l, 4, v);
                        case 8 -> GpuPrograms.setMatrixOf(program, l, 2, v);
                        case 9 -> GpuPrograms.setMatrixOf(program, l, 3, v);
                        default -> GpuPrograms.setMatrixOf(program, l, 4, v);
                    }
                    uploaded[i] = v.clone();
                }
            }
        }

        private static java.nio.ByteBuffer room(java.nio.ByteBuffer b, int need) {
            if (b.capacity() >= need) return b;
            return org.lwjgl.BufferUtils.createByteBuffer(Math.max(need, b.capacity() * 2));
        }

        /** crossgroup: the active draws parked, those of the key of {@code s} (a parked bucket or a new one) made active */
        private static void switchBucket(State s, ShaderInstance sh, Object chunk, int[] units) {
            Bucket to = null;
            for (Bucket b : PARKED) {
                if (b.matches(s, sh, chunk, units)) {
                    to = b;
                    break;
                }
            }
            if (to == null && PARKED.size() >= MAX_BUCKETS) {
                flush(1);
                return;
            }
            Bucket keep = SPARE.isEmpty() ? new Bucket() : SPARE.remove(SPARE.size() - 1);
            keep.park();
            PARKED.add(keep);
            GROUPED++;
            if (to != null) {
                PARKED.remove(to);
                to.unpark();
                SPARE.add(to);
            }
        }

        /** all pending draws: the parked buckets in the order their keys came, the active one (the latest draw's) last */
        static void flush(int why) {
            if (count == 0) return;
            FLUSH_BY[why]++;
            if (carried) CARRIED_FLUSHES++;
            boolean wasCarried = carried, wasUnbound = unbound;
            carried = false;
            unbound = false;
            ownGl++;
            long t0 = RenderProfiler.ON ? System.nanoTime() : 0L;
            try {
                if (!PARKED.isEmpty()) {
                    Bucket active = SPARE.isEmpty() ? new Bucket() : SPARE.remove(SPARE.size() - 1);
                    active.park();
                    for (Bucket b : PARKED) {
                        b.unpark();
                        SPARE.add(b);
                        flushActive(wasUnbound);
                    }
                    PARKED.clear();
                    active.unpark();
                    SPARE.add(active);
                }
                flushActive(wasUnbound);
                // carried past a section end: back to what restoreVanillaState left (and no vertex array bound), the
                // state the following GL calls had unbatched
                if (wasCarried) vanillaDefaults();
            } finally {
                count = 0;
                cur = 0;
                if (!PARKED.isEmpty()) {
                    // an exception part way: drop what is left
                    for (Bucket b : PARKED) {
                        java.util.Arrays.fill(b.meshes, null);
                        b.n = 0;
                        SPARE.add(b);
                    }
                    PARKED.clear();
                }
                ownGl--;
                if (RenderProfiler.ON) {
                    long dt = System.nanoTime() - t0;
                    RenderProfiler.SUB[7] += dt;
                    RenderProfiler.outsideSection(dt); // a flush after the section of its draws: still RTM block entity time
                }
            }
        }

        /** draws the active key's pending draws */
        private static void flushActive(boolean wasUnbound) {
            int n = cur;
            if (n == 0) return;
            cur = 0;
            try {
                BATCH_FLUSHES++;
                ShaderInstance sh = kShader;
                // the fixed-function state the draws had (draw() applied it for each and put the polygon offset and the
                // colour mask back afterwards)
                if (kBlend) {
                    RenderSystem.enableBlend();
                    RenderSystem.blendFunc(kSrc, kDst);
                } else {
                    RenderSystem.disableBlend();
                }
                if (kDepthTest) {
                    RenderSystem.enableDepthTest();
                } else {
                    RenderSystem.disableDepthTest();
                }
                RenderSystem.depthFunc(kDepthFunc);
                RenderSystem.depthMask(kDepthMask);
                if (kCull) {
                    RenderSystem.enableCull();
                    cullFace(kCullFace);
                } else {
                    RenderSystem.disableCull();
                }
                applyCaps(kCaps);
                if (kPoly) {
                    RenderSystem.enablePolygonOffset();
                    RenderSystem.polygonOffset(kOffF, kOffU);
                }
                RenderSystem.colorMask(kCR, kCG, kCB, kCA);
                LegacyMeshArena.bindChunk(kChunk);
                // their textures on the sampler units (as rebindSamplersIfChanged)
                int active = GpuTextures.activeUnit();
                for (int j = 0; j < kTexN; ++j) {
                    if (K_TEX[j] >= 0) {
                        RenderSystem.activeTexture(GpuTextures.UNIT0 + j);
                        RenderSystem.bindTexture(K_TEX[j]);
                        LAST_SAMPLER_TEX[j] = K_TEX[j];
                    }
                }
                GpuTextures.activeUnit(active);
                lastSamplerShader = sh;
                lastSamplerEpoch = texEpoch;
                // the twin of the active path, built for this shader (tryAppend built it; else one by one)
                Twin t = twin();
                if (t != null && t.shader != sh) t = null;
                if (t == null || n < (t.instanced ? smallInstanced : small)) {
                    // crossbatch: draws of a section that did not apply the program: it may not be the current one
                    if (wasUnbound) GpuPrograms.useDirect(sh.getId());
                    drawOneByOne(sh, n);
                } else if (t.multi) {
                    drawMulti(t, sh, n);
                } else if (t.instanced) {
                    drawInstanced(t, sh, n);
                } else {
                    drawIndirect(t, sh, n);
                }
                vaoBound = true;
                // as draw() after each of them
                if (kPoly) {
                    RenderSystem.polygonOffset(0.0F, 0.0F);
                    RenderSystem.disablePolygonOffset();
                }
                RenderSystem.colorMask(true, true, true, true);
            } finally {
                java.util.Arrays.fill(meshes, 0, n, null);
            }
        }

        private static final Matrix4f TMP_B_MV = new Matrix4f();
        private static final Matrix3f TMP_B_N = new Matrix3f();

        /**
         * the draws with the legacy_gl program, as fastDraw makes them: ModelViewMat, LegacyNormalMat and LegacyLightUV
         * set and uploaded where they differ from what the program holds (the light directions were checked equal when
         * the draws were recorded), then the mesh
         */
        private static void drawOneByOne(ShaderInstance sh, int n) {
            for (int i = 0; i < n; ++i) {
                if (sh.MODEL_VIEW_MATRIX != null) sh.MODEL_VIEW_MATRIX.set(TMP_B_MV.set(mv, i * 16));
                int q = i * 9;
                u(U_NORMAL).set(TMP_B_N.set(nrm[q], nrm[q + 1], nrm[q + 2], nrm[q + 3], nrm[q + 4], nrm[q + 5], nrm[q + 6], nrm[q + 7], nrm[q + 8]));
                u(U_LIGHTUV).set(info[i * 6], info[i * 6 + 1]);
                u(U_GENS).set(gen[i * 8], gen[i * 8 + 1], gen[i * 8 + 2], gen[i * 8 + 3]);
                u(U_GENT).set(gen[i * 8 + 4], gen[i * 8 + 5], gen[i * 8 + 6], gen[i * 8 + 7]);
                for (int k = 0; k < 7; ++k) {
                    if (k == 3 || k == 4) continue; // light directions: checked equal when recorded
                    int j = FAST_IDX[k];
                    if (j < 0) continue;
                    com.mojang.blaze3d.shaders.Uniform un = UP_U[j];
                    if (!((tw.com.c_trec.rtmr.mixin.client.UniformAccessor) un).rtm$isDirty()) continue;
                    if (!sameValues(un, UP_LAST[j])) {
                        un.upload();
                        UP_LAST[j] = copyInto(un, UP_LAST[j]);
                    }
                }
                meshes[i].draw();
            }
        }

        private static void drawIndirect(Twin t, ShaderInstance sh, int n) {
                int program = t.program;
                syncUniforms(t);

                // indirect calls: consecutive draws of the same kind, at most perCall each; uniform block data of a call
                // starts at an offset aligned for glBindBufferRange
                int calls = 0, uPos = 0, cPos = 0, maxIdx = 0;
                ubuf = room(ubuf, n * REC + (n / perCall + n + 1) * uboAlign + REC);
                cbuf = room(cbuf, n * 20);
                ubuf.clear();
                cbuf.clear();
                for (int i = 0; i < n; ++i) {
                    int o = i * 6;
                    int mode = info[o + 2], elem = info[o + 3];
                    if (i == 0 || mode != info[(cStart[calls - 1]) * 6 + 2] || elem != info[(cStart[calls - 1]) * 6 + 3]
                            || cLen[calls - 1] == perCall) {
                        if (calls == cStart.length) {
                            cStart = java.util.Arrays.copyOf(cStart, calls * 2);
                            cLen = java.util.Arrays.copyOf(cLen, calls * 2);
                            cUbo = java.util.Arrays.copyOf(cUbo, calls * 2);
                            cCmd = java.util.Arrays.copyOf(cCmd, calls * 2);
                        }
                        uPos = (uPos + uboAlign - 1) / uboAlign * uboAlign;
                        cStart[calls] = i;
                        cLen[calls] = 0;
                        cUbo[calls] = uPos;
                        cCmd[calls] = cPos;
                        calls++;
                    }
                    cLen[calls - 1]++;
                    ubuf.position(uPos);
                    for (int k = 0; k < 16; ++k) ubuf.putFloat(mv[i * 16 + k]);
                    for (int c = 0; c < 3; ++c) {
                        ubuf.putFloat(nrm[i * 9 + c * 3]).putFloat(nrm[i * 9 + c * 3 + 1]).putFloat(nrm[i * 9 + c * 3 + 2]).putFloat(0.0F);
                    }
                    ubuf.putInt(info[o]).putInt(info[o + 1]).putInt(0).putInt(0);
                    for (int g = 0; g < 8; ++g) ubuf.putFloat(gen[i * 8 + g]);
                    uPos += REC;
                    cbuf.position(cPos);
                    if (elem != 0) {
                        // glDrawElementsBaseVertex(mode, indexCount, type, 0, first)
                        cbuf.putInt(info[o + 5]).putInt(1).putInt(0).putInt(info[o + 4]).putInt(0);
                        cPos += 20;
                        maxIdx = Math.max(maxIdx, info[o + 5]);
                    } else {
                        // glDrawArrays(mode, first, count)
                        cbuf.putInt(info[o + 5]).putInt(1).putInt(info[o + 4]).putInt(0);
                        cPos += 16;
                    }
                }
                ubuf.position(0).limit(uPos);
                cbuf.position(0).limit(cPos);
                int indexType = maxIdx > 0 ? LegacyMeshArena.quadIndexType(kChunk, maxIdx) : 0;
                // appended behind the data of the earlier flushes (the GPU may still read those); a full ring is orphaned
                GpuBuffers.bindDirect(GpuBuffers.Target.UNIFORM, ubo);
                int uBase = (uHead + uboAlign - 1) / uboAlign * uboAlign;
                // room behind the data for a whole block (each call binds the full block size, see below)
                if (uBase + uPos + perCall * REC > URING) {
                    GpuBuffers.allocateDirect(GpuBuffers.Target.UNIFORM, Math.max(URING, uPos + perCall * REC), GpuBuffers.Usage.STREAM);
                    uBase = 0;
                }
                GpuBuffers.updateDirect(GpuBuffers.Target.UNIFORM, uBase, ubuf);
                uHead = uBase + uPos;
                GpuBuffers.bindDirect(GpuBuffers.Target.UNIFORM, 0);
                GpuBuffers.bindDirect(GpuBuffers.Target.INDIRECT, indirect);
                int cBase = (cHead + 3) & ~3;
                if (cBase + cPos > CRING) {
                    GpuBuffers.allocateDirect(GpuBuffers.Target.INDIRECT, Math.max(CRING, cPos), GpuBuffers.Usage.STREAM);
                    cBase = 0;
                }
                GpuBuffers.updateDirect(GpuBuffers.Target.INDIRECT, cBase, cbuf);
                cHead = cBase + cPos;
                GpuPrograms.useDirect(program);
                for (int c = 0; c < calls; ++c) {
                    int o = cStart[c] * 6;
                    // the range as large as the declared block (a smaller range is not valid everywhere); draws read only
                    // their own records (gl_DrawIDARB < the call's draw count)
                    GpuBuffers.bindUniformRange(binding, ubo, uBase + cUbo[c], (long) perCall * REC);
                    if (info[o + 3] != 0) {
                        GpuDraw.multiElementsIndirect(info[o + 2], indexType, cBase + cCmd[c], cLen[c], 20);
                    } else {
                        GpuDraw.multiArraysIndirect(info[o + 2], cBase + cCmd[c], cLen[c], 16);
                    }
                    BATCH_CALLS++;
                }
                // the legacy_gl program current again (ShaderInstance#lastProgramId still names it)
                GpuPrograms.useDirect(sh.getId());
                GpuBuffers.bindDirect(GpuBuffers.Target.INDIRECT, 0);
                // nothing of ours left on the indexed uniform buffer binding (other renderers may use the same index)
                GpuBuffers.unbindUniform(binding);
                LegacyMeshArena.countDraws(n, calls);
        }

        /**
         * the instanced fallback (see the class comment): the records in windows of {@link #perCall} (each window at an
         * offset aligned for glBindBufferRange), then per window the draws in recorded order, consecutive draws of the
         * same range as one instanced call
         */
        private static void drawInstanced(Twin t, ShaderInstance sh, int n) {
            syncUniforms(t);
            int stride = (perCall * REC + uboAlign - 1) / uboAlign * uboAlign;
            int windows = (n + perCall - 1) / perCall;
            int maxIdx = 0;
            ubuf = room(ubuf, windows * stride);
            ubuf.clear();
            for (int i = 0; i < n; ++i) {
                int o = i * 6;
                ubuf.position(i / perCall * stride + i % perCall * REC);
                for (int k = 0; k < 16; ++k) ubuf.putFloat(mv[i * 16 + k]);
                for (int c = 0; c < 3; ++c) {
                    ubuf.putFloat(nrm[i * 9 + c * 3]).putFloat(nrm[i * 9 + c * 3 + 1]).putFloat(nrm[i * 9 + c * 3 + 2]).putFloat(0.0F);
                }
                ubuf.putInt(info[o]).putInt(info[o + 1]).putInt(0).putInt(0);
                for (int g = 0; g < 8; ++g) ubuf.putFloat(gen[i * 8 + g]);
                if (info[o + 3] != 0) maxIdx = Math.max(maxIdx, info[o + 5]);
            }
            int end = (windows - 1) * stride + (n - (windows - 1) * perCall) * REC;
            ubuf.position(0).limit(end);
            int indexType = maxIdx > 0 ? LegacyMeshArena.quadIndexType(kChunk, maxIdx) : 0;
            // appended behind the data of the earlier flushes (the GPU may still read those); a full ring is orphaned
            GpuBuffers.bindDirect(GpuBuffers.Target.UNIFORM, ubo);
            int uBase = (uHead + uboAlign - 1) / uboAlign * uboAlign;
            // room behind the last window for a whole block (each window binds the full block size)
            if (uBase + end + perCall * REC > URING) {
                GpuBuffers.allocateDirect(GpuBuffers.Target.UNIFORM, Math.max(URING, end + perCall * REC), GpuBuffers.Usage.STREAM);
                uBase = 0;
            }
            GpuBuffers.updateDirect(GpuBuffers.Target.UNIFORM, uBase, ubuf);
            uHead = uBase + end;
            GpuBuffers.bindDirect(GpuBuffers.Target.UNIFORM, 0);
            GpuPrograms.useDirect(t.program);
            int calls = 0;
            for (int w = 0; w < windows; ++w) {
                int from = w * perCall, to = Math.min(n, from + perCall);
                // the range as large as the declared block; a call reads only the records of its instances
                GpuBuffers.bindUniformRange(binding, ubo, uBase + (long) w * stride, (long) perCall * REC);
                for (int i = from; i < to; ) {
                    int o = i * 6;
                    int mode = info[o + 2], elem = info[o + 3], first = info[o + 4], cnt = info[o + 5];
                    int j = i + 1;
                    // the same range again (only the per-draw records differ): one more instance
                    while (j < to && info[j * 6 + 2] == mode && info[j * 6 + 3] == elem && info[j * 6 + 4] == first && info[j * 6 + 5] == cnt) j++;
                    int b = i - from;
                    if (b != t.base) {
                        GpuPrograms.set1i(t.baseLoc, b);
                        t.base = b;
                        INST_BASE_SETS++;
                    }
                    if (elem != 0) {
                        // as glDrawElementsBaseVertex(mode, indexCount, type, 0, first), j - i times
                        GpuDraw.elementsInstancedBaseVertex(mode, cnt, indexType, 0L, j - i, first);
                    } else {
                        // as glDrawArrays(mode, first, count), j - i times
                        GpuDraw.arraysInstanced(mode, first, cnt, j - i);
                    }
                    if (j - i > 1) INST_MULTI++;
                    calls++;
                    i = j;
                }
            }
            BATCH_CALLS += calls;
            // the legacy_gl program current again (ShaderInstance#lastProgramId still names it)
            GpuPrograms.useDirect(sh.getId());
            // nothing of ours left on the indexed uniform buffer binding (other renderers may use the same index)
            GpuBuffers.unbindUniform(binding);
            LegacyMeshArena.countDraws(n, calls);
        }

        /** multi draw fallback: draw arguments in recorded order (first vertex / base vertex, vertex / index count) */
        private static java.nio.IntBuffer mFirst = org.lwjgl.BufferUtils.createIntBuffer(1024), mCount = org.lwjgl.BufferUtils.createIntBuffer(1024);
        /** byte offsets into the quad index buffer of glMultiDrawElementsBaseVertex: all 0 */
        private static org.lwjgl.PointerBuffer mZero = org.lwjgl.BufferUtils.createPointerBuffer(512);
        /** the ranges of the multi draw call being planned, sorted by first vertex, and their draws */
        private static int[] sStart = new int[512], sEnd = new int[512], sIdx = new int[512];
        /** per call: instances (a run of one range), 0 = a multi draw call */
        private static int[] cRun = new int[64];
        /** multi draw calls planned so far (LegacyMeshArena.occurrence) */
        private static int callSeq;

        /** draws {@code a} and {@code b} draw the same range */
        private static boolean sameRange(int a, int b) {
            int x = a * 6, y = b * 6;
            return info[x + 2] == info[y + 2] && info[x + 3] == info[y + 3] && info[x + 4] == info[y + 4] && info[x + 5] == info[y + 5];
        }

        /** the end (exclusive) of the vertex range of draw {@code d} */
        private static int rangeEnd(int d) {
            int o = d * 6;
            // quads: 6 indices per 4 vertices
            return info[o + 4] + (info[o + 3] != 0 ? info[o + 5] / 6 * 4 : info[o + 5]);
        }

        /** the record of draw {@code d} at {@code pos} of ubuf: light.z = the end of its range, light.w = records in its window */
        private static void putRecord(int pos, int d, int end, int records) {
            ubuf.position(pos);
            for (int k = 0; k < 16; ++k) ubuf.putFloat(mv[d * 16 + k]);
            for (int c = 0; c < 3; ++c) {
                ubuf.putFloat(nrm[d * 9 + c * 3]).putFloat(nrm[d * 9 + c * 3 + 1]).putFloat(nrm[d * 9 + c * 3 + 2]).putFloat(0.0F);
            }
            ubuf.putInt(info[d * 6]).putInt(info[d * 6 + 1]).putInt(end).putInt(records);
            for (int g = 0; g < 8; ++g) ubuf.putFloat(gen[d * 8 + g]);
        }

        /**
         * the multi draw fallback (port, perf, macOS; user decision 2026-12-01): the pending draws in recorded order as
         * <ul>
         * <li>runs of one range drawn again (repeated rail / car parts): one instanced call, records in instance order;</li>
         * <li>otherwise as many following draws of the same kind (arrays / quad elements) as have vertex ranges that do not
         * overlap: one glMultiDrawArrays / glMultiDrawElementsBaseVertex call (its draws are made in order, as separate
         * draws would be), records sorted by first vertex so that the vertex shader finds the draw of its vertex by
         * gl_VertexID (binary search over the range ends).</li>
         * </ul>
         * Each call has its own window of the uniform buffer (at most {@link #perCall} records), bound with
         * glBindBufferRange; no per-draw uniform. A draw of a range already in the call (the same part of the next block
         * entity) starts the next call
         */
        private static void drawMulti(Twin t, ShaderInstance sh, int n) {
            syncUniforms(t);
            int calls = 0, uPos = 0, mPos = 0, maxIdx = 0;
            ubuf = room(ubuf, n * REC + (n + 1) * uboAlign + REC);
            if (mFirst.capacity() < n) {
                mFirst = org.lwjgl.BufferUtils.createIntBuffer(Math.max(n, mFirst.capacity() * 2));
                mCount = org.lwjgl.BufferUtils.createIntBuffer(mFirst.capacity());
            }
            if (sStart.length < perCall) {
                sStart = new int[perCall];
                sEnd = new int[perCall];
                sIdx = new int[perCall];
            }
            if (mZero.capacity() < perCall) mZero = org.lwjgl.BufferUtils.createPointerBuffer(perCall);
            ubuf.clear();
            int i = 0;
            while (i < n) {
                if (calls == cStart.length) {
                    cStart = java.util.Arrays.copyOf(cStart, calls * 2);
                    cLen = java.util.Arrays.copyOf(cLen, calls * 2);
                    cUbo = java.util.Arrays.copyOf(cUbo, calls * 2);
                    cCmd = java.util.Arrays.copyOf(cCmd, calls * 2);
                }
                if (calls >= cRun.length) cRun = java.util.Arrays.copyOf(cRun, cStart.length);
                int o = i * 6;
                int mode = info[o + 2], elem = info[o + 3];
                if (elem != 0) maxIdx = Math.max(maxIdx, info[o + 5]);
                uPos = (uPos + uboAlign - 1) / uboAlign * uboAlign;
                cStart[calls] = i;
                cUbo[calls] = uPos;
                int j = i + 1;
                while (j < n && j - i < perCall && sameRange(j, i)) j++;
                if (j - i > 1) {
                    // a run: one instanced call
                    int end = rangeEnd(i);
                    for (int k = i; k < j; ++k) {
                        putRecord(uPos, k, end, j - i);
                        uPos += REC;
                    }
                    cLen[calls] = j - i;
                    cRun[calls] = 1;
                    calls++;
                    i = j;
                    continue;
                }
                // a multi draw call: draws of this kind while their ranges do not overlap and no run starts; a mesh
                // drawn again in the call is drawn from a copy of its vertices (LegacyMeshArena.aliasFirst)
                int g = 0, k = i;
                int call = ++callSeq;
                while (k < n && g < perCall) {
                    int ok = k * 6;
                    if (info[ok + 2] != mode || info[ok + 3] != elem) break;
                    if (g > 0 && k + 1 < n && sameRange(k + 1, k)) break;
                    int s = info[ok + 4], e = rangeEnd(k);
                    int occ = LegacyMeshArena.occurrence(meshes[k], call);
                    if (occ > 0) {
                        int a = LegacyMeshArena.aliasFirst(meshes[k], occ);
                        if (a < 0) break;
                        e += a - s;
                        s = a;
                    }
                    int lo = 0, hi = g;
                    while (lo < hi) {
                        int mid = (lo + hi) >>> 1;
                        if (sStart[mid] < s) lo = mid + 1; else hi = mid;
                    }
                    if ((lo > 0 && sEnd[lo - 1] > s) || (lo < g && sStart[lo] < e)) break;
                    System.arraycopy(sStart, lo, sStart, lo + 1, g - lo);
                    System.arraycopy(sEnd, lo, sEnd, lo + 1, g - lo);
                    System.arraycopy(sIdx, lo, sIdx, lo + 1, g - lo);
                    sStart[lo] = s;
                    sEnd[lo] = e;
                    sIdx[lo] = k;
                    g++;
                    LegacyMeshArena.markOccurrence(meshes[k], call, occ);
                    mFirst.put(mPos + k - i, s);
                    mCount.put(mPos + k - i, info[ok + 5]);
                    if (elem != 0) maxIdx = Math.max(maxIdx, info[ok + 5]);
                    k++;
                }
                for (int q = 0; q < g; ++q) {
                    putRecord(uPos, sIdx[q], sEnd[q], g);
                    uPos += REC;
                }
                cLen[calls] = g;
                cRun[calls] = 0;
                cCmd[calls] = mPos;
                mPos += g;
                calls++;
                i = k;
            }
            ubuf.position(0).limit(uPos);
            int indexType = maxIdx > 0 ? LegacyMeshArena.quadIndexType(kChunk, maxIdx) : 0;
            // appended behind the data of the earlier flushes (the GPU may still read those); a full ring is orphaned
            GpuBuffers.bindDirect(GpuBuffers.Target.UNIFORM, ubo);
            int uBase = (uHead + uboAlign - 1) / uboAlign * uboAlign;
            // room behind the last window for a whole block (each window binds the full block size)
            if (uBase + uPos + perCall * REC > URING) {
                GpuBuffers.allocateDirect(GpuBuffers.Target.UNIFORM, Math.max(URING, uPos + perCall * REC), GpuBuffers.Usage.STREAM);
                uBase = 0;
            }
            GpuBuffers.updateDirect(GpuBuffers.Target.UNIFORM, uBase, ubuf);
            uHead = uBase + uPos;
            GpuBuffers.bindDirect(GpuBuffers.Target.UNIFORM, 0);
            GpuPrograms.useDirect(t.program);
            long firstAddr = org.lwjgl.system.MemoryUtil.memAddress0(mFirst), countAddr = org.lwjgl.system.MemoryUtil.memAddress0(mCount);
            long zeroAddr = mZero.address0();
            for (int c = 0; c < calls; ++c) {
                int o = cStart[c] * 6, len = cLen[c];
                int mode = info[o + 2];
                // the range as large as the declared block; a call reads only the records of its window
                GpuBuffers.bindUniformRange(binding, ubo, uBase + cUbo[c], (long) perCall * REC);
                if (cRun[c] != 0) {
                    if (info[o + 3] != 0) {
                        // as glDrawElementsBaseVertex(mode, indexCount, type, 0, first), len times
                        GpuDraw.elementsInstancedBaseVertex(mode, info[o + 5], indexType, 0L, len, info[o + 4]);
                    } else {
                        GpuDraw.arraysInstanced(mode, info[o + 4], info[o + 5], len);
                    }
                } else if (info[o + 3] != 0) {
                    // per draw as glDrawElementsBaseVertex(mode, indexCount, type, 0, first)
                    GpuDraw.multiElementsBaseVertex(mode, countAddr + 4L * cCmd[c], indexType, zeroAddr, len, firstAddr + 4L * cCmd[c]);
                } else {
                    // per draw as glDrawArrays(mode, first, count)
                    GpuDraw.multiArrays(mode, firstAddr + 4L * cCmd[c], countAddr + 4L * cCmd[c], len);
                }
                if (len > 1) INST_MULTI++;
            }
            BATCH_CALLS += calls;
            // the legacy_gl program current again (ShaderInstance#lastProgramId still names it)
            GpuPrograms.useDirect(sh.getId());
            // nothing of ours left on the indexed uniform buffer binding (other renderers may use the same index)
            GpuBuffers.unbindUniform(binding);
            LegacyMeshArena.countDraws(n, calls);
        }
    }

    // ---------------------------------------------------------------- repeated-draw fast path (RenderPerf.fastdraw)

    /**
     * port (perf, user decision 2026-11-30): a draw of the legacy_gl program whose uniform inputs other than the
     * modelview, its normal matrix, the lightmap coordinates and the two light directions are the same as those of the
     * last draw that went the full way (recordFast) only sets and uploads those five, compared with the values the
     * program holds (UP_LAST) as the full way does; every other uniform would be set to the value it already holds and
     * not uploaded. Switch rails and other scripts replay hundreds of small lists per block entity whose draws differ
     * only in these. The fixed-function state, the textures and the sampler rebind are handled as on the full way.
     * Conditions (otherwise the full way, which records the inputs again): same shader, applied in full or rebound in
     * this legacy section and still the current program, uniform arrays of this shader, modelview projection (no legacy
     * projection), no lightmap texgen and no point lights, and every input compared equal by value: the LegacyFlags /
     * light mask / alpha values, legacy texture matrix, RenderSystem projection / inverse view rotation / texture
     * matrix, shader colour, glint alpha, fog start / end / colour / shape, game time and window size. Any section start
     * or end, shader change, Iris draw or vanilla state restore drops the recorded inputs.
     */
    public static long FAST_DRAWS;
    private static ShaderInstance fastShader;
    private static int fastFlags, fastMask, fastAlphaRef, fastAlphaFunc, fastGlint, fastFogStart, fastFogEnd, fastFogShape,
            fastGameTime, fastW, fastH;
    private static final int[] FAST_COLOR = new int[4], FAST_FOG_COLOR = new int[4];
    private static final Matrix4f FAST_TEXMAT = new Matrix4f(), FAST_PROJ = new Matrix4f(), FAST_RS_TEXMAT = new Matrix4f();
    private static final Matrix3f FAST_IVR = new Matrix3f();
    /** UP_U indices of ModelViewMat, LegacyNormalMat, LegacyLightUV, Light0_Direction, Light1_Direction (-1 = not a Uniform of it) */
    private static final int[] FAST_IDX = new int[7];
    private static final com.mojang.blaze3d.shaders.Uniform[] FAST_U = new com.mojang.blaze3d.shaders.Uniform[7];
    /**
     * port (perf, C2): lightmap texgen / point light inputs of the last full draw (vehicle light gradient, interior
     * lights): the table and the eye-space point lights must be equal for the fast path; the texgen planes are per draw
     * (object space of the draw, see draw()) and set by the fast path itself (FAST_GS / FAST_GT)
     */
    private static int fastTableCount;
    private static final float[] FAST_TABLE_U = new float[LIGHT_TABLE_MAX], FAST_TABLE_V = new float[LIGHT_TABLE_MAX];
    private static final float[] FAST_POINT_POS = new float[12], FAST_POINT_SPEC = new float[12];
    /** the object-space texgen planes of the current fast draw (zero without texgen) */
    static final org.joml.Vector4f FAST_GS = new org.joml.Vector4f(), FAST_GT = new org.joml.Vector4f();

    private static boolean fastLightingEqual(State s) {
        if (!RenderPerf.texgenfast) return !s.lightGen && !(s.pointLights != 0 && s.lighting);
        if (s.lightGen && (s.lightTableCount != fastTableCount || (s.lightTableCount > 0
                && (!java.util.Arrays.equals(s.lightTableU, FAST_TABLE_U) || !java.util.Arrays.equals(s.lightTableV, FAST_TABLE_V))))) {
            return false;
        }
        return !(s.pointLights != 0 && s.lighting)
                || (java.util.Arrays.equals(s.pointPos, FAST_POINT_POS) && java.util.Arrays.equals(s.pointSpec, FAST_POINT_SPEC));
    }
    private static ShaderInstance fastIdxShader;

    /**
     * measurement (RenderProfiler): draws of a block entity section that could not go into the pending batch because
     * an input differs from the recorded ones - 0 LegacyFlags, 1 light mask, 2 alpha test, 3 shader colour, 4 fog /
     * glint / game time, 5 window size / matrices
     */
    public static final long[] CROSS_MISS = new long[6];

    private static int fastMiss(int flagsV, int maskV, float alphaRefV, int alphaFuncV) {
        if (flagsV != fastFlags) return 0;
        if (maskV != fastMask) return 1;
        if (Float.floatToRawIntBits(alphaRefV) != fastAlphaRef || alphaFuncV != fastAlphaFunc) return 2;
        float[] c = RenderSystem.getShaderColor();
        for (int i = 0; i < 4; ++i) if (Float.floatToRawIntBits(c[i]) != FAST_COLOR[i]) return 3;
        float[] fc = RenderSystem.getShaderFogColor();
        for (int i = 0; i < 4; ++i) if (Float.floatToRawIntBits(fc[i]) != FAST_FOG_COLOR[i]) return 4;
        if (Float.floatToRawIntBits(RenderSystem.getShaderGlintAlpha()) != fastGlint
                || Float.floatToRawIntBits(RenderSystem.getShaderFogStart()) != fastFogStart
                || Float.floatToRawIntBits(RenderSystem.getShaderFogEnd()) != fastFogEnd
                || RenderSystem.getShaderFogShape().getIndex() != fastFogShape
                || Float.floatToRawIntBits(RenderSystem.getShaderGameTime()) != fastGameTime) {
            return 4;
        }
        return 5;
    }

    private static boolean fastInputsEqual(int flagsV, int maskV, float alphaRefV, int alphaFuncV) {
        if (flagsV != fastFlags || maskV != fastMask || Float.floatToRawIntBits(alphaRefV) != fastAlphaRef || alphaFuncV != fastAlphaFunc) {
            return false;
        }
        float[] c = RenderSystem.getShaderColor();
        for (int i = 0; i < 4; ++i) if (Float.floatToRawIntBits(c[i]) != FAST_COLOR[i]) return false;
        float[] fc = RenderSystem.getShaderFogColor();
        for (int i = 0; i < 4; ++i) if (Float.floatToRawIntBits(fc[i]) != FAST_FOG_COLOR[i]) return false;
        if (Float.floatToRawIntBits(RenderSystem.getShaderGlintAlpha()) != fastGlint
                || Float.floatToRawIntBits(RenderSystem.getShaderFogStart()) != fastFogStart
                || Float.floatToRawIntBits(RenderSystem.getShaderFogEnd()) != fastFogEnd
                || RenderSystem.getShaderFogShape().getIndex() != fastFogShape
                || Float.floatToRawIntBits(RenderSystem.getShaderGameTime()) != fastGameTime) {
            return false;
        }
        com.mojang.blaze3d.platform.Window window = Minecraft.getInstance().getWindow();
        return window.getWidth() == fastW && window.getHeight() == fastH
                && FAST_TEXMAT.equals(TEXTURE.peek()) && FAST_PROJ.equals(RenderSystem.getProjectionMatrix())
                && FAST_RS_TEXMAT.equals(RenderSystem.getTextureMatrix()) && FAST_IVR.equals(RenderSystem.getInverseViewRotationMatrix());
    }

    /** after a full-way draw of the legacy_gl program: its uniform inputs, see {@link #fastDraw} */
    private static void recordFast(State s, int flagsV, int maskV, float alphaRefV, int alphaFuncV) {
        if (!RenderPerf.fastdraw || !RenderPerf.drawpath || !RenderPerf.uniforms || shader == null || upArraysShader != shader
                || appliedShader != shader || !appliedInSection || beginDepth == 0 || customProjection()) {
            fastShader = null;
            return;
        }
        fastShader = shader;
        fastFlags = flagsV;
        fastTableCount = s.lightTableCount;
        System.arraycopy(s.lightTableU, 0, FAST_TABLE_U, 0, LIGHT_TABLE_MAX);
        System.arraycopy(s.lightTableV, 0, FAST_TABLE_V, 0, LIGHT_TABLE_MAX);
        System.arraycopy(s.pointPos, 0, FAST_POINT_POS, 0, 12);
        System.arraycopy(s.pointSpec, 0, FAST_POINT_SPEC, 0, 12);
        fastMask = maskV;
        fastAlphaRef = Float.floatToRawIntBits(alphaRefV);
        fastAlphaFunc = alphaFuncV;
        float[] c = RenderSystem.getShaderColor();
        for (int i = 0; i < 4; ++i) FAST_COLOR[i] = Float.floatToRawIntBits(c[i]);
        float[] fc = RenderSystem.getShaderFogColor();
        for (int i = 0; i < 4; ++i) FAST_FOG_COLOR[i] = Float.floatToRawIntBits(fc[i]);
        fastGlint = Float.floatToRawIntBits(RenderSystem.getShaderGlintAlpha());
        fastFogStart = Float.floatToRawIntBits(RenderSystem.getShaderFogStart());
        fastFogEnd = Float.floatToRawIntBits(RenderSystem.getShaderFogEnd());
        fastFogShape = RenderSystem.getShaderFogShape().getIndex();
        fastGameTime = Float.floatToRawIntBits(RenderSystem.getShaderGameTime());
        com.mojang.blaze3d.platform.Window window = Minecraft.getInstance().getWindow();
        fastW = window.getWidth();
        fastH = window.getHeight();
        FAST_TEXMAT.set(TEXTURE.peek());
        FAST_PROJ.set(RenderSystem.getProjectionMatrix());
        FAST_RS_TEXMAT.set(RenderSystem.getTextureMatrix());
        FAST_IVR.set(RenderSystem.getInverseViewRotationMatrix());
    }

    private static boolean fastDraw(GpuMesh vb, State s, Matrix4f legacyMv, int flagsV, int maskV, float alphaRefV, int alphaFuncV) {
        ShaderInstance sh = shader;
        if (!RenderPerf.fastdraw || sh == null || sh != fastShader || sh != appliedShader || sh != upArraysShader
                || !RenderPerf.drawpath || !RenderPerf.uniforms || beginDepth == 0 || customProjection() || !fastLightingEqual(s)) {
            return false;
        }
        // the program applied in this section and still current; otherwise (crossbatch) only into the pending batch
        boolean current = appliedInSection && tw.com.c_trec.rtmr.mixin.client.ShaderInstanceAccessor.rtm$getLastProgramId() == sh.getId();
        if (!current && !Batch.crossAccepts(s, sh)) return false;
        if (!fastInputsEqual(flagsV, maskV, alphaRefV, alphaFuncV)) {
            if (RenderProfiler.ON && !current) CROSS_MISS[fastMiss(flagsV, maskV, alphaRefV, alphaFuncV)]++;
            return false;
        }
        if (fastIdxShader != sh || FAST_U[0] != sh.MODEL_VIEW_MATRIX) {
            Object[] targets = {sh.MODEL_VIEW_MATRIX, u(U_NORMAL), u(U_LIGHTUV), sh.getUniform("Light0_Direction"), sh.getUniform("Light1_Direction"),
                    u(U_GENS), u(U_GENT)};
            for (int k = 0; k < 7; ++k) {
                FAST_IDX[k] = -1;
                FAST_U[k] = null;
                for (int i = 0; i < UP_U.length; ++i) {
                    if (UP_U[i] == targets[k]) {
                        FAST_IDX[k] = i;
                        FAST_U[k] = UP_U[i];
                        break;
                    }
                }
            }
            FAST_U[0] = sh.MODEL_VIEW_MATRIX;
            fastIdxShader = sh;
        }
        // the values the full way sets for these five (draw(): normal matrix, lightmap coordinates; drawBound:
        // ModelViewMat, setupShaderLights)
        normalMatrix(legacyMv, TMP_NORMAL);
        // (C2) and the texgen planes in the object space of this draw, as draw() sets them
        if (s.lightGen) {
            TMP_GEN_MAT.set(legacyMv).transpose();
            TMP_GEN_MAT.transform(FAST_GS.set(s.lightGenS));
            TMP_GEN_MAT.transform(FAST_GT.set(s.lightGenT));
        } else {
            FAST_GS.set(0.0F, 0.0F, 0.0F, 0.0F);
            FAST_GT.set(0.0F, 0.0F, 0.0F, 0.0F);
        }
        if (!current) {
            if (!Batch.tryAppend(vb, s, sh, true)) return false; // the full way
            CROSS_DRAWS++;
            return true;
        }
        FAST_DRAWS++;
        if (Batch.tryAppend(vb, s, sh, false)) return true;
        flushBatch(7);
        u(U_NORMAL).set(TMP_NORMAL);
        u(U_LIGHTUV).set(s.lightU, s.lightV);
        if (s.lightGen) {
            u(U_GENS).set(FAST_GS);
            u(U_GENT).set(FAST_GT);
        }
        if (sh.MODEL_VIEW_MATRIX != null) sh.MODEL_VIEW_MATRIX.set(TMP_MV);
        vb.bind();
        if (RenderProfiler.ON) {
            long t = System.nanoTime();
            RenderProfiler.SUB[5] += t - profT0;
            profT0 = t;
        }
        RenderSystem.setupShaderLights(sh);
        rebindSamplersIfChanged(sh, (tw.com.c_trec.rtmr.mixin.client.ShaderInstanceAccessor) sh);
        for (int k = 0; k < 7; ++k) {
            int i = FAST_IDX[k];
            if (i < 0) continue;
            com.mojang.blaze3d.shaders.Uniform un = UP_U[i];
            if (!((tw.com.c_trec.rtmr.mixin.client.UniformAccessor) un).rtm$isDirty()) continue;
            if (!sameValues(un, UP_LAST[i])) {
                un.upload();
                UP_LAST[i] = copyInto(un, UP_LAST[i]);
            }
        }
        long tB = RenderProfiler.ON ? System.nanoTime() : 0L;
        vb.draw();
        if (RenderProfiler.ON) {
            long t = System.nanoTime();
            RenderProfiler.SUB[6] += tB - profT0;
            RenderProfiler.SUB[7] += t - tB;
        }
        vaoBound = true; // beginDepth > 0: unbound when the legacy section ends (releaseVao)
        return true;
    }

    /** GlStateManager._bindTexture / _deleteTexture calls so far (GlStateManagerVaoMixin) */
    static int texEpoch;
    private static int lastSamplerEpoch;
    private static ShaderInstance lastSamplerShader, samplerUnitsShader;
    private static final int[] LAST_SAMPLER_TEX = new int[16];
    private static int[] samplerUnitsCache = new int[0];

    /** per sampler j of the shader (bound to unit j by apply): the RenderSystem shader texture index, -1 if not a SamplerN */
    private static int[] samplerUnits(ShaderInstance sh, tw.com.c_trec.rtmr.mixin.client.ShaderInstanceAccessor acc) {
        if (samplerUnitsShader != sh) {
            List<String> names = acc.rtm$getSamplerNames();
            int[] units = new int[Math.min(names.size(), LAST_SAMPLER_TEX.length)];
            for (int j = 0; j < units.length; ++j) {
                String name = names.get(j);
                units[j] = name.startsWith("Sampler") ? Integer.parseInt(name.substring(7)) : -1;
            }
            samplerUnitsCache = units;
            samplerUnitsShader = sh;
        }
        return samplerUnitsCache;
    }

    /** copyOf into the array of {@code last} when it has the same size */
    private static java.nio.Buffer copyInto(com.mojang.blaze3d.shaders.Uniform u, java.nio.Buffer last) {
        if (last != null) {
            if (u.getType() <= 3) {
                java.nio.IntBuffer src = u.getIntBuffer();
                if (last instanceof java.nio.IntBuffer ib && ib.limit() == src.limit()) {
                    src.get(0, ib.array());
                    return last;
                }
            } else {
                FloatBuffer src = u.getFloatBuffer();
                if (last instanceof FloatBuffer fb && fb.limit() == src.limit()) {
                    src.get(0, fb.array());
                    return last;
                }
            }
        }
        return copyOf(u);
    }

    private static java.nio.Buffer copyOf(com.mojang.blaze3d.shaders.Uniform u) {
        if (u.getType() <= 3) {
            java.nio.IntBuffer src = u.getIntBuffer();
            int[] a = new int[src.limit()];
            src.get(0, a);
            return java.nio.IntBuffer.wrap(a);
        }
        FloatBuffer src = u.getFloatBuffer();
        float[] a = new float[src.limit()];
        src.get(0, a);
        return FloatBuffer.wrap(a);
    }

    private static boolean sameValues(com.mojang.blaze3d.shaders.Uniform u, java.nio.Buffer last) {
        if (u.getType() <= 3) {
            java.nio.IntBuffer cur = u.getIntBuffer(), old = (java.nio.IntBuffer) last;
            if (cur.limit() != old.limit()) return false;
            for (int i = 0; i < old.limit(); ++i) if (cur.get(i) != old.get(i)) return false;
            return true;
        }
        FloatBuffer cur = u.getFloatBuffer(), old = (FloatBuffer) last;
        if (cur.limit() != old.limit()) return false;
        for (int i = 0; i < old.limit(); ++i) if (Float.floatToRawIntBits(cur.get(i)) != Float.floatToRawIntBits(old.get(i))) return false;
        return true;
    }
    /** restore the vanilla defaults RenderSystem expects after a legacy section */
    /** vanilla expects no vertex array bound outside its own draws */
    private static boolean vaoBound;

    static void releaseVao() {
        if (vaoBound) {
            vaoBound = false;
            VertexBuffer.unbind();
        }
    }

    /** GlStateManagerVaoMixin: GlStateManager._bindTexture / _deleteTexture(s) */
    public static void onTextureBindingChange() {
        texEpoch++;
    }

    /** GlStateManagerVaoMixin: a vertex array was bound through GlStateManager */
    public static void onVaoBound(int vao) {
        LegacyMeshArena.currentVao = vao;
    }

    public static void restoreVanillaState() {
        if (LegacyDrawRecorder.cap != null) LegacyDrawRecorder.fail(LegacyDrawRecorder.F_SECTION);
        // crossbatch: right after the end of a block entity section that carried its draws they stay pending; the
        // state below is set now and put back by the flush after drawing them (Batch.flush)
        boolean carry = Batch.carried && Batch.count != 0 && beginDepth == 0;
        if (!carry) flushBatch(5);
        LegacyMeshArena.currentVao = -1;
        appliedInSection = false;
        if (!keepFastInputs()) fastShader = null;
        boolean iris = irisCarry;
        if (!iris) {
            irisInSection = false;
            clearIris();
        }
        if (carry || iris) ownGl++;
        try {
            vanillaDefaults();
        } finally {
            if (carry || iris) ownGl--;
        }
    }

    /** the GL state restoreVanillaState leaves (no vertex array, depth test / writes LEQUAL, cull, no blend / offset) */
    private static void vanillaDefaults() {
        releaseVao();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.enableCull();
        cullFace(GL11.GL_BACK);
        applyCaps(0);
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disablePolygonOffset();
    }

    // ---------------------------------------------------------------- GL_SELECT (mouse picking)

    /*
     * GL_SELECT emulation on the CPU, for GLHelper.startMousePicking / finishMousePicking (marker anchor dragging,
     * in-world InternalGUI buttons). While selecting, immediate geometry is not drawn: every primitive is transformed
     * to clip space and clipped against the pick box (the pick matrix region around the window centre, the whole
     * depth range); a primitive that survives is a hit for the name on top of the name stack. Hit records are written
     * like GL: when the name stack changes or selection ends, with the min / max window depth as unsigned 32 bit
     * values and in drawing order. Point size and line width do not matter (as in GL selection).
     */
    static boolean selectMode;

    /** GL_SELECT render mode (picking) */
    public static boolean isSelectMode() {
        return selectMode;
    }
    private static float selRx, selRy;
    private static final Deque<Integer> NAME_STACK = new ArrayDeque<>();
    private static boolean selHit;
    private static float selZMin, selZMax;
    private static final List<int[]> SEL_RECORDS = new ArrayList<>();
    private static final Matrix4f SEL_MVP = new Matrix4f();
    private static final org.joml.Vector4f SEL_V = new org.joml.Vector4f();

    /** glRenderMode(GL_SELECT) + gluPickMatrix(window centre, range, range) */
    public static void startSelect(float rangePx) {
        if (LegacyDrawRecorder.cap != null) LegacyDrawRecorder.fail(LegacyDrawRecorder.F_SELECT);
        flushBatch();
        int w = Math.max(1, Minecraft.getInstance().getWindow().getWidth());
        int h = Math.max(1, Minecraft.getInstance().getWindow().getHeight());
        selectMode = true;
        selRx = rangePx / (float) w;
        selRy = rangePx / (float) h;
        NAME_STACK.clear();
        SEL_RECORDS.clear();
        selHit = false;
    }

    /** glRenderMode(GL_RENDER): the number of hit records */
    public static int endSelect() {
        if (!selectMode) return 0;
        flushHit();
        selectMode = false;
        NAME_STACK.clear();
        return SEL_RECORDS.size();
    }

    public static boolean isSelecting() {
        return selectMode;
    }

    /** hit record {@code index}: {names on the stack..., zMin, zMax} as GL wrote them ({nameCount, zMin, zMax, names}) */
    public static int[] getHitRecord(int index) {
        return index < SEL_RECORDS.size() ? SEL_RECORDS.get(index) : null;
    }

    public static void initNames() {
        if (!selectMode) return;
        flushHit();
        NAME_STACK.clear();
    }

    public static void pushName(int name) {
        if (!selectMode) return;
        flushHit();
        NAME_STACK.push(name);
    }

    public static void popName() {
        if (!selectMode) return;
        flushHit();
        if (!NAME_STACK.isEmpty()) NAME_STACK.pop();
    }

    public static void loadName(int name) {
        if (!selectMode) return;
        flushHit();
        if (!NAME_STACK.isEmpty()) NAME_STACK.pop();
        NAME_STACK.push(name);
    }

    private static void flushHit() {
        if (!selHit) return;
        selHit = false;
        int n = NAME_STACK.size();
        int[] rec = new int[3 + n];
        rec[0] = n;
        rec[1] = (int) (long) (net.minecraft.util.Mth.clamp(selZMin, 0.0F, 1.0F) * 4294967295.0D);
        rec[2] = (int) (long) (net.minecraft.util.Mth.clamp(selZMax, 0.0F, 1.0F) * 4294967295.0D);
        int i = 0;
        // GL lists the names bottom to top
        java.util.Iterator<Integer> it = NAME_STACK.descendingIterator();
        while (it.hasNext()) rec[3 + i++] = it.next();
        SEL_RECORDS.add(rec);
    }

    private static void selectTest(int glMode, float[] v, int count) {
        if (count == 0) return;
        Matrix4f legacyMv = MODELVIEW.peek();
        Matrix4f proj = customProjection() ? PROJECTION.peek() : RenderSystem.getProjectionMatrix();
        SEL_MVP.set(proj);
        if (!customProjection()) SEL_MVP.mul(RenderSystem.getModelViewMatrix());
        SEL_MVP.mul(legacyMv);
        float[][] c = new float[count][];
        for (int i = 0; i < count; i++) {
            SEL_V.set(v[i * 3], v[i * 3 + 1], v[i * 3 + 2], 1.0F);
            SEL_MVP.transform(SEL_V);
            c[i] = new float[]{SEL_V.x, SEL_V.y, SEL_V.z, SEL_V.w};
        }
        switch (glMode) {
            case GL11.GL_POINTS -> {
                for (float[] p : c) clipAndRecord(new float[][]{p});
            }
            case GL11.GL_LINES -> {
                for (int i = 0; i + 1 < count; i += 2) clipAndRecord(new float[][]{c[i], c[i + 1]});
            }
            case GL11.GL_LINE_STRIP, GL11.GL_LINE_LOOP -> {
                for (int i = 0; i + 1 < count; i++) clipAndRecord(new float[][]{c[i], c[i + 1]});
                if (glMode == GL11.GL_LINE_LOOP && count > 2) clipAndRecord(new float[][]{c[count - 1], c[0]});
            }
            case GL11.GL_TRIANGLES -> {
                for (int i = 0; i + 2 < count; i += 3) clipAndRecord(new float[][]{c[i], c[i + 1], c[i + 2]});
            }
            case GL11.GL_TRIANGLE_STRIP, GL11.GL_QUAD_STRIP -> {
                for (int i = 0; i + 2 < count; i++) clipAndRecord(new float[][]{c[i], c[i + 1], c[i + 2]});
            }
            case GL11.GL_TRIANGLE_FAN, GL11.GL_POLYGON -> clipAndRecord(c);
            default -> { // GL_QUADS
                for (int i = 0; i + 3 < count; i += 4) clipAndRecord(new float[][]{c[i], c[i + 1], c[i + 2], c[i + 3]});
            }
        }
    }

    /** clips a point / segment / convex polygon (clip space) against the pick box; records the depth range of a hit */
    private static void clipAndRecord(float[][] poly) {
        // planes a*x + b*y + c*z + d*w >= 0
        float[][] planes = {
                {-1, 0, 0, selRx}, {1, 0, 0, selRx},
                {0, -1, 0, selRy}, {0, 1, 0, selRy},
                {0, 0, -1, 1}, {0, 0, 1, 1}};
        List<float[]> pts = new ArrayList<>(java.util.Arrays.asList(poly));
        boolean segment = poly.length == 2;
        for (float[] pl : planes) {
            if (pts.isEmpty()) return;
            List<float[]> out = new ArrayList<>();
            if (pts.size() == 1) {
                if (dist(pl, pts.get(0)) >= 0) out.add(pts.get(0));
            } else if (segment) {
                float[] a = pts.get(0), b = pts.get(1);
                float da = dist(pl, a), db = dist(pl, b);
                if (da >= 0 && db >= 0) {
                    out.add(a);
                    out.add(b);
                } else if (da >= 0 || db >= 0) {
                    float[] m = lerp(a, b, da / (da - db));
                    out.add(da >= 0 ? a : m);
                    out.add(da >= 0 ? m : b);
                }
            } else {
                for (int i = 0; i < pts.size(); i++) {
                    float[] a = pts.get(i), b = pts.get((i + 1) % pts.size());
                    float da = dist(pl, a), db = dist(pl, b);
                    if (da >= 0) out.add(a);
                    if ((da >= 0) != (db >= 0)) out.add(lerp(a, b, da / (da - db)));
                }
            }
            pts = out;
        }
        if (pts.isEmpty()) return;
        for (float[] p : pts) {
            if (p[3] <= 0.0F) continue;
            float z = (p[2] / p[3] + 1.0F) * 0.5F;
            if (!selHit) {
                selHit = true;
                selZMin = z;
                selZMax = z;
            } else {
                selZMin = Math.min(selZMin, z);
                selZMax = Math.max(selZMax, z);
            }
        }
    }

    private static float dist(float[] pl, float[] p) {
        return pl[0] * p[0] + pl[1] * p[1] + pl[2] * p[2] + pl[3] * p[3];
    }

    private static float[] lerp(float[] a, float[] b, float t) {
        return new float[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t, a[3] + (b[3] - a[3]) * t};
    }
}
