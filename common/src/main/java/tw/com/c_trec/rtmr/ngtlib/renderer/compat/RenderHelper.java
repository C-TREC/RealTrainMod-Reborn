package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import org.joml.Matrix3f;
import org.joml.Vector3f;

/**
 * 1.12 {@code net.minecraft.client.renderer.RenderHelper} on the legacy GL layer: GL_LIGHTING with the two 1.12
 * "standard item" lights. Like glLightfv(GL_POSITION), the light directions are fixed in eye space with the legacy
 * modelview current at the time of the call; the legacy_gl shader uses the same 0.4 ambient / 0.6 diffuse model.
 */
@Environment(EnvType.CLIENT)
public final class RenderHelper {
    private static final Vector3f LIGHT0_POS = new Vector3f(0.2F, 1.0F, -0.7F).normalize();
    private static final Vector3f LIGHT1_POS = new Vector3f(-0.2F, 1.0F, 0.7F).normalize();

    private RenderHelper() {
    }

    public static void disableStandardItemLighting() {
        GL11.glDisable(GL11.GL_LIGHTING);
        GL11.glDisable(GL11.GL_LIGHT0);
        GL11.glDisable(GL11.GL_LIGHT1);
        GL11.glDisable(GL11.GL_COLOR_MATERIAL);
    }

    public static void enableStandardItemLighting() {
        GL11.glEnable(GL11.GL_LIGHTING);
        GL11.glEnable(GL11.GL_LIGHT0);
        GL11.glEnable(GL11.GL_LIGHT1);
        GL11.glEnable(GL11.GL_COLOR_MATERIAL);
        Matrix3f rot = new Matrix3f(LegacyGL.modelView()).normal();
        Vector3f l0 = rot.transform(new Vector3f(LIGHT0_POS)).normalize();
        Vector3f l1 = rot.transform(new Vector3f(LIGHT1_POS)).normalize();
        RenderSystem.setShaderLights(l0, l1);
    }

    public static void enableGUIStandardItemLighting() {
        GL11.glPushMatrix();
        GL11.glRotatef(-30.0F, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(165.0F, 1.0F, 0.0F, 0.0F);
        enableStandardItemLighting();
        GL11.glPopMatrix();
    }
}
