package tw.com.c_trec.rtmr.item.flag.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import tw.com.c_trec.rtmr.item.flag.ItemSignalFlag;
import tw.com.c_trec.rtmr.platform.client.RtmClientPlatform;

/**
 * Draws an unfurled signal flag (its item model {@code signal_flag_*_unfurled} is builtin/entity): the pole and the
 * cloth wrapped on it from the furled model, then the flying cloth as a waving grid. The cloth has the size and UV of
 * the cloth of the modeller's unfurled model (from [7.75, 2.25, -5.75] to [8.25, 18.25, 7.25], u 0..13 from the
 * pole out, v 0..16 from the top), cut into {@link #PANELS} flat panels that fold at their hinges.
 */
@Environment(EnvType.CLIENT)
public final class SignalFlagRenderer implements RtmClientPlatform.DynamicItemRenderer {
    public static final SignalFlagRenderer INSTANCE = new SignalFlagRenderer();

    /** cloth in model units (1/16 block) */
    private static final float X = 8.0F, HALF = 0.25F, TOP = 18.25F, BOTTOM = 2.25F, POLE_Z = 7.25F, LENGTH = 13.0F;
    /**
     * the flying cloth is a few stiff panels hinged one after the other (Minecraft style: flat faces, no smooth
     * curve); each hinge swings a little more than the one before it, a bit later
     */
    private static final int PANELS = 3;
    /** hinge swing (degrees) from the pole out, angular speed (rad / s), delay from one hinge to the next (rad) */
    private static final float[] HINGE_DEG = {5.0F, 8.0F, 11.0F};
    private static final float SPEED = 2.4F, LAG = 0.9F;

    private static final ResourceLocation RED = new ResourceLocation("minecraft", "block/red_wool");
    private static final ResourceLocation GREEN = new ResourceLocation("minecraft", "block/green_wool");
    private static final Direction[] FACES = {Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST, null};

    private SignalFlagRenderer() {
    }

    @Override
    public void render(ItemStack stack, ItemDisplayContext mode, PoseStack matrices, MultiBufferSource buffers, int light, int overlay) {
        if (!(stack.getItem() instanceof ItemSignalFlag flag)) return;
        Minecraft mc = Minecraft.getInstance();
        // with the enchantment glint where the stack has it (easter-egg flags), as vanilla items are drawn
        VertexConsumer vc = net.minecraft.client.renderer.entity.ItemRenderer.getFoilBufferDirect(buffers, Sheets.cutoutBlockSheet(), true, stack.hasFoil());
        PoseStack.Pose pose = matrices.last();

        // pole and the cloth on it: the furled model (the item's own model, without its overrides)
        BakedModel furled = mc.getItemRenderer().getItemModelShaper().getItemModel(stack.getItem());
        RandomSource random = RandomSource.create(42L);
        for (Direction face : FACES) {
            random.setSeed(42L);
            for (BakedQuad quad : furled.getQuads(null, face, random)) {
                vc.putBulkData(pose, quad, 1.0F, 1.0F, 1.0F, light, overlay);
            }
        }

        TextureAtlasSprite wool = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(flag.color == ItemSignalFlag.Color.RED ? RED : GREEN);
        boolean still = mode == ItemDisplayContext.GUI || mode == ItemDisplayContext.FIXED || mode == ItemDisplayContext.GROUND;
        float time = still ? 0.0F : (Util.getMillis() % 3_600_000L) / 1000.0F;
        float phase = still ? 1.2F : (System.identityHashCode(stack) & 1023) * 0.0061F;
        float amplitude = still ? 0.5F : 1.0F;
        cloth(vc, pose.pose(), pose.normal(), wool, time, phase, amplitude, light, overlay);
    }

