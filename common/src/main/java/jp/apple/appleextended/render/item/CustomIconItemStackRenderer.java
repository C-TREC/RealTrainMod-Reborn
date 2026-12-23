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

package jp.apple.appleextended.render.item;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.item.ItemWithModel;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import tw.com.c_trec.rtmr.platform.client.RtmClientPlatform;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Draws a model-pack item's {@code customIconTexture} (ModelConfig) like a vanilla generated item: the 16x16 square
 * extruded 1/16 thick with a side face on every pixel edge next to a transparent pixel (front at z 8.5/16, back at
 * 7.5/16, as ItemModelGenerator builds item/generated models), for stacks whose baked model was swapped for the
 * built-in one by {@link CustomIconModelHandler} (which keeps the item's own held / dropped / framed transforms).
 * 1.7.10: a custom icon was held, dropped and framed like any item (extruded, the normal held angle); the port first
 * drew a flat quad in a model without transforms, i.e. held flat to the screen like a shield.
 */
@Environment(EnvType.CLIENT)
public class CustomIconItemStackRenderer implements RtmClientPlatform.DynamicItemRenderer {
    public static final CustomIconItemStackRenderer INSTANCE = new CustomIconItemStackRenderer();

    private static final float FRONT = 8.5F / 16.0F;
    private static final float BACK = 7.5F / 16.0F;
    /** side faces per icon texture */
    private final Map<ResourceLocation, Shape> shapes = new HashMap<>();

    @Override
    public void render(ItemStack stack, ItemDisplayContext mode, PoseStack matrices, MultiBufferSource vertexConsumers, int light, int overlay) {
        if (!(stack.getItem() instanceof ItemWithModel)) {
            return;
        }
        ResourceLocation tex = ((ItemWithModel<?>) stack.getItem()).getCustomIconTexture(stack);
        if (tex == null) {
            return;
        }
        tex = tw.com.c_trec.rtmr.compat.pack.PackPaths.toMinecraftTexture(tex);

        VertexConsumer buffer = vertexConsumers.getBuffer(RenderType.entityTranslucentCull(tex));
        Matrix4f m = matrices.last().pose();
        Matrix3f n = matrices.last().normal();
        // front (+z) and back (-z): the whole texture
        quad(buffer, m, n, light, 0.0F, 0.0F, 1.0F,
                0, 0, FRONT, 0, 1, 1, 0, FRONT, 1, 1, 1, 1, FRONT, 1, 0, 0, 1, FRONT, 0, 0);
        quad(buffer, m, n, light, 0.0F, 0.0F, -1.0F,
                0, 1, BACK, 0, 0, 1, 1, BACK, 1, 0, 1, 0, BACK, 1, 1, 0, 0, BACK, 0, 1);
        // the side faces: invisible in the GUI (orthographic, seen edge-on), as for vanilla items
        if (mode == ItemDisplayContext.GUI) {
            return;
        }
        float[] q = shape(tex).sides;
        for (int i = 0; i < q.length; i += Shape.STRIDE) {
            quad(buffer, m, n, light, q[i], q[i + 1], q[i + 2],
                    q[i + 3], q[i + 4], q[i + 5], q[i + 6], q[i + 7],
                    q[i + 8], q[i + 9], q[i + 10], q[i + 11], q[i + 12],
                    q[i + 13], q[i + 14], q[i + 15], q[i + 16], q[i + 17],
                    q[i + 18], q[i + 19], q[i + 20], q[i + 21], q[i + 22]);
        }
    }

    private static void quad(VertexConsumer b, Matrix4f m, Matrix3f n, int light, float nx, float ny, float nz,
                             float x0, float y0, float z0, float u0, float v0, float x1, float y1, float z1, float u1, float v1,
                             float x2, float y2, float z2, float u2, float v2, float x3, float y3, float z3, float u3, float v3) {
        vertex(b, m, n, light, nx, ny, nz, x0, y0, z0, u0, v0);
        vertex(b, m, n, light, nx, ny, nz, x1, y1, z1, u1, v1);
        vertex(b, m, n, light, nx, ny, nz, x2, y2, z2, u2, v2);
        vertex(b, m, n, light, nx, ny, nz, x3, y3, z3, u3, v3);
    }

    private static void vertex(VertexConsumer b, Matrix4f m, Matrix3f n, int light, float nx, float ny, float nz, float x, float y, float z, float u, float v) {
        b.vertex(m, x, y, z).color(255, 255, 255, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(light).normal(n, nx, ny, nz).endVertex();
    }

    /** the side faces of {@code tex}, rebuilt when the texture object changes (resource reload, pack reload) */
    private Shape shape(ResourceLocation tex) {
        AbstractTexture current = Minecraft.getInstance().getTextureManager().getTexture(tex);
        Shape s = this.shapes.get(tex);
        if (s == null || s.texture != current) {
            s = new Shape(current, sides(tex));
            this.shapes.put(tex, s);
        }
        return s;
    }

    /**
     * one side face on every edge between an opaque pixel (alpha != 0) and a transparent one or the border, with
     * the UVs of that pixel (ItemModelGenerator: the same faces, per pixel instead of merged runs)
     */
    private static float[] sides(ResourceLocation tex) {
        NativeImage img = read(tex);
        if (img == null) {
            return new float[0];
        }
        try {
            int w = img.getWidth();
            int h = img.getHeight();
            float[] out = new float[64 * Shape.STRIDE];
            int count = 0;
            for (int py = 0; py < h; ++py) {
                for (int px = 0; px < w; ++px) {
                    if (transparent(img, px, py)) continue;
                    float x0 = px / (float) w, x1 = (px + 1) / (float) w;
                    float y1 = 1.0F - py / (float) h, y0 = 1.0F - (py + 1) / (float) h;
                    float u0 = px / (float) w, u1 = (px + 1) / (float) w;
                    float v0 = py / (float) h, v1 = (py + 1) / (float) h;
                    if (transparent(img, px - 1, py)) { // west (-x)
                        out = grow(out, count);
                        put(out, count++, -1, 0, 0,
                                x0, y0, BACK, u0, v1, x0, y0, FRONT, u1, v1, x0, y1, FRONT, u1, v0, x0, y1, BACK, u0, v0);
                    }
                    if (transparent(img, px + 1, py)) { // east (+x)
                        out = grow(out, count);
                        put(out, count++, 1, 0, 0,
                                x1, y0, FRONT, u0, v1, x1, y0, BACK, u1, v1, x1, y1, BACK, u1, v0, x1, y1, FRONT, u0, v0);
                    }
                    if (transparent(img, px, py - 1)) { // up (+y)
                        out = grow(out, count);
                        put(out, count++, 0, 1, 0,
                                x0, y1, FRONT, u0, v0, x1, y1, FRONT, u1, v0, x1, y1, BACK, u1, v1, x0, y1, BACK, u0, v1);
                    }
                    if (transparent(img, px, py + 1)) { // down (-y)
                        out = grow(out, count);
                        put(out, count++, 0, -1, 0,
                                x0, y0, BACK, u0, v0, x1, y0, BACK, u1, v0, x1, y0, FRONT, u1, v1, x0, y0, FRONT, u0, v1);
                    }
                }
            }
            return java.util.Arrays.copyOf(out, count * Shape.STRIDE);
        } finally {
            img.close();
        }
    }

    private static boolean transparent(NativeImage img, int x, int y) {
        return x < 0 || y < 0 || x >= img.getWidth() || y >= img.getHeight() || (img.getPixelRGBA(x, y) >>> 24) == 0;
    }

    private static float[] grow(float[] a, int count) {
        return (count + 1) * Shape.STRIDE <= a.length ? a : java.util.Arrays.copyOf(a, a.length * 2);
    }

    private static void put(float[] a, int index, float... v) {
        System.arraycopy(v, 0, a, index * Shape.STRIDE, Shape.STRIDE);
    }

    private static NativeImage read(ResourceLocation tex) {
        Optional<Resource> res = Minecraft.getInstance().getResourceManager().getResource(tex);
        if (res.isEmpty()) {
            return null;
        }
        try (InputStream in = res.get().open()) {
            return NativeImage.read(in);
        } catch (Exception e) {
            RTMCore.LOGGER.warn("[appleextended] cannot read custom icon {}: drawn without side faces", tex, e);
            return null;
        }
    }

    private record Shape(AbstractTexture texture, float[] sides) {
        /** normal xyz + 4 x (x, y, z, u, v) */
        static final int STRIDE = 3 + 4 * 5;
    }
}
