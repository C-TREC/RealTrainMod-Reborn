package tw.com.c_trec.rtmr.gui.selectmodel;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import tw.com.c_trec.rtmr.formation.client.FormationWidgets.FramedButton;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Model screen: the colour chooser inside the game, in place of RTM's Swing colour chooser. A
 * saturation / brightness square and a hue bar, the new colour beside the colour the panel opened with (a click on it
 * goes back), R / G / B / hex fields that follow each other (a wrong value is shown in red and not taken), the preview
 * samples of the Swing chooser, and the favourite / recent colours of {@link SavedColors}.
 */
@Environment(EnvType.CLIENT)
public final class ColorPanel extends SlidePanel {
    private static final Pattern HEX = Pattern.compile("^(0x|#)?([0-9a-fA-F]{6})$");
    private static final int HUE_W = 12, SWATCH_W = 48, FIELD_H = 14, LABEL_H = 10, CHIP = 14, CHIP_GAP = 2, BTN_H = 16;
    private static final String SAMPLE = "Sample Text";

    private final IntConsumer onDone;
    private float hue, sat, val;
    private int original;
    private EditBox fr, fg, fb, fhex;
    private Button cancel, done;
    private boolean updating;
    private String error;
    /** 1 = square, 2 = hue bar being dragged */
    private int dragging;
    /** the favourite pressed (to move it by dragging), -1 none */
    private int pressedFav = -1;

    // layout (absolute, without the slide)
    private int sqX, sqY, sqW, sqH, hueX, swX, fieldY, errY, prevY, favY, recY, btnY;

    public ColorPanel(IntConsumer onDone) {
        super(320);
        this.onDone = onDone;
    }

    public void open(int rgb) {
        this.original = rgb & 0xFFFFFF;
        this.setRgb(this.original);
        this.dragging = 0;
        this.pressedFav = -1;
        this.refreshFields(null);
        this.error = null;
        super.open();
    }

    public int rgb() {
        return Mth.hsvToRgb(this.hue / 360.0F, this.sat, this.val) & 0xFFFFFF;
    }

