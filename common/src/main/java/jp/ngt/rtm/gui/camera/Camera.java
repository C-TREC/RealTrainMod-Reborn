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

package jp.ngt.rtm.gui.camera;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import jp.ngt.ngtlib.io.NGTFileLoader;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.util.ColorUtil;
import tw.com.c_trec.rtmr.compat.gui.FontRenderer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL43;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;

/**
 * Screenshot camera (item held in the main hand, first person = view mode 4): zoom, "sensitivity" (the previous
 * frame blended over the screen) and depth of field.
 * <p>
 * port: 1.12 used legacy GLSL (gl_TexCoord, ftransform, ARB shader objects) and fixed-function quads; 1.20 runs a
 * core profile, so the two passes are drawn as full-screen quads with GLSL 150 programs (the same maths as
 * assets/rtm/shaders/dof.fsh, which stays in the jar for reference). GL bindings go through GlStateManager so the
 * vanilla state cache stays valid. Everything else (depth read-back and its curve, gaussian weights, 8 depth slices,
 * 2 passes, blending) is the 1.12 algorithm.
 */
@Environment(EnvType.CLIENT)
public final class Camera {
    public static final Camera INSTANCE = new Camera();

    private static final int DELAY = 10;
    private static final int GAUS_MAX = 24;
    private static final int DEPTH_SPLIT = 8;
    /**
     * ぼかし強度
     */
    private static final float GAUS_COEF = 20.0F;
    /**
     * 目の前のブロックの深度が約0.8
     */
    private static final float MIN_DEPTH = 0.75F;
    private final float[] gaussianWeights = new float[GAUS_MAX];
    private final FloatBuffer gaussianWeightsBuf = BufferUtils.createFloatBuffer(GAUS_MAX);

    private static final String VSH = "#version 150\n"
            + "in vec2 Position;\n"
            + "in vec2 UV0;\n"
            + "out vec2 texCoord;\n"
            + "void main() { texCoord = UV0; gl_Position = vec4(Position, 0.0, 1.0); }\n";

    /** 1.12 dof.fsh */
    private static final String DOF_FSH = "#version 150\n"
            + "#define RANGE 24\n"
            + "const int rng2 = RANGE - 1;\n"
            + "uniform sampler2D texture0, texture1;\n"
            + "uniform float width, height;\n"
            + "uniform float weight[RANGE];\n"
            + "uniform int pass;\n"
            + "uniform float threshold;\n"
            + "in vec2 texCoord;\n"
            + "out vec4 fragColor;\n"
            + "vec4 getColor(float x, float y) {\n"
            + "  vec2 pos = vec2(x, y);\n"
            + "  vec4 depth = texture(texture1, pos);\n"
            + "  return ((pass == 0) ? ((depth.g <= threshold) ? vec4(texture(texture0, pos).rgb, 1.0) : vec4(0.0)) : texture(texture0, pos));\n"
            + "}\n"
            + "void main() {\n"
            + "  vec4 destColor = vec4(0.0);\n"
            + "  float wFrag = 1.0 / width;\n"
            + "  float hFrag = 1.0 / height;\n"
            + "  for (int i = -rng2; i <= rng2; ++i) {\n"
            + "    float x = texCoord.x + ((pass == 0) ? (float(i) * wFrag) : 0.0);\n"
            + "    float y = texCoord.y + ((pass == 1) ? (float(i) * hFrag) : 0.0);\n"
            + "    destColor += (getColor(x, y) * weight[abs(i)]);\n"
            + "  }\n"
            + "  fragColor = destColor;\n"
            + "}\n";

    /** 1.12 fixed-function textured quad with glColor */
    private static final String BLIT_FSH = "#version 150\n"
            + "uniform sampler2D texture0;\n"
            + "uniform vec4 color;\n"
            + "in vec2 texCoord;\n"
            + "out vec4 fragColor;\n"
            + "void main() { fragColor = texture(texture0, texCoord) * color; }\n";

    /**
     * ガウスぼかし用FBO(横, 縦+合計, 深度)
     */
    private final int[] gaussianFBO = {-1, -1, -1};
    /**
     * ガウスぼかし用テクスチャ(横, 縦+合計, 深度)
     */
    private final int[] gaussianTex = {-1, -1, -1};
    /**
     * MC画面のコピー(モーションブラー用, DOF用)
     */
    private final int[] mcScreenTex = {-1, -1};
    private int dofShader = -1;
    private int blitShader = -1;
    private int vao = -1;
    private int vbo = -1;
    private FloatBuffer depthBuffer;
    private IntBuffer depthColorBuffer;
    private int texW;
    private int texH;

