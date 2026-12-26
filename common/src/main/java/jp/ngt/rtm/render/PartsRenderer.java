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

package jp.ngt.rtm.render;

import tw.com.c_trec.rtmr.ngtlib.renderer.compat.Mouse;

import com.anatawa12.fixRtm.asm.config.MainConfig;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.io.ScriptUtil;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.renderer.GLHelper;
import jp.ngt.ngtlib.renderer.NGTTessellator;
import jp.ngt.ngtlib.util.MCWrapperClient;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.ngtlib.util.NGTUtilClient;
import jp.ngt.rtm.modelpack.IResourceSelector;
import jp.ngt.rtm.modelpack.modelset.ModelSetBase;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.Vector3f;

import javax.script.ScriptEngine;
import java.util.*;


@Environment(EnvType.CLIENT)
public abstract class PartsRenderer<T, MS extends ModelSetBase> {
    public static final String PACKAGE_NAME = "jp.ngt.rtm.render";
    public static final Calendar CALENDAR = Calendar.getInstance();
    public static final ResourceLocation TEX_LIGHT = new ResourceLocation("rtm", "textures/effect/light.png");

    protected MS modelSet;
    public ModelObject modelObj; // public for tw.com.c_trec.rtmr.render.PartsCapture (protected in 1.12)
    private ScriptEngine script;
    protected List<Parts> partsList = new ArrayList<Parts>();
    protected List<ActionParts> targetsList = new ArrayList<ActionParts>();
    protected Map<Integer, Object> dataMap = new HashMap<Integer, Object>();

    public int currentMatId;
    public int currentPass;
    public T hittedEntity;
    protected Map<T, ActionParts> hittedParts = new HashMap<>();
    private int mouseHoldCount;
    private int dragStartPos;

    public PartsRenderer(String... par1) {
    }

    public void setScript(ScriptEngine se, ResourceLocation rl) {
        this.script = se;
        this.scriptPath = rl.toString();
        this.scriptRawGl = tw.com.c_trec.rtmr.ngtlib.renderer.compat.ScriptRawGl.uses(rl);
    }

    /**
     * the script calls OpenGL classes past the GL11 emulation (raw GL the batching cannot see): its calls draw the
     * pending batched draws first and batch nothing (tw.com.c_trec.rtmr.ngtlib.renderer.compat.ScriptRawGl)
     */
    private boolean scriptRawGl;

    private String scriptPath;

    /** the file of the render script, null without one */
    public String getScriptPath() {
        return this.scriptPath;
    }

    /** the script calls OpenGL past the GL11 emulation (see scriptRawGl) */
    public boolean scriptUsesRawGl() {
        return this.scriptRawGl;
    }

    /** set when a callScript call threw (reported, fallback returned); tw.com.c_trec.rtmr.render.RailScriptThrottle */
    protected boolean scriptFailed;

    public ScriptEngine getScript() {
        return this.script;
    }

    private void execScriptFunc(String func, Object... args) {
        this.callScript(func, null, args);
    }

    /**
     * a function of this model's script, called while drawing. Whatever it throws (a
     * legacy member without a mapping, a script bug) is reported once (ScriptUtil#reportError), the drawing state put
     * back (pushes it left unpopped, a display list it began) and fallback returned; 1.12 threw it into the game and
     * crashed it.
     */
    protected Object callScript(String func, Object fallback, Object... args) {
        // the drawing state only on the render thread: init() runs on fixRTM's model construct threads, which have no GL
        // context, and touching LegacyGL there loads Iris' GL classes off-thread (a native crash in glGetInteger)
        boolean render = com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread();
        int[] gl = render ? tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL.snapshot() : null;
        boolean rawGl = render && this.scriptRawGl;
        if (rawGl) {
            tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL.flushBatch();
            tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL.batchSuppress++;
        }
        try {
            Object r = ScriptUtil.doScriptFunction(this.script, func, args);
            return r != null ? r : fallback;
        } catch (Throwable e) {
            if (e instanceof VirtualMachineError vme && !(e instanceof StackOverflowError)) throw vme;
            this.scriptFailed = true;
            if (gl != null) tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL.restore(gl);
            ScriptUtil.reportError(this.modelSet != null ? this.modelSet.getConfig().getName() : String.valueOf(this.script), func, e);
            return fallback;
        } finally {
            if (rawGl) tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL.batchSuppress--;
        }
    }

