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

package jp.ngt.rtm.util;

import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/**
 * 1.12 RenderUtil. The custom lights are the fixed-function GL_LIGHT4..7 point lights of 1.12; LegacyGL tracks their
 * enable state / eye-space position / specular colour and the legacy_gl shader evaluates them per vertex with the same
 * light and material values (diffuse 0.7, ambient 0.2, gold specular, shininess 51.2; GL_COLOR_MATERIAL supplies
 * ambient / diffuse). GL_LIGHT0/1 (the MC lights) are switched off while a custom light is on, as in 1.12.
 */
@Environment(EnvType.CLIENT)
public final class RenderUtil {
    private static float[] COLOR_BUF = {0.0F, 0.0F, 0.0F};
    /** dev test only (-PrtmGapstest): draw as before the port of the custom lights (no point lights) */
    public static boolean testDisablePointLights;

    /**
     * id:0~3
     * r:-1でランダム
     */
    public static void enableCustomLighting(int id, float x, float y, float z, float r, float g, float b) {
        int light = getLight(id);
        if (light < 0 || testDisablePointLights) {
            return;
        }

        GL11.glDisable(GL11.GL_LIGHT0);//上からの光
        GL11.glDisable(GL11.GL_LIGHT1);

        if (r < 0.0F) {
            float hue = (float) (((int) ((double) ((System.currentTimeMillis() / 50) % 24000) * 15.0D)) % 360) / 360.0F;
            float[] buf = convertHueToRGB(hue);
            r = buf[0];
            g = buf[1];
            b = buf[2];
        }

        GL11.glEnable(light);
        // 1.12: glLight GL_POSITION (x, y, z, 1), GL_SPECULAR (r, g, b, 1), GL_DIFFUSE 0.7, GL_AMBIENT 0.2 and the
        //  glMaterial values (see class comment)
        LegacyGL.pointLight(id, x, y, z, r, g, b);
    }

    public static void disableCustomLighting(int id) {
        int light = getLight(id);
        if (light < 0) {
            return;
        }
        GL11.glDisable(light);

        GL11.glEnable(GL11.GL_LIGHT0);
        GL11.glEnable(GL11.GL_LIGHT1);
    }

    private static int getLight(int id) {
        switch (id) {
            case 0:
                return GL11.GL_LIGHT4;
            case 1:
                return GL11.GL_LIGHT5;
            case 2:
                return GL11.GL_LIGHT6;
            case 3:
                return GL11.GL_LIGHT7;
        }
        return -1;
    }

    /**
     * @param hue 0.0~1.0
     *
     */
    public static float[] convertHueToRGB(float hue) {
        int huei = (int) (hue * 360.0F);
        float r = 0.0F;
        float g = 0.0F;
        float b = 0.0F;
        switch (huei / 60) {
            case 0:
                r = 1.0F;
                g = ((float) (huei) / 60.0F);
                b = 0.0F;
                break;
            case 1:
                r = ((float) (120 - huei) / 60.0F);
                g = 1.0F;
                b = 0.0F;
                break;
            case 2:
                r = 0.0F;
                g = 1.0F;
                b = ((float) (120 - huei) / 60.0F);
                break;
            case 3:
                r = 0.0F;
                g = ((float) (240 - huei) / 60.0F);
                b = 1.0F;
                break;
            case 4:
                r = ((float) (huei - 240) / 60.0F);
                g = 0.0F;
                b = 1.0F;
                break;
            case 5:
                r = 1.0F;
                g = 0.0F;
                b = ((float) (360 - huei) / 60.0F);
                break;
        }
        COLOR_BUF[0] = r;
        COLOR_BUF[1] = g;
        COLOR_BUF[2] = b;
        return COLOR_BUF;
    }
}
