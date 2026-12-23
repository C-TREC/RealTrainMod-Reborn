/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.ngtlib.renderer;

import tw.com.c_trec.rtmr.ngtlib.renderer.PackGLTracker;

import com.mojang.blaze3d.systems.RenderSystem;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.math.NGTMath;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import jp.ngt.ngtlib.util.Locker;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import tw.com.c_trec.rtmr.render.gpu.GpuState;
import tw.com.c_trec.rtmr.render.gpu.GpuTextures;
import tw.com.c_trec.rtmr.render.gpu.GpuVertexArrays;

import org.jetbrains.annotations.Nullable;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;

@Environment(EnvType.CLIENT)
public final class GLHelper {
    public static final GLHelper INSTANCE = new GLHelper();
    public static final Locker LOCKER = new Locker();

    private List<GLObject> activeGLLists = new ArrayList<>();
    private List<GLObject> deleteGLLists = new ArrayList<>();

    private static boolean lightGradientActive = false;
    private static boolean lightGradientSuspended = false;

    private GLHelper() {
    }

    public static void checkGLError(String par1) {
        checkGLError(par1, false);
    }

    public static void checkGLError(String par1, boolean par2) {
        // the real GL error flag (compat GL11.glGetError always reports GL_NO_ERROR)
        int i = GpuState.error();
        if (i != 0) {
            if (par2) {
                return;
            }
            NGTLog.debug("GL_ERROR" + "@" + par1);
            NGTLog.debug(i + ": " + translateGLErrorString(i));
        }
    }

    /** org.lwjgl.opengl.Util.translateGLErrorString (LWJGL2) */
    private static String translateGLErrorString(int error) {
        return switch (error) {
            case GL11.GL_NO_ERROR -> "No error";
            case GL11.GL_INVALID_ENUM -> "Invalid enum";
            case GL11.GL_INVALID_VALUE -> "Invalid value";
            case GL11.GL_INVALID_OPERATION -> "Invalid operation";
            case GL11.GL_STACK_OVERFLOW -> "Stack overflow";
            case GL11.GL_STACK_UNDERFLOW -> "Stack underflow";
            case GL11.GL_OUT_OF_MEMORY -> "Out of memory";
            case 0x0506 -> "Invalid framebuffer operation"; // GL_INVALID_FRAMEBUFFER_OPERATION
            default -> null;
        };
    }

    public static void initGLList() {
        LOCKER.lock();
        if (!INSTANCE.activeGLLists.isEmpty()) {
            for (GLObject dl : INSTANCE.activeGLLists) {
                if (GL11.glIsList(dl.value)) {
                    dl.setDelFlag(true);
                }
            }
            INSTANCE.activeGLLists.clear();

        }
        LOCKER.unlock();
    }

    /** drops deleted lists from the active list (PackGLTracker) */
    public static void forget(java.util.Collection<GLObject> lists) {
        if (lists.isEmpty()) return;
        java.util.Set<GLObject> set = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        set.addAll(lists);
        LOCKER.lock();
        INSTANCE.activeGLLists.removeIf(set::contains);
        LOCKER.unlock();
    }

    public static void deleteGLList(GLObject par1) {
        LOCKER.lock();
        if (par1 != null) {
            INSTANCE.activeGLLists.remove(par1);
            INSTANCE.deleteGLLists.add(par1);
            par1.setDelFlag(true);
        }
        LOCKER.unlock();
    }

    /**
     * deletes the lists queued by deleteGLList. KaizPatchX deleted the queue on a texture reload only, so every rail
     * and machine that was unloaded kept its geometry in the mesh arena. Called on the render thread at the start of a
     * level pass, outside any compile. An id that generateGLList handed out again in the meantime is kept.
     */
    public static void freeDeletedLists() {
        LOCKER.lock();
        try {
            if (INSTANCE.deleteGLLists.isEmpty()) return;
            java.util.Set<Integer> live = new java.util.HashSet<>();
            for (GLObject o : INSTANCE.activeGLLists) {
                if (o instanceof DisplayList) live.add(o.value);
            }
            for (GLObject o : INSTANCE.deleteGLLists) {
                if (o instanceof DisplayList && o.value > 0 && !live.contains(o.value) && GL11.glIsList(o.value)) {
                    GL11.glDeleteLists(o.value, 1);
                }
            }
            INSTANCE.deleteGLLists.clear();
        } finally {
            LOCKER.unlock();
        }
    }

    /**
     * 1.7.10 / KaizPatchX script API (KaizPatchX ngtlib GLHelper#generateGLList()): always a new list.
     * KaizPatchX behavior: script-callable alias
     */
    public static DisplayList generateGLList() {
        return generateGLList(null);
    }