    public Parts registerParts(Parts par1) {
        this.partsList.add(par1);
        if (par1 instanceof ActionParts) {
            ActionParts actionParts = (ActionParts) par1;
            actionParts.id = this.targetsList.size() + 1;
            this.targetsList.add(actionParts);
        }
        return par1;
    }

    public void init(MS par1, ModelObject par2) {
        this.modelSet = par1;
        this.modelObj = par2;

        if (this.script != null) {
            this.execScriptFunc("init", par1, par2);
        }

        for (Parts parts : this.partsList) {
            parts.init(this);
        }
    }

    public void preRender(T t, boolean smoothing, boolean culling, float par3) {
    }

    public void postRender(T t, boolean smoothing, boolean culling, float par3) {
    }

    private ActionParts selectHits(T t, int hits) {
        if (true) {
            int i = 1;
            double d0 = Double.MAX_VALUE;

            for (int j = 0; j < hits; ++j) {
                double d1 = GLHelper.getRealDistance(GLHelper.getPickedObjDepth(j));
                if (0 < d1 && d1 < d0) {
                    int k = GLHelper.getPickedObjId(j);
                    i = k;
                    d0 = d1;
                }
            }

            if (!MainConfig.actionPartsImprovements
                    || d0 <= NGTUtilClient.getMinecraft().gameMode.getPickRange())
                return this.targetsList.get(i - 1);
        }

        return Mouse.isButtonDown(1) ? this.hittedParts.get(t) : null;
    }

    private void checkMouseAction(T t) {
        if (Mouse.isButtonDown(1)) {
            ActionParts actionparts = this.hittedParts.get(t);
            if (actionparts != null && this.hittedEntity == t) {
                if (actionparts.behavior == ActionType.TOGGLE) {
                    if (this.mouseHoldCount == 0) {
                        this.onRightClick(this.hittedEntity, actionparts);
                    }

                    ++this.mouseHoldCount;
                } else {
                    int i = actionparts.behavior == ActionType.DRAG_X ? Mouse.getX() : Mouse.getY();
                    if (this.mouseHoldCount == 0) {
                        this.dragStartPos = i;
                    }

                    this.onRightDrag(t, actionparts, i - this.dragStartPos);
                    ++this.mouseHoldCount;
                }
            }
        } else {
            this.mouseHoldCount = 0;
            this.dragStartPos = 0;
        }
    }

    private void onRightClick(T t, ActionParts parts) {
        this.execScriptFunc("onRightClick", t, parts);
    }

    private void onRightDrag(T t, ActionParts parts, int move) {
        this.execScriptFunc("onRightDrag", t, parts, move);
    }

    public void render(T t, RenderPass pass, float partialTick) {
        // picking is made from the player's view only; the shadow map pass of an Iris shader pack draws the body
        // from the sun with its own matrices, where picking hit whatever part was at the centre of the shadow map (and
        // ran the drag / click handlers a second time per frame)
        if (t != null && pass == RenderPass.NORMAL && this.currentMatId == 0 && !this.targetsList.isEmpty()
                && !(tw.com.c_trec.rtmr.ngtlib.renderer.compat.IrisCompat.loaded() && tw.com.c_trec.rtmr.ngtlib.renderer.compat.IrisCompat.isShadowPass())) {
            this.render(t, RenderPass.PICK, partialTick);
        }

        if (pass == RenderPass.PICK
                && MainConfig.actionPartsImprovements
                && NGTUtilClient.getMinecraft().screen != null) {
            this.hittedParts.put(t, null);
            this.checkMouseAction(t);
            return;
        }

        this.currentPass = pass.id;
        if (pass == RenderPass.PICK) {
            GLHelper.startMousePicking(1.0F);
        }

        if (this.modelObj != null) {
            jp.apple.appleextended.script.api.gif.ScriptGifRenderer.setCurrentModelObject(this.modelObj);
        }

        this.execScriptFunc("render", t, pass.id, partialTick);

        jp.apple.appleextended.script.api.gif.ScriptGifRenderer.clearCurrentModelObject();

        if (pass == RenderPass.PICK) {
            int hits = GLHelper.finishMousePicking();
            ActionParts actionparts = this.selectHits(t, hits);
            if (actionparts != null) {
                this.hittedEntity = t;
            }

            this.hittedParts.put(t, actionparts);
            this.checkMouseAction(t);
        }

    }

