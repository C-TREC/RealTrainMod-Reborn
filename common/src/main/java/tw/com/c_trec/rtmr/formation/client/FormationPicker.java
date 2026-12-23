package tw.com.c_trec.rtmr.formation.client;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.modelpack.ModelPackManager;
import jp.ngt.rtm.modelpack.cfg.TrainConfig;
import jp.ngt.rtm.modelpack.modelset.ResourceSet;
import jp.ngt.rtm.modelpack.state.ResourceState;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import org.joml.Matrix4f;
import tw.com.c_trec.rtmr.formation.FormationPlan;
import tw.com.c_trec.rtmr.gui.ModelList;

import java.util.ArrayList;
import java.util.List;

/**
 * The train list of the formation screen. It slides out from
 * behind the window on the left (the "+" opens it). The mouse over a train shows it at the place it would go, faded in
 * and blinking; a left click adds it there for good and the next one goes behind it. A left click on the selected car
 * opens it to replace that car instead. The list holds every train kind (EC / DC / CC / TC / Test), each by pack.
 */
@Environment(EnvType.CLIENT)
final class FormationPicker {
    static final int W = 196;
    private static final int SEARCH_H = 14, DONE_H = 16;
    private static final double SLIDE_MS = 280.0D, GHOST_IN_MS = 200.0D, BLINK_MS = 1100.0D;
    /** after an add, the entry still under the mouse previews again only after this (the new car is seen first) */
    private static final long QUIET_MS = 250L;
    /** the kinds in this order */
    private static final String[] KINDS = {"EC", "DC", "CC", "TC", "Test"};

    private final FormationScreen screen;
    ModelList list;
    private EditBox search;
    private Button done;
    private final List<AbstractWidget> widgets = new ArrayList<>();

    private boolean open;
    /** 0 = behind the window .. 1 = out (linear; drawn eased) */
    private double slide;
    private long slideFrame;
    /** where an added car goes; while replacing, the car replaced */
    private int at;
    private boolean replacing;

    private ResourceSet<?> ghost;
    private PreviewTrain ghostPreview;
    private long ghostSince;
    ResourceSet<?> quiet;
    private long quietUntil;
    private TextureTarget target;

    FormationPicker(FormationScreen screen) {
        this.screen = screen;
    }

    /** the widgets for the screen (the list kept, the search box and the done button re-made on every init) */
    void init() {
        Minecraft mc = Minecraft.getInstance();
        // made once: an init again (a resize, back from another screen) keeps the open groups and the scroll
        if (this.list == null) {
            List<ResourceSet<?>> sets = new ArrayList<>();
            for (ResourceSet s : ModelPackManager.INSTANCE.getModelListUnconstructed(RTMResource.TRAIN_EC.parent)) sets.add(s);
            this.list = new ModelList(0, 0, W - 12, 10, sets, FormationPicker::kindKey,
                    k -> Component.translatable("rtmr.formation.kind." + k.substring(1)), new ModelList.Listener() {
                @Override
                public void hovered(ResourceSet<?> set) {
                    FormationPicker.this.hover(set);
                }

                @Override
                public void chosen(ResourceSet<?> set) {
                    FormationPicker.this.choose(set);
                }
            });
        }
        String typed = this.search == null ? "" : this.search.getValue();
        this.search = new EditBox(mc.font, 0, 0, W - 12, SEARCH_H, Component.translatable("rtmr.formation.search"));
        this.search.setHint(Component.translatable("rtmr.formation.search"));
        this.search.setValue(typed);
        this.search.setResponder(this.list::setQuery);
        this.done = FormationWidgets.framed(Button.builder(Component.translatable("gui.done"), b -> this.close()).bounds(0, 0, W - 12, DONE_H));
        this.widgets.clear();
        this.widgets.add(this.search);
        this.widgets.add(this.list);
        this.widgets.add(this.done);
        this.disposeGhost();
    }

    /** the kind as a sortable key: its place in KINDS, then its name */
    static String kindKey(ResourceSet<?> set) {
        String sub = set.getConfig() instanceof TrainConfig cfg ? cfg.getSubType() : "?";
        for (int i = 0; i < KINDS.length; ++i) if (KINDS[i].equals(sub)) return i + sub;
        return KINDS.length + sub;
    }