    private boolean isActive;
    private boolean mcTexRendered;

    private float scale = 1.0F;
    private float sensitivity = 1.0F;
    private float focus = 0.5F;
    /**
     * 0:none, 1:auto, 2:manual
     */
    private int focusMode;

    private float fovModification = 1.0F;
    private float frameBufU = 1.0F;
    private float frameBufV = 1.0F;
    private int tickCount;
    private boolean glCreated;

    private Camera() {
    }

    /** 1.12 constructor (GL objects; port: created on first use on the render thread) */
    private void createGlObjects() {
        if (this.glCreated) {
            return;
        }
        this.glCreated = true;
        for (int i = 0; i < this.gaussianFBO.length; ++i) {
            this.gaussianFBO[i] = GlStateManager.glGenFramebuffers();
            this.gaussianTex[i] = GlStateManager._genTexture();
        }

        for (int i = 0; i < 2; ++i) {
            this.mcScreenTex[i] = GlStateManager._genTexture();
        }

        this.vao = GL30.glGenVertexArrays();
        this.vbo = GL15.glGenBuffers();
    }

    private void init(int w, int h) {
        this.createGlObjects();
        this.texW = w;
        this.texH = h;
        for (int i = 0; i < this.gaussianFBO.length; ++i) {
            this.initTexture(this.gaussianTex[i], w, h);

            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, this.gaussianFBO[i]);
            GlStateManager._glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, this.gaussianTex[i], 0);
        }
        Minecraft.getInstance().getMainRenderTarget().bindWrite(false);

        for (int i = 0; i < 2; ++i) {
            this.initTexture(this.mcScreenTex[i], w, h);
        }

        if (this.dofShader < 0) {
            this.dofShader = createProgram(VSH, DOF_FSH);
            this.blitShader = createProgram(VSH, BLIT_FSH);
        }

        if (this.depthBuffer == null || this.depthBuffer.capacity() < w * h) {
            this.depthBuffer = BufferUtils.createFloatBuffer(w * h);
            this.depthColorBuffer = BufferUtils.createIntBuffer(w * h);
        }
    }

    private static int createProgram(String vsh, String fsh) {
        int program = GlStateManager.glCreateProgram();
        int v = compile(GL20.GL_VERTEX_SHADER, vsh);
        int f = compile(GL20.GL_FRAGMENT_SHADER, fsh);
        if (v <= 0 || f <= 0) {
            return -1;
        }
        GlStateManager.glAttachShader(program, v);
        GlStateManager.glAttachShader(program, f);
        GL20.glBindAttribLocation(program, 0, "Position");
        GL20.glBindAttribLocation(program, 1, "UV0");
        GlStateManager.glLinkProgram(program);
        if (GlStateManager.glGetProgrami(program, GL20.GL_LINK_STATUS) == 0) {
            NGTLog.debug("[Camera] shader link error: " + GlStateManager.glGetProgramInfoLog(program, 32768));
            return -1;
        }
        return program;
    }

    private static int compile(int type, String src) {
        int shader = GlStateManager.glCreateShader(type);
        GlStateManager.glShaderSource(shader, java.util.List.of(src));
        GlStateManager.glCompileShader(shader);
        if (GlStateManager.glGetShaderi(shader, GL20.GL_COMPILE_STATUS) == 0) {
            NGTLog.debug("[Camera] shader compile error: " + GlStateManager.glGetShaderInfoLog(shader, 32768));
            return -1;
        }
        return shader;
    }

    private void initTexture(int texture, int w, int h) {
        GlStateManager._bindTexture(texture);
        GlStateManager._texImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (IntBuffer) null);
        // 1.12 GL_CLAMP (removed in core profiles; with GL_NEAREST it samples the edge texel = CLAMP_TO_EDGE)
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        GlStateManager._bindTexture(0);
    }

    //runGameLoop
    // entityRenderer.updateCameraAndRender
    //  renderWorld
    //  mc.ingameGUI.renderGameOverlay
    //   ココ
    //   renderHelmet
    public void onRenderGameOverlayPre() {
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL.onExternalGl(); // port: raw GL after the pending batched legacy draws
        if (!this.isActive) {
            return;
        }

        if (this.sensitivity < 1.0F) {
            if (this.sensitivity < 1.0F) {
                if (this.tickCount >= DELAY) {
                    this.tickCount = 0;
                    this.copyScreenBuf(0);
                }
                ++this.tickCount;
            }
        }
    }

    /** 1.12 RenderWorldLastEvent (end of the world pass, before the hand) */
    public void onRenderWorldPost() {
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL.onExternalGl(); // port: raw GL after the pending batched legacy draws
        if (!this.isActive) {
            return;
        }

        if (this.focusMode > 0) {
            this.copyDepthBuffer();
            this.copyScreenBuf(1);
        }
    }

    private void copyScreenBuf(int texId) {
        RenderTarget fb = Minecraft.getInstance().getMainRenderTarget();
        int w = fb.width;
        int h = fb.height;
        if (w != this.texW || h != this.texH) {
            return;// port: resized while active (1.12 copied with the old size: GL error); re-initialised by render()
        }
        this.mcTexRendered = true;

        GL43.glCopyImageSubData(fb.getColorTextureId(), GL11.GL_TEXTURE_2D, 0, 0, 0, 0,
                this.mcScreenTex[texId], GL11.GL_TEXTURE_2D, 0, 0, 0, 0, w, h, 1);

        // 1.20 render targets have no power-of-two padding
        this.frameBufU = 1.0F;
        this.frameBufV = 1.0F;
    }

    private void copyDepthBuffer() {
        RenderTarget fb = Minecraft.getInstance().getMainRenderTarget();
        int w = fb.width;
        int h = fb.height;
        if (w != this.texW || h != this.texH) {
            return;
        }
        this.depthBuffer.clear();
        fb.bindWrite(false);
        GL11.glReadPixels(0, 0, w, h, GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, this.depthBuffer);
        fb.bindWrite(false);
        this.depthColorBuffer.clear();
        for (int i = 0; i < w * h; ++i) {
            float depth = this.depthBuffer.get(i);
            this.depthColorBuffer.put(this.depth2Color(depth));
        }
        this.depthColorBuffer.flip();
        GlStateManager._bindTexture(this.gaussianTex[2]);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
        GL11.glTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, w, h, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, this.depthColorBuffer);
        GlStateManager._bindTexture(0);

        if (this.focusMode == 1) {
            int index = (h / 2) * w + (w / 2);
            int g = ColorUtil.getG(this.depthColorBuffer.get(index));
            this.focus = (float) g / 255.0F;
        }
    }

    private int depth2Color(float depth) {
        int c0 = (int) (this.fixDepth(depth) * 255.0F);
        return ColorUtil.encode(c0, c0, c0);
    }

    /**
     * デフォルトの深度値は1.0寄りなので補正
     */
    private float fixDepth(float depth) {
        if (depth >= MIN_DEPTH) {
            double d0 = (depth - MIN_DEPTH) / (1.0F - MIN_DEPTH);
            if (d0 >= 1.0D) {
                return 1.0F;
            }
            d0 *= d0;//^2
            d0 *= d0;//^4
            d0 *= d0;//^8
            return (float) (-Math.sqrt(1 - d0) + 1);//円弧のx^2をx^8にしたもの
        } else {
            return 0.0F;
        }
    }

    public void off() {
        if (this.isActive) {
            this.isActive = false;
            this.mcTexRendered = false;
            this.tickCount = 0;
        }
    }

    /** 1.12 RenderGameOverlayEvent.Pre(HELMET) while the camera is the view mode */
    public void render(Minecraft mc, int guiW, int guiH) {
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL.onExternalGl(); // port: raw GL after the pending batched legacy draws
        RenderTarget fb = mc.getMainRenderTarget();
        int w = fb.width;
        int h = fb.height;

        if (!this.isActive || w != this.texW || h != this.texH) {
            this.isActive = true;
            this.mcTexRendered = false;
            this.init(w, h);
        }

        RenderSystem.disableDepthTest();

        if (this.sensitivity < 1.0F) {
            this.renderDelayFrame(mc, guiW, guiH);
        }

        if (this.focusMode > 0 && this.dofShader > 0) {
            this.checkScreenshot(w, h, "ss_depth");
            this.renderDOF(mc, guiW, guiH);
        }

        RenderSystem.enableDepthTest();

        this.updateKeyState();

        this.renderText(mc, guiW, guiH);
    }

    private void renderDelayFrame(Minecraft mc, int guiW, int guiH) {
        if (!this.mcTexRendered) {
            return;
        }

        //前回画面を透過して描画
        int alpha = (int) (255.0F * (1.0F - this.sensitivity));
        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
        GlStateManager._bindTexture(this.mcScreenTex[0]);
        this.renderBuffer(alpha);
    }

    private void renderDOF(Minecraft mc, int guiW, int guiH) {
        if (!this.mcTexRendered) {
            return;
        }

        int prog = this.dofShader;
        GlStateManager._glUseProgram(prog);
        GL20.glUniform1i(GL20.glGetUniformLocation(prog, "texture0"), 0);
        GL20.glUniform1i(GL20.glGetUniformLocation(prog, "texture1"), 1);
        GL20.glUniform1f(GL20.glGetUniformLocation(prog, "width"), guiW);
        GL20.glUniform1f(GL20.glGetUniformLocation(prog, "height"), guiH);

        RenderSystem.activeTexture(GL13.GL_TEXTURE1);
        GlStateManager._bindTexture(this.gaussianTex[2]);//深度用テクスチャ(不変なのでここでバインド)

        for (int frame = DEPTH_SPLIT; frame > 0; --frame)//奥から描画する
        {
            float blurThreshold = (float) frame / (float) DEPTH_SPLIT;//背景描画のためmax1.0
            double blurStrMax = (double) GAUS_MAX * ((double) mc.getWindow().getWidth() / 1500.0D);
            if (blurStrMax > GAUS_MAX) {
                blurStrMax = GAUS_MAX;
            }
            float focusDif = Math.abs(blurThreshold - this.focus);
            int range = (int) Math.floor(NGTMath.sigmoid(focusDif * 2.0D, 7.0D) * blurStrMax);//深度によってぼかし範囲変える
            this.calcGaussian(range);

            GL20.glUniform1f(GL20.glGetUniformLocation(prog, "threshold"), blurThreshold);
            this.gaussianWeightsBuf.rewind();
            GL20.glUniform1fv(GL20.glGetUniformLocation(prog, "weight"), this.gaussianWeightsBuf);

            for (int pass = 0; pass < 2; ++pass) {
                GL20.glUniform1i(GL20.glGetUniformLocation(prog, "pass"), pass);
                GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, this.gaussianFBO[pass]);
                RenderSystem.activeTexture(GL13.GL_TEXTURE0);
                switch (pass) {
                    case 0:
                        GlStateManager._bindTexture(this.mcScreenTex[1]);//pass1:MC→横ぼかし
                        break;
                    case 1:
                        GlStateManager._bindTexture(this.gaussianTex[0]);//pass2:横→縦ぼかし+合成
                        break;
                }
                this.drawQuad(-1);
            }
        }

        mc.getMainRenderTarget().bindWrite(false);//MCのFBOに戻す(ビューポート初期化なし)

        GlStateManager._glUseProgram(0);
        RenderSystem.activeTexture(GL13.GL_TEXTURE1);
        GlStateManager._bindTexture(0);

        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
        GlStateManager._bindTexture(this.gaussianTex[1]);
        this.renderBuffer(0xFF);
    }

    private int calcGaussian(int range) {
        range = NGTMath.clamp(range, 0, GAUS_MAX);
        float[] weight = this.gaussianWeights;
        if (range <= 0)//ぼかしなし
        {
            for (int i = 0; i < weight.length; i++) {
                weight[i] = (i == 0) ? 1.0F : 0.0F;
            }
            // 1.12 returned here without refilling the uniform buffer (the previous slice's weights were sent)
            return 0;
        }

        int maxIndex = 0;
        double total = 0.0D;
        double variance = GAUS_COEF * ((double) (range * range) / (double) (GAUS_MAX * GAUS_MAX));//大きいほど扁平
        for (int i = 0; i < weight.length; i++) {
            double r = 1.0D + 2.0D * i;
            double w = Math.exp(-0.5D * (r * r) / variance);
            if (w < (1.0D / 255.0D))//8bitの分解能未満
            {
                maxIndex = i - 1;
                break;
            }

            weight[i] = (float) w;
            if (i > 0) {
                w *= 2.0D;//正負両側の分を積算
            }
            total += w;
        }

        this.gaussianWeightsBuf.clear();
        for (int i = 0; i < weight.length; i++) {
            if (i > maxIndex) {
                weight[i] = 0.0F;
            }
            weight[i] /= total;//積分値を1.0にする
            this.gaussianWeightsBuf.put(weight[i]);
        }
        this.gaussianWeightsBuf.flip();
        return maxIndex;
    }

    /** 1.12 renderBuffer: a full-screen textured quad, glColor(1, 1, 1, alpha / 255) */
    private void renderBuffer(int alpha) {
        GlStateManager._glUseProgram(this.blitShader);
        GL20.glUniform1i(GL20.glGetUniformLocation(this.blitShader, "texture0"), 0);
        float a = alpha > 0 ? (float) alpha / 255.0F : 1.0F;
        GL20.glUniform4f(GL20.glGetUniformLocation(this.blitShader, "color"), 1.0F, 1.0F, 1.0F, a);
        this.drawQuad(alpha);
        GlStateManager._glUseProgram(0);
    }

    private void drawQuad(int alpha) {
        //GL11.glDisable(GL11.GL_DEPTH_TEST);
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);//FBOにはα値が含まれてるので、それは無視する

        float u = this.frameBufU;
        float v = this.frameBufV;
        float[] data = {
                -1.0F, -1.0F, 0.0F, 0.0F,
                1.0F, -1.0F, u, 0.0F,
                -1.0F, 1.0F, 0.0F, v,
                1.0F, 1.0F, u, v};
        GL30.glBindVertexArray(this.vao);
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, this.vbo);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, data, GL15.GL_STREAM_DRAW);
        GL20.glEnableVertexAttribArray(0);
        GL20.glVertexAttribPointer(0, 2, GL11.GL_FLOAT, false, 16, 0L);
        GL20.glEnableVertexAttribArray(1);
        GL20.glVertexAttribPointer(1, 2, GL11.GL_FLOAT, false, 16, 8L);
        GL11.glDrawArrays(GL11.GL_TRIANGLE_STRIP, 0, 4);
        GL30.glBindVertexArray(0);
        GlStateManager._glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
        BufferUploader.invalidate();

        RenderSystem.depthMask(true);
        //GL11.glEnable(GL11.GL_DEPTH_TEST);
    }

    private void renderText(Minecraft mc, int guiW, int guiH) {
        int x = 5;
        int y = 5;
        int fontH = 10;
        int color = 0x00FF10;
        String focusStatus;
        switch (this.focusMode) {
            case 0:
                focusStatus = "NONE";
                break;
            case 1:
                focusStatus = String.format("AUTO(%.3f)", this.focus);
                break;
            case 2:
                focusStatus = String.format("%.3f", this.focus);
                break;
            default:
                focusStatus = "err";
        }
        FontRenderer fontRenderer = FontRenderer.get();
        String s = String.format("x%.1f S:%d%% F:%s", this.scale, (int) (this.sensitivity * 100.0F), focusStatus);
        fontRenderer.drawStringWithShadow(s, x, y, color);
        y += fontH;
        fontRenderer.drawStringWithShadow(
                String.format("Zoom:[%c][%c]", CameraKey.ZOOM_OUT.chara, CameraKey.ZOOM_IN.chara), x, y, color);
        y += fontH;
        fontRenderer.drawStringWithShadow(
                String.format("Sensitivity:[%c][%c]", CameraKey.SENSIT_DOWN.chara, CameraKey.SENSIT_UP.chara), x, y, color);
        y += fontH;
        fontRenderer.drawStringWithShadow(
                String.format("Focus:[%c][%c] [%c]", CameraKey.FOCUS_OUT.chara, CameraKey.FOCUS_IN.chara, CameraKey.FOCUS_MODE.chara), x, y, color);
    }

    private void updateKeyState() {
        this.scale = CameraKeySet.ZOOM.updateValue(this.scale);
        float defaultFov = Minecraft.getInstance().options.fov().get().floatValue();
        double d0 = Math.tan(NGTMath.toRadians(defaultFov * 0.5F)) / this.scale;
        float fov = (float) (NGTMath.toDegrees(Math.atan(d0) * 2.0D));//scale=tan(defFov/2)/tan(newFov/2)
        this.fovModification = fov / defaultFov;

        this.sensitivity = CameraKeySet.SENSITIVITY.updateValue(this.sensitivity);

        if (this.focusMode == 2) {
            this.focus = CameraKeySet.FOCUS.updateValue(this.focus);//フォーカス手動変更
        }

        if (CameraKey.FOCUS_MODE.isPressed()) {
            this.focusMode = (this.focusMode + 1) % 3;
        }
    }

    public float getFov() {
        return this.fovModification;
    }

    //DEBUG////////////////////////////////////////////////////////////////////////////////////////////////////////

    private void checkScreenshot(int w, int h, String fileName) {
        if (CameraKey.DEBUG.isPressed()) {
            try {
                BufferedImage image = this.getDepthBufT(w, h);
                File file = new File(NGTFileLoader.getModsDir().get(0), fileName + ".png");
                ImageIO.write(image, "png", file);
                NGTLog.showChatMessage("save:%s", file.getAbsolutePath());
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }

    private BufferedImage getDepthBufT(int w, int h) {
        IntBuffer buf = BufferUtils.createIntBuffer(w * h);
        GlStateManager._bindTexture(this.gaussianTex[2]);
        GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buf);
        GlStateManager._bindTexture(0);
        BufferedImage image = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < buf.capacity(); ++i) {
            int color = buf.get(i);
            image.getRaster().getDataBuffer().setElem(i, color);
        }
        return image;
    }
}