    /**
     * for tw.com.c_trec.rtmr.render.VehicleRenderCache: the NORMAL pass of this renderer runs
     * the picking pass of its ActionParts (reads the camera and the mouse, calls the script's onRightClick / onRightDrag)
     */
    public boolean hasActionParts() {
        return !this.targetsList.isEmpty();
    }

    /**
     * what ActionParts#render reads to draw the outline - the aimed part (of hittedEntity)
     * and the right button (its colour); 0 when no part is aimed at
     */
    public int outlineState() {
        ActionParts parts = this.hittedEntity == null ? null : this.hittedParts.get(this.hittedEntity);
        return parts == null ? 0 : (parts.id << 1) | (Mouse.buttonDown(1) ? 1 : 0);
    }

    public boolean shouldRenderOutline(Object entity) {
        // KaizPatchX has no OUTLINE (253) pass, so scripts never get pass 253 (ModelObject#render and RenderVehicleBase
        // only issue it when this returns true).
        // AppleExtended: this.hittedEntity == entity && this.hittedParts.get(entity) != null
        return false;
    }

    public String getModelName() {
        return this.modelSet.getConfig().getName();
    }

    @Deprecated
    public float sigmoid(float par1) {
        // a pantograph value an add-on drives past RTM's range (lower than RTM's lowest) goes on
        // past 1 smoothly; anything else exactly as before
        if (par1 > 1.0F && VehiclePartsRenderer.isPantographBeyond(par1)) {
            return (float) sigmoidBeyond(par1);
        }
        return (float) NGTMath.sigmoid(par1, 5.0D);
    }

    /** the slope of sigmoid(x, 5) at x = 1, and the slope it blends to past 1 over BEYOND_BLEND */
    private static final double SIGMOID_C = 5.0D, BEYOND_SLOPE = 1.0D, BEYOND_BLEND = 0.25D;

    /**
     * sigmoid(x, 5) carried on past x = 1 with value and slope continuous (and its curvature: the
     * slope blends from the sigmoid's own slope at 1 to BEYOND_SLOPE with a smoothstep over BEYOND_BLEND, then straight)
     */
    public static double sigmoidBeyond(double x) {
        if (x <= 1.0D) {
            return NGTMath.sigmoid(x, SIGMOID_C);
        }
        double h = 0.5D * SIGMOID_C;
        double g0 = ((-h) / Math.sqrt(1.0D + h * h) + 1.0D) * 0.5D, g1 = (h / Math.sqrt(1.0D + h * h) + 1.0D) * 0.5D;
        double s1 = 0.5D * SIGMOID_C / Math.pow(1.0D + h * h, 1.5D) / (g1 - g0);
        double t = x - 1.0D, w = BEYOND_BLEND;
        if (t <= w) {
            double u = t / w;
            // slope s1 + (S - s1) * (3u^2 - 2u^3), integrated
            return 1.0D + s1 * t + (BEYOND_SLOPE - s1) * w * (u * u * u - 0.5D * u * u * u * u);
        }
        return 1.0D + s1 * w + (BEYOND_SLOPE - s1) * w * 0.5D + BEYOND_SLOPE * (t - w);
    }

    public void rotate(float angle, char axis, float x, float y, float z) {
        GL11.glTranslatef(x, y, z);
        switch (axis) {
            case 'X':
                GL11.glRotatef(angle, 1.0F, 0.0F, 0.0F);
                break;
            case 'Y':
                GL11.glRotatef(angle, 0.0F, 1.0F, 0.0F);
                break;
            case 'Z':
                GL11.glRotatef(angle, 0.0F, 0.0F, 1.0F);
                break;
        }
        GL11.glTranslatef(-x, -y, -z);
    }

