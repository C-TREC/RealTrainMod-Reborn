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

package jp.apple.appleextended.highlight;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.platform.client.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * While the player holds a matching item (main or off hand), outlines every matching block within 16 blocks of the
 * player (a 33^3 scan per entry and frame, as 1.12), without depth test, in the entry's colour and line width.
 * port: GL_LINES immediate mode -> a DEBUG_LINES BufferBuilder with the position-colour shader; the 1.12 translate by
 * the interpolated player position (1.12 modelview origin) is the camera position here (1.20 pose origin).
 */
@Environment(EnvType.CLIENT)
public class BlockHighlightRenderer {
    private static final int SCAN_RADIUS = 16;
    /** dev self test: boxes drawn in the last frame */
    public static int lastBoxCount;

    private BlockHighlightRenderer() {
    }

    public static void onRenderWorldLast(WorldRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        lastBoxCount = 0;
        if (mc.player == null || mc.level == null) return;

        for (HighlightEntry entry : HighlightRegistry.getEntries()) {
            if (!isHoldingMatchingItem(mc.player, entry)) continue;

            List<AABB> boxes = collectBoxes(mc.level, mc.player.blockPosition(), entry);
            if (boxes.isEmpty()) continue;

            lastBoxCount += boxes.size();
            renderHighlights(context, boxes, entry);
        }
    }

    private static boolean isHoldingMatchingItem(Player player, HighlightEntry entry) {
        return matches(player.getMainHandItem(), entry)
                || matches(player.getOffhandItem(), entry);
    }

    private static boolean matches(ItemStack stack, HighlightEntry entry) {
        return !stack.isEmpty() && entry.itemPredicate.test(stack);
    }

    private static List<AABB> collectBoxes(Level world, BlockPos center, HighlightEntry entry) {
        List<AABB> result = new ArrayList<>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -SCAN_RADIUS; dx <= SCAN_RADIUS; dx++) {
            for (int dy = -SCAN_RADIUS; dy <= SCAN_RADIUS; dy++) {
                for (int dz = -SCAN_RADIUS; dz <= SCAN_RADIUS; dz++) {
                    pos.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    BlockState state = world.getBlockState(pos);
                    Block block = state.getBlock();
                    if (entry.blockPredicate.test(block)) {
                        // 1.12 IBlockState#getBoundingBox (the selection box) -> the outline shape's bounds
                        VoxelShape shape = state.getShape(world, pos);
                        AABB box = shape.isEmpty() ? Shapes.block().bounds() : shape.bounds();
                        result.add(box.move(pos));
                    }
                }
            }
        }
        return result;
    }

    private static void renderHighlights(WorldRenderContext context, List<AABB> boxes, HighlightEntry entry) {
        Vec3 cam = context.camera().getPosition();
        Matrix4f m = context.matrixStack().last().pose();

        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.lineWidth(entry.lineWidth);

        BufferBuilder buf = Tesselator.getInstance().getBuilder();
        buf.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
        for (AABB box : boxes) {
            drawAABBOutline(buf, m, box.move(-cam.x, -cam.y, -cam.z), entry); // camera relative in double precision
        }
        BufferUploader.drawWithShader(buf.end());

        RenderSystem.lineWidth(1.0F);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void line(BufferBuilder buf, Matrix4f m, HighlightEntry e, double x0, double y0, double z0, double x1, double y1, double z1) {
        buf.vertex(m, (float) x0, (float) y0, (float) z0).color(e.r, e.g, e.b, e.a).endVertex();
        buf.vertex(m, (float) x1, (float) y1, (float) z1).color(e.r, e.g, e.b, e.a).endVertex();
    }

    private static void drawAABBOutline(BufferBuilder buf, Matrix4f m, AABB b, HighlightEntry e) {
        line(buf, m, e, b.minX, b.minY, b.minZ, b.maxX, b.minY, b.minZ);
        line(buf, m, e, b.maxX, b.minY, b.minZ, b.maxX, b.minY, b.maxZ);
        line(buf, m, e, b.maxX, b.minY, b.maxZ, b.minX, b.minY, b.maxZ);
        line(buf, m, e, b.minX, b.minY, b.maxZ, b.minX, b.minY, b.minZ);

        line(buf, m, e, b.minX, b.maxY, b.minZ, b.maxX, b.maxY, b.minZ);
        line(buf, m, e, b.maxX, b.maxY, b.minZ, b.maxX, b.maxY, b.maxZ);
        line(buf, m, e, b.maxX, b.maxY, b.maxZ, b.minX, b.maxY, b.maxZ);
        line(buf, m, e, b.minX, b.maxY, b.maxZ, b.minX, b.maxY, b.minZ);

        line(buf, m, e, b.minX, b.minY, b.minZ, b.minX, b.maxY, b.minZ);
        line(buf, m, e, b.maxX, b.minY, b.minZ, b.maxX, b.maxY, b.minZ);
        line(buf, m, e, b.maxX, b.minY, b.maxZ, b.maxX, b.maxY, b.maxZ);
        line(buf, m, e, b.minX, b.minY, b.maxZ, b.minX, b.maxY, b.maxZ);
    }
}