    private void setRgb(int rgb) {
        float r = (rgb >> 16 & 255) / 255.0F, g = (rgb >> 8 & 255) / 255.0F, b = (rgb & 255) / 255.0F;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), d = max - min;
        if (d > 0.0F) {
            float h;
            if (max == r) h = (g - b) / d % 6.0F;
            else if (max == g) h = (b - r) / d + 2.0F;
            else h = (r - g) / d + 4.0F;
            h *= 60.0F;
            this.hue = h < 0.0F ? h + 360.0F : h;
        }
        this.sat = max == 0.0F ? 0.0F : d / max;
        this.val = max;
    }

    // ------------------------------------------------------------------------------------------------- widgets

    @Override
    protected void layout() {
        int inner = this.w - 2 * PAD;
        int favRows = this.favRows();
        int fixed = 4 + LABEL_H + FIELD_H + 2 + LABEL_H + LABEL_H + 38 + 4 + LABEL_H + favRows * (CHIP + CHIP_GAP) + 2 + LABEL_H + CHIP + 6 + BTN_H;
        this.sqX = this.x + PAD;
        this.sqY = this.y + PAD;
        this.sqH = Math.max(36, Math.min(120, this.h - 2 * PAD - fixed));
        this.sqW = inner - HUE_W - SWATCH_W - 8;
        this.hueX = this.sqX + this.sqW + 4;
        this.swX = this.hueX + HUE_W + 4;
        this.fieldY = this.sqY + this.sqH + 4 + LABEL_H;
        this.errY = this.fieldY + FIELD_H + 2;
        this.prevY = this.errY + LABEL_H + LABEL_H;
        this.favY = this.prevY + 38 + 4 + LABEL_H;
        this.recY = this.favY + favRows * (CHIP + CHIP_GAP) + 2 + LABEL_H;
        this.btnY = this.y + this.h - PAD - BTN_H;

        this.widgets.clear();
        int fw = this.fieldW();
        this.fr = this.field(this.sqX, fw, s -> this.typedRgb());
        this.fg = this.field(this.sqX + fw + 4, fw, s -> this.typedRgb());
        this.fb = this.field(this.sqX + 2 * (fw + 4), fw, s -> this.typedRgb());
        this.fhex = this.field(this.sqX + 3 * (fw + 4), inner - 3 * (fw + 4), s -> this.typedHex());
        int bw = (inner - 4) / 2;
        this.cancel = this.widgets.add(new FramedButton(this.sqX, this.btnY, bw, BTN_H, Component.translatable("rtmr.selectmodel.cancel"), b -> this.close()));
        this.done = this.widgets.add(new FramedButton(this.sqX + bw + 4, this.btnY, bw, BTN_H, Component.translatable("rtmr.selectmodel.done"), b -> this.finish()));
        String keep = this.error;
        this.refreshFields(null);
        this.error = keep;
    }

    private int fieldW() {
        return (this.w - 2 * PAD - 3 * 4) / 5;
    }

    private EditBox field(int x, int w, Consumer<String> responder) {
        EditBox box = this.widgets.add(new EditBox(this.font, x + 1, this.fieldY + 1, w - 2, FIELD_H - 2, Component.empty()));
        box.setMaxLength(10);
        box.setResponder(s -> {
            if (!this.updating) responder.accept(s);
        });
        return box;
    }

    private int chipsPerRow() {
        return Math.max(1, (this.w - 2 * PAD + CHIP_GAP) / (CHIP + CHIP_GAP));
    }

    private int favRows() {
        int n = SavedColors.get().favorites.size() + 1;
        return Math.max(1, (n + this.chipsPerRow() - 1) / this.chipsPerRow());
    }

    /** the fields from the colour; {@code skip} = the field group being typed in (rgb or hex) */
    private void refreshFields(EditBox skip) {
        if (this.fr == null) return;
        this.updating = true;
        int c = this.rgb();
        if (skip != this.fr) {
            this.fr.setValue(String.valueOf(c >> 16 & 255));
            this.fg.setValue(String.valueOf(c >> 8 & 255));
            this.fb.setValue(String.valueOf(c & 255));
        }
        if (skip != this.fhex) this.fhex.setValue(SavedColors.hex(c));
        this.updating = false;
        this.error = null;
    }

    private void typedRgb() {
        int[] v = new int[3];
        EditBox[] boxes = {this.fr, this.fg, this.fb};
        for (int i = 0; i < 3; ++i) {
            String s = boxes[i].getValue().trim();
            if (!s.matches("\\d{1,3}") || Integer.parseInt(s) > 255) {
                this.error = Component.translatable("rtmr.selectmodel.color.err_rgb").getString();
                return;
            }
            v[i] = Integer.parseInt(s);
        }
        this.setRgb(v[0] << 16 | v[1] << 8 | v[2]);
        this.refreshFields(this.fr);
    }

    private void typedHex() {
        Matcher m = HEX.matcher(this.fhex.getValue().trim());
        if (!m.matches()) {
            this.error = Component.translatable("rtmr.selectmodel.color.err_hex").getString();
            return;
        }
        this.setRgb(Integer.parseInt(m.group(2), 16));
        this.refreshFields(this.fhex);
    }

    private void pick(int rgb) {
        this.setRgb(rgb);
        this.refreshFields(null);
    }

    private void finish() {
        if (this.error != null && this.dragging == 0) {
            // a wrong value in a field: the colour shown is the last good one, which is what done takes
            this.refreshFields(null);
        }
        int c = this.rgb();
        SavedColors.get().used(c);
        this.onDone.accept(c);
        this.close();
    }

    // ------------------------------------------------------------------------------------------------- drawing

    @Override
    protected void renderContent(GuiGraphics g, int mx, int my, float pt) {
        // the square: each column a gradient from the column's full-brightness colour down to black
        for (int i = 0; i < this.sqW; ++i) {
            int top = 0xFF000000 | Mth.hsvToRgb(this.hue / 360.0F, i / (float) Math.max(1, this.sqW - 1), 1.0F);
            g.fillGradient(this.sqX + i, this.sqY, this.sqX + i + 1, this.sqY + this.sqH, top, 0xFF000000);
        }
        SelectModelTextures.draw(g, SelectModelTextures.SWATCH_FRAME, this.sqX - 1, this.sqY - 1, this.sqW + 2, this.sqH + 2);
        int kx = this.sqX + Math.round(this.sat * (this.sqW - 1)), ky = this.sqY + Math.round((1.0F - this.val) * (this.sqH - 1));
        SelectModelTextures.draw(g, SelectModelTextures.KNOB, kx - 3, ky - 3);
        for (int s = 0; s < 6; ++s) {
            int y0 = this.sqY + this.sqH * s / 6, y1 = this.sqY + this.sqH * (s + 1) / 6;
            g.fillGradient(this.hueX, y0, this.hueX + HUE_W, y1, 0xFF000000 | Mth.hsvToRgb(s / 6.0F, 1.0F, 1.0F), 0xFF000000 | Mth.hsvToRgb(((s + 1) % 6) / 6.0F, 1.0F, 1.0F));
        }
        SelectModelTextures.draw(g, SelectModelTextures.SWATCH_FRAME, this.hueX - 1, this.sqY - 1, HUE_W + 2, this.sqH + 2);
        int hy = this.sqY + Math.round(this.hue / 360.0F * (this.sqH - 1));
        SelectModelTextures.draw(g, SelectModelTextures.HUE_MARK, this.hueX - 2, hy - 1, HUE_W + 4, 3);

        int c = 0xFF000000 | this.rgb();
        int half = (this.sqH - 2 * LABEL_H) / 2;
        g.drawString(this.font, Component.translatable("rtmr.selectmodel.color.new"), this.swX, this.sqY, 0x404040, false);
        swatch(g, this.swX, this.sqY + LABEL_H, SWATCH_W, half, c);
        swatch(g, this.swX, this.sqY + LABEL_H + half, SWATCH_W, half, 0xFF000000 | this.original);
        g.drawString(this.font, Component.translatable("rtmr.selectmodel.color.original"), this.swX, this.sqY + LABEL_H + 2 * half + 1, 0x404040, false);

        int fw = this.fieldW();
        int ly = this.fieldY - LABEL_H + 1;
        g.drawString(this.font, "R", this.sqX, ly, 0x404040, false);
        g.drawString(this.font, "G", this.sqX + fw + 4, ly, 0x404040, false);
        g.drawString(this.font, "B", this.sqX + 2 * (fw + 4), ly, 0x404040, false);
        g.drawString(this.font, Component.translatable("rtmr.selectmodel.color.hex"), this.sqX + 3 * (fw + 4), ly, 0x404040, false);
        String err = this.error != null ? this.error : SavedColors.get().problem();
        if (err != null) g.drawString(this.font, this.font.plainSubstrByWidth(err, this.w - 2 * PAD), this.sqX, this.errY, 0xC01010, false);

        g.drawString(this.font, Component.translatable("rtmr.selectmodel.color.preview"), this.sqX, this.prevY - LABEL_H, 0x404040, false);
        this.renderSamples(g, this.sqX, this.prevY, c);

        g.drawString(this.font, Component.translatable("rtmr.selectmodel.color.favorites"), this.sqX, this.favY - LABEL_H, 0x404040, false);
        Component hint = Component.translatable("rtmr.selectmodel.color.favorites_hint");
        g.drawString(this.font, hint, this.x + this.w - PAD - this.font.width(hint), this.favY - LABEL_H, 0x606060, false);
        List<Integer> fav = SavedColors.get().favorites;
        for (int i = 0; i <= fav.size(); ++i) {
            if (i == fav.size() && fav.size() >= SavedColors.MAX_FAVORITES) break;
            int cx = this.chipX(i), cy = this.chipY(i);
            boolean over = mx >= cx && mx < cx + CHIP && my >= cy && my < cy + CHIP;
            if (i < fav.size()) {
                swatch(g, cx, cy, CHIP, CHIP, 0xFF000000 | fav.get(i));
                if (over && this.pressedFav >= 0 && this.pressedFav != i) {
                    SelectModelTextures.draw(g, SelectModelTextures.HOVER_FRAME, cx - 1, cy - 1, CHIP + 2, CHIP + 2);
                }
            } else {
                SelectModelTextures.draw(g, SelectModelTextures.ADD_CHIP, cx, cy, CHIP, CHIP);
                if (over) SelectModelTextures.draw(g, SelectModelTextures.HOVER_FRAME, cx, cy, CHIP, CHIP);
            }
        }
        g.drawString(this.font, Component.translatable("rtmr.selectmodel.color.recent"), this.sqX, this.recY - LABEL_H, 0x404040, false);
        List<Integer> rec = SavedColors.get().recent;
        for (int i = 0; i < rec.size(); ++i) swatch(g, this.sqX + i * (CHIP + CHIP_GAP), this.recY, CHIP, CHIP, 0xFF000000 | rec.get(i));
    }

    /** the Swing chooser's preview: colour squares on white / black, sample text, a large swatch */
    private void renderSamples(GuiGraphics g, int x, int y, int c) {
        int s = 16, gap = 2;
        int[] bg = {0xFFFFFFFF, 0xFF000000, 0xFFFFFFFF, c, 0xFFFFFFFF, 0xFF000000};
        for (int i = 0; i < 6; ++i) {
            int bx = x + i % 3 * (s + gap), by = y + i / 3 * (s + gap);
            g.fill(bx, by, bx + s, by + s, bg[i]);
            if (i < 3) {
                g.fill(bx + 4, by + 4, bx + 12, by + 12, c);
                g.fill(bx + 7, by + 7, bx + 10, by + 10, i == 2 ? 0xFF000000 : 0xFFFFFFFF);
            } else if (i > 3) {
                g.fill(bx + 2, by + 2, bx + 14, by + 14, c);
            }
        }
        int tx = x + 3 * (s + gap) + 4, tw = this.font.width(SAMPLE) + 4;
        for (int i = 0; i < 6; ++i) {
            int bx = tx + i % 2 * (tw + 2), by = y + i / 2 * 12;
            boolean onColour = i / 2 == 1;
            g.fill(bx, by, bx + tw, by + 11, onColour ? c : 0xFFFFFFFF);
            g.drawString(this.font, SAMPLE, bx + 2, by + 2, onColour ? 0x000000 : c & 0xFFFFFF, false);
        }
        int big = 34, bx = tx + 2 * (tw + 2) + 4;
        if (bx + big <= this.x + this.w - PAD) g.fill(bx, y, bx + big, y + big, c);
    }

    /** a colour in the texture's swatch frame */
    private static void swatch(GuiGraphics g, int x, int y, int w, int h, int argb) {
        g.fill(x, y, x + w, y + h, argb);
        SelectModelTextures.draw(g, SelectModelTextures.SWATCH_FRAME, x, y, w, h);
    }

    private int chipX(int i) {
        return this.sqX + i % this.chipsPerRow() * (CHIP + CHIP_GAP);
    }

    private int chipY(int i) {
        return this.favY + i / this.chipsPerRow() * (CHIP + CHIP_GAP);
    }

    // ------------------------------------------------------------------------------------------------- input

    private int favAt(double mx, double my) {
        List<Integer> fav = SavedColors.get().favorites;
        for (int i = 0; i <= fav.size(); ++i) {
            int cx = this.chipX(i), cy = this.chipY(i);
            if (mx >= cx && mx < cx + CHIP && my >= cy && my < cy + CHIP) return i;
        }
        return -1;
    }

    @Override
    protected void clickContent(double mx, double my, int button) {
        SavedColors saved = SavedColors.get();
        int half = (this.sqH - 2 * LABEL_H) / 2;
        if (button == 0 && mx >= this.sqX && mx < this.sqX + this.sqW && my >= this.sqY && my < this.sqY + this.sqH) {
            this.dragging = 1;
            this.dragContent(mx, my, 0);
        } else if (button == 0 && mx >= this.hueX && mx < this.hueX + HUE_W && my >= this.sqY && my < this.sqY + this.sqH) {
            this.dragging = 2;
            this.dragContent(mx, my, 0);
        } else if (button == 0 && mx >= this.swX && mx < this.swX + SWATCH_W && my >= this.sqY + LABEL_H + half && my < this.sqY + LABEL_H + 2 * half) {
            this.pick(this.original);
        } else if (my >= this.recY && my < this.recY + CHIP && mx >= this.sqX) {
            int i = (int) ((mx - this.sqX) / (CHIP + CHIP_GAP));
            if (button == 0 && i < saved.recent.size()) this.pick(saved.recent.get(i));
        } else {
            int i = this.favAt(mx, my);
            if (i < 0) return;
            if (i == saved.favorites.size()) {
                if (button != 0 || saved.favorites.size() >= SavedColors.MAX_FAVORITES) return;
                int c = this.rgb();
                if (saved.favorites.contains(c)) {
                    this.error = Component.translatable("rtmr.selectmodel.color.err_dup").getString();
                    return;
                }
                saved.favorites.add(c);
                saved.save();
                this.layout();
            } else if (button == 1) {
                saved.favorites.remove(i);
                saved.save();
                this.layout();
            } else if (button == 0) {
                this.pressedFav = i;
            }
        }
    }

    @Override
    protected boolean dragContent(double mx, double my, int button) {
        if (this.dragging == 1) {
            this.sat = (float) Mth.clamp((mx - this.sqX) / Math.max(1, this.sqW - 1), 0.0D, 1.0D);
            this.val = 1.0F - (float) Mth.clamp((my - this.sqY) / Math.max(1, this.sqH - 1), 0.0D, 1.0D);
            this.refreshFields(null);
            return true;
        }
        if (this.dragging == 2) {
            this.hue = (float) Mth.clamp((my - this.sqY) / Math.max(1, this.sqH - 1), 0.0D, 1.0D) * 359.9F;
            this.refreshFields(null);
            return true;
        }
        return this.pressedFav >= 0;
    }

    @Override
    protected boolean releaseContent(double mx, double my, int button) {
        boolean was = this.dragging != 0;
        this.dragging = 0;
        if (this.pressedFav < 0) return was;
        SavedColors saved = SavedColors.get();
        int from = this.pressedFav, to = this.favAt(mx, my);
        this.pressedFav = -1;
        if (to == from) {
            this.pick(saved.favorites.get(from));
        } else if (to >= 0 && to < saved.favorites.size()) {
            saved.favorites.add(to, saved.favorites.remove(from));
            saved.save();
        }
        return true;
    }

    @Override
    public void close() {
        this.dragging = 0;
        this.pressedFav = -1;
        super.close();
    }
}