    /**
     * the pivot (origin) of a Blockbench group of this renderer's .bbmodel model, in model
     * coordinates as drawn ({@link tw.com.c_trec.rtmr.api.model.BBModels#pivot}); null and one log line when the model is
     * no .bbmodel or has no such group.
     */
    public float[] getPivot(String group) {
        return tw.com.c_trec.rtmr.api.model.BBModels.pivot(this, group);
    }

    /**
     * {@link #rotate(float, char, float, float, float)} about the pivot of a Blockbench group;
     * no rotation (and one log line) when the group has no pivot.
     */
    public void rotate(float angle, char axis, String group) {
        float[] p = this.getPivot(group);
        if (p != null) {
            this.rotate(angle, axis, p[0], p[1], p[2]);
        }
    }

    /** Molang variables and effect times per drawn object (BBAnimator) */
    public java.util.Map<Object, Object> bbAnimStates;

    /**
     * applies the pose of a Blockbench group under an animation at a play time in seconds to
     * the modelview, for the part drawn next (tw.com.c_trec.rtmr.api.model.BBAnimator)
     */
    public void pose(Object entity, String bone, String animation, double time) {
        tw.com.c_trec.rtmr.api.model.BBAnimator.pose(this, entity, bone, animation, time);
    }

    /** the pose under several animations at once, each with its play time */
    public void pose(Object entity, String bone, String[] animations, double[] times) {
        tw.com.c_trec.rtmr.api.model.BBAnimator.pose(this, entity, bone, animations, times);
    }

    /** plays the animation's sound / particle / timeline keyframes passed since the last call */
    public void playAnimationEffects(Object entity, String animation, double time) {
        tw.com.c_trec.rtmr.api.model.BBAnimator.effects(this, entity, animation, time);
    }

    /** sets a Molang variable / query value of the drawn object ("v.speed", "q.is_open") */
    public void setMolang(Object entity, String name, double value) {
        tw.com.c_trec.rtmr.api.model.BBAnimator.setMolang(this, entity, name, value);
    }

    /** a Molang variable / query of the drawn object as the animations see it */
    public double getMolang(Object entity, String name) {
        return tw.com.c_trec.rtmr.api.model.BBAnimator.getMolang(this, entity, name);
    }

    /** the animation's length in seconds (0 when the model has no such animation) */
    public double getAnimationLength(String animation) {
        return tw.com.c_trec.rtmr.api.model.BBAnimator.length(this, animation);
    }

    /** whether the model has the animation */
    public boolean hasAnimation(String animation) {
        return tw.com.c_trec.rtmr.api.model.BBAnimator.has(this, animation);
    }

    public int getMCTime() {
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyDrawRecorder.volatileInput(); // input a record cannot hold
        return (int) NGTUtil.getClientWorld().getDayTime() % 24000;
    }

    public int getMCHour() {
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyDrawRecorder.volatileInput(); // input a record cannot hold
        int t0 = this.getMCTime();
        return ((t0 / 1000) + 6) % 24;
    }

    public int getMCMinute() {
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyDrawRecorder.volatileInput(); // input a record cannot hold
        int t0 = this.getMCTime();
        return (int) ((float) (t0 % 1000) * 0.06F);
    }

    public int getSystemTime() {
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyDrawRecorder.volatileInput(); // input a record cannot hold
        return (int) ((System.currentTimeMillis() / 1000L) % 86400L);
    }

    public long getSystemTimeMillis() {
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyDrawRecorder.volatileInput(); // input a record cannot hold
        return System.currentTimeMillis();
    }

    public int getSystemHour() {
        return CALENDAR.get(Calendar.HOUR_OF_DAY);
    }

    public int getSystemMinute() {
        return CALENDAR.get(Calendar.MINUTE);
    }

    public int getSystemSecond() {
        return CALENDAR.get(Calendar.SECOND);
    }

    public int getSystemMillisecond() {
        return CALENDAR.get(Calendar.MILLISECOND);
    }

    public Object getData(int id) {
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyDrawRecorder.volatileInput(); // input a record cannot hold
        if (this.dataMap.containsKey(id)) {
            return this.dataMap.get(id);
        }
        return 0;
    }

