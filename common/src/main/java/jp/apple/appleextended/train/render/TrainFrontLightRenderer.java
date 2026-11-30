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

package jp.apple.appleextended.train.render;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import tw.com.c_trec.rtmr.appleextended.mixin.GameRendererFovInvoker;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.util.NGTUtilClient;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.entity.train.parts.EntityVehiclePart;
import jp.ngt.rtm.entity.train.util.TrainState;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import dev.architectury.event.events.client.ClientTickEvent;
import dev.architectury.registry.client.keymappings.KeyMappingRegistry;
import tw.com.c_trec.rtmr.platform.client.WorldRenderContext;
import tw.com.c_trec.rtmr.platform.client.WorldRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Head lights of the front cars: a screen-space pass after the world (spot lights with screen-space shadow rays
 * against a copy of the depth buffer), additive. L toggles the light, H high / low beam, of the train the player
 * rides (front car only); the state is the train's FrontLight / HighBeam TrainState (DataMap, synced).
 * port:
 * <ul>
 * <li>RenderWorldLastEvent -> Fabric WorldRenderEvents.LAST; KeyInputEvent -> client tick (consumeClick).</li>
 * <li>ARB shader objects with GLSL 1.20 / fixed-function quad -> GLSL 1.50 core program (same math,
 *     assets/appleextended/shaders/core/), a full-screen triangle fan from a VAO.</li>
 * <li>1.12 read GL_MODELVIEW / GL_PROJECTION: the projection was the pure perspective and the modelview held the camera
 *     rotation plus bobbing / hurt shake. 1.20 puts bobbing and hurt shake into the projection, so the view matrix here
 *     is perspective^-1 * projection * pose and the projection uniform is the pure perspective of the frame's fov:
 *     the same two matrices as 1.12.</li>
 * <li>glPushAttrib / glPopAttrib -> the touched state is restored explicitly (program, VAO, buffer, texture binding
 *     through GlStateManager so Minecraft's state caches stay right).</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class TrainFrontLightRenderer {
    /** ライトのON/OFF */
    public static final KeyMapping LIGHT_KEY =
            new KeyMapping("key.appleextended.light", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_L, "key.categories.appleextended");
    /** ハイビーム/ロービームの切り替え */
    public static final KeyMapping BEAM_KEY =
            new KeyMapping("key.appleextended.beam", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, "key.categories.appleextended");

    private static final boolean ENABLED = true;
    /** 同時に光らせる車両数 */
    private static final int MAX_CARS = 8;
    /** 1両あたりのライト数 */
    private static final int LIGHTS_PER_CAR = 2;
    /** (シェーダの MAX_LIGHTS と合わせること) */
    private static final int MAX_LIGHTS = MAX_CARS * LIGHTS_PER_CAR;
    /** 中心からの距離 */
    private static final float HEADLIGHT_SPACING = 0.7F;
    private static final double SEARCH_RANGE = 128.0D;
    private static final float FRONT_OFFSET = 3.0F;
    private static final float LIGHT_HEIGHT = 1.8F;

    private static final float LOW_RANGE = 35.0F;
    private static final float LOW_INNER_DEG = 12.0F;
    private static final float LOW_OUTER_DEG = 32.0F;
    private static final float LOW_INTENSITY = 0.5F;
    private static final float LOW_TILT_DEG = 1.5F;

    private static final float HIGH_RANGE = 90.0F;
    private static final float HIGH_INNER_DEG = 6.0F;
    private static final float HIGH_OUTER_DEG = 18.0F;
    private static final float HIGH_INTENSITY = 0.7F;

    private static final String SHADER_DIR = "/assets/appleextended/shaders/core/";

    private static TrainFrontLightRenderer instance;

    private final FloatBuffer projBuf = BufferUtils.createFloatBuffer(16);
    private final FloatBuffer posBuf = BufferUtils.createFloatBuffer(MAX_LIGHTS * 3);
    private final FloatBuffer dirBuf = BufferUtils.createFloatBuffer(MAX_LIGHTS * 3);
    private final FloatBuffer paramBuf = BufferUtils.createFloatBuffer(MAX_LIGHTS * 4);
    /** the 1.12 modelview (camera rotation + bobbing), camera relative */
    private final Matrix4f viewMat = new Matrix4f();
    private int program = -2; // -2: 未作成 / -1: 失敗
    private int uDepth, uProj, uLightPos, uLightDir, uLightParam, uCount;
    private int depthTex = 0;
    private int texW = -1, texH = -1;
    private int vao = 0, vbo = 0;
    /** dev self test: lights drawn in the last frame */
    public int lastLightCount;

    public static TrainFrontLightRenderer getInstance() {
        return instance;
    }

    public static void register() {
        KeyMappingRegistry.register(LIGHT_KEY);
        KeyMappingRegistry.register(BEAM_KEY);
        instance = new TrainFrontLightRenderer();
        WorldRenderEvents.LAST.register(instance::onRenderLast);
        ClientTickEvent.CLIENT_POST.register(mc -> instance.onKeyInput());
    }

    private static float frontLength(EntityTrainBase train) {
        try {
            float[][] bp = train.getResourceState().getResourceSet().getConfig().getBogiePos();
            return Math.max(Math.abs(bp[0][2]), Math.abs(bp[1][2]));
        } catch (RuntimeException e) {
            return 10.0F;
        }
    }

    private static String loadShader(String name) throws IOException {
        InputStream in = TrainFrontLightRenderer.class.getResourceAsStream(SHADER_DIR + name);
        if (in == null) {
            throw new IOException("shader not found: " + SHADER_DIR + name);
        }
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            in.close();
        }
    }

    public void onRenderLast(WorldRenderContext context) {
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL.onExternalGl(); // port: raw GL after the pending batched legacy draws
        Minecraft mc = Minecraft.getInstance();
        this.lastLightCount = 0;
        if (!ENABLED || mc.level == null || mc.getCameraEntity() == null || NGTUtilClient.usingShader()) {
            return;
        }
        if (this.program == -1) {
            return;
        }
        if (this.program == -2 && !this.createProgram()) {
            return;
        }

        // 1.12 GL_PROJECTION (pure perspective) and GL_MODELVIEW (rotation + bobbing): see the class comment
        double fov = ((GameRendererFovInvoker) mc.gameRenderer).rtm$invokeGetFov(context.camera(), context.tickDelta(), true);
        Matrix4f perspective = mc.gameRenderer.getProjectionMatrix(fov);
        this.viewMat.set(perspective).invert().mul(context.projectionMatrix()).mul(context.matrixStack().last().pose());
        this.projBuf.clear();
        perspective.get(this.projBuf);

        float[][] lights = this.collectLights(mc, context.camera().getPosition(), context.tickDelta());
        if (lights.length == 0) {
            return;
        }
        this.lastLightCount = lights.length;

        int prevProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        int prevVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int prevBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        int prevActive = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        int prevTex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            this.drawLightPass(mc, lights);
        } finally {
            GL20.glUseProgram(prevProgram);
            GL30.glBindVertexArray(prevVao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, prevBuffer);
            BufferUploader.invalidate();
            GlStateManager._bindTexture(prevTex);
            GlStateManager._activeTexture(prevActive);
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            RenderSystem.disableBlend();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
        }
    }

    private void drawLightPass(Minecraft mc, float[][] lights) {
        int w = mc.getMainRenderTarget().width;
        int h = mc.getMainRenderTarget().height;

        if (this.depthTex == 0) {
            this.depthTex = GlStateManager._genTexture();
        }
        GlStateManager._bindTexture(this.depthTex);
        if (w != this.texW || h != this.texH) {
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL14.GL_DEPTH_COMPONENT24, w, h, 0,
                    GL11.GL_DEPTH_COMPONENT, GL11.GL_UNSIGNED_INT, (ByteBuffer) null);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
            this.texW = w;
            this.texH = h;
        }
        // the depth of the bound (main) framebuffer
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, w, h);

        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);

        GL20.glUseProgram(this.program);
        GL20.glUniform1i(this.uDepth, 0);
        this.projBuf.rewind();
        GL20.glUniformMatrix4fv(this.uProj, false, this.projBuf);

        this.posBuf.clear();
        this.dirBuf.clear();
        this.paramBuf.clear();
        for (float[] l : lights) {
            this.posBuf.put(l[0]).put(l[1]).put(l[2]);
            this.dirBuf.put(l[3]).put(l[4]).put(l[5]);
            this.paramBuf.put(l[6]).put(l[7]).put(l[8]).put(l[9]);
        }
        this.posBuf.flip();
        this.dirBuf.flip();
        this.paramBuf.flip();
        // as 1.12: up to 16 lights are sent to the 8-element arrays; GL ignores the elements past the end and the
        // shader loop stops at MAX_LIGHTS (8), so the 4 nearest cars light up
        GL20.glUniform3fv(this.uLightPos, this.posBuf);
        GL20.glUniform3fv(this.uLightDir, this.dirBuf);
        GL20.glUniform4fv(this.uLightParam, this.paramBuf);
        GL20.glUniform1i(this.uCount, lights.length);

        GL30.glBindVertexArray(this.vao);
        GL11.glDrawArrays(GL11.GL_TRIANGLE_FAN, 0, 4);
    }

    private float[][] collectLights(Minecraft mc, Vec3 cam, float pt) {
        double camX = cam.x;
        double camY = cam.y;
        double camZ = cam.z;

        // {distSq, 光源中心xyz, 向きxyz, 横方向x,z, ハイビーム(0/1)}
        List<double[]> list = new ArrayList<double[]>();
        for (Entity e : mc.level.entitiesForRendering()) {
            if (!(e instanceof EntityTrainBase)) {
                continue;
            }
            EntityTrainBase train = (EntityTrainBase) e;
            if (train.getVehicleState(TrainState.TrainStateType.Role) != TrainState.Role_Front.data) {
                continue;
            }
            if (!TrainBeamState.isOn(train)) {
                continue;
            }

            double x = train.xOld + (train.getX() - train.xOld) * pt - camX;
            double y = train.yOld + (train.getY() - train.yOld) * pt - camY;
            double z = train.zOld + (train.getZ() - train.zOld) * pt - camZ;
            double distSq = x * x + y * y + z * z;
            if (distSq > SEARCH_RANGE * SEARCH_RANGE) {
                continue;
            }

            boolean high = TrainBeamState.isHigh(train);
            float yaw = train.yRotO + NGTMath.wrapAngle(train.getYRot() - train.yRotO) * pt;
            float pitch = train.xRotO + (train.getXRot() - train.xRotO) * pt;
            double yr = Math.toRadians(yaw);
            double pr = Math.toRadians(pitch - (high ? 0.0F : LOW_TILT_DEG));
            double fx = Math.sin(yr) * Math.cos(pr);
            double fy = Math.sin(pr);
            double fz = Math.cos(yr) * Math.cos(pr);

            double len = frontLength(train) + FRONT_OFFSET;
            list.add(new double[]{distSq,
                    x + fx * len, y + fy * len + LIGHT_HEIGHT, z + fz * len,
                    fx, fy, fz,
                    Math.cos(yr), -Math.sin(yr),
                    high ? 1.0D : 0.0D});
        }
        if (list.isEmpty()) {
            return new float[0][];
        }

        list.sort(Comparator.comparingDouble(a -> a[0]));

        int cars = Math.min(list.size(), MAX_CARS);
        float[][] result = new float[cars * LIGHTS_PER_CAR][10];
        for (int i = 0; i < cars; ++i) {
            double[] d = list.get(i);
            boolean high = d[9] > 0.5D;
            float range = high ? HIGH_RANGE : LOW_RANGE;
            float inner = high ? HIGH_INNER_DEG : LOW_INNER_DEG;
            float outer = high ? HIGH_OUTER_DEG : LOW_OUTER_DEG;
            float intensity = high ? HIGH_INTENSITY : LOW_INTENSITY;
            for (int s = 0; s < LIGHTS_PER_CAR; ++s) {
                float[] r = result[i * LIGHTS_PER_CAR + s];
                double side = (s == 0 ? -1.0D : 1.0D) * HEADLIGHT_SPACING;
                this.toView(d[1] + d[7] * side, d[2], d[3] + d[8] * side, 1.0F, r, 0);
                this.toView(d[4], d[5], d[6], 0.0F, r, 3);
                r[6] = range;
                r[7] = (float) Math.cos(Math.toRadians(inner));
                r[8] = (float) Math.cos(Math.toRadians(outer));
                r[9] = intensity / LIGHTS_PER_CAR;
            }
        }
        return result;
    }

    private void toView(double x, double y, double z, float w, float[] out, int offset) {
        Vector4f v = this.viewMat.transform(new Vector4f((float) x, (float) y, (float) z, w));
        out[offset] = v.x;
        out[offset + 1] = v.y;
        out[offset + 2] = v.z;
    }

    private boolean createProgram() {
        try {
            int vs = compile(GL20.GL_VERTEX_SHADER, loadShader("train_front_light.vsh"));
            int fs = compile(GL20.GL_FRAGMENT_SHADER, loadShader("train_front_light.fsh"));
            int p = GL20.glCreateProgram();
            GL20.glAttachShader(p, vs);
            GL20.glAttachShader(p, fs);
            GL20.glBindAttribLocation(p, 0, "Position");
            GL20.glLinkProgram(p);
            GL20.glDeleteShader(vs);
            GL20.glDeleteShader(fs);
            if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
                NGTLog.debug("[FrontLight] shader link failed: " + GL20.glGetProgramInfoLog(p));
                GL20.glDeleteProgram(p);
                this.program = -1;
                return false;
            }
            this.uDepth = GL20.glGetUniformLocation(p, "uDepth");
            this.uProj = GL20.glGetUniformLocation(p, "uProj");
            this.uLightPos = GL20.glGetUniformLocation(p, "uLightPos");
            this.uLightDir = GL20.glGetUniformLocation(p, "uLightDir");
            this.uLightParam = GL20.glGetUniformLocation(p, "uLightParam");
            this.uCount = GL20.glGetUniformLocation(p, "uCount");

            // full-screen quad (1.12 glBegin(GL_QUADS) of the same four corners)
            int prevVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
            int prevBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
            this.vao = GL30.glGenVertexArrays();
            this.vbo = GL15.glGenBuffers();
            GL30.glBindVertexArray(this.vao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.vbo);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, new float[]{-1.0F, -1.0F, 1.0F, -1.0F, 1.0F, 1.0F, -1.0F, 1.0F}, GL15.GL_STATIC_DRAW);
            GL20.glEnableVertexAttribArray(0);
            GL20.glVertexAttribPointer(0, 2, GL11.GL_FLOAT, false, 0, 0L);
            GL30.glBindVertexArray(prevVao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, prevBuffer);
            BufferUploader.invalidate();

            this.program = p;
            return true;
        } catch (Exception e) {
            this.program = -1;
            NGTLog.debug("[FrontLight] shader failed: " + e.getMessage());
            e.printStackTrace();
            return false;
        }
    }

    private static int compile(int type, String source) throws IOException {
        int s = GL20.glCreateShader(type);
        GL20.glShaderSource(s, source);
        GL20.glCompileShader(s);
        if (GL20.glGetShaderi(s, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            String log = GL20.glGetShaderInfoLog(s);
            GL20.glDeleteShader(s);
            throw new IOException("compile failed: " + log);
        }
        return s;
    }

    private void onKeyInput() {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null) {
            return;
        }

        int lightPress = 0;
        while (LIGHT_KEY.consumeClick()) {
            ++lightPress;
        }
        int beamPress = 0;
        while (BEAM_KEY.consumeClick()) {
            ++beamPress;
        }
        if (lightPress == 0 && beamPress == 0) {
            return;
        }
        this.onKeys(player, lightPress, beamPress);
    }

    /** the 1.12 key handler body after counting the presses (public for the dev self test) */
    public void onKeys(Player player, int lightPress, int beamPress) {
        Entity riding = player.getVehicle();
        EntityTrainBase train = null;
        if (riding instanceof EntityTrainBase) {
            train = (EntityTrainBase) riding;
        } else if (riding instanceof EntityVehiclePart) {
            EntityVehicleBase<?> v = ((EntityVehiclePart) riding).getParentVehicle();
            if (v instanceof EntityTrainBase) {
                train = (EntityTrainBase) v;
            }
        }
        if (train == null) {
            return;
        }

        if (train.getVehicleState(TrainState.TrainStateType.Role) != TrainState.Role_Front.data) {
            player.displayClientMessage(Component.literal("ライトが無効です"), true);
            return;
        }

        boolean lightOn = TrainBeamState.isOn(train);
        if ((lightPress & 1) == 1) {
            lightOn = TrainBeamState.toggleOn(train);
            player.displayClientMessage(Component.literal(lightOn ? "ライト ON" : "ライト OFF"), true);
        }
        if ((beamPress & 1) == 1) {
            boolean high = TrainBeamState.toggleHigh(train);
            String msg = high ? "ハイビーム" : "ロービーム";
            if (!lightOn) {
                msg += "ライトOFF";
            }
            player.displayClientMessage(Component.literal(msg), true);
        }
    }
}