    List<AbstractWidget> widgets() {
        return this.widgets;
    }

    boolean isOpen() {
        return this.open;
    }

    /** the slide, eased: 0 .. 1 */
    double shown() {
        return FormationScreen.ease(this.slide);
    }

    boolean fullyOut() {
        return this.open && this.slide >= 1.0D;
    }

    /** open to add cars at place {@code at} (0 = before car 1) */
    void openAt(int at) {
        this.at = at;
        this.replacing = false;
        this.open = true;
        this.disposeGhost();
    }

    /** open to replace car {@code i} */
    void openReplace(int i) {
        this.at = i;
        this.replacing = true;
        this.open = true;
        this.disposeGhost();
    }

    void close() {
        this.open = false;
        this.disposeGhost();
        this.screen.pickerInput(this.widgets, false);
    }

    /** the selection moved while the list is open: the next car goes behind the selected place */
    void follow(int selected, int cars) {
        if (!this.open) return;
        this.replacing = false;
        this.at = Math.max(0, Math.min(cars, selected + 1));
        this.disposeGhost();
    }

    /** where the next car goes (adding), or the car replaced */
    int at() {
        return this.at;
    }

    boolean replacing() {
        return this.replacing;
    }

    /** the slide one frame on; returns true while it moves */
    boolean step() {
        long now = Util.getMillis();
        double dt = this.slideFrame == 0L ? 0.0D : Math.min(100L, now - this.slideFrame);
        this.slideFrame = now;
        double target = this.open ? 1.0D : 0.0D;
        if (this.slide == target) return false;
        double step = dt / SLIDE_MS;
        this.slide = target > this.slide ? Math.min(target, this.slide + step) : Math.max(target, this.slide - step);
        if (this.slide >= 1.0D) this.screen.pickerInput(this.widgets, true);
        return true;
    }

    /** the list window's place */
    void place(int x, int y, int h) {
        this.search.setX(x + 6);
        this.search.setY(y + 6);
        this.list.setX(x + 6);
        this.list.setY(y + 6 + SEARCH_H + 4);
        this.list.setSize(W - 12, h - 12 - SEARCH_H - 4 - DONE_H - 4);
        this.done.setX(x + 6);
        this.done.setY(y + h - 6 - DONE_H);
    }

    void render(GuiGraphics g, int x, int y, int h, int mouseX, int mouseY, float partialTicks) {
        float alpha = (float) this.shown();
        boolean live = this.fullyOut();
        int mx = live ? mouseX : -1, my = live ? mouseY : -1;
        RenderSystem.enableBlend();
        g.setColor(1.0F, 1.0F, 1.0F, alpha);
        FormationWidgets.nine(g, FormationWidgets.WINDOW, x, y, W, h, 4);
        this.search.render(g, mx, my, partialTicks);
        this.list.render(g, mx, my, partialTicks);
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        this.done.setAlpha(alpha);
        this.done.render(g, mx, my, partialTicks);
    }

    // ------------------------------------------------------------------------------------------------- choosing

    void hover(ResourceSet<?> set) {
        if (set != null && set == this.quiet && Util.getMillis() < this.quietUntil) return;
        this.quiet = null;
        if (set == this.ghost) return;
        this.disposeGhost();
        if (set == null || !this.open) return;
        if (!this.replacing && !this.screen.hasRoom()) return;
        FormationPlan plan = this.screen.plan.copy();
        FormationPlan.Car car = new FormationPlan.Car(set.getConfig().getName(), false, freshState(set.getConfig().getName()));
        if (this.replacing) plan.cars.set(this.at, car);
        else plan.cars.add(this.at, car);
        this.ghost = set;
        this.ghostPreview = this.screen.newPreview(plan);
        this.ghostSince = Util.getMillis();
    }

    void choose(ResourceSet<?> set) {
        String name = set.getConfig().getName();
        this.disposeGhost();
        if (this.replacing) {
            this.screen.replaceCar(this.at, name, freshState(name));
            this.replacing = false;
            this.at = this.at + 1;
        } else {
            if (!this.screen.addCar(this.at, name, freshState(name))) return;
            this.at++;
        }
        this.quiet = set;
        this.quietUntil = Util.getMillis() + QUIET_MS;
    }