    /** formation tool preview: drops what this renderer keeps for an entity that is gone (by entity and id) */
    public void rtmrForget(Object entity, int id) {
        this.dataMap.remove(id);
        this.hittedParts.remove(entity);
        if (this.bbAnimStates != null) this.bbAnimStates.remove(entity);
    }

    public void setData(int id, Object value) {
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyDrawRecorder.volatileInput(); // input a record cannot hold
        this.dataMap.put(id, value);
    }

    public static Vector3f getViewerVec(double x, double y, double z) {
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyDrawRecorder.volatileInput(); // input a record cannot hold
        Entity viewer = NGTUtilClient.getMinecraft().getCameraEntity();
        float vx = (float) (viewer.getX() - x);
        float vy = (float) (viewer.getY() + (double) viewer.getEyeHeight() - y);
        float vz = (float) (viewer.getZ() - z);
        return new Vector3f(vx, vy, vz);
    }

    public void renderLightEffect(Vector3f normal, double[] pos, float rL, float rS, float length, int color, int type, boolean reverse) {
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyDrawRecorder.volatileInput(); // input a record cannot hold
        GL11.glDisable(GL11.GL_CULL_FACE);

        GLHelper.disableLighting();
        GLHelper.setLightmapMaxBrightness();
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glShadeModel(GL11.GL_SMOOTH);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        GL11.glDepthMask(false);

        renderLightEffectS(normal, pos[0], pos[1], pos[2], rL, rS, length, color, type, reverse);

        GL11.glDepthMask(true);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glShadeModel(GL11.GL_FLAT);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GLHelper.enableLighting();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

        GL11.glEnable(GL11.GL_CULL_FACE);
    }

    protected static final double BRIGHTNESS_RATE = 1.0D / 256.0D;
    protected static final boolean DEBUG = false;
    protected static final byte DIV_NUM = 32;
    protected static final float ANGLE = 360.0F / DIV_NUM;

    public static void renderLightEffectS(Vector3f normal, double x, double y, double z, float rL, float rS, float length, int color, int type, boolean reverse) {
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyDrawRecorder.volatileInput(); // input a record cannot hold
        boolean useVec = (normal != null);
        Vector3f viewerVec = null;
        float viewerAngle = 0.0F;
        if (useVec) {
            viewerVec = getViewerVec(x, y, z);
            viewerAngle = NGTMath.toDegrees(Vector3f.angle(normal, viewerVec));
        }

        if (reverse) {
            viewerAngle = NGTMath.wrapAngle(viewerAngle + 180.0F);
        }

        if (viewerAngle > 90.0F) {
            viewerAngle = 180.0F - viewerAngle;
        }

        float lightStrength = 1.0F;
        if (viewerAngle > 45.0F) {
            lightStrength = (90.0F - viewerAngle) / 45.0F;
        }

        NGTTessellator tessellator = NGTTessellator.instance;

        if (DEBUG && useVec) {
            tessellator.startDrawing(GL11.GL_LINES);
            tessellator.setColorRGBA_I(0xFF0000, 0xFF);
            tessellator.addVertex(0.0F, 0.0F, 0.0F);
            tessellator.addVertex(normal.x, normal.y, normal.z);
            tessellator.setColorRGBA_I(0x00FF00, 0xFF);
            tessellator.addVertex(0.0F, 0.0F, 0.0F);
            tessellator.addVertex(viewerVec.x, viewerVec.y, viewerVec.z);
            tessellator.draw();
        }

        if (type == 0) {
            tessellator.startDrawing(GL11.GL_TRIANGLE_FAN);
            tessellator.setColorRGBA_I(color, 0xFF);
            tessellator.addVertex(0.0F, 0.0F, 0.0F);
            tessellator.setColorRGBA_I(0x000000, 0x00);
            for (int i = 0; i <= DIV_NUM; ++i) {
                float rad = NGTMath.toRadians((float) i * ANGLE);
                tessellator.addVertex(NGTMath.getCos(rad) * rL * lightStrength, NGTMath.getSin(rad) * rL * lightStrength, 0.0F);
            }
            tessellator.draw();
        } else if (type == 1) {
            float angle = NGTMath.toDegrees((float) Math.atan2(rL, length));
            float distance = 256.0F;
            if (useVec) {
                distance = viewerVec.lengthSquared();
            }

            float brightness = 0.0F;
            if (viewerAngle < angle) {
                brightness = 1.0F - (viewerAngle / angle);
            } else {
                float b0 = ((viewerAngle - angle) / (90.0F - angle));
                float b1 = (float) ((double) distance * BRIGHTNESS_RATE);
                if (b1 > 1.0F) {
                    b1 = 1.0F;
                }
                brightness = b0 * b1;
            }

            if (brightness > 0.0F) {
                int alpha = (int) (255.0F * brightness);
                tessellator.startDrawing(GL11.GL_TRIANGLE_FAN);
                tessellator.setColorRGBA_I(color, alpha);
                tessellator.addVertex(0.0F, 0.0F, 0.0F);
                tessellator.setColorRGBA_I(0x000000, 0x00);
                for (int i = 0; i <= DIV_NUM; ++i) {
                    float rad = NGTMath.toRadians((float) -i * ANGLE);
                    tessellator.addVertex(NGTMath.getCos(rad) * rL, NGTMath.getSin(rad) * rL, length);
                }
                tessellator.draw();

                float b3 = (float) ((double) distance * BRIGHTNESS_RATE);
                if (b3 > 1.0F) {
                    b3 = 1.0F;
                }
                float f3 = rS * b3;

                tessellator.startDrawing(GL11.GL_TRIANGLES);
                for (int i = 0; i <= DIV_NUM; ++i) {
                    float rad = NGTMath.toRadians((float) i * ANGLE);
                    float sin = NGTMath.getSin(rad);
                    float cos = NGTMath.getCos(rad);
                    tessellator.setColorRGBA_I(0x000000, 0x00);
                    tessellator.addVertex(cos * rL, sin * rL, length);
                    tessellator.setColorRGBA_I(color, alpha >> 1);
                    tessellator.addVertex(0.0F, 0.0F, 0.0F);
                    tessellator.setColorRGBA_I(0x000000, 0x00);
                    tessellator.addVertex(cos * f3, sin * f3, 0.0F);
                }
                tessellator.draw();
            }
        }
    }

