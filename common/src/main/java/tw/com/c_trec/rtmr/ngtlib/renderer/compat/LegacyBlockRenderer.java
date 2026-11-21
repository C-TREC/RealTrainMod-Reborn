package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import jp.ngt.ngtlib.renderer.NGTTessellator;
import jp.ngt.ngtlib.util.NGTUtilClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 1.12 {@code BlockRendererDispatcher#renderBlockBrightness} through {@link LegacyGL}: the baked model of a block
 * state drawn in immediate mode (1.12 BlockModelRenderer#renderModelBrightness: rotated 90 degrees around Y, colour =
 * brightness, tinted quads multiplied by the block colour of tint index 0, normals of the quads, the current lightmap).
 * <p>
 * port: 1.12 drew ENTITYBLOCK_ANIMATED blocks (chests) with the chest renderer; those 1.20 block entity models are
 * not drawn here (limitation).
 */
@Environment(EnvType.CLIENT)
public final class LegacyBlockRenderer {
    private static final RandomSource RANDOM = RandomSource.create();

    private LegacyBlockRenderer() {
    }

    public static void renderBlockBrightness(BlockState state, float brightness) {
        if (state.getRenderShape() != RenderShape.MODEL) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        BakedModel model = mc.getBlockRenderer().getBlockModel(state);
        GL11.glRotatef(90.0F, 0.0F, 1.0F, 0.0F);
        int i = mc.getBlockColors().getColor(state, null, null, 0);
        float r = (float) (i >> 16 & 255) / 255.0F;
        float g = (float) (i >> 8 & 255) / 255.0F;
        float b = (float) (i & 255) / 255.0F;
        NGTUtilClient.bindTexture(TextureAtlas.LOCATION_BLOCKS);

        NGTTessellator tessellator = NGTTessellator.instance;
        tessellator.startDrawingQuads();
        for (Direction face : Direction.values()) {
            RANDOM.setSeed(42L);
            renderQuads(tessellator, model.getQuads(state, face, RANDOM), brightness, r, g, b);
        }
        RANDOM.setSeed(42L);
        renderQuads(tessellator, model.getQuads(state, null, RANDOM), brightness, r, g, b);
        tessellator.draw();
    }

    private static void renderQuads(NGTTessellator tessellator, java.util.List<BakedQuad> quads, float brightness, float r, float g, float b) {
        for (BakedQuad quad : quads) {
            float cr = brightness, cg = brightness, cb = brightness;
            if (quad.isTinted()) {
                cr *= r;
                cg *= g;
                cb *= b;
            }
            tessellator.setColorRGBA_F(cr, cg, cb, 1.0F);
            net.minecraft.core.Vec3i n = quad.getDirection().getNormal();
            tessellator.setNormal((float) n.getX(), (float) n.getY(), (float) n.getZ());
            int[] data = quad.getVertices();
            int stride = data.length / 4;
            for (int v = 0; v < 4; ++v) {
                int o = v * stride;
                tessellator.addVertexWithUV(Float.intBitsToFloat(data[o]), Float.intBitsToFloat(data[o + 1]), Float.intBitsToFloat(data[o + 2]),
                        Float.intBitsToFloat(data[o + 4]), Float.intBitsToFloat(data[o + 5]));
            }
        }
    }
}
