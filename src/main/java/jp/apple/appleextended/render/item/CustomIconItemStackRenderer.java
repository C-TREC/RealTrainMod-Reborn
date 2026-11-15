/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.apple.appleextended.render.item;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import jp.ngt.rtm.item.ItemWithModel;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.BuiltinItemRendererRegistry;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Draws a model-pack item's {@code customIconTexture} (ModelConfig) as a flat 16x16 square in the item's 0..1 box, for
 * stacks whose baked model was swapped for the built-in one by {@link CustomIconModelHandler}.
 * 1.12: a TileEntityItemStackRenderer (POSITION_TEX quad, blend SRC_ALPHA / ONE_MINUS_SRC_ALPHA). port: Fabric's
 * DynamicItemRenderer with a translucent entity render type of the texture (same quad, same corners and UVs: the
 * 1.12 translate(.5) scale(1/16, -1/16, 1/16) translate(-8, -8, 0) of the 0..16 quad = x, y in 0..1 at z = 0.5).
 */
@Environment(EnvType.CLIENT)
public class CustomIconItemStackRenderer implements BuiltinItemRendererRegistry.DynamicItemRenderer {
    public static final CustomIconItemStackRenderer INSTANCE = new CustomIconItemStackRenderer();

    @Override
    public void render(ItemStack stack, ItemDisplayContext mode, PoseStack matrices, MultiBufferSource vertexConsumers, int light, int overlay) {
        if (!(stack.getItem() instanceof ItemWithModel)) {
            return;
        }
        ResourceLocation tex = ((ItemWithModel<?>) stack.getItem()).getCustomIconTexture(stack);
        if (tex == null) {
            return;
        }
        tex = jp.ngt.rtm.compat.pack.PackPaths.toMinecraft(tex);

        VertexConsumer buffer = vertexConsumers.getBuffer(RenderType.entityTranslucent(tex));
        Matrix4f m = matrices.last().pose();
        Matrix3f n = matrices.last().normal();
        vertex(buffer, m, n, 0.0F, 0.0F, 0.0F, 1.0F, light);
        vertex(buffer, m, n, 1.0F, 0.0F, 1.0F, 1.0F, light);
        vertex(buffer, m, n, 1.0F, 1.0F, 1.0F, 0.0F, light);
        vertex(buffer, m, n, 0.0F, 1.0F, 0.0F, 0.0F, light);
    }

    private static void vertex(VertexConsumer buffer, Matrix4f m, Matrix3f n, float x, float y, float u, float v, int light) {
        buffer.vertex(m, x, y, 0.5F).color(255, 255, 255, 255).uv(u, v).overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(light).normal(n, 0.0F, 0.0F, 1.0F).endVertex();
    }
}
