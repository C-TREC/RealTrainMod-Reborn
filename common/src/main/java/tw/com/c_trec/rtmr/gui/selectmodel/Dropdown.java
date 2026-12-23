package tw.com.c_trec.rtmr.gui.selectmodel;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import tw.com.c_trec.rtmr.gui.DropdownList;

import java.util.List;
import java.util.function.Consumer;

/** Model screen: the list a drop-down button opens under itself, in the model screen's art */
@Environment(EnvType.CLIENT)
final class Dropdown {
    private static final DropdownList.Style STYLE = new DropdownList.Style(200.0F, 3, 6, 0xFFFFFF, 0xFFFFFF, 4, 3, 6,
            (g, x, y, w, h) -> SelectModelTextures.draw(g, SelectModelTextures.LIST_BACK, x, y, w, h),
            (g, x, y, w, h) -> SelectModelTextures.draw(g, SelectModelTextures.LIST_HOVER, x, y, w, h),
            (g, x, y, w, h) -> SelectModelTextures.draw(g, SelectModelTextures.STRIP, x, y, w, h));
    private final List<String> values;
    private final Consumer<String> chosen;
    private final DropdownList list;

    /** opens under (or, without room, over) the box x, y, w, h; {@code bottom} = lowest y the list may reach */
    Dropdown(List<String> values, String current, int x, int y, int w, int h, int bottom, Consumer<String> chosen) {
        this.values = values;
        this.chosen = chosen;
        this.list = new DropdownList(STYLE, values::size, values::get, values.indexOf(current));
        int listH = this.list.height();
        this.list.place(x, y + h + listH <= bottom ? y + h : y - listH, w);
    }

    void render(GuiGraphics g, int mx, int my) {
        this.list.render(g, mx, my, -1);
    }

    /** true = the click was on the list (a value chosen) */
    boolean click(double mx, double my) {
        if (!this.list.contains(mx, my)) return false;
        int row = this.list.rowAt(my);
        if (row >= 0 && row < this.list.rows()) this.chosen.accept(this.values.get(this.list.first() + row));
        return true;
    }

    void scroll(double delta) {
        this.list.scroll(delta);
    }
}
