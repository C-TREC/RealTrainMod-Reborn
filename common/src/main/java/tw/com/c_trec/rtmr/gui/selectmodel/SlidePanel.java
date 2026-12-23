package tw.com.c_trec.rtmr.gui.selectmodel;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import tw.com.c_trec.rtmr.formation.client.FormationWidgets;

/**
 * Model screen: a window of the model screen that slides in from the right and fades in (the DataMap and
 * colour panels), drawn over everything else. Only an open panel takes input.
 */
@Environment(EnvType.CLIENT)
public abstract class SlidePanel {
    private static final double SLIDE_MS = 350.0D;
    /** how far right of its place the panel starts */
    private static final int SLIDE_PX = 60;
    protected static final int PAD = 6;

    protected final Font font = Minecraft.getInstance().font;
    protected final WidgetGroup widgets = new WidgetGroup();
    private final Anim.Toggle slide = new Anim.Toggle(SLIDE_MS);
    protected int x, y, w, h;
    private final int prefW;

    protected SlidePanel(int width) {
        this.prefW = width;
    }

    /** the panel against {@code right}, from {@code top} to {@code bottom}, at most {@code maxW} wide */
    public void place(int right, int top, int bottom, int maxW) {
        this.w = Math.min(this.prefW, maxW);
        this.x = right - this.w;
        this.y = top;
        this.h = bottom - top;
        this.layout();
    }

    /** puts the widgets for x / y / w / h */
    protected abstract void layout();

    public void open() {
        this.slide.set(true);
    }

    public void close() {
        this.slide.set(false);
        this.widgets.focus(null);
    }

    /** the keyboard goes elsewhere */
    public void unfocus() {
        this.widgets.focus(null);
    }

    public boolean isOpen() {
        return this.slide.on();
    }

    /** the slide's progress, 0 .. 1 */
    public double slide() {
        return this.slide.progress();
    }

    public boolean contains(double mx, double my) {
        return this.isOpen() && mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h;
    }

    private int offset() {
        return (int) Math.round(SLIDE_PX * (1.0D - this.slide.eased()));
    }

    public void render(GuiGraphics g, int mouseX, int mouseY, float pt) {
        this.slide.step();
        if (this.slide.gone()) return;
        float alpha = (float) this.slide.eased();
        int dx = this.offset();
        int mx = this.isOpen() ? mouseX - dx : -1, my = this.isOpen() ? mouseY : -1;
        g.pose().pushPose();
        g.pose().translate(dx, 0.0F, 400.0F);
        RenderSystem.enableBlend();
        g.setColor(1.0F, 1.0F, 1.0F, alpha);
        FormationWidgets.nine(g, FormationWidgets.WINDOW, this.x, this.y, this.w, this.h, 4);
        this.renderContent(g, mx, my, pt);
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        this.widgets.render(g, mx, my, pt, alpha);
        this.renderOver(g, mx, my, pt);
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        g.pose().popPose();
    }

    /** drawn under the widgets, with the panel's fade as the shader colour */
    protected abstract void renderContent(GuiGraphics g, int mx, int my, float pt);

    /** drawn over the widgets (open lists) */
    protected void renderOver(GuiGraphics g, int mx, int my, float pt) {
    }

    public void tick() {
        if (this.isOpen()) this.widgets.tick();
    }

    public boolean mouseClicked(double mx, double my, int button) {
        if (!this.isOpen()) return false;
        mx -= this.offset();
        if (this.clickOver(mx, my, button)) return true;
        if (this.widgets.mouseClicked(mx, my, button)) return true;
        this.clickContent(mx, my, button);
        return mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h;
    }

    public boolean mouseReleased(double mx, double my, int button) {
        if (!this.isOpen()) return false;
        mx -= this.offset();
        return this.releaseContent(mx, my, button) | this.widgets.mouseReleased(mx, my, button);
    }

    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (!this.isOpen()) return false;
        mx -= this.offset();
        return this.dragContent(mx, my, button) || this.widgets.mouseDragged(mx, my, button, dx, dy);
    }

    public boolean mouseScrolled(double mx, double my, double delta) {
        if (!this.isOpen()) return false;
        mx -= this.offset();
        return this.scrollOver(mx, my, delta) || this.widgets.mouseScrolled(mx, my, delta)
                || mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h;
    }

    /** a click for an open list over the widgets (true = taken) */
    protected boolean clickOver(double mx, double my, int button) {
        return false;
    }

    /** a click on the panel outside its widgets */
    protected void clickContent(double mx, double my, int button) {
    }

    protected boolean dragContent(double mx, double my, int button) {
        return false;
    }

    protected boolean releaseContent(double mx, double my, int button) {
        return false;
    }

    protected boolean scrollOver(double mx, double my, double delta) {
        return false;
    }

    public boolean keyPressed(int key, int scan, int mods) {
        return this.isOpen() && this.widgets.keyPressed(key, scan, mods);
    }

    public boolean charTyped(char c, int mods) {
        return this.isOpen() && this.widgets.charTyped(c, mods);
    }

    /** Esc: an open list inside the panel closes first (true = handled) */
    public boolean escapeInside() {
        return false;
    }
}
