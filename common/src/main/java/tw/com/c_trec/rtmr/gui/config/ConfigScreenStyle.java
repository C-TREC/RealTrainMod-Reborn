package tw.com.c_trec.rtmr.gui.config;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.compat.gui.Gui;

/** The panels, bars and marks of the RTM config screen. */
@Environment(EnvType.CLIENT)
public final class ConfigScreenStyle {
    public static final int TEXT = 0xFFFFFF;
    public static final int TEXT_DIM = 0xA0A0A0;
    public static final int TEXT_OFF = 0x606060;
    public static final int TEXT_GROUP = 0xD0D0D0;
    public static final int VALUE_ON = 0x7CE07C;
    public static final int VALUE_OFF = 0xFF7B7B;
    public static final int SCROLLBAR_WIDTH = 4;

    private static final int ACCENT = 0xFFFFD35A;
    private static final int BAR = 0xC0101010;
    private static final int LIST = 0x90000000;
    private static final int SIDE = 0x50000000;
    private static final int LINE = 0x38FFFFFF;
    private static final int CHOSEN = 0x38FFFFFF;
    private static final int HOVERED = 0x1CFFFFFF;
    private static final int MIN_THUMB_HEIGHT = 16;

    private ConfigScreenStyle() {
    }

    /** title bar, group list, option list and button bar, with lines between them */
    public static void panels(int width, int height, int top, int bottom, int groupWidth) {
        Gui.drawRect(0, 0, width, top, BAR);
        Gui.drawRect(0, top, width, bottom, LIST);
        Gui.drawRect(0, top, groupWidth, bottom, SIDE);
        Gui.drawRect(0, bottom, width, height, BAR);
        Gui.drawRect(0, top - 1, width, top, LINE);
        Gui.drawRect(0, bottom, width, bottom + 1, LINE);
        Gui.drawRect(groupWidth - 1, top, groupWidth, bottom, LINE);
    }

    public static void group(int y, int width, int height, boolean chosen, boolean hovered) {
        if (chosen) {
            Gui.drawRect(0, y, width - 1, y + height, CHOSEN);
            Gui.drawRect(0, y, 2, y + height, ACCENT);
        } else if (hovered) {
            Gui.drawRect(0, y, width - 1, y + height, HOVERED);
        }
    }

    /** between groups of different config files */
    public static void groupLine(int y, int width) {
        Gui.drawRect(6, y, width - 7, y + 1, LINE);
    }

    public static void hoveredRow(int left, int y, int right, int height) {
        Gui.drawRect(left, y, right, y + height, HOVERED);
    }

    /** beside a name whose value was changed and is not saved yet */
    public static void changedMark(int x, int centerY) {
        Gui.drawRect(x, centerY - 1, x + 3, centerY + 2, ACCENT);
    }

    /** the scroll bar of a list with more rows than fit */
    public static void scrollbar(int x, int top, int bottom, int scroll, int content) {
        int view = bottom - top;
        int thumb = thumbHeight(view, content);
        int y = top + scroll * (view - thumb) / (content - view);
        Gui.drawRect(x, top, x + SCROLLBAR_WIDTH, bottom, 0x60000000);
        Gui.drawRect(x, y, x + SCROLLBAR_WIDTH, y + thumb, 0xFF8B8B8B);
        Gui.drawRect(x, y, x + SCROLLBAR_WIDTH - 1, y + thumb - 1, 0xFFC6C6C6);
    }

    /** the scroll position that puts the middle of the thumb at the mouse */
    public static int scrollAt(int mouseY, int top, int bottom, int content) {
        int view = bottom - top;
        int thumb = thumbHeight(view, content);
        return (mouseY - top - thumb / 2) * (content - view) / (view - thumb);
    }

    private static int thumbHeight(int view, int content) {
        return Math.max(MIN_THUMB_HEIGHT, view * view / content);
    }
}
