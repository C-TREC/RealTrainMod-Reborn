package tw.com.c_trec.rtmr.ngtlib.renderer.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * port: vanilla 1.20 renderers (PoseStack + MultiBufferSource) called from code on the legacy GL layer. The pose is the
 * current legacy modelview, the light the current legacy lightmap coordinates; the geometry is drawn immediately
 * (own buffer, flushed after each call) so it lands in the legacy draw order, then the vanilla render state that the
 * legacy layer expects is restored.
 */
@Environment(EnvType.CLIENT)
public final class LegacyVanillaBridge {
    private static final MultiBufferSource.BufferSource BUFFERS = MultiBufferSource.immediate(new com.mojang.blaze3d.vertex.BufferBuilder(0x10000));

    /** dev test counters (-PrtmRendergapstest) */
    public static int ITEM_DRAWS, BLOCK_ENTITY_DRAWS;
    public static boolean testDisableItems, testDisableBlockEntities;
    public static final java.util.Set<String> TEST_BLOCK_ENTITY_TYPES = new java.util.HashSet<>();

    private LegacyVanillaBridge() {
    }

    /** a PoseStack whose pose is the current legacy modelview (the space vanilla render types draw in) */
    public static PoseStack poseStack() {
        Matrix4f mv = LegacyGL.modelView();
        PoseStack poseStack = new PoseStack();
        poseStack.last().pose().set(mv);
        poseStack.last().normal().set(LegacyGL.normalMatrix(mv, new Matrix3f()));
        return poseStack;
    }

    /**
     * 1.12 {@code TileEntitySpecialRenderer#render(tile, 0, 0, 0, partialTicks, 0, 1.0F)} of a vanilla renderer: the block
     * entity drawn at the origin of the current legacy modelview
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void renderBlockEntity(BlockEntityRenderer renderer, BlockEntity tile, float partialTicks) {
        if (testDisableBlockEntities) return;
        try {
            renderer.render(tile, partialTicks, poseStack(), BUFFERS, LegacyGL.packedLight(), OverlayTexture.NO_OVERLAY);
            BUFFERS.endBatch();
            ++BLOCK_ENTITY_DRAWS;
            TEST_BLOCK_ENTITY_TYPES.add(tile.getClass().getSimpleName());
        } finally {
            LegacyGL.restoreVanillaState();
        }
    }

    /**
     * 1.12 {@code RenderItem#renderItem(stack, TransformType.NONE)} at the current legacy modelview. As 1.12, the block
     * atlas is bound afterwards and blend / rescale normal are off, alpha test GL_GREATER 0.1.
     */
    public static void renderItem(ItemStack stack, Level level) {
        if (stack == null || stack.isEmpty() || testDisableItems) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        try {
            mc.getItemRenderer().renderStatic(stack, ItemDisplayContext.NONE, LegacyGL.packedLight(), OverlayTexture.NO_OVERLAY,
                    poseStack(), BUFFERS, level, 0);
            BUFFERS.endBatch();
            ++ITEM_DRAWS;
        } finally {
            LegacyGL.restoreVanillaState();
            jp.ngt.ngtlib.util.NGTUtilClient.bindTexture(TextureAtlas.LOCATION_BLOCKS);
            GL11.glDisable(GL11.GL_BLEND);
            GL11.glDisable(org.lwjgl.opengl.GL12.GL_RESCALE_NORMAL);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        }
    }
}