    public static DisplayList generateGLList(@Nullable GLObject par1) {
        LOCKER.lock();
        int value = 0;
        if (par1 != null && par1.value > 0 && GL11.glIsList(par1.value)) {
            value = par1.value;
        } else {
            value = GL11.glGenLists(1);
        }
        DisplayList list = new DisplayList(value);
        INSTANCE.activeGLLists.add(list);
        LOCKER.unlock();
        return list;
    }

    @Deprecated
    public static GLObject generateVAO(int size) {
        LOCKER.lock();
        GLObject list = new GLObject(GpuVertexArrays.create());
        INSTANCE.activeGLLists.add(list);
        LOCKER.unlock();
        return list;
    }

    static int nextVBOId = 1;

    public static VBO generateVBO(int size) {
        LOCKER.lock();
        VBO obj = new VBO(++nextVBOId, size);
        INSTANCE.activeGLLists.add(obj);
        LOCKER.unlock();
        return obj;
    }

    public static VertexArray2 generateVA() {
        LOCKER.lock();
        VertexArray2 obj = new VertexArray2(++nextVBOId);
        INSTANCE.activeGLLists.add(obj);
        LOCKER.unlock();
        return obj;
    }

    public static boolean isValid(GLObject par1) {
        if (par1 != null) {
            if (par1.delFlag) {
                return false;
            } else if (par1.value > 0) {
                return true;
            }
        }
        return false;
    }

    // KaizPatchX behavior: compile depth tracking (KaizPatchX ngtlib GLHelper) so that
    // Parts#render can draw directly into an enclosing display list (rail static lists compile the whole script call)
    private static final ThreadLocal<Integer> COMPILE_DEPTH = ThreadLocal.withInitial(() -> 0);

    public static void startCompile(GLObject par1) {
        LOCKER.lock();
        incrementCompileDepth();
        try {
            GL11.glNewList(par1.value, GL11.GL_COMPILE);
        } catch (RuntimeException e) {
            decrementCompileDepth();
            LOCKER.unlock();
            throw e;
        }
    }

    public static void endCompile() {
        try {
            GL11.glEndList();
        } finally {
            decrementCompileDepth();
            LOCKER.unlock();
        }
    }

    /** KaizPatchX GLHelper#isCompiling: true while a display list is being compiled on this thread */
    public static boolean isCompiling() {
        return COMPILE_DEPTH.get() > 0;
    }

    private static void incrementCompileDepth() {
        COMPILE_DEPTH.set(COMPILE_DEPTH.get() + 1);
    }

    private static void decrementCompileDepth() {
        int depth = COMPILE_DEPTH.get() - 1;
        if (depth <= 0) {
            COMPILE_DEPTH.remove();
        } else {
            COMPILE_DEPTH.set(depth);
        }
    }

    public static void callList(GLObject par1) {
        GL11.glCallList(par1.value);
    }

    public static void setColor(int rgb, int alpha) {
        float r = (float) (rgb >> 16) / 255.0F;
        float g = (float) ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (float) (rgb & 0xFF) / 255.0F;
        float a = (float) alpha / 255.0F;
        GL11.glColor4f(r, g, b, a);
    }

    public static void beginLightGradientState() {
        lightGradientActive = true;
        lightGradientSuspended = false;
    }

    public static void endLightGradientState() {
        lightGradientActive = false;
        lightGradientSuspended = false;
    }

    /**
     * for tw.com.c_trec.rtmr.render.VehicleRenderCache: 1 = a vehicle light gradient is on, 2 = a body script
     * suspended it (setLightmapMaxBrightness until enableLighting) - an input of the body call and part of what it leaves
     */
    public static int lightGradientState() {
        return (lightGradientActive ? 1 : 0) | (lightGradientSuspended ? 2 : 0);
    }

    /** what a body call replayed instead of run would have left, see {@link #lightGradientState} */
    public static void setLightGradientSuspended(boolean suspended) {
        lightGradientSuspended = suspended;
    }

    private static void setLightGradientEnabled(boolean enabled) {
        LegacyGL.lightmapTexGen(enabled);
    }

    private static void suspendLightGradient() {
        if (lightGradientActive && !lightGradientSuspended) {
            setLightGradientEnabled(false);
            lightGradientSuspended = true;
        }
    }

    private static void resumeLightGradient() {
        if (lightGradientActive && lightGradientSuspended) {
            setLightGradientEnabled(true);
            lightGradientSuspended = false;
        }
    }

    public static void setBrightness(int par1) {
        suspendLightGradient();
        int x = par1 & 0xFFFF;
        int y = par1 >> 16;
        LegacyGL.lightmap((float) x, (float) y);
    }

    public static void setLightmapMaxBrightness() {
        suspendLightGradient();
        LegacyGL.lightmap(240.0F, 240.0F);
    }

