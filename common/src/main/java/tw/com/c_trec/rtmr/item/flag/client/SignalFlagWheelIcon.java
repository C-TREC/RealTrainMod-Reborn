package tw.com.c_trec.rtmr.item.flag.client;

import jp.ngt.rtm.RTMCore;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

/**
 * The small picture under a label of the signal flag wheel: an image (any size, drawn 16 x 16) or items (side by
 * side). A signal json names it with {@code "icon"}: a {@code <namespace>:textures/....png} path or an item id; without
 * it the wheel shows the flags the signal uses, furled or unfurled as the signal leaves them.
 */
@Environment(EnvType.CLIENT)
public record SignalFlagWheelIcon(ResourceLocation texture, List<ItemStack> items) {
    public static final int SIZE = 16;

    public static SignalFlagWheelIcon of(List<ItemStack> items) {
        return new SignalFlagWheelIcon(null, List.copyOf(items));
    }

    /** the "icon" of a signal json, null (with a warning) when it names nothing that exists */
    public static SignalFlagWheelIcon parse(String id, String value, ResourceManager manager) {
        ResourceLocation loc = ResourceLocation.tryParse(value);
        if (loc == null) {
            RTMCore.LOGGER.warn("[RTM] signal flag action {}: icon {} is no resource location", id, value);
            return null;
        }
        if (loc.getPath().endsWith(".png")) {
            if (manager.getResource(loc).isEmpty()) {
                RTMCore.LOGGER.warn("[RTM] signal flag action {}: no icon image {}", id, loc);
                return null;
            }
            return new SignalFlagWheelIcon(loc, List.of());
        }
        var item = BuiltInRegistries.ITEM.get(loc);
        if (item == Items.AIR) {
            RTMCore.LOGGER.warn("[RTM] signal flag action {}: icon {} is neither a .png nor an item", id, loc);
            return null;
        }
        return of(List.of(new ItemStack(item)));
    }

    public int width() {
        return this.texture != null || this.items.isEmpty() ? SIZE : SIZE + (this.items.size() - 1) * 12;
    }

    /** drawn with its top centre at (x, y) */
    public void draw(GuiGraphics g, int x, int y) {
        int left = x - this.width() / 2;
        if (this.texture != null) {
            g.blit(this.texture, left, y, SIZE, SIZE, 0.0F, 0.0F, 1, 1, 1, 1);
            return;
        }
        for (int i = 0; i < this.items.size(); ++i) {
            g.renderItem(this.items.get(i), left + i * 12, y);
        }
    }
}