    private static void cloth(VertexConsumer vc, Matrix4f m, Matrix3f n, TextureAtlasSprite s, float time, float phase, float amplitude, int light, int overlay) {
        // hinge points in the x / z plane (model units): from the pole outwards; alpha = angle from -z towards +x
        float len = LENGTH / PANELS;
        float[] px = new float[PANELS + 1], pz = new float[PANELS + 1], nx = new float[PANELS], nz = new float[PANELS];
        px[0] = X;
        pz[0] = POLE_Z;
        float alpha = 0.0F;
        for (int k = 0; k < PANELS; ++k) {
            alpha += amplitude * HINGE_DEG[k] * Mth.DEG_TO_RAD * Mth.sin(time * SPEED - k * LAG + phase);
            float sin = Mth.sin(alpha), cos = Mth.cos(alpha);
            px[k + 1] = px[k] + len * sin;
            pz[k + 1] = pz[k] - len * cos;
            nx[k] = cos; // front normal: the panel direction (sin, -cos) turned to +x
            nz[k] = sin;
        }
        float yt = TOP / 16.0F, yb = BOTTOM / 16.0F;
        for (int k = 0; k < PANELS; ++k) {
            float u0 = len * k, u1 = len * (k + 1);
            float ox = nx[k] * HALF, oz = nz[k] * HALF;
            float fx0 = (px[k] + ox) / 16.0F, fz0 = (pz[k] + oz) / 16.0F, fx1 = (px[k + 1] + ox) / 16.0F, fz1 = (pz[k + 1] + oz) / 16.0F;
            float bx0 = (px[k] - ox) / 16.0F, bz0 = (pz[k] - oz) / 16.0F, bx1 = (px[k + 1] - ox) / 16.0F, bz1 = (pz[k + 1] - oz) / 16.0F;
            // front, as seen from its normal: top-left (pole side), bottom-left, bottom-right, top-right
            vertex(vc, m, n, s, fx0, yt, fz0, u0, 0.0F, nx[k], nz[k], light, overlay);
            vertex(vc, m, n, s, fx0, yb, fz0, u0, 16.0F, nx[k], nz[k], light, overlay);
            vertex(vc, m, n, s, fx1, yb, fz1, u1, 16.0F, nx[k], nz[k], light, overlay);
            vertex(vc, m, n, s, fx1, yt, fz1, u1, 0.0F, nx[k], nz[k], light, overlay);
            // back: the same corners the other way round
            vertex(vc, m, n, s, bx1, yt, bz1, u1, 0.0F, -nx[k], -nz[k], light, overlay);
            vertex(vc, m, n, s, bx1, yb, bz1, u1, 16.0F, -nx[k], -nz[k], light, overlay);
            vertex(vc, m, n, s, bx0, yb, bz0, u0, 16.0F, -nx[k], -nz[k], light, overlay);
            vertex(vc, m, n, s, bx0, yt, bz0, u0, 0.0F, -nx[k], -nz[k], light, overlay);
            // top and bottom edges (half a pixel thick: the wool's top / bottom row)
            vertex(vc, m, n, s, bx0, yt, bz0, u0, 0.0F, 0.0F, 1.0F, 0.0F, light, overlay);
            vertex(vc, m, n, s, fx0, yt, fz0, u0, 0.5F, 0.0F, 1.0F, 0.0F, light, overlay);
            vertex(vc, m, n, s, fx1, yt, fz1, u1, 0.5F, 0.0F, 1.0F, 0.0F, light, overlay);
            vertex(vc, m, n, s, bx1, yt, bz1, u1, 0.0F, 0.0F, 1.0F, 0.0F, light, overlay);
            vertex(vc, m, n, s, bx1, yb, bz1, u1, 16.0F, 0.0F, -1.0F, 0.0F, light, overlay);
            vertex(vc, m, n, s, fx1, yb, fz1, u1, 15.5F, 0.0F, -1.0F, 0.0F, light, overlay);
            vertex(vc, m, n, s, fx0, yb, fz0, u0, 15.5F, 0.0F, -1.0F, 0.0F, light, overlay);
            vertex(vc, m, n, s, bx0, yb, bz0, u0, 16.0F, 0.0F, -1.0F, 0.0F, light, overlay);
            if (k == PANELS - 1) {
                // free end, facing outwards along the last panel
                float ex = Mth.sin(alpha), ez = -Mth.cos(alpha);
                vertex(vc, m, n, s, fx1, yt, fz1, LENGTH, 0.0F, ex, 0.0F, ez, light, overlay);
                vertex(vc, m, n, s, fx1, yb, fz1, LENGTH, 16.0F, ex, 0.0F, ez, light, overlay);
                vertex(vc, m, n, s, bx1, yb, bz1, LENGTH + 0.5F, 16.0F, ex, 0.0F, ez, light, overlay);
                vertex(vc, m, n, s, bx1, yt, bz1, LENGTH + 0.5F, 0.0F, ex, 0.0F, ez, light, overlay);
            }
        }
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Matrix3f n, TextureAtlasSprite s, float x, float y, float z,
                               float u, float v, float nx, float nz, int light, int overlay) {
        vertex(vc, m, n, s, x, y, z, u, v, nx, 0.0F, nz, light, overlay);
    }

    private static void vertex(VertexConsumer vc, Matrix4f m, Matrix3f n, TextureAtlasSprite s, float x, float y, float z,
                               float u, float v, float nx, float ny, float nz, int light, int overlay) {
        vc.vertex(m, x, y, z).color(255, 255, 255, 255).uv(s.getU(u), s.getV(v)).overlayCoords(overlay).uv2(light)
                .normal(n, nx, ny, nz).endVertex();
    }
}
