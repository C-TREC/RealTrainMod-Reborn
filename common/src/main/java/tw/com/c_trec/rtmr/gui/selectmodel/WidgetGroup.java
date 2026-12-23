package tw.com.c_trec.rtmr.gui.selectmodel;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;

import java.util.ArrayList;
import java.util.List;

/**
 * Model screen: vanilla widgets of one part of the model screen with their own focus. The model screen
 * keeps RTM's 1.12-style screen class (pack scripts and subclasses use it), whose input does not reach vanilla widgets,
 * so each part hands mouse and keys to its widgets here.
 */
@Environment(EnvType.CLIENT)
public final class WidgetGroup {
    private final List<AbstractWidget> widgets = new ArrayList<>();
    private AbstractWidget focused;
    private AbstractWidget pressed;

    public <T extends AbstractWidget> T add(T w) {
        this.widgets.add(w);
        return w;
    }

    public void remove(AbstractWidget w) {
        this.widgets.remove(w);
        if (this.focused == w) this.focus(null);
        if (this.pressed == w) this.pressed = null;
    }

    public void clear() {
        this.focus(null);
        this.pressed = null;
        this.widgets.clear();
    }

    public List<AbstractWidget> widgets() {
        return this.widgets;
    }

    public void render(GuiGraphics g, int mx, int my, float pt, float alpha) {
        for (AbstractWidget w : this.widgets) {
            w.setAlpha(alpha);
            // text fields draw at full opacity themselves: the shader colour fades them
            g.setColor(1.0F, 1.0F, 1.0F, alpha);
            w.render(g, mx, my, pt);
        }
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    public void tick() {
        for (AbstractWidget w : this.widgets) if (w instanceof EditBox e) e.tick();
    }

    public void focus(AbstractWidget w) {
        if (this.focused != null && this.focused != w) this.focused.setFocused(false);
        this.focused = w;
        if (w != null) w.setFocused(true);
    }

    public AbstractWidget focused() {
        return this.focused;
    }

    /** a text box has the keyboard */
    public boolean typing() {
        return this.focused instanceof EditBox e && e.isVisible();
    }

    public boolean mouseClicked(double mx, double my, int button) {
        for (int i = this.widgets.size() - 1; i >= 0; --i) {
            AbstractWidget w = this.widgets.get(i);
            if (!w.visible || !w.isMouseOver(mx, my)) continue;
            this.focus(w instanceof EditBox ? w : null);
            if (w.mouseClicked(mx, my, button)) {
                this.pressed = w;
                return true;
            }
            return w instanceof EditBox;
        }
        this.focus(null);
        return false;
    }

    public boolean mouseReleased(double mx, double my, int button) {
        AbstractWidget p = this.pressed;
        this.pressed = null;
        return p != null && p.mouseReleased(mx, my, button);
    }

    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        return this.pressed != null && this.pressed.mouseDragged(mx, my, button, dx, dy);
    }

    public boolean mouseScrolled(double mx, double my, double delta) {
        for (int i = this.widgets.size() - 1; i >= 0; --i) {
            AbstractWidget w = this.widgets.get(i);
            if (w.visible && w.isMouseOver(mx, my) && w.mouseScrolled(mx, my, delta)) return true;
        }
        return false;
    }

    public boolean keyPressed(int key, int scan, int mods) {
        return this.focused != null && this.focused.keyPressed(key, scan, mods);
    }

    public boolean charTyped(char c, int mods) {
        return this.focused != null && this.focused.charTyped(c, mods);
    }
}
