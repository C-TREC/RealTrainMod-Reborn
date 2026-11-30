/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2026 Applepie and other contributors.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is part of AppleExtended, licensed under the GNU Lesser General Public License version 3
 *  * (with the Original RTM Author Exception).
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.apple.appleextended.script.api.gif;

import com.mojang.blaze3d.platform.NativeImage;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.BufferBuilder;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.DefaultVertexFormats;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GlStateManager;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.Tessellator;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.texture.DynamicTexture;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.metadata.IIOMetadataNode;
import javax.imageio.stream.ImageInputStream;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

@Environment(EnvType.CLIENT)
public class GifAnimation {
    private final List<BufferedImage> rawFrames = new ArrayList<>();
    private final List<DynamicTexture> frames = new ArrayList<>();
    private final List<Integer> delays = new ArrayList<>();
    private int totalDuration = 0;
    private boolean uploaded = false;
    private int lastFrame = -1; // port: frame drawn last (self-test)

    public GifAnimation(InputStream stream) throws IOException {
        ImageInputStream iis = ImageIO.createImageInputStream(stream);
        Iterator<ImageReader> readers = ImageIO.getImageReadersByFormatName("gif");
        if (!readers.hasNext()) throw new IOException("No GIF reader found");

        ImageReader reader = readers.next();
        reader.setInput(iis);

        int numImages = reader.getNumImages(true);

        BufferedImage masterImage = null;
        Graphics2D g2d = null;

        String prevDisposalMethod = "none";
        int prevLeft = 0, prevTop = 0, prevWidth = 0, prevHeight = 0;

        for (int i = 0; i < numImages; i++) {
            BufferedImage image = reader.read(i);

            IIOMetadata metadata = reader.getImageMetadata(i);
            String metaFormat = metadata.getNativeMetadataFormatName();
            IIOMetadataNode root = (IIOMetadataNode) metadata.getAsTree(metaFormat);

            IIOMetadataNode gce = (IIOMetadataNode) root.getElementsByTagName("GraphicControlExtension").item(0);
            String disposalMethod = "none";
            int delay = 100;

            if (gce != null) {
                disposalMethod = gce.getAttribute("disposalMethod");
                int d = Integer.parseInt(gce.getAttribute("delayTime"));
                delay = (d <= 1) ? 100 : d * 10;
            }

            int left = 0, top = 0;
            if (root.getElementsByTagName("ImageDescriptor").getLength() > 0) {
                IIOMetadataNode idNode = (IIOMetadataNode) root.getElementsByTagName("ImageDescriptor").item(0);
                left = Integer.parseInt(idNode.getAttribute("imageLeftPosition"));
                top = Integer.parseInt(idNode.getAttribute("imageTopPosition"));
            }

            if (i == 0) {
                masterImage = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
                g2d = masterImage.createGraphics();
            } else {
                if ("restoreToBackgroundColor".equals(prevDisposalMethod)) {
                    g2d.setComposite(AlphaComposite.Clear);
                    g2d.fillRect(prevLeft, prevTop, prevWidth, prevHeight);
                    g2d.setComposite(AlphaComposite.SrcOver);
                }
            }

            g2d.drawImage(image, left, top, null);

            BufferedImage frameCopy = new BufferedImage(masterImage.getWidth(), masterImage.getHeight(), BufferedImage.TYPE_INT_ARGB);
            Graphics2D copyG = frameCopy.createGraphics();
            copyG.drawImage(masterImage, 0, 0, null);
            copyG.dispose();
            rawFrames.add(frameCopy);

            this.delays.add(delay);
            this.totalDuration += delay;

            prevDisposalMethod = disposalMethod;
            prevLeft = left;
            prevTop = top;
            prevWidth = image.getWidth();
            prevHeight = image.getHeight();
        }

        if (g2d != null) {
            g2d.dispose();
        }

        reader.dispose();
        iis.close();
    }

    private void ensureUploaded() {
        if (uploaded) return;
        for (BufferedImage img : rawFrames) {
            frames.add(new DynamicTexture(toNativeImage(img))); // port: 1.12 DynamicTexture(BufferedImage)
        }
        rawFrames.clear();
        uploaded = true;
    }

    public void render(float[][] vertices) {
        if (this.totalDuration == 0 || vertices == null || vertices.length < 4) return;
        for (int i = 0; i < 4; i++) {
            if (vertices[i] == null || vertices[i].length < 3) return;
        }

        ensureUploaded();
        if (frames.isEmpty()) return;

        long relTime = System.currentTimeMillis() % this.totalDuration;
        int currentFrame = frames.size() - 1;
        long sum = 0;
        for (int i = 0; i < this.delays.size(); i++) {
            sum += this.delays.get(i);
            if (relTime < sum) {
                currentFrame = i;
                break;
            }
        }

        this.lastFrame = currentFrame; // port: for the self-test
        DynamicTexture texture = this.frames.get(currentFrame);

        GlStateManager.pushMatrix();
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(770, 771); // SRC_ALPHA, ONE_MINUS_SRC_ALPHA
        GlStateManager.disableCull();
        GlStateManager.enableAlpha();
        GlStateManager.alphaFunc(516, 0.1F);

        GlStateManager.color(1.0f, 1.0f, 1.0f, 1.0f);
        GlStateManager.bindTexture(texture.getId());

        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buf = tessellator.getBuffer();
        buf.begin(7, DefaultVertexFormats.POSITION_TEX);
        buf.pos(vertices[0][0], vertices[0][1], vertices[0][2]).tex(0.0, 0.0).endVertex();
        buf.pos(vertices[1][0], vertices[1][1], vertices[1][2]).tex(1.0, 0.0).endVertex();
        buf.pos(vertices[2][0], vertices[2][1], vertices[2][2]).tex(1.0, 1.0).endVertex();
        buf.pos(vertices[3][0], vertices[3][1], vertices[3][2]).tex(0.0, 1.0).endVertex();
        tessellator.draw();

        GlStateManager.bindTexture(0);
        GlStateManager.enableCull();
        GlStateManager.disableBlend();
        GlStateManager.enableLighting();
        GlStateManager.popMatrix();
    }

    /** port: 1.12 DynamicTexture(BufferedImage) uploaded the ARGB ints; NativeImage#setPixelRGBA takes ABGR */
    private static NativeImage toNativeImage(BufferedImage img) {
        int w = img.getWidth();
        int h = img.getHeight();
        NativeImage out = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int argb = img.getRGB(x, y);
                out.setPixelRGBA(x, y, (argb & 0xFF00FF00) | ((argb >> 16) & 0xFF) | ((argb & 0xFF) << 16));
            }
        }
        return out;
    }

    /**
     * port: frees the GPU textures (render thread). 1.12 dropped the cached animations without deleting their
     * textures; nothing draws a released animation (it is no longer in the cache).
     */
    void release() {
        for (DynamicTexture t : this.frames) {
            t.close();
        }
        this.frames.clear();
    }

    /** port (self-test): number of frames, -1 before the first draw uploaded them */
    public int getFrameCount() {
        return this.uploaded ? this.frames.size() : -1;
    }

    /** port (self-test): index of the frame drawn last, -1 before the first draw */
    public int getLastFrame() {
        return this.lastFrame;
    }

    public int getTotalDuration() {
        return this.totalDuration;
    }
}
