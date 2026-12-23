package tw.com.c_trec.rtmr.compat.script.shim;

import com.mojang.blaze3d.systems.RenderSystem;
import jp.ngt.ngtlib.io.ScriptUtil;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;

/**
 * Forge's weather renderer hook (1.12 EntityRenderer#renderRainSnow): when a script set an IRenderHandler as the
 * weather renderer of the client world (LegacyWorldProvider#setWeatherRenderer), it draws rain and snow and vanilla
 * does not (LevelRendererWeatherMixin, at the start of LevelRenderer#renderSnowAndRain, where Forge asked).
 * <p>
 * It draws through LegacyGL with the 1.12 modelview (camera rotation and the camera's offset from the view entity: the
 * script offsets by that entity's position itself) and the 1.12 state of the weather pass: depth test on, no depth writes, culling and alpha test on,
 * blending off, lighting and the lightmap off until the script turns them on. A handler that throws is reported once
 * and removed (vanilla rain and snow again), the game goes on.
 */
@Environment(EnvType.CLIENT)
public final class LegacyWeatherRender {
    private LegacyWeatherRender() {
    }

    /** draws the weather with the script's renderer of the client world; false = none set (vanilla draws it) */
    public static boolean render(float partialTicks) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (!(LegacyWorldProvider.weatherRenderer(level) instanceof LegacyRenderHandler handler)) return false;
        // 1.12: the script offsets by the interpolated position of the view entity (its feet); the GL modelview held the
        // camera's offset from there (the eye height, third person distance). 1.20: rotation only, at the camera
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        Entity view = mc.getCameraEntity();
        Matrix4f base = new Matrix4f(RenderSystem.getModelViewMatrix());
        if (view != null) {
            base.translate((float) (Mth.lerp(partialTicks, view.xOld, view.getX()) - cam.x),
                    (float) (Mth.lerp(partialTicks, view.yOld, view.getY()) - cam.y),
                    (float) (Mth.lerp(partialTicks, view.zOld, view.getZ()) - cam.z));
        }
        LegacyGL.begin(base);
        try {
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
            GL11.glEnable(GL11.GL_CULL_FACE);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glDisable(GL11.GL_LIGHTING);
            LegacyGL.setLightmapEnabled(false);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            handler.render(partialTicks, level, mc);
            return true;
        } catch (Throwable e) {
            // a pack's weather renderer never crashes the game: reported once and taken out
            if (e instanceof VirtualMachineError vme && !(e instanceof StackOverflowError)) throw vme;
            ScriptUtil.reportError("weather renderer (IRenderHandler) " + handler.getClass().getName(), "render", e);
            LegacyWorldProvider.removeWeatherRenderer(level, handler);
            return false;
        } finally {
            LegacyGL.end();
            LegacyGL.restoreVanillaState();
        }
    }
}
