package tw.com.c_trec.rtmr.compat.gui;

import com.mojang.blaze3d.platform.NativeImage;
import jp.ngt.rtm.RTMCore;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.io.InputStream;
import java.util.Optional;

/**
 * 1.12 GUI sheet textures for 1.12 GUI code (and pack scripts) that bind them and draw with 1.12 UVs.
 * vanilla 1.20.1 still has {@code textures/gui/widgets.png} (hotbar (0,0), hotbar selection (0,22),
 * buttons disabled / normal / hovered (0,46) (0,66) (0,86)) and {@code textures/gui/container/stats_icons.png} (slot
 * frame at (0,0)) in the 1.12 layout and uses them itself: they are used as they are (the 1.20.4 port rebuilt them
 * from the 1.20.2+ GUI sprites). Only the creative tab sheet differs: 1.20.1 tabs are 26 wide at u = column * 26,
 * 1.12 tabs 28 wide at u = column * 28. A 1.12-layout copy {@link #TABS} is built from the vanilla sheet on every
 * resource reload (rows v = 0 top, 32 top selected, 64 bottom, 96 bottom selected; the two middle columns of each tab
 * repeated, border kept; 1.12 columns 0..4 = 1.20.1 columns 0..4, column 5 (right aligned tab) = 1.20.1 column 6),
 * under an RTM name so vanilla's creative screen keeps its own sheet.
 */
@Environment(EnvType.CLIENT)
public final class LegacyGuiTextures {
    public static final ResourceLocation WIDGETS = new ResourceLocation("textures/gui/widgets.png");
    public static final ResourceLocation TABS = new ResourceLocation("rtm", "textures/gui/legacy/creative_tabs_1_12.png");
    public static final ResourceLocation STATS_ICONS = new ResourceLocation("textures/gui/container/stats_icons.png");
    private static final ResourceLocation VANILLA_TABS = new ResourceLocation("textures/gui/container/creative_inventory/tabs.png");

    private LegacyGuiTextures() {
    }

    public static void reload(ResourceManager manager) {
        try {
            NativeImage src = read(manager, VANILLA_TABS);
            NativeImage tabs = new NativeImage(256, 256, true);
            tabs.fillRect(0, 0, 256, 256, 0);
            if (src != null) {
                for (int row = 0; row < 4; ++row) {
                    for (int col = 0; col < 6; ++col) {
                        int srcCol = col == 5 ? 6 : col;
                        stretchTab(src, srcCol * 26, row * 32, tabs, col * 28, row * 32);
                    }
                }
                src.close();
            }
            register(TABS, tabs);
        } catch (RuntimeException e) {
            RTMCore.LOGGER.error("[gui] could not build the 1.12 GUI textures", e);
        }
    }

    private static void register(ResourceLocation rl, NativeImage img) {
        Minecraft mc = Minecraft.getInstance();
        mc.getTextureManager().release(rl);
        mc.getTextureManager().register(rl, new DynamicTexture(img));
    }

    private static NativeImage read(ResourceManager manager, ResourceLocation rl) {
        Optional<Resource> res = manager.getResource(rl);
        if (res.isEmpty()) {
            RTMCore.LOGGER.warn("[gui] missing texture {}", rl);
            return null;
        }
        try (InputStream in = res.get().open()) {
            return NativeImage.read(in);
        } catch (IOException | RuntimeException e) {
            // resource pack content: a broken image is treated like a missing one
            RTMCore.LOGGER.warn("[gui] cannot read texture {}", rl, e);
            return null;
        }
    }

    /** 26 wide tab at (sx0, sy0) -> 28 wide 1.12 tab at (x, y): columns 0..12, 12, 13, 13..25 */
    private static void stretchTab(NativeImage img, int sx0, int sy0, NativeImage dst, int x, int y) {
        int w = 26;
        int extra = 28 - w;
        int mid = w / 2;
        // a resource pack may scale the sheet: sample it at the 256 based coordinates
        float scale = img.getWidth() / 256.0F;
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
            for (int dy = 0; dy < 32; ++dy) {
                int px = (int) ((sx0 + sx) * scale);
                int py = (int) ((sy0 + dy) * scale);
                if (px < img.getWidth() && py < img.getHeight()) {
                    dst.setPixelRGBA(x + dx, y + dy, img.getPixelRGBA(px, py));
                }
            }
        }
    }
}
