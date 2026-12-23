package tw.com.c_trec.rtmr.gui;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.function.IntFunction;
import java.util.function.IntSupplier;

/**
 * The list a drop-down button opens: up to {@link #MAX_ROWS} labels drawn over everything else, the row under the mouse
 * marked, the wheel scrolling a longer list with a thumb at the right edge. The owner places it ({@link #place}) and
 * gives its look ({@link Style}), so the model screen and the formation tool share the list but keep their own art.
 */
@Environment(EnvType.CLIENT)
public final class DropdownList {
    public static final int ROW_H = 11, MAX_ROWS = 10;

    /** paints one part of the list into the rectangle x, y, w, h */
    @FunctionalInterface
    public interface Paint {
        void draw(GuiGraphics g, int x, int y, int w, int h);
    }

    /**
     * the look of a list
     *
     * @param z            how far in front of the screen the list is drawn
     * @param textX        the labels' distance from the left edge
     * @param textMargin   the part of the width a label may not use
     * @param textColor    a label's colour
     * @param currentColor the current value's label colour
     * @param thumbInset   the thumb's left edge, from the right edge of the list
     * @param thumbWidth   the thumb's width
     * @param minThumb     the thumb's least height
     * @param background   the list's back (the whole list)
     * @param hover        the row under the mouse (inside the list's 1-pixel edge)
     * @param thumb        the scroll position's thumb
     */
    public record Style(float z, int textX, int textMargin, int textColor, int currentColor, int thumbInset, int thumbWidth,
                        int minThumb, Paint background, Paint hover, Paint thumb) {
    }

    private final Style style;
    private final IntSupplier count;
    private final IntFunction<String> label;
    private int x, y, width;
    /** the value in the top row */
    private int first;

    /**
     * a list of {@code count} labels scrolled so that {@code current} (-1: none) is in the middle where it can be;
     * {@link #place} it before it is drawn
     */
    public DropdownList(Style style, IntSupplier count, IntFunction<String> label, int current) {
        this.style = style;
        this.count = count;
        this.label = label;
        int rows = this.rows();
        this.first = Math.max(0, Math.min(Math.max(0, count.getAsInt() - rows), current - rows / 2));
    }

    public void place(int x, int y, int width) {
        this.x = x;
        this.y = y;
        this.width = width;
    }

    public int x() {
        return this.x;
    }

    public int y() {
        return this.y;
    }

    /** the rows shown */
    public int rows() {
        return Math.min(MAX_ROWS, this.count.getAsInt());
    }

    public int height() {
        return this.rows() * ROW_H + 2;
    }

    /** the value in the top row */
    public int first() {
        return this.first;
    }

    public void render(GuiGraphics g, int mouseX, int mouseY, int current) {
        Font font = Minecraft.getInstance().font;
        Style s = this.style;
        int rows = this.rows(), count = this.count.getAsInt(), h = rows * ROW_H + 2;
        g.pose().pushPose();
        g.pose().translate(0.0F, 0.0F, s.z());
        s.background().draw(g, this.x, this.y, this.width, h);
        for (int r = 0; r < rows; ++r) {
            int i = this.first + r;
            if (i >= count) break;
            int rowY = this.y + 1 + r * ROW_H;
            boolean over = mouseX >= this.x && mouseX < this.x + this.width && mouseY >= rowY && mouseY < rowY + ROW_H;
            if (over) s.hover().draw(g, this.x + 1, rowY, this.width - 2, ROW_H);
            int color = i == current ? s.currentColor() : s.textColor();
            g.drawString(font, font.plainSubstrByWidth(this.label.apply(i), this.width - s.textMargin()), this.x + s.textX(), rowY + 2, color, false);
        }
        if (count > rows) {
            int thumbH = Math.max(s.minThumb(), h * rows / count);
            int thumbY = this.y + (h - thumbH) * this.first / Math.max(1, count - rows);
            s.thumb().draw(g, this.x + this.width - s.thumbInset(), thumbY, s.thumbWidth(), thumbH);
        }
        g.pose().popPose();
    }

    public boolean contains(double mouseX, double mouseY) {
        return mouseX >= this.x && mouseX < this.x + this.width && mouseY >= this.y && mouseY < this.y + this.height();
    }

    /** the row (0 = the top one shown) at a height; past the last row at the list's lower edge */
    public int rowAt(double mouseY) {
        return (int) ((mouseY - this.y - 1) / ROW_H);
    }

    /** the wheel: one value per notch */
    public void scroll(double delta) {
        this.first = Math.max(0, Math.min(Math.max(0, this.count.getAsInt() - this.rows()), this.first - (int) Math.signum(delta)));
    }
}
