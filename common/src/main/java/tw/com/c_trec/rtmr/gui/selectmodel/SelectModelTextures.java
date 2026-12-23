package tw.com.c_trec.rtmr.gui.selectmodel;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import tw.com.c_trec.rtmr.gui.GuiTextures;

/**
 * Model screen: the model screen's own pictures, all in rtm:textures/gui/model_select.png (64 x 32;
 * resource packs replace it). The windows and buttons come from the formation tool's texture, the list from
 * model_list.png.
 */
@Environment(EnvType.CLIENT)
public final class SelectModelTextures {
    public static final ResourceLocation TEXTURE = new ResourceLocation("rtm", "textures/gui/model_select.png");
    private static final int TEX_W = 64, TEX_H = 32;

    /** a part of the texture; {@code border} = the edge kept when it is stretched (0: stretched whole) */
    public record Part(int u, int v, int w, int h, int border) {
    }

    public static final Part STRIP = new Part(0, 0, 8, 8, 2);
    public static final Part STRIP_HOVER = new Part(8, 0, 8, 8, 2);
    public static final Part ARROW_CLOSE = new Part(16, 0, 8, 8, 0);
    public static final Part ARROW_OPEN = new Part(24, 0, 8, 8, 0);
    public static final Part FULL_GROW = new Part(40, 16, 12, 12, 0);
    public static final Part FULL_SHRINK = new Part(52, 16, 12, 12, 0);
    public static final Part PREVIEW_FRAME = new Part(0, 8, 8, 8, 2);
    public static final Part FIELD = new Part(8, 8, 8, 8, 1);
    public static final Part SWATCH_FRAME = new Part(16, 8, 8, 8, 1);
    public static final Part ERROR_FRAME = new Part(24, 8, 8, 8, 1);
    public static final Part LIST_BACK = new Part(32, 8, 8, 8, 1);
    public static final Part LIST_HOVER = new Part(40, 8, 8, 8, 0);
    public static final Part HOVER_FRAME = new Part(48, 8, 8, 8, 1);
    public static final Part ADD_CHIP = new Part(0, 16, 14, 14, 0);
    public static final Part KNOB = new Part(16, 16, 7, 7, 0);
    public static final Part HUE_MARK = new Part(24, 16, 16, 3, 1);

    private SelectModelTextures() {
    }

    /** the part at x, y, stretched to w x h keeping its border */
    public static void draw(GuiGraphics g, Part p, int x, int y, int w, int h) {
        RenderSystem.enableBlend();
        if (p.border() == 0) {
            g.blit(TEXTURE, x, y, w, h, p.u(), p.v(), p.w(), p.h(), TEX_W, TEX_H);
        } else {
            GuiTextures.nine(g, new GuiTextures.Part(TEXTURE, TEX_W, TEX_H, p.u(), p.v(), p.w(), p.h()), x, y, w, h, p.border());
        }
    }

    /** the part at its own size */
    public static void draw(GuiGraphics g, Part p, int x, int y) {
        draw(g, p, x, y, p.w(), p.h());
    }
}
