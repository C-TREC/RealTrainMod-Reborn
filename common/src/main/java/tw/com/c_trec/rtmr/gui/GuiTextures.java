package tw.com.c_trec.rtmr.gui;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** Drawing parts of a texture the user can repaint (frames that keep their edges) */
@Environment(EnvType.CLIENT)
public final class GuiTextures {
    private GuiTextures() {
    }

    /** a part of a texture: {@code tex} of {@code texW} x {@code texH}, the part at u, v of w x h */
    public record Part(ResourceLocation tex, int texW, int texH, int u, int v, int w, int h) {
        public void blit(GuiGraphics g, int x, int y) {
            g.blit(this.tex, x, y, this.w, this.h, this.u, this.v, this.w, this.h, this.texW, this.texH);
        }
    }

    /** a nine-slice of the part with the same border {@code b} on every side: corners as they are, the rest stretched */
    public static void nine(GuiGraphics g, Part p, int x, int y, int w, int h, int b) {
        ResourceLocation t = p.tex;
        int tw = p.texW, th = p.texH;
        int u0 = p.u, v0 = p.v, u1 = p.u + p.w - b, v1 = p.v + p.h - b;
        int cw = p.w - 2 * b, ch = p.h - 2 * b;
        int iw = w - 2 * b, ih = h - 2 * b;
        g.blit(t, x, y, b, b, u0, v0, b, b, tw, th);
        g.blit(t, x + w - b, y, b, b, u1, v0, b, b, tw, th);
        g.blit(t, x, y + h - b, b, b, u0, v1, b, b, tw, th);
        g.blit(t, x + w - b, y + h - b, b, b, u1, v1, b, b, tw, th);
        if (iw > 0) {
            g.blit(t, x + b, y, iw, b, u0 + b, v0, cw, b, tw, th);
            g.blit(t, x + b, y + h - b, iw, b, u0 + b, v1, cw, b, tw, th);
        }
        if (ih > 0) {
            g.blit(t, x, y + b, b, ih, u0, v0 + b, b, ch, tw, th);
            g.blit(t, x + w - b, y + b, b, ih, u1, v0 + b, b, ch, tw, th);
        }
        if (iw > 0 && ih > 0) {
            g.blit(t, x + b, y + b, iw, ih, u0 + b, v0 + b, cw, ch, tw, th);
        }
    }

    /**
     * a frame from the part's border {@code b}: corners as they are, the edges repeated (not stretched, so a dashed
     * edge stays dashed), the inside left clear
     */
    public static void frame(GuiGraphics g, Part p, int x, int y, int w, int h, int b) {
        ResourceLocation t = p.tex;
        int tw = p.texW, th = p.texH;
        int u0 = p.u, v0 = p.v, u1 = p.u + p.w - b, v1 = p.v + p.h - b;
        int cw = p.w - 2 * b, ch = p.h - 2 * b;
        g.blit(t, x, y, b, b, u0, v0, b, b, tw, th);
        g.blit(t, x + w - b, y, b, b, u1, v0, b, b, tw, th);
        g.blit(t, x, y + h - b, b, b, u0, v1, b, b, tw, th);
        g.blit(t, x + w - b, y + h - b, b, b, u1, v1, b, b, tw, th);
        for (int i = b; i < w - b; i += cw) {
            int n = Math.min(cw, w - b - i);
            g.blit(t, x + i, y, n, b, u0 + b, v0, n, b, tw, th);
            g.blit(t, x + i, y + h - b, n, b, u0 + b, v1, n, b, tw, th);
        }
        for (int i = b; i < h - b; i += ch) {
            int n = Math.min(ch, h - b - i);
            g.blit(t, x, y + i, b, n, u0, v0 + b, b, n, tw, th);
            g.blit(t, x + w - b, y + i, b, n, u1, v0 + b, b, n, tw, th);
        }
    }
}