    public void bindTexture(ResourceLocation texture) {
        NGTUtilClient.bindTexture(texture);
    }

    public abstract Level getWorld(T entity);

    public int getColor(T entity) {
        if (entity instanceof IResourceSelector) {
            return ((IResourceSelector) entity).getResourceState().color;
        }
        return 0;
    }

    public ItemStack getInventoryItem(T entity, int slotIndex) {
        if (entity instanceof Container) {
            Container inv = (Container) entity;
            if (slotIndex >= 0 && slotIndex < inv.getContainerSize()) {
                return inv.getItem(slotIndex);
            }
        }
        return null;
    }

    public int getStackSize(ItemStack stack) {
        return stack.getCount();
    }

    public void renderItem(T entity, ItemStack stack) {
        GL11.glPushMatrix();
        GLHelper.enableLighting();
        // 1.12 RenderItem#renderItem(stack, TransformType.NONE): the vanilla item renderer at the legacy modelview
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyVanillaBridge.renderItem(stack, entity == null ? null : this.getWorld(entity));
        GLHelper.enableLighting();
        GL11.glPopMatrix();
    }

    @Deprecated
    public void spawnParticle(T entity, String name, double posX, double posY, double posZ, double speedX, double speedY, double speedZ) {
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyDrawRecorder.volatileInput(); // input a record cannot hold
        MCWrapperClient.spawnParticle(this.getWorld(entity), name, posX, posY, posZ, speedX, speedY, speedZ);
    }

    @Deprecated
    public void playSound(T entity, String name, double posX, double posY, double posZ, float volume, float pitch, boolean distanceDelay) {
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyDrawRecorder.volatileInput(); // input a record cannot hold
        MCWrapperClient.playSound(this.getWorld(entity), name, posX, posY, posZ, volume, pitch, distanceDelay);
    }

    public void debug(String msg, Object... args) {
        NGTLog.debug(msg, args);
    }

    public static boolean validPath(String par1) {
        return par1 != null && par1.length() > 0;
    }
}