    /** a train item's state for the model, as RTM's model list makes it */
    private static CompoundTag freshState(String name) {
        ResourceState rs = new ResourceState(RTMResource.TRAIN_EC.parent, null);
        rs.setResourceName(name);
        rs.getResourceSet();
        return FormationPlan.cleanState(rs.writeToNBT());
    }

    /** the entry under the mouse after the quiet time: previewed again behind the car just added */
    void tick() {
        if (this.ghostPreview != null) this.ghostPreview.tick();
        if (this.quiet != null && Util.getMillis() >= this.quietUntil && this.open) {
            ResourceSet<?> q = this.quiet;
            this.quiet = null;
            this.hover(q);
        }
    }

    // ------------------------------------------------------------------------------------------------- the faded car

    /** the formation as previewed: with the faded car while one is shown */
    PreviewTrain previewOr(PreviewTrain base) {
        return this.ghostPreview != null ? this.ghostPreview : base;
    }

    /** the faded car's place in {@link #previewOr}, -1 for none */
    int ghostIndex() {
        return this.ghostPreview == null ? -1 : this.at;
    }

    /** the car of the plan drawn at place {@code i} of {@link #previewOr}, -1 for the faded car */
    int planIndex(int i) {
        if (this.ghostPreview == null) return i;
        if (i == this.at) return -1;
        return !this.replacing && i > this.at ? i - 1 : i;
    }

    /** place {@code planIndex} of the plan in {@link #previewOr} */
    int shownIndex(int planIndex) {
        if (this.ghostPreview == null || this.replacing || planIndex < this.at) return planIndex;
        return planIndex + 1;
    }

    /** the faded car's opacity now: fading in, then blinking */
    private float ghostAlpha() {
        double t = Util.getMillis() - this.ghostSince;
        double in = Math.min(1.0D, t / GHOST_IN_MS);
        double blink = 0.375D + 0.175D * Math.cos(Math.max(0.0D, t - GHOST_IN_MS) / BLINK_MS * Math.PI * 2.0D);
        return (float) (in * blink);
    }

    /**
     * the faded car: drawn alone into a picture of the window's size, then that picture over the preview at the car's
     * opacity (a model cannot be drawn half transparent itself)
     */
    void renderGhost(GuiGraphics g, Matrix4f view, double fx, double fy, double fz, float partialTicks, int x0, int y0, int w, int h) {
        if (this.ghostPreview == null) return;
        Minecraft mc = Minecraft.getInstance();
        int fw = mc.getWindow().getWidth(), fh = mc.getWindow().getHeight();
        if (this.target == null) {
            this.target = new TextureTarget(fw, fh, true, Minecraft.ON_OSX);
        } else if (this.target.width != fw || this.target.height != fh) {
            this.target.resize(fw, fh, Minecraft.ON_OSX);
        }
        g.flush();
        this.target.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
        this.target.clear(Minecraft.ON_OSX);
        this.target.bindWrite(true);
        int ghost = this.ghostIndex();
        this.ghostPreview.render(view, fx, fy, fz, partialTicks, i -> i == ghost);
        mc.getMainRenderTarget().bindWrite(true);
        double scale = mc.getWindow().getGuiScale();
        float u0 = (float) (x0 * scale / fw), u1 = (float) ((x0 + w) * scale / fw);
        float v0 = 1.0F - (float) (y0 * scale / fh), v1 = 1.0F - (float) ((y0 + h) * scale / fh);
        Matrix4f m = g.pose().last().pose();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, this.target.getColorTextureId());
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, this.ghostAlpha());
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        b.vertex(m, x0, y0 + h, 0.0F).uv(u0, v1).endVertex();
        b.vertex(m, x0 + w, y0 + h, 0.0F).uv(u1, v1).endVertex();
        b.vertex(m, x0 + w, y0, 0.0F).uv(u1, v0).endVertex();
        b.vertex(m, x0, y0, 0.0F).uv(u0, v0).endVertex();
        Tesselator.getInstance().end();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.enableDepthTest();
    }

    private void disposeGhost() {
        if (this.ghostPreview != null) this.ghostPreview.dispose();
        this.ghostPreview = null;
        this.ghost = null;
    }

    void dispose() {
        this.disposeGhost();
        if (this.target != null) {
            this.target.destroyBuffers();
            this.target = null;
        }
    }
}
