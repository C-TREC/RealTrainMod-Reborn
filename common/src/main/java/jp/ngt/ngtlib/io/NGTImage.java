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

package jp.ngt.ngtlib.io;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;

import java.awt.*;
import java.awt.image.BufferedImage;

public final class NGTImage {
    public static int[] getARGBFromInt(int par1) {
        int a = par1 >> 24;
        int r = (par1 >> 16) & 0xFF;
        int g = (par1 >> 8) & 0xFF;
        int b = par1 & 0xFF;
        return new int[]{a, r, g, b};
    }

    public static int getIntFromARGB(int a, int r, int g, int b) {
        return a << 24 | r << 16 | g << 8 | b;
    }

    /**
     * 明度
     */
    public static int getColorValue(int par1) {
        int[] argb = getARGBFromInt(par1);
        int value = 0;
        for (int i = 1; i < argb.length; ++i) {
            if (value < argb[i]) {
                value = argb[i];
            }
        }
        return value;
    }

    /**
     * 補色
     */
    public static int getComplementaryColor(int par1) {
        int[] argb = getARGBFromInt(par1);
        int max = 0;
        int min = 255;
        for (int i = 1; i < argb.length; ++i) {
            if (max < argb[i]) {
                max = argb[i];
            }

            if (min > argb[i]) {
                min = argb[i];
            }
        }

        int i0 = max + min;
        return getIntFromARGB(argb[0], i0 - argb[1], i0 - argb[2], i0 - argb[3]);
    }

    public static class Thumbnail {
        private final BufferedImage image;
        private final int glID;

        public Thumbnail(BufferedImage source, int width, int height) {
            BufferedImage thumb = new BufferedImage(width, height, source.getType());
            Graphics2D g2d = thumb.createGraphics();
            g2d.setRenderingHint(RenderingHints.KEY_ALPHA_INTERPOLATION, RenderingHints.VALUE_ALPHA_INTERPOLATION_QUALITY);
            g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2d.setRenderingHint(RenderingHints.KEY_COLOR_RENDERING, RenderingHints.VALUE_COLOR_RENDER_QUALITY);
            g2d.setRenderingHint(RenderingHints.KEY_DITHERING, RenderingHints.VALUE_DITHER_ENABLE);
            g2d.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2d.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            g2d.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_NORMALIZE);
            g2d.drawImage(source, 0, 0, width, height, null);

            this.image = thumb;
            this.glID = TextureUtil.generateTextureId();
            // port: 1.12.2 TextureUtil.uploadTextureImage(id, img) = allocate (mip level 0) + upload
            // with blur=false (GL_NEAREST) and clamp=false (GL_REPEAT). Same via NativeImage on 1.20.4.
            TextureUtil.prepareImage(this.glID, width, height);
            try (NativeImage nativeImage = new NativeImage(width, height, false)) {
                for (int y = 0; y < height; ++y) {
                    for (int x = 0; x < width; ++x) {
                        int argb = thumb.getRGB(x, y);
                        //NativeImage#setPixelRGBA takes ABGR
                        int abgr = (argb & 0xFF00FF00) | ((argb >> 16) & 0xFF) | ((argb & 0xFF) << 16);
                        nativeImage.setPixelRGBA(x, y, abgr);
                    }
                }
                nativeImage.upload(0, 0, 0, 0, 0, width, height, false, false, false, false);
            }
        }

        public void bindTexture() {
            // port: through the legacy GL state (LegacyGL), which the NGTTessellator draws with; a raw GL bind was ignored
            // (the thumbnail was drawn with the previously bound GUI texture)
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, this.glID);
        }

        public void deleteTexture() {
            tw.com.c_trec.rtmr.render.gpu.GpuTextures.delete(this.glID);
        }
    }
}