    public static void enableLighting() {
        resumeLightGradient();
        GL11.glEnable(GL11.GL_LIGHTING);
    }

    public static void disableLighting() {
        GL11.glDisable(GL11.GL_LIGHTING);
    }

    public static int getBlockTextureWidth() {
        BlockState state = Blocks.STONE.defaultBlockState();
        TextureAtlasSprite icon = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getParticleIcon(state);
        int maxSize = NGTMath.floor(1.0F / (icon.getU1() - icon.getU0())) * icon.contents().width();
        return maxSize;
    }

    public static int getBlockTextureHeight() {
        BlockState state = Blocks.STONE.defaultBlockState();
        TextureAtlasSprite icon = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getParticleIcon(state);
        int maxSize = NGTMath.floor(1.0F / (icon.getV1() - icon.getV0())) * icon.contents().height();
        return maxSize;
    }

    public static IntBuffer getBlockTexture(int width, int height) {
        int pixelCount = width * height;
        ByteBuffer byteBuf = ByteBuffer.allocateDirect(pixelCount << 2).order(ByteOrder.nativeOrder());
        IntBuffer buffer = byteBuf.asIntBuffer();
        // real GL binding: glGetTexImage reads the texture bound on the active unit
        RenderSystem.assertOnRenderThread();
        int prev = GpuTextures.bound();
        GpuTextures.bind(Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getId());
        GpuTextures.readArgb(buffer); // GL_BGRA / GL_UNSIGNED_INT_8_8_8_8_REV
        GpuTextures.bind(prev);
        return buffer;
    }

    /**
     * ARB shader objects do not exist in the core profile. The only remaining caller is
     *  ModelObject (model pack vsh/fsh shaders, legacy GLSL); Camera DOF and the AppleExtended front light were
     *  rewritten on GLSL 150 separately. Returns -1, the original "failed" value, so ModelObject takes its no-shader path.
     */
    public static int getShaderProgram(String vsh, String fsh) {
        return -1;
    }

    private static double DEPTH_RANGE;
    private static double NEAR_CLIP = 0.05F;

    /**
     * 1.12: glSelectBuffer, glRenderMode(GL_SELECT), glInitNames, glPushName(0), gluPickMatrix at the window centre.
     * GL_SELECT does not exist in the core profile; LegacyGL emulates it on the CPU (same hits, records and
     * depths for immediate geometry).
     */
    public static void startMousePicking(float range) {
        LegacyGL.startSelect(range);
        LegacyGL.initNames();
        LegacyGL.pushName(0);
        DEPTH_RANGE = getFarPlaneDistance() * (double) Mth.SQRT_OF_TWO - NEAR_CLIP;
    }

    public static int finishMousePicking() {
        int hits = LegacyGL.endSelect();
        SELECT_RECORDS = new int[0];
        java.util.List<Integer> flat = new java.util.ArrayList<>();
        for (int i = 0; i < hits; i++) {
            int[] rec = LegacyGL.getHitRecord(i);
            for (int v : rec) flat.add(v);
        }
        SELECT_RECORDS = flat.stream().mapToInt(Integer::intValue).toArray();
        return hits;
    }

    /** the GL selection buffer of the last picking pass (records {nameCount, zMin, zMax, names...}) */
    private static int[] SELECT_RECORDS = new int[0];

    private static int selectBuf(int index) {
        return index >= 0 && index < SELECT_RECORDS.length ? SELECT_RECORDS[index] : 0;
    }

    public static int getPickedObjId(int count) {
        return selectBuf(count * 4 + 3);
    }

    public static double getPickedObjDepth(int count) {
        double depthRaw = (double) Integer.toUnsignedLong(selectBuf(count * 4 + 1));
        return (depthRaw / (double) 0xFFFFFFFFL);
    }

    public static void preMoveTexUV(float u, float v) {
        GL11.glMatrixMode(GL11.GL_TEXTURE);
        GL11.glPushMatrix();
        GL11.glTranslatef(u, v, 0.0F);
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
    }

    public static void postMoveTexUV() {
        GL11.glMatrixMode(GL11.GL_TEXTURE);
        GL11.glPopMatrix();
        GL11.glMatrixMode(GL11.GL_MODELVIEW);
    }

    public static double getRealDistance(double distance) {
        double z_n = 2.0 * distance - 1.0;
        double zFar = getFarPlaneDistance() * (double) Mth.SQRT_OF_TWO;
        return 2.0 * NEAR_CLIP * zFar / (zFar + NEAR_CLIP - z_n * (zFar - NEAR_CLIP));
    }

    /** 1.12.2 EntityRenderer.farPlaneDistance = renderDistanceChunks * 16 */
    private static float getFarPlaneDistance() {
        return (float) (Minecraft.getInstance().options.getEffectiveRenderDistance() * 16);
    }
}
