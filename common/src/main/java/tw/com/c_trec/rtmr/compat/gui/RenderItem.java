package tw.com.c_trec.rtmr.compat.gui;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * 1.12 {@code RenderItem} GUI methods ({@code GuiScreen#itemRender}) on the 1.20 GuiGraphics item renderer, at the
 * current legacy modelview. {@link #zLevel} is added to the vanilla item depth as in 1.12.
 */
@Environment(EnvType.CLIENT)
public class RenderItem {
    private static RenderItem instance;

    public float zLevel;

    protected RenderItem() {
    }

    public static RenderItem get() {
        if (instance == null) {
            instance = new RenderItem();
        }
        return instance;
    }

    public void renderItemAndEffectIntoGUI(ItemStack stack, int x, int y) {
        this.renderItemAndEffectIntoGUI(Minecraft.getInstance().player, stack, x, y);
    }

    public void renderItemAndEffectIntoGUI(LivingEntity entity, ItemStack stack, int x, int y) {
        if (stack == null || stack.isEmpty()) return;
        float z = this.zLevel;
        LegacyGui.withLegacyPose(() -> {
            LegacyGui.graphics().pose().translate(0.0F, 0.0F, z);
            if (entity != null) {
                LegacyGui.graphics().renderItem(entity, stack, x, y, 0);
            } else {
                LegacyGui.graphics().renderItem(stack, x, y);
            }
        });
    }

    public void renderItemIntoGUI(ItemStack stack, int x, int y) {
        if (stack == null || stack.isEmpty()) return;
        float z = this.zLevel;
        LegacyGui.withLegacyPose(() -> {
            LegacyGui.graphics().pose().translate(0.0F, 0.0F, z);
            LegacyGui.graphics().renderFakeItem(stack, x, y);
        });
    }

    public void renderItemOverlays(FontRenderer fr, ItemStack stack, int xPosition, int yPosition) {
        this.renderItemOverlayIntoGUI(fr, stack, xPosition, yPosition, null);
    }

    public void renderItemOverlayIntoGUI(FontRenderer fr, ItemStack stack, int xPosition, int yPosition, String text) {
        if (stack == null || stack.isEmpty()) return;
        float z = this.zLevel;
        LegacyGui.withLegacyPose(() -> {
            LegacyGui.graphics().pose().translate(0.0F, 0.0F, z);
            LegacyGui.graphics().renderItemDecorations(Minecraft.getInstance().font, stack, xPosition, yPosition, text);
        });
    }
}
