package jp.ngt.rtm.compat.gui;

import com.mojang.blaze3d.platform.NativeImage;
import jp.ngt.rtm.RTMCore;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.InputStream;
import java.util.Optional;

/**
 * 1.12 GUI sheet textures that 1.20.4 replaced by GUI sprites. They are rebuilt (same file name, same 1.12 layout)
 * from the current 1.20.4 sprites on every resource reload, so 1.12 GUI code (and pack scripts) that bind them and
 * draw with 1.12 UVs keep working:
 * <ul>
 *   <li>{@code textures/gui/widgets.png}: hotbar (0,0), hotbar selection (0,22), buttons disabled / normal / hovered
 *       (0,46) (0,66) (0,86), 200x20 each</li>
 *   <li>{@code textures/gui/container/stats_icons.png}: the 18x18 slot frame at (0,0)</li>
 *   <li>{@code textures/gui/container/creative_inventory/tabs.png}: tabs 28x32 at u = column * 28; rows v = 0 top,
 *       32 top selected, 64 bottom, 96 bottom selected. 1.20.4 tab sprites are 26 wide: the two middle columns are
 *       repeated (border kept). 1.12 columns 0..4 use sprites 1..5, column 5 (right aligned tab) sprite 7.</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class LegacyGuiTextures {
    public static final ResourceLocation WIDGETS = new ResourceLocation("textures/gui/widgets.png");
    public static final ResourceLocation TABS = new ResourceLocation("textures/gui/container/creative_inventory/tabs.png");
    public static final ResourceLocation STATS_ICONS = new ResourceLocation("textures/gui/container/stats_icons.png");

    private LegacyGuiTextures() {
    }

    public static void reload(ResourceManager manager) {
        try {
            NativeImage widgets = new NativeImage(256, 256, true);
            widgets.fillRect(0, 0, 256, 256, 0);
            blit(manager, widgets, "hud/hotbar", 0, 0);
            blit(manager, widgets, "hud/hotbar_selection", 0, 22);
            blit(manager, widgets, "widget/button_disabled", 0, 46);
            blit(manager, widgets, "widget/button", 0, 66);
            blit(manager, widgets, "widget/button_highlighted", 0, 86);
            register(WIDGETS, widgets);

            NativeImage tabs = new NativeImage(256, 256, true);
            tabs.fillRect(0, 0, 256, 256, 0);
            String[] rows = {"tab_top_unselected_", "tab_top_selected_", "tab_bottom_unselected_", "tab_bottom_selected_"};
            for (int row = 0; row < 4; ++row) {
                for (int col = 0; col < 6; ++col) {
                    int sprite = col == 5 ? 7 : col + 1;
                    NativeImage img = read(manager, "container/creative_inventory/" + rows[row] + sprite);
                    if (img == null) continue;
                    stretchTab(img, tabs, col * 28, row * 32);
                    img.close();
                }
            }
            register(TABS, tabs);

            NativeImage stats = new NativeImage(128, 128, true);
            stats.fillRect(0, 0, 128, 128, 0);
            blit(manager, stats, "container/slot", 0, 0);
            register(STATS_ICONS, stats);
        } catch (Exception e) {
            RTMCore.LOGGER.error("[gui] could not build the 1.12 GUI textures", e);
        }
    }

    private static void register(ResourceLocation rl, NativeImage img) {
        Minecraft mc = Minecraft.getInstance();
        mc.getTextureManager().release(rl);
        mc.getTextureManager().register(rl, new DynamicTexture(img));
    }

    private static NativeImage read(ResourceManager manager, String sprite) {
        ResourceLocation rl = new ResourceLocation("minecraft", "textures/gui/sprites/" + sprite + ".png");
        Optional<Resource> res = manager.getResource(rl);
        if (res.isEmpty()) {
            RTMCore.LOGGER.warn("[gui] missing sprite {}", rl);
            return null;
        }
        try (InputStream in = res.get().open()) {
            return NativeImage.read(in);
        } catch (Exception e) {
            RTMCore.LOGGER.warn("[gui] cannot read sprite {}", rl, e);
            return null;
        }
    }

    private static void blit(ResourceManager manager, NativeImage dst, String sprite, int x, int y) {
        NativeImage img = read(manager, sprite);
        if (img == null) return;
        for (int i = 0; i < img.getWidth() && x + i < dst.getWidth(); ++i) {
            for (int j = 0; j < img.getHeight() && y + j < dst.getHeight(); ++j) {
                dst.setPixelRGBA(x + i, y + j, img.getPixelRGBA(i, j));
            }
        }
        img.close();
    }

    /** 26 wide sprite -> 28 wide 1.12 tab: columns 0..12, 12, 13, 13..25 */
    private static void stretchTab(NativeImage img, NativeImage dst, int x, int y) {
        int w = img.getWidth();
        int extra = 28 - w;
        int mid = w / 2;
        for (int dx = 0; dx < 28; ++dx) {
            int sx;
            if (dx < mid) {
                sx = dx;
            } else if (dx < mid + extra) {
                sx = mid - 1 + (dx - mid) % 2;
            } else {
                sx = dx - extra;
            }
            sx = Math.max(0, Math.min(w - 1, sx));
            for (int dy = 0; dy < 32 && dy < img.getHeight(); ++dy) {
                dst.setPixelRGBA(x + dx, y + dy, img.getPixelRGBA(sx, dy));
            }
        }
    }
}
