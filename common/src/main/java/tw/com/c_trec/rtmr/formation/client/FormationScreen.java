package tw.com.c_trec.rtmr.formation.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import jp.ngt.rtm.RTMConfig;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.entity.train.util.TrainState;
import jp.ngt.rtm.modelpack.cfg.TrainConfig;
import jp.ngt.rtm.modelpack.modelset.ResourceSet;
import jp.ngt.rtm.modelpack.state.ResourceState;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;
import tw.com.c_trec.rtmr.formation.FormationPlan;
import tw.com.c_trec.rtmr.formation.ItemFormationTool;
import tw.com.c_trec.rtmr.formation.PacketFormationTool;
import tw.com.c_trec.rtmr.formation.client.FormationWidgets.DropdownButton;
import tw.com.c_trec.rtmr.formation.client.FormationWidgets.GroupHeader;
import tw.com.c_trec.rtmr.formation.client.FormationWidgets.IconButton;
import tw.com.c_trec.rtmr.gui.DropdownList;
import tw.com.c_trec.rtmr.gui.ModelPacks;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The formation screen. The preview shows the whole formation as it will stand on the rails (real cars running their
 * pack scripts, {@link PreviewTrain}), at a fixed angle from above; the cars that are not selected are faded. Shift +
 * mouse wheel (or the zoom buttons, in larger steps) zooms steplessly from the whole formation to a close view of part
 * of a car; the mouse wheel slides the view along the formation and the car at the centre becomes the selected one.
 * Below it the position bar (click or drag to a car) and the buttons previous / view to the front / delete / copy /
 * turn / view to the back / next; left of the window zoom in, zoom out, the whole formation's data, save and load a
 * template. Past either end of the formation is an empty place with a "+" that opens the train list beside the window
 * ({@link FormationPicker}: every train kind, previewed in place). Left click on a car selects it, on the selected car
 * opens the list to replace it; right click shows the car's data (destination, lights, pantograph, custom buttons),
 * which slides out from behind the window while the two move to stay centred. The previous / next keys (key settings,
 * only in this screen), Delete and Ctrl+D work too. The formation is stored in the tool when the screen closes.
 */
@Environment(EnvType.CLIENT)
public class FormationScreen extends Screen {
    // FormationWidgets.BACKGROUND is painted for this layout (preview frame, bar groove)
    private static final int WIN_W = FormationWidgets.BACKGROUND.w(), WIN_H = FormationWidgets.BACKGROUND.h();
    private static final int PV_X = 8, PV_Y = 8, PV_H = 140;
    static final int PV_W = 232;
    static final int BAR_Y = 152, BAR_H = 8;
    private static final int BTN_Y = 170, BTN_W = 24, BTN_H = 20;
    private static final int SIDE_W = 22;
    private static final int PANEL_W = 176, ROW_H = 17, WIDGET_H = 15, INDENT = 6;
    /** the camera: looking down by PITCH, the line of cars turned by YAW */
    private static final float PITCH = 28.0F, YAW = -38.0F;
    /** the "+" places stand this far beyond the end couplers (blocks) */
    private static final double PLUS_GAP = 4.0D;
    private static final double BODY_MID = 2.4D;
    /** the closest zoom shows this much of the formation either side of the centre (blocks) */
    private static final double CLOSE_HALF = 2.0D;
    /**
     * Shift + wheel: one notch zooms by this share of the way between the whole formation and the closest view; the
     * zoom buttons by the larger one
     */
    static final double ZOOM_STEP = 0.08D;
    private static final double ZOOM_BUTTON_STEP = 0.25D;
    /** the wheel: one notch slides the view by this share of the length seen */
    private static final double SLIDE_SHARE = 0.15D;
    /** the view stops when the "+" place is this far inside the preview's edge (pixels) */
    private static final double VIEW_EDGE_PX = 10.0D;
    /** the data panel's slide in or out (ms) */
    private static final double PANEL_SLIDE_MS = 280.0D;

    private final InteractionHand hand;
    FormationPlan plan;
    PreviewTrain preview;
    /** -1 = the place before car 1, plan.cars.size() = the place after the last car */
    int selected;
    /** 0 = the whole formation, 1 = the closest view (log scale between); NaN until the first frame sets it */
    double zoom = Double.NaN;
    /** the place along the formation the view is aimed at; NaN = at the selected car */
    double viewS = Double.NaN;
    private boolean dirty;

    private double focusS = Double.NaN, scale = Double.NaN;
    private long lastFrame;

    int left, top;
    private IconButton bPrev, bFirst, bDelete, bCopy, bFlip, bLast, bNext, bSave, bLoad;
    IconButton bZoomIn, bZoomOut, bData;
    private IconButton bPlusFront, bPlusBack;

    enum Panel {NONE, CAR, GROUP}

    /** the panel shown (still while it slides back in), {@link #panelOpen} = it is meant to be out */
    private Panel panel = Panel.NONE;
    private boolean panelOpen;
    /** the panel's slide, 0 = behind the window .. 1 = out beside it (linear; drawn eased) */
    double panelSlide;
    private long slideFrame;
    private boolean barDrag;
    final FormationPicker picker = new FormationPicker(this);
    final FormationCarSettings carSettings = new FormationCarSettings(this);
    /** the parameters typed for a car, applied when its state is kept (a half typed text is not parsed on every key) */
    private String pendingArg;
    private int pendingArgCar = -1;
    private int panelY, panelH;
    int panelX, panelW = PANEL_W, panelScroll;
    private static final int MIN_PANEL_W = 132;
    final List<PanelRow> rows = new ArrayList<>();
    /** whole data panel: the cars of the group under the mouse, drawn unfaded */
    private int[] hoverGroup;
    private Matrix4f lastView;

    /** a data panel row: {@code under} = the fold keys that hide it, {@code indent} = its depth under them */
    record PanelRow(Component label, List<AbstractWidget> widgets, int[] group, boolean header, String[] under, int indent) {
    }

    public FormationScreen(InteractionHand hand, FormationPlan plan) {
        super(Component.translatable("rtmr.formation.title"));
        this.hand = hand;
        this.plan = plan;
        this.selected = plan.cars.isEmpty() ? 0 : 0;
    }

    public static void open(InteractionHand hand) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !ItemFormationTool.isTool(mc.player.getItemInHand(hand))) return;
        mc.setScreen(new FormationScreen(hand, FormationPlan.of(mc.player.getItemInHand(hand))));
    }

    // ------------------------------------------------------------------------------------------------- layout

    @Override
    protected void init() {
        this.bPrev = this.addRenderableWidget(new IconButton(0, 0, BTN_W, BTN_H, FormationWidgets.ICON_PREV, tip("prev"), b -> this.select(this.selected - 1)));
        this.bFirst = this.addRenderableWidget(new IconButton(0, 0, BTN_W, BTN_H, FormationWidgets.ICON_FIRST, tip("first"), b -> this.viewEnd(true)));
        this.bDelete = this.addRenderableWidget(new IconButton(0, 0, BTN_W, BTN_H, FormationWidgets.ICON_DELETE, tip("delete"), b -> this.delete()));
        this.bCopy = this.addRenderableWidget(new IconButton(0, 0, BTN_W, BTN_H, FormationWidgets.ICON_COPY, tip("copy"), b -> this.copy()));
        this.bFlip = this.addRenderableWidget(new IconButton(0, 0, BTN_W, BTN_H, FormationWidgets.ICON_FLIP, tip("flip"), b -> this.flip()));
        this.bLast = this.addRenderableWidget(new IconButton(0, 0, BTN_W, BTN_H, FormationWidgets.ICON_LAST, tip("last"), b -> this.viewEnd(false)));
        this.bNext = this.addRenderableWidget(new IconButton(0, 0, BTN_W, BTN_H, FormationWidgets.ICON_NEXT, tip("next"), b -> this.select(this.selected + 1)));
        this.bZoomIn = this.addRenderableWidget(new IconButton(0, 0, SIDE_W, SIDE_W, FormationWidgets.ICON_ZOOM_IN, tip("zoom_in"), b -> this.zoomBy(ZOOM_BUTTON_STEP)));
        this.bZoomOut = this.addRenderableWidget(new IconButton(0, 0, SIDE_W, SIDE_W, FormationWidgets.ICON_ZOOM_OUT, tip("zoom_out"), b -> this.zoomBy(-ZOOM_BUTTON_STEP)));
        this.bData = this.addRenderableWidget(new IconButton(0, 0, SIDE_W, SIDE_W, FormationWidgets.ICON_DATA_ALL, tip("data_all"),
                b -> this.openPanel(this.panelOpen && this.panel == Panel.GROUP ? Panel.NONE : Panel.GROUP)));
        this.bSave = this.addRenderableWidget(new IconButton(0, 0, SIDE_W, SIDE_W, FormationWidgets.ICON_SAVE, tip("save"), b -> this.minecraft.setScreen(new TemplateScreens.Save(this))));
        this.bLoad = this.addRenderableWidget(new IconButton(0, 0, SIDE_W, SIDE_W, FormationWidgets.ICON_LOAD, tip("load"), b -> this.minecraft.setScreen(new TemplateScreens.Load(this))));
        this.bPlusFront = this.addRenderableWidget(new IconButton(0, 0, 20, 20, FormationWidgets.ICON_PLUS, tip("add"), b -> this.openPicker(0)));
        this.bPlusBack = this.addRenderableWidget(new IconButton(0, 0, 20, 20, FormationWidgets.ICON_PLUS, tip("add"), b -> this.openPicker(this.plan.cars.size())));
        this.picker.init();
        this.carSettings.place(this.width, this.height);
        // back from another screen with the list out: its new widgets take clicks again
        if (this.picker.fullyOut()) this.pickerInput(this.picker.widgets(), true);
        this.rebuildPreview();
        this.placeWindows();
        this.buildPanel();
        this.updateButtons();
    }

    /**
     * the window, its buttons and the data panel for the panel's slide: the panel comes out from behind the window
     * while the window moves aside, so the two together stay centred
     */
    private void placeWindows() {
        double e = ease(this.panelSlide), l = this.picker.shown();
        // what stands left of the window: the side buttons, or the train list replacing them
        int leftPart = (int) Math.round((SIDE_W + 4) + (FormationPicker.W + 4 - (SIDE_W + 4)) * l);
        int alone = (this.width - WIN_W - leftPart) / 2 + leftPart;
        // narrow screens: the window goes left as far as needed, down to the edge
        int beside = Math.max(leftPart + 2, Math.min(alone - PANEL_W / 2, this.width - PANEL_W - 6 - WIN_W));
        // a screen too narrow for the list and the window: the window stays whole, the list goes past the left edge
        this.left = Math.min((int) Math.round(alone + (beside - alone) * e), this.width - WIN_W - 2);
        this.top = (this.height - WIN_H) / 2;
        int outX = beside + WIN_W + 2;
        this.panelW = Math.max(MIN_PANEL_W, Math.min(PANEL_W, this.width - outX - 2));
        outX = Math.min(outX, this.width - this.panelW);
        int inX = this.left + WIN_W - this.panelW;
        this.panelX = (int) Math.round(inX + (outX - inX) * e);
        this.panelY = this.top;
        this.panelH = WIN_H;
        int bx = this.left + (WIN_W - (7 * BTN_W + 6 * 4)) / 2, by = this.top + BTN_Y;
        IconButton[] row = {this.bPrev, this.bFirst, this.bDelete, this.bCopy, this.bFlip, this.bLast, this.bNext};
        for (int i = 0; i < row.length; ++i) {
            row[i].setX(bx + i * (BTN_W + 4));
            row[i].setY(by);
        }
        IconButton[] side = {this.bZoomIn, this.bZoomOut, this.bData, this.bSave, this.bLoad};
        for (int i = 0; i < side.length; ++i) {
            side[i].setX(this.left - SIDE_W - 4);
            side[i].setY(this.top + 8 + i * (SIDE_W + 4));
            // the train list takes their place
            side[i].setAlpha((float) (1.0D - l));
            side[i].visible = l < 1.0D;
        }
        this.picker.place(this.pickerX(), this.top, WIN_H);
        if (this.panel != Panel.NONE) this.layoutPanel();
    }

    /** the train list's left edge: out of the window's left side as it slides */
    private int pickerX() {
        int inX = this.left, outX = this.left - 4 - FormationPicker.W;
        return (int) Math.round(inX + (outX - inX) * this.picker.shown());
    }

    /** ease in and out (cubic) */
    static double ease(double t) {
        return t < 0.5D ? 4.0D * t * t * t : 1.0D - Math.pow(-2.0D * t + 2.0D, 3.0D) / 2.0D;
    }

    /** the panel's slide one frame on; a panel slid back in is dropped, one fully out takes clicks */
    private void slidePanel() {
        long now = Util.getMillis();
        double dt = this.slideFrame == 0L ? 0.0D : Math.min(100L, now - this.slideFrame);
        this.slideFrame = now;
        double target = this.panelOpen ? 1.0D : 0.0D;
        if (this.panelSlide == target) return;
        double step = dt / PANEL_SLIDE_MS;
        this.panelSlide = target > this.panelSlide ? Math.min(target, this.panelSlide + step) : Math.max(target, this.panelSlide - step);
        if (this.panelSlide >= 1.0D) this.panelInput(true);
        if (this.panelSlide <= 0.0D && !this.panelOpen) {
            this.clearPanelWidgets();
            this.panel = Panel.NONE;
        }
        this.placeWindows();
    }

    private static Component tip(String key) {
        return Component.translatable("rtmr.formation.button." + key);
    }

    int pvX() {
        return this.left + PV_X;
    }

    private int pvY() {
        return this.top + PV_Y;
    }

    void rebuildPreview() {
        if (this.preview != null) this.preview.dispose();
        this.preview = null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        this.preview = new PreviewTrain(mc.level, this.plan, mc.player.getX(), mc.player.getY(), mc.player.getZ());
        int n = this.plan.cars.size();
        this.selected = Math.max(n == 0 ? 0 : -1, Math.min(n, this.selected));
    }

    void changed() {
        this.dirty = true;
        this.rebuildPreview();
        this.viewS = Double.NaN;
        if (this.panelOpen) this.buildPanel();
        this.updateButtons();
    }

    void updateButtons() {
        int n = this.plan.cars.size();
        boolean onCar = this.selected >= 0 && this.selected < n;
        this.bPrev.active = this.selected > (n == 0 ? 0 : -1);
        this.bNext.active = this.selected < (n == 0 ? 0 : n);
        double[] range = this.viewRange(this.targetK());
        boolean aimed = !Double.isNaN(this.viewS);
        this.bFirst.active = n > 0 && (this.selected != 0 || aimed && this.viewS < range[1] - 1.0E-3);
        this.bLast.active = n > 0 && (this.selected != n - 1 || aimed && this.viewS > range[0] + 1.0E-3);
        this.bDelete.active = onCar;
        this.bCopy.active = onCar && n < RTMConfig.formationToolMaxCars;
        this.bFlip.active = onCar;
        boolean zoomable = n > 0 && !Double.isNaN(this.zoom);
        this.bZoomIn.active = n > 0 && (!zoomable || this.zoom < 1.0D);
        this.bZoomOut.active = zoomable && this.zoom > 0.0D;
        this.bData.active = n > 0;
        this.bSave.active = n > 0;
        this.bLoad.active = !FormationTemplates.all().isEmpty();
    }

    // ------------------------------------------------------------------------------------------------- editing

    public void select(int i) {
        int n = this.plan.cars.size();
        int sel = Math.max(n == 0 ? 0 : -1, Math.min(n == 0 ? 0 : n, i));
        this.viewS = this.clampView(this.slotS(sel));
        this.setSelected(sel);
    }

    /** the selection without moving the view (the view itself chose it) */
    private void setSelected(int sel) {
        int n = this.plan.cars.size();
        if (sel != this.selected) {
            this.picker.follow(sel, n);
            this.carSettings.close();
        }
        if (sel != this.selected) {
            this.selected = sel;
            if (this.panelOpen && this.panel == Panel.CAR) {
                if (sel >= 0 && sel < n) this.buildPanel(); else this.openPanel(Panel.NONE);
            }
        }
        this.updateButtons();
    }

    /** « / »: the view to the front (car 1) or the back (the last car) of the formation */
    void viewEnd(boolean front) {
        int n = this.plan.cars.size();
        if (n == 0) return;
        double[] range = this.viewRange(this.targetK());
        this.viewS = front ? range[1] : range[0];
        this.setSelected(front ? 0 : n - 1);
    }

    // ------------------------------------------------------------------------------------------------- zoom and view

    /** pixels per block showing the whole formation */
    private double wholeK() {
        PreviewTrain p = this.shownPreview();
        return this.fit(this.slotS(-1), this.slotS(p == null ? 0 : p.cars.size()), 0.9D);
    }

    /** pixels per block of the closest view */
    private double closeK() {
        return Math.max(this.wholeK(), this.fit(CLOSE_HALF, -CLOSE_HALF, 1.0D));
    }

    /** pixels per block at zoom {@code z} */
    private double kAt(double z) {
        double a = Math.log(this.wholeK()), b = Math.log(this.closeK());
        return Math.exp(a + (b - a) * z);
    }

    /** the zoom showing {@code k} pixels per block */
    private double zoomOf(double k) {
        double a = Math.log(this.wholeK()), b = Math.log(this.closeK());
        return b - a < 1.0E-6 ? 0.0D : Math.max(0.0D, Math.min(1.0D, (Math.log(k) - a) / (b - a)));
    }

    /** the zoom showing car {@code i} whole (the zoom the screen opens with) */
    double carZoom(int i) {
        PreviewTrain p = this.preview;
        if (p == null || i < 0 || i >= p.cars.size()) return 0.0D;
        PreviewTrain.Car c = p.cars.get(i);
        return this.zoomOf(this.fit(c.s + c.half, c.s - c.half, 0.8D));
    }

    /** the zoom and the view's aim, set from the selected car when not set yet */
    void ensureView() {
        if (this.preview == null || this.preview.cars.isEmpty()) return;
        if (Double.isNaN(this.zoom)) this.zoom = this.carZoom(Math.max(0, Math.min(this.preview.cars.size() - 1, this.selected)));
        if (Double.isNaN(this.viewS)) this.viewS = this.clampView(this.slotS(this.selected));
    }

    /** pixels per block the camera is going to */
    private double targetK() {
        if (this.preview == null || this.preview.cars.isEmpty()) return this.fit(10.0D, -10.0D, 0.8D);
        if (Double.isNaN(this.zoom)) this.zoom = this.carZoom(Math.max(0, Math.min(this.preview.cars.size() - 1, this.selected)));
        return this.kAt(this.zoom);
    }

    /** blocks along the formation from the preview's centre to its edge at {@code k} pixels per block */
    private double halfSeen(double k) {
        Matrix4f m = this.view(1.0D);
        double savedFocus = this.focusS;
        this.focusS = 0.0D;
        float[] a = this.project(m, 0.0D, BODY_MID), b = this.project(m, 1.0D, BODY_MID);
        this.focusS = savedFocus;
        double dx = Math.abs(b[0] - a[0]) * k + 1.0E-6, dy = Math.abs(b[1] - a[1]) * k + 1.0E-6;
        return Math.min((PV_W / 2.0D - VIEW_EDGE_PX) / dx, (PV_H / 2.0D - VIEW_EDGE_PX) / dy);
    }

    /** where the view may aim at {@code k} pixels per block: {back, front}; the same place when all of it is seen */
    private double[] viewRange(double k) {
        PreviewTrain p = this.shownPreview();
        int n = p == null ? 0 : p.cars.size();
        if (n == 0) return new double[]{0.0D, 0.0D};
        double back = this.slotS(n), front = this.slotS(-1), half = this.halfSeen(k);
        double lo = back + half, hi = front - half;
        if (lo > hi) lo = hi = (back + front) * 0.5D;
        return new double[]{lo, hi};
    }

    double clampView(double s) {
        double[] range = this.viewRange(this.targetK());
        return Math.max(range[0], Math.min(range[1], s));
    }

    /** zoom in (positive) or out by {@code step} of the way between the whole formation and the closest view */
    void zoomBy(double step) {
        if (this.preview == null || this.preview.cars.isEmpty()) return;
        this.ensureView();
        this.zoom = Math.max(0.0D, Math.min(1.0D, this.zoom + step));
        this.viewS = this.clampView(this.viewS);
        this.updateButtons();
    }

    /** the wheel: the view slides along the formation (up = to the front); the car at the centre becomes the selected one */
    void slideView(double delta) {
        if (this.preview == null || this.preview.cars.isEmpty()) return;
        this.ensureView();
        double k = this.targetK();
        double[] range = this.viewRange(k);
        if (range[1] - range[0] < 1.0E-6) return; // all of it is seen: nothing to slide
        this.viewS = Math.max(range[0], Math.min(range[1], this.viewS + Math.signum(delta) * this.halfSeen(k) * 2.0D * SLIDE_SHARE));
        this.setSelected(this.carAtS(this.viewS));
    }

    /** the car at place {@code s} along the formation (between two cars: the nearer one) */
    private int carAtS(double s) {
        PreviewTrain p = this.shownPreview();
        int best = 0;
        double bestD = Double.MAX_VALUE;
        for (int i = 0; p != null && i < p.cars.size(); ++i) {
            double d = s > p.frontEnd(i) ? s - p.frontEnd(i) : (s < p.backEnd(i) ? p.backEnd(i) - s : 0.0D);
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        return best;
    }

    private void delete() {
        int n = this.plan.cars.size();
        if (this.selected < 0 || this.selected >= n) return;
        this.plan.cars.remove(this.selected);
        if (this.selected >= this.plan.cars.size()) this.selected = this.plan.cars.size() - 1;
        if (this.plan.cars.isEmpty()) {
            this.selected = 0;
            this.openPanel(Panel.NONE);
        }
        // the open train list's place may name the car just removed, or lie past the end
        this.picker.follow(this.selected, this.plan.cars.size());
        this.changed();
    }

    private void copy() {
        int n = this.plan.cars.size();
        if (this.selected < 0 || this.selected >= n) return;
        if (!this.roomFor(1)) return;
        this.syncState(this.selected);
        this.plan.cars.add(this.selected + 1, this.plan.cars.get(this.selected).copy());
        this.selected++;
        this.picker.follow(this.selected, this.plan.cars.size());
        this.changed();
    }

    private void flip() {
        int n = this.plan.cars.size();
        if (this.selected < 0 || this.selected >= n) return;
        this.syncState(this.selected);
        FormationPlan.Car car = this.plan.cars.get(this.selected);
        car.reversed = !car.reversed;
        this.changed();
    }

    private boolean roomFor(int more) {
        if (this.plan.cars.size() + more <= RTMConfig.formationToolMaxCars) return true;
        if (this.minecraft.player != null) {
            this.minecraft.player.displayClientMessage(Component.translatable("rtmr.formation.too_many",
                    this.plan.cars.size() + more, RTMConfig.formationToolMaxCars).withStyle(ChatFormatting.RED), true);
        }
        return false;
    }

    /** the preview car's state back into the plan (what the data panels changed) */
    private void syncState(int i) {
        if (this.preview == null || i < 0 || i >= this.preview.cars.size()) return;
        if (i == this.pendingArgCar && this.pendingArg != null) {
            this.preview.cars.get(i).train.getResourceState().setArg(this.pendingArg, true);
            this.pendingArg = null;
            this.pendingArgCar = -1;
        }
        this.plan.cars.get(i).state = FormationPlan.cleanState(this.preview.cars.get(i).train.getResourceState().writeToNBT());
        this.dirty = true;
    }

    private void syncAll() {
        if (this.preview == null) return;
        for (int i = 0; i < this.preview.cars.size(); ++i) this.syncState(i);
    }

    // ------------------------------------------------------------------------------------------------- the train list

    /** the formation as previewed: with the train list's faded car while one is shown */
    PreviewTrain shownPreview() {
        return this.picker.previewOr(this.preview);
    }

    /** the "+" at place {@code at}: the train list opens, cars added there */
    void openPicker(int at) {
        this.syncAll();
        this.picker.openAt(at);
        this.pickerOpened();
    }

    /** a click on the selected car: the train list opens to replace it */
    void openPickerReplace(int car) {
        this.syncAll();
        this.picker.openReplace(car);
        this.pickerOpened();
    }

    /** the list and the data panel do not fit beside the window together: the list takes the panel's turn */
    private void pickerOpened() {
        if (this.panelOpen) this.openPanel(Panel.NONE);
        this.updateButtons();
    }

    void pickerInput(List<AbstractWidget> widgets, boolean on) {
        for (AbstractWidget w : widgets) {
            this.removeWidget(w);
            if (on) this.addWidget(w);
        }
    }

    boolean hasRoom() {
        return this.plan.cars.size() < RTMConfig.formationToolMaxCars;
    }

    PreviewTrain newPreview(FormationPlan p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return null;
        return new PreviewTrain(mc.level, p, mc.player.getX(), mc.player.getY(), mc.player.getZ());
    }

    /** the train list's choice: a new car at place {@code at}; false when the formation is full */
    boolean addCar(int at, String model, CompoundTag state) {
        if (!this.roomFor(1)) return false;
        this.syncAll();
        this.plan.cars.add(Math.max(0, Math.min(this.plan.cars.size(), at)), new FormationPlan.Car(model, false, state));
        this.selected = Math.max(0, Math.min(this.plan.cars.size() - 1, at));
        this.changed();
        return true;
    }

    /** the train list's choice for the car replaced */
    void replaceCar(int i, String model, CompoundTag state) {
        if (i < 0 || i >= this.plan.cars.size()) return;
        this.syncAll();
        FormationPlan.Car car = this.plan.cars.get(i);
        car.model = model;
        car.state = state;
        this.selected = i;
        this.changed();
    }

    /** a template loaded: replaces the formation */
    void load(FormationPlan p) {
        this.plan = p.copy();
        this.selected = 0;
        this.picker.follow(this.selected, this.plan.cars.size());
        this.viewS = Double.NaN;
        this.zoom = Double.NaN;
        // another screen is open: no slide
        this.clearPanelWidgets();
        this.panel = Panel.NONE;
        this.panelOpen = false;
        this.panelSlide = 0.0D;
        this.dirty = true;
    }

    // ------------------------------------------------------------------------------------------------- panels

    void openPanel(Panel p) {
        if (p == Panel.CAR && (this.selected < 0 || this.selected >= this.plan.cars.size())) p = Panel.NONE;
        if (p == Panel.GROUP && this.plan.cars.isEmpty()) p = Panel.NONE;
        this.drop = null;
        this.panelScroll = 0;
        if (p == Panel.NONE) {
            // the rows stay drawn while the panel slides back in (slidePanel drops them)
            this.carSettings.close();
            this.panelOpen = false;
            this.panelInput(false);
        } else {
            this.panel = p;
            this.panelOpen = true;
            this.buildPanel();
            if (this.picker.isOpen()) this.picker.close();
        }
        this.updateButtons();
    }

    private void clearPanelWidgets() {
        this.drop = null;
        for (PanelRow r : this.rows) for (AbstractWidget w : r.widgets) this.removeWidget(w);
        this.rows.clear();
    }

    /**
     * the panel's widgets take clicks only while the panel is fully out; they are drawn by {@link #renderPanel} (right of
     * the window, faded), never by the screen
     */
    private void panelInput(boolean on) {
        for (PanelRow r : this.rows) {
            for (AbstractWidget w : r.widgets) {
                this.removeWidget(w);
                if (on) this.addWidget(w);
            }
        }
    }

    private void buildPanel() {
        this.clearPanelWidgets();
        this.hoverGroup = null;
        if (this.panel == Panel.NONE || this.preview == null) return;
        if (this.panel == Panel.CAR) this.buildCarRows(this.selected);
        else this.buildGroupRows();
        this.rows.add(new PanelRow(null, List.of(this.addRenderableWidget(FormationWidgets.framed(Button.builder(Component.translatable("gui.done"),
                b -> this.openPanel(Panel.NONE)).bounds(0, 0, 10, WIDGET_H)))), null, false, NO_FOLD, 0));
        this.panelInput(this.panelOpen && this.panelSlide >= 1.0D);
        this.layoutPanel();
    }

    private List<PreviewTrain.Car> cars() {
        return this.preview == null ? List.of() : this.preview.cars;
    }

    /** a car has destinations when its config names them (the rollsign is the texture's, or drawn by the pack's script) */
    private static boolean hasRollsign(TrainConfig cfg) {
        return cfg.rollsignNames != null && cfg.rollsignNames.length > 0;
    }

    /** two cars have the same kind of destination when their rollsign texture and destination names agree */
    private static String rollsignKind(TrainConfig cfg) {
        return hasRollsign(cfg) ? cfg.rollsignTexture + "|" + String.join("\u0001", cfg.rollsignNames) : null;
    }

    private Component stateLabel(TrainState.TrainStateType type, int v) {
        if (type == TrainState.TrainStateType.ChunkLoader) {
            return v == 0 ? Component.translatable("options.off") : Component.literal(String.valueOf(v));
        }
        String text = I18n.get("state." + type.stateName + "." + TrainState.getState(type, (byte) v).stateName);
        // the label column names the state already: "車廂燈: 關閉" -> "關閉"
        int colon = Math.max(text.lastIndexOf(':'), text.lastIndexOf('\uFF1A'));
        if (colon >= 0 && colon < text.length() - 1) text = text.substring(colon + 1).trim();
        return Component.literal(text);
    }

    /** the states the panels set: head light, interior light, pantograph, chunk loader (radius 0-8), with their value counts */
    private static final TrainState.TrainStateType[] PANEL_STATES = {TrainState.TrainStateType.Light, TrainState.TrainStateType.InteriorLight,
            TrainState.TrainStateType.Pantograph, TrainState.TrainStateType.ChunkLoader};
    private static final int[] PANEL_STATE_COUNTS = {3, 3, 2, 9};
    private static final String[] PANEL_STATE_KEYS = {"light", "interior_light", "pantograph", "chunk_loader"};

    // ---- folding: a header row folds the rows under it; the fold keys stay while the screen is open

    private static final String[] NO_FOLD = new String[0];
    final java.util.Set<String> folded = new java.util.HashSet<>();
    private final java.util.Set<String> foldSeen = new java.util.HashSet<>();

    private boolean isFolded(String key) {
        return this.folded.contains(key);
    }

    /** the first time a fold key is seen it takes {@code byDefault} */
    private void foldDefault(String key, boolean byDefault) {
        if (this.foldSeen.add(key) && byDefault) this.folded.add(key);
    }

    private void toggleFold(String key) {
        if (!this.folded.remove(key)) this.folded.add(key);
        this.drop = null;
        this.layoutPanel();
    }

    private static String[] under(String[] parents, String key) {
        String[] r = Arrays.copyOf(parents, parents.length + 1);
        r[parents.length] = key;
        return r;
    }

    private void headerRow(Component title, String key, int[] group, String[] parents, int indent) {
        GroupHeader h = new GroupHeader(title, () -> this.isFolded(key), b -> this.toggleFold(key));
        this.rows.add(new PanelRow(title, List.of(this.addRenderableWidget(h)), group, true, parents, indent));
    }

    private DropdownButton dropdown(java.util.function.IntSupplier count, java.util.function.IntSupplier get, java.util.function.IntConsumer set,
                                    java.util.function.IntFunction<Component> text) {
        return this.addRenderableWidget(new DropdownButton(0, 0, 10, WIDGET_H, count, get, set, text, this::openDrop));
    }

    private void buildCarRows(int i) {
        List<PreviewTrain.Car> cars = this.cars();
        if (i < 0 || i >= cars.size()) return;
        PreviewTrain.Car car = cars.get(i);
        EntityTrainBase t = car.train;
        TrainConfig cfg = car.cfg;
        this.rows.add(new PanelRow(Component.translatable("rtmr.formation.panel.car", i + 1, car.cfg.getName()), List.of(), null, true, NO_FOLD, 0));
        this.carSettingsRows(i, t);
        if (hasRollsign(cfg)) {
            String[] names = cfg.rollsignNames;
            this.stateRow(Component.translatable("state.destination"), () -> names.length, TrainState.TrainStateType.Destination, t,
                    v -> Component.literal(names[Math.min(v, names.length - 1)]),
                    v -> this.forCars(c -> {
                        int same = hasRollsign(c.cfg) ? sameName(names, Math.min(v, names.length - 1), c.cfg.rollsignNames) : -1;
                        if (same >= 0) c.train.setTrainStateData_NoSync(TrainState.TrainStateType.Destination, (byte) same);
                        return same >= 0;
                    }));
        }
        for (int k = 0; k < PANEL_STATES.length; ++k) {
            TrainState.TrainStateType type = PANEL_STATES[k];
            int n = PANEL_STATE_COUNTS[k];
            this.stateRow(Component.translatable("rtmr.formation.panel." + PANEL_STATE_KEYS[k]), () -> n, type, t,
                    v -> this.stateLabel(type, v),
                    v -> this.forCars(c -> {
                        c.train.setTrainStateData_NoSync(type, (byte) v);
                        return true;
                    }));
        }
        String[][] buttons = cfg.customButtons;
        int shown = 0;
        if (buttons != null) for (String[] values : buttons) if (values != null && values.length > 0) shown++;
        if (shown == 0) return;
        String foldKey = "car:buttons";
        this.foldDefault(foldKey, true);
        this.headerRow(Component.translatable("rtmr.formation.panel.custom_buttons", shown), foldKey, null, NO_FOLD, 0);
        String[] in = new String[]{foldKey};
        for (int j = 0; j < buttons.length; ++j) {
            String[] values = buttons[j];
            if (values == null || values.length == 0) continue;
            int index = j;
            DropdownButton cb = this.dropdown(() -> values.length,
                    () -> Math.min(values.length - 1, Math.max(0, t.getResourceState().getDataMap().getInt("Button" + index))),
                    v -> {
                        t.getResourceState().getDataMap().setInt("Button" + index, v, 3);
                        this.syncState(i);
                    },
                    v -> Component.literal(values[Math.min(v, values.length - 1)]));
            Button all = this.applyAllButton(() -> {
                int v = Math.min(values.length - 1, Math.max(0, t.getResourceState().getDataMap().getInt("Button" + index)));
                return this.forCars(c -> {
                    int k = sameButton(cfg, index, c.cfg);
                    int same = k < 0 ? -1 : sameName(values, v, c.cfg.customButtons[k]);
                    if (same >= 0) c.train.getResourceState().getDataMap().setInt("Button" + k, same, 3);
                    return same >= 0;
                });
            });
            this.rows.add(new PanelRow(Component.literal(buttonTip(cfg, j)), List.of(cb, all), null, false, in, 1));
        }
    }

    /** the car's own settings, folded at first: name, parameters, colour and DataMap (as the model screen sets them) */
    private void carSettingsRows(int i, EntityTrainBase t) {
        String foldKey = "car:settings";
        this.foldDefault(foldKey, true);
        this.headerRow(Component.translatable("rtmr.formation.panel.settings"), foldKey, null, NO_FOLD, 0);
        String[] in = new String[]{foldKey};
        ResourceState st = t.getResourceState();
        EditBox name = this.panelField(st.getName(), text -> {
            st.setName(text);
            this.syncState(i);
        });
        this.rows.add(new PanelRow(Component.translatable("rtmr.selectmodel.name"), List.of(name), null, false, in, 1));
        EditBox arg = this.panelField(st.getArg(), text -> {
            this.pendingArg = text;
            this.pendingArgCar = i;
        });
        this.rows.add(new PanelRow(Component.translatable("rtmr.selectmodel.args"), List.of(arg), null, false, in, 1));
        Component swatch = Component.literal("\u25A0 ").withStyle(sty -> sty.withColor(st.color & 0xFFFFFF))
                .append(Component.literal(String.format(Locale.ROOT, "0x%06X", st.color & 0xFFFFFF)));
        Button color = this.addRenderableWidget(FormationWidgets.framed(Button.builder(swatch, b -> this.carSettings.openColor(i)).bounds(0, 0, 10, WIDGET_H)));
        this.rows.add(new PanelRow(Component.translatable("rtmr.selectmodel.color"), List.of(color), null, false, in, 1));
        Button dataMap = this.addRenderableWidget(FormationWidgets.framed(Button.builder(Component.translatable("rtmr.selectmodel.edit_datamap"),
                b -> this.carSettings.openDataMap(i)).bounds(0, 0, 10, WIDGET_H)));
        this.rows.add(new PanelRow(null, List.of(dataMap), null, false, in, 1));
    }

    private EditBox panelField(String value, java.util.function.Consumer<String> changed) {
        EditBox box = this.addRenderableWidget(new EditBox(this.font, 0, 0, 10, WIDGET_H, Component.empty()));
        box.setMaxLength(256);
        box.setValue(value);
        box.setResponder(changed);
        return box;
    }

    /** the state of car {@code car} as the preview holds it (what the formation keeps), null for none */
    ResourceState carState(int car) {
        if (this.preview == null || car < 0 || car >= this.preview.cars.size()) return null;
        return this.preview.cars.get(car).train.getResourceState();
    }

    /** a car panel's colour or DataMap was set: kept, and the car's rows show it */
    void carEdited(int car) {
        this.syncState(car);
        if (this.panelOpen && this.panel == Panel.CAR && this.selected == car) this.buildPanel();
    }

    private void stateRow(Component label, java.util.function.IntSupplier count, TrainState.TrainStateType type, EntityTrainBase t,
                          java.util.function.IntFunction<Component> text, java.util.function.IntUnaryOperator applyAll) {
        int i = this.selected;
        DropdownButton cb = this.dropdown(count, () -> Math.max(0, Math.min(count.getAsInt() - 1, t.getVehicleState(type))),
                v -> {
                    t.setTrainStateData_NoSync(type, (byte) v);
                    this.syncState(i);
                }, text);
        Button all = this.applyAllButton(() -> applyAll.applyAsInt(t.getVehicleState(type)));
        this.rows.add(new PanelRow(label, List.of(cb, all), null, false, NO_FOLD, 0));
    }

    /** @param apply gives the number of cars that took the value; the others have nothing of that name */
    private Button applyAllButton(java.util.function.IntSupplier apply) {
        return this.addRenderableWidget(new IconButton(0, 0, WIDGET_H, WIDGET_H, FormationWidgets.ICON_APPLY_ALL, Component.translatable("rtmr.formation.panel.apply_all"), b -> {
            int taken = apply.getAsInt();
            b.setTooltip(Tooltip.create(Component.translatable("rtmr.formation.panel.applied", taken, this.cars().size())));
            this.syncAll();
            this.refreshPanel();
        }));
    }

    /** @return how many cars {@code set} was true for */
    private int forCars(java.util.function.Predicate<PreviewTrain.Car> set) {
        int count = 0;
        for (PreviewTrain.Car c : this.cars()) if (set.test(c)) ++count;
        return count;
    }

    /**
     * where {@code others} has the name of {@code values[index]}: at the same place if it is there, else where it comes
     * first; -1 without one. The cars of a train may have their lists in another order, so the place alone says nothing
     */
    static int sameName(String[] values, int index, String[] others) {
        String name = String.valueOf(values[index]).strip();
        if (index < others.length && name.equals(String.valueOf(others[index]).strip())) return index;
        for (int i = 0; i < others.length; ++i) if (name.equals(String.valueOf(others[i]).strip())) return i;
        return -1;
    }

    /** the button of another car with the label of button {@code j}; one without a label is the same only at the same place with the same values. -1 for none */
    static int sameButton(TrainConfig cfg, int j, TrainConfig other) {
        if (hasButton(other, j) && buttonKey(cfg, j).equals(buttonKey(other, j))) return j;
        if (!hasButtonTip(cfg, j) || other.customButtons == null) return -1;
        String label = cfg.customButtonTips[j].strip();
        if (hasButton(other, j) && hasButtonTip(other, j) && label.equals(other.customButtonTips[j].strip())) return j;
        for (int k = 0; k < other.customButtons.length; ++k) {
            if (hasButton(other, k) && hasButtonTip(other, k) && label.equals(other.customButtonTips[k].strip())) return k;
        }
        return -1;
    }

    private static boolean hasButton(TrainConfig cfg, int j) {
        return cfg.customButtons != null && j < cfg.customButtons.length && cfg.customButtons[j] != null && cfg.customButtons[j].length > 0;
    }

    private static boolean hasButtonTip(TrainConfig cfg, int j) {
        return cfg.customButtonTips != null && j < cfg.customButtonTips.length && cfg.customButtonTips[j] != null && !cfg.customButtonTips[j].isBlank();
    }

    private static String buttonTip(TrainConfig cfg, int j) {
        String tip = cfg.customButtonTips != null && j < cfg.customButtonTips.length ? cfg.customButtonTips[j] : null;
        return tip == null || tip.isEmpty() ? I18n.get("rtmr.formation.panel.button", j + 1) : tip;
    }

    /** custom buttons of two cars are the same button when index, label and values agree */
    private static String buttonKey(TrainConfig cfg, int j) {
        return j + "\u0001" + buttonTip(cfg, j) + "\u0001" + String.join("\u0002", cfg.customButtons[j]);
    }

    /** the one value every car of {@code g} has, -1 when they differ */
    private static int common(int[] g, java.util.function.IntUnaryOperator valueOf) {
        int v = valueOf.applyAsInt(g[0]);
        for (int i : g) if (valueOf.applyAsInt(i) != v) return -1;
        return v;
    }

    /**
     * the whole data panel: runs of cars with the same destination kind, then the cars without a rollsign; each group
     * folds (the one with the selected car open), its custom buttons fold once more (folded)
     */
    private void buildGroupRows() {
        List<PreviewTrain.Car> cars = this.cars();
        List<int[]> groups = new ArrayList<>();
        List<String> kinds = new ArrayList<>();
        List<Integer> others = new ArrayList<>();
        for (int i = 0; i < cars.size(); ++i) {
            String kind = rollsignKind(cars.get(i).cfg);
            if (kind == null) {
                others.add(i);
                continue;
            }
            int g = groups.size() - 1;
            if (g >= 0 && kinds.get(g).equals(kind) && groups.get(g)[groups.get(g).length - 1] == i - 1) {
                int[] old = groups.get(g);
                int[] grown = Arrays.copyOf(old, old.length + 1);
                grown[old.length] = i;
                groups.set(g, grown);
            } else {
                groups.add(new int[]{i});
                kinds.add(kind);
            }
        }
        int count = groups.size() + (others.isEmpty() ? 0 : 1);
        for (int[] g : groups) this.groupRows(g, false, count);
        if (!others.isEmpty()) this.groupRows(others.stream().mapToInt(Integer::intValue).toArray(), true, count);
    }

    private void groupRows(int[] g, boolean others, int groupCount) {
        List<PreviewTrain.Car> cars = this.cars();
        String key = others ? "group:others" : "group:" + g[0] + "-" + g[g.length - 1] + ":" + rollsignKind(cars.get(g[0]).cfg);
        boolean hasSelected = false;
        for (int i : g) hasSelected |= i == this.selected;
        this.foldDefault(key, groupCount > 1 && !hasSelected);
        this.headerRow(this.groupTitle(g, others), key, g, NO_FOLD, 0);
        String[] in = new String[]{key};
        if (!others) {
            String[] names = cars.get(g[0]).cfg.rollsignNames;
            DropdownButton cb = this.dropdown(() -> names.length,
                    () -> common(g, i -> Math.max(0, Math.min(names.length - 1, cars.get(i).train.getVehicleState(TrainState.TrainStateType.Destination)))),
                    v -> {
                        for (int i : g) cars.get(i).train.setTrainStateData_NoSync(TrainState.TrainStateType.Destination, (byte) v);
                        this.syncAll();
                    }, v -> Component.literal(names[Math.min(v, names.length - 1)]));
            this.rows.add(new PanelRow(Component.translatable("state.destination"), List.of(cb), g, false, in, 1));
        }
        for (int k = 0; k < PANEL_STATES.length; ++k) {
            TrainState.TrainStateType type = PANEL_STATES[k];
            int n = PANEL_STATE_COUNTS[k];
            DropdownButton cb = this.dropdown(() -> n,
                    () -> common(g, i -> Math.max(0, Math.min(n - 1, cars.get(i).train.getVehicleState(type)))),
                    v -> {
                        for (int i : g) cars.get(i).train.setTrainStateData_NoSync(type, (byte) v);
                        this.syncAll();
                    }, v -> this.stateLabel(type, v));
            this.rows.add(new PanelRow(Component.translatable("rtmr.formation.panel." + PANEL_STATE_KEYS[k]), List.of(cb), g, false, in, 1));
        }
        this.groupButtonRows(g, key, in);
    }

    private Component groupTitle(int[] g, boolean others) {
        List<PreviewTrain.Car> cars = this.cars();
        LinkedHashMap<String, Boolean> models = new LinkedHashMap<>();
        for (int i : g) models.put(cars.get(i).cfg.getName(), true);
        String list = String.join(", ", models.keySet());
        if (others) return Component.translatable("rtmr.formation.panel.group_others", list);
        if (g.length == 1) return Component.translatable("rtmr.formation.panel.car", g[0] + 1, list);
        return Component.translatable("rtmr.formation.panel.group", g[0] + 1, g[g.length - 1] + 1, list);
    }

    /** the custom buttons of a group (folded by default): one row per distinct button (index, label, values) */
    private void groupButtonRows(int[] g, String groupKey, String[] parents) {
        List<PreviewTrain.Car> cars = this.cars();
        Map<String, List<int[]>> byKey = new LinkedHashMap<>(); // key -> [car, button index]
        Map<Integer, java.util.Set<String>> keysAt = new java.util.HashMap<>();
        for (int i : g) {
            String[][] buttons = cars.get(i).cfg.customButtons;
            if (buttons == null) continue;
            for (int j = 0; j < buttons.length; ++j) {
                if (buttons[j] == null || buttons[j].length == 0) continue;
                String key = buttonKey(cars.get(i).cfg, j);
                byKey.computeIfAbsent(key, k -> new ArrayList<>()).add(new int[]{i, j});
                keysAt.computeIfAbsent(j, k -> new java.util.HashSet<>()).add(key);
            }
        }
        if (byKey.isEmpty()) return;
        String foldKey = groupKey + ":buttons";
        this.foldDefault(foldKey, true);
        this.headerRow(Component.translatable("rtmr.formation.panel.custom_buttons", byKey.size()), foldKey, g, parents, 1);
        String[] in = under(parents, foldKey);
        for (Map.Entry<String, List<int[]>> e : byKey.entrySet()) {
            List<int[]> owners = e.getValue();
            int[] firstOwner = owners.get(0);
            PreviewTrain.Car c0 = cars.get(firstOwner[0]);
            String[] values = c0.cfg.customButtons[firstOwner[1]];
            String label = buttonTip(c0.cfg, firstOwner[1]);
            if (keysAt.get(firstOwner[1]).size() > 1) {
                LinkedHashMap<String, Boolean> models = new LinkedHashMap<>();
                for (int[] o : owners) models.put(cars.get(o[0]).cfg.getName(), true);
                label = label + " (" + String.join(", ", models.keySet()) + ")";
            }
            int[] ownerIdx = new int[owners.size()];
            for (int k = 0; k < ownerIdx.length; ++k) ownerIdx[k] = k;
            DropdownButton cb = this.dropdown(() -> values.length,
                    () -> common(ownerIdx, k -> Math.max(0, Math.min(values.length - 1,
                            cars.get(owners.get(k)[0]).train.getResourceState().getDataMap().getInt("Button" + owners.get(k)[1])))),
                    v -> {
                        for (int[] o : owners) cars.get(o[0]).train.getResourceState().getDataMap().setInt("Button" + o[1], v, 3);
                        this.syncAll();
                    }, v -> Component.literal(values[Math.min(v, values.length - 1)]));
            this.rows.add(new PanelRow(Component.literal(label), List.of(cb), g, false, in, 2));
        }
    }

    private void refreshPanel() {
        for (PanelRow r : this.rows) for (AbstractWidget w : r.widgets) if (w instanceof DropdownButton cb) cb.refresh();
    }

    int panelRowsVisible() {
        return Math.max(1, (this.panelH - 22) / ROW_H);
    }

    /** the rows not folded away, in order */
    List<PanelRow> shownRows() {
        List<PanelRow> l = new ArrayList<>();
        for (PanelRow r : this.rows) {
            boolean open = true;
            for (String k : r.under) open &= !this.isFolded(k);
            if (open) l.add(r);
        }
        return l;
    }

    /** label column width of a row (the value buttons take the rest) */
    private int labelWidth(PanelRow r) {
        return (this.panelW - 12) * 9 / 20 - r.indent * INDENT;
    }

    void layoutPanel() {
        int x = this.panelX + 6, y = this.panelY + 8;
        int visible = this.panelRowsVisible();
        List<PanelRow> shown = this.shownRows();
        this.panelScroll = Math.max(0, Math.min(this.panelScroll, Math.max(0, shown.size() - visible)));
        for (PanelRow r : this.rows) for (AbstractWidget w : r.widgets) w.visible = false;
        int full = this.panelW - 12;
        for (int k = 0; k < shown.size(); ++k) {
            PanelRow r = shown.get(k);
            int vk = k - this.panelScroll;
            if (vk < 0 || vk >= visible) continue;
            int ry = y + vk * ROW_H + (ROW_H - WIDGET_H) / 2;
            int rx = x + r.indent * INDENT;
            if (r.header || r.label == null) {
                // a fold header or the done button: the whole row
                for (AbstractWidget w : r.widgets) {
                    w.visible = true;
                    w.setX(rx);
                    w.setY(r.header ? ry + 1 : ry);
                    w.setWidth(full - r.indent * INDENT);
                }
                continue;
            }
            int wx = rx + this.labelWidth(r);
            int rest = x + full - wx;
            int extra = 0;
            for (int j = 1; j < r.widgets.size(); ++j) extra += r.widgets.get(j).getWidth() + 2;
            for (int j = 0; j < r.widgets.size(); ++j) {
                AbstractWidget w = r.widgets.get(j);
                w.visible = true;
                if (j == 0) w.setWidth(rest - extra);
                w.setX(wx);
                w.setY(ry);
                wx += w.getWidth() + 2;
            }
        }
    }

    // ---- the dropdown list of a value button (drawn over everything, closed by a pick or a click elsewhere)

    DropdownButton drop;
    /** the open list of {@link #drop} */
    DropdownList dropList;

    private void openDrop(DropdownButton b) {
        if (this.drop == b) {
            this.drop = null;
            return;
        }
        this.drop = b;
        this.dropList = new DropdownList(FormationWidgets.DROPDOWN_LIST, b::count, i -> b.labelOf(i).getString(), b.value());
    }

    /**
     * puts the list under its button (over it when there is no room below), as wide as its longest value, inside the
     * screen; again each frame, as the button may move while the list is open
     */
    void placeDrop() {
        DropdownButton b = this.drop;
        int w = b.getWidth();
        for (int i = 0; i < b.count(); ++i) w = Math.max(w, this.font.width(b.labelOf(i)) + 10);
        w = Math.min(w, this.width - 4);
        int h = this.dropList.height();
        int x = Math.max(2, Math.min(b.getX(), this.width - w - 2));
        int y = b.getY() + b.getHeight();
        if (y + h > this.height - 2) y = Math.max(2, b.getY() - h);
        this.dropList.place(x, y, w);
    }

    private void renderDrop(GuiGraphics g, int mouseX, int mouseY) {
        if (this.drop == null || !this.drop.visible) {
            this.drop = null;
            return;
        }
        this.placeDrop();
        this.dropList.render(g, mouseX, mouseY, this.drop.value());
    }

    /** a click while the list is open: a pick, or closing it; always taken */
    private boolean clickDrop(double mx, double my) {
        this.placeDrop();
        if (this.dropList.contains(mx, my)) {
            int i = this.dropList.rowAt(my) + this.dropList.first();
            if (i >= 0 && i < this.drop.count()) {
                this.drop.playDownSound(Minecraft.getInstance().getSoundManager());
                this.drop.choose(i);
                this.refreshPanel();
            }
        }
        this.drop = null;
        return true;
    }

    // ------------------------------------------------------------------------------------------------- camera

    double slotS(int slot) {
        PreviewTrain p = this.shownPreview();
        int n = p == null ? 0 : p.cars.size();
        if (n == 0) return 0.0D;
        if (slot < 0) return p.frontEnd(0) + PLUS_GAP;
        if (slot >= n) return p.backEnd(n - 1) - PLUS_GAP;
        return p.cars.get(slot).s;
    }

    /** the screen transform with the focus point at the preview centre, {@code k} pixels per block */
    private Matrix4f view(double k) {
        Matrix4f m = new Matrix4f();
        m.translate(this.pvX() + PV_W / 2.0F, this.pvY() + PV_H / 2.0F + 6.0F, 400.0F);
        m.scale((float) k, (float) k, (float) -k);
        m.rotate(Axis.ZP.rotationDegrees(180.0F));
        m.rotate(Axis.XP.rotationDegrees(-PITCH));
        m.rotate(Axis.YP.rotationDegrees(YAW));
        return m;
    }

    private float[] project(Matrix4f m, double s, double up) {
        Vector3f v = new Vector3f((float) (s - this.focusS), (float) (up - BODY_MID), 0.0F);
        m.transformPosition(v);
        return new float[]{v.x, v.y};
    }

    /** pixels per block that fit the line from {@code s0} to {@code s1} into the preview */
    private double fit(double s0, double s1, double margin) {
        Matrix4f m = this.view(1.0D);
        double savedFocus = this.focusS;
        this.focusS = 0.0D;
        float[] a = this.project(m, s0, 0.0D), b = this.project(m, s1, 0.0D);
        float[] a2 = this.project(m, s0, 4.5D);
        this.focusS = savedFocus;
        double dx = Math.abs(a[0] - b[0]) + 1.0E-3, dy = Math.abs(a[1] - b[1]) + Math.abs(a2[1] - a[1]) + 1.0E-3;
        return Math.min(PV_W * margin / dx, PV_H * margin / dy);
    }

    private void updateCamera() {
        PreviewTrain p = this.shownPreview();
        int n = p == null ? 0 : p.cars.size();
        double targetK = this.targetK();
        double targetS = 0.0D;
        if (n > 0) {
            this.ensureView();
            // the train list's faded car is looked at while it is shown
            int ghost = this.picker.ghostIndex();
            if (ghost >= 0 && ghost < n) this.viewS = p.cars.get(ghost).s;
            // the zoom changes what can be seen, so the aim is kept inside it
            this.viewS = this.clampView(this.viewS);
            targetS = this.viewS;
        }
        long now = Util.getMillis();
        double dt = this.lastFrame == 0L ? 1.0D : Math.min(0.25D, (now - this.lastFrame) / 1000.0D);
        this.lastFrame = now;
        if (Double.isNaN(this.focusS) || Double.isNaN(this.scale)) {
            this.focusS = targetS;
            this.scale = targetK;
            return;
        }
        double a = 1.0D - Math.exp(-dt * 10.0D);
        this.focusS += (targetS - this.focusS) * a;
        this.scale = Math.exp(Math.log(this.scale) + (Math.log(targetK) - Math.log(this.scale)) * a);
    }

    // ------------------------------------------------------------------------------------------------- drawing

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTicks) {
        this.renderBackground(g);
        this.slidePanel();
        if (this.picker.step()) this.placeWindows();
        FormationWidgets.blit(g, FormationWidgets.BACKGROUND, this.left, this.top);
        this.updateCamera();
        this.updateHoverGroup(mouseX, mouseY);
        this.renderPreview(g, partialTicks);
        this.placePlusButtons();
        this.renderBar(g);
        boolean dropOpen = this.drop != null;
        // while a list is open the widgets under it get no hover (their tooltips would cover it)
        super.render(g, dropOpen ? -1 : mouseX, dropOpen ? -1 : mouseY, partialTicks);
        if (this.panel != Panel.NONE) {
            // only right of the window, so the panel seems to come from behind it (drawing it first would not do: button
            // text is drawn a little in front of the flat textures and would show through the window)
            g.enableScissor(this.left + WIN_W, 0, this.width, this.height);
            this.renderPanel(g, mouseX, mouseY, partialTicks);
            g.disableScissor();
        }
        if (this.picker.shown() > 0.0D) {
            // the same way on the left
            g.enableScissor(0, 0, this.left, this.height);
            this.picker.render(g, this.pickerX(), this.top, WIN_H, mouseX, mouseY, partialTicks);
            g.disableScissor();
        }
        int ix = this.pvX() + 4, iy = this.pvY() + PV_H - 20;
        RenderSystem.enableBlend();
        FormationWidgets.blit(g, FormationWidgets.ICON_INFO, ix, iy);
        if (mouseX >= ix && mouseX < ix + 16 && mouseY >= iy && mouseY < iy + 16) {
            g.renderComponentTooltip(this.font, this.infoLines(), mouseX, mouseY);
        }
        this.renderDrop(g, mouseX, mouseY);
        this.carSettings.render(g, mouseX, mouseY, partialTicks);
    }

    /** the data panel and its widgets, faded with its slide */
    private void renderPanel(GuiGraphics g, int mouseX, int mouseY, float partialTicks) {
        float alpha = (float) ease(this.panelSlide);
        boolean out = this.panelSlide >= 1.0D && this.drop == null;
        int mx = out ? mouseX : -1, my = out ? mouseY : -1;
        RenderSystem.enableBlend();
        g.setColor(1.0F, 1.0F, 1.0F, alpha);
        FormationWidgets.nine(g, FormationWidgets.WINDOW, this.panelX, this.panelY, this.panelW, this.panelH, 4);
        this.renderPanelLabels(g, mx, my);
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        for (PanelRow r : this.rows) {
            for (AbstractWidget w : r.widgets) {
                w.setAlpha(alpha);
                // text fields draw at full opacity themselves: the shader colour fades them
                g.setColor(1.0F, 1.0F, 1.0F, alpha);
                w.render(g, mx, my, partialTicks);
                g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
            }
        }
    }

    private void renderPreview(GuiGraphics g, float partialTicks) {
        PreviewTrain p = this.shownPreview();
        int x0 = this.pvX(), y0 = this.pvY();
        g.enableScissor(x0, y0, x0 + PV_W, y0 + PV_H);
        try {
            if (p == null || p.cars.isEmpty()) {
                g.drawCenteredString(this.font, Component.translatable("rtmr.formation.empty_hint"), x0 + PV_W / 2, y0 + PV_H / 2 + 16, 0xE0E0E0);
                return;
            }
            Matrix4f m = new Matrix4f(g.pose().last().pose()).mul(this.view(this.scale));
            this.lastView = new Matrix4f(this.view(this.scale));
            double fx = p.baseX + this.focusS, fy = p.baseY + BODY_MID, fz = p.baseZ;
            int sel = this.picker.shownIndex(this.selected);
            int[] lit = this.hoverGroup != null ? this.hoverGroup : (this.selected >= 0 && this.selected < this.plan.cars.size() ? new int[]{this.selected} : new int[0]);
            // close up on a car the cars around are not faded
            boolean closeUp = sel >= 0 && sel < p.cars.size() && this.halfSeen(this.scale) <= p.cars.get(sel).half;
            boolean fade = !closeUp || this.hoverGroup != null;
            java.util.function.IntPredicate isLit = i -> {
                if (!fade) return true;
                int planI = this.picker.planIndex(i);
                for (int j : lit) if (j == planI) return true;
                return false;
            };
            // only the cars that can be in the preview; the train list's faded car is drawn on its own
            double reach = (PV_W + PV_H) / Math.max(0.01D, this.scale);
            int ghost = this.picker.ghostIndex();
            java.util.function.IntPredicate near = i -> i != ghost && Math.abs(p.cars.get(i).s - this.focusS) < reach + p.cars.get(i).half;
            RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
            Lighting.setupForEntityInInventory();
            p.render(m, fx, fy, fz, partialTicks, i -> near.test(i) && !isLit.test(i));
            RenderSystem.enableBlend();
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 3000.0F);
            FormationWidgets.blit(g, FormationWidgets.FADE, x0, y0, PV_W, PV_H);
            g.pose().popPose();
            g.flush();
            RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
            p.render(m, fx, fy, fz, partialTicks, i -> near.test(i) && isLit.test(i));
            if (ghost >= 0) this.picker.renderGhost(g, m, fx, fy, fz, partialTicks, x0, y0, PV_W, PV_H);
            Lighting.setupFor3DItems();
            RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
            this.renderCarMarks(g, p);
            this.renderPickerMarks(g, p);
        } finally {
            g.disableScissor();
        }
    }

    /** a red frame over cars whose model no pack has, "loading" over cars still being built */
    private void renderCarMarks(GuiGraphics g, PreviewTrain p) {
        Matrix4f m = this.view(this.scale);
        for (int i = 0; i < p.cars.size(); ++i) {
            int planI = this.picker.planIndex(i);
            if (planI < 0) continue;
            PreviewTrain.Car c = p.cars.get(i);
            boolean loading = !c.missing && !jp.ngt.rtm.modelpack.ModelPackManager.INSTANCE.modelConstructed;
            ResourceSet set = FormationPlan.trainSet(this.plan.cars.get(planI).model);
            if (set != null && set.lazyState != 0 && !tw.com.c_trec.rtmr.modelpack.LazyConstruct.readyOrRequest(set)) loading = true;
            if (!c.missing && !loading) continue;
            float[] a = this.project(m, c.s, BODY_MID);
            if (c.missing) {
                g.drawCenteredString(this.font, Component.translatable("rtmr.formation.missing_model", this.plan.cars.get(planI).model).withStyle(ChatFormatting.RED), (int) a[0], (int) a[1] - 4, 0xFF5555);
            } else {
                g.drawCenteredString(this.font, Component.translatable("rtmr.formation.loading"), (int) a[0], (int) a[1] - 4, 0xFFFFFF);
            }
        }
    }

    /** the train list open and no faded car shown: a mark where the next car goes */
    private void renderPickerMarks(GuiGraphics g, PreviewTrain p) {
        if (!this.picker.isOpen() || this.picker.ghostIndex() >= 0) return;
        Matrix4f m = this.view(this.scale);
        int n = p.cars.size(), at = this.picker.at();
        if (n == 0) return;
        double s = this.picker.replacing() ? p.cars.get(Math.min(n - 1, at)).s
                : at <= 0 ? p.frontEnd(0) + 0.5D : at >= n ? p.backEnd(n - 1) - 0.5D : (p.backEnd(at - 1) + p.frontEnd(at)) * 0.5D;
        float[] a = this.project(m, s, BODY_MID + 3.0D);
        g.drawCenteredString(this.font, "\u25BC", (int) a[0], (int) a[1] - 10, 0xFFE066);
    }

    private void placePlusButtons() {
        PreviewTrain shown = this.shownPreview();
        int n = shown == null ? 0 : shown.cars.size();
        Matrix4f m = this.view(Double.isNaN(this.scale) ? 1.0D : this.scale);
        this.placePlus(this.bPlusFront, m, n == 0 ? 0.0D : this.slotS(-1), true);
        this.placePlus(this.bPlusBack, m, this.slotS(n), n > 0);
    }

    private void placePlus(IconButton b, Matrix4f m, double s, boolean wanted) {
        if (this.preview == null || Double.isNaN(this.focusS)) {
            b.visible = false;
            return;
        }
        float[] a = this.project(m, s, BODY_MID);
        int x = Math.round(a[0]) - 10, y = Math.round(a[1]) - 10;
        b.setX(x);
        b.setY(y);
        b.visible = wanted && x >= this.pvX() && y >= this.pvY() && x + 20 <= this.pvX() + PV_W && y + 20 <= this.pvY() + PV_H;
        b.active = this.plan.cars.size() < RTMConfig.formationToolMaxCars;
    }

    private void renderBar(GuiGraphics g) {
        int x = this.pvX(), y = this.top + BAR_Y, w = PV_W;
        int n = this.plan.cars.size();
        int slots = n + 2;
        double cell = (w - 2) / (double) slots;
        for (int i = 0; i < n; ++i) {
            if (FormationPlan.trainSet(this.plan.cars.get(i).model) == null) {
                int mx = x + 1 + (int) ((i + 1) * cell + cell / 2) - 2;
                FormationWidgets.blit(g, FormationWidgets.BAR_MISSING, mx, y + 2);
            }
        }
        int slot = (n == 0 ? 0 : this.selected) + 1;
        int hx = x + 1 + (int) (slot * cell);
        int hw = Math.max(4, (int) Math.round(cell));
        FormationWidgets.nine(g, FormationWidgets.BAR_HANDLE, hx, y, Math.min(hw, x + w - hx), BAR_H, 1);
    }

    private void renderPanelLabels(GuiGraphics g, int mouseX, int mouseY) {
        int x = this.panelX + 6, y = this.panelY + 8;
        int visible = this.panelRowsVisible();
        List<PanelRow> shown = this.shownRows();
        Component tip = null;
        for (int k = 0; k < shown.size(); ++k) {
            int vk = k - this.panelScroll;
            if (vk < 0 || vk >= visible) continue;
            PanelRow r = shown.get(k);
            if (r.label == null || (r.header && !r.widgets.isEmpty())) continue; // fold headers draw themselves
            int ry = y + vk * ROW_H + (ROW_H - 8) / 2;
            int rx = x + r.indent * INDENT;
            int lw = r.header ? this.panelW - 12 : this.labelWidth(r) - 3;
            String text = r.label.getString();
            String cut = this.font.plainSubstrByWidth(text, lw);
            if (cut.length() < text.length()) {
                cut = this.font.plainSubstrByWidth(text, lw - this.font.width("\u2026")) + "\u2026";
                if (mouseX >= rx && mouseX < rx + lw && mouseY >= ry - 4 && mouseY < ry + 12) tip = r.label;
            }
            g.drawString(this.font, cut, rx, ry, r.header ? 0x202020 : 0x404040, false);
        }
        if (shown.size() > visible) {
            String more = (this.panelScroll + 1) + "-" + Math.min(shown.size(), this.panelScroll + visible) + "/" + shown.size();
            g.drawString(this.font, more, this.panelX + this.panelW - 6 - this.font.width(more), this.panelY + this.panelH - 11, 0x606060, false);
        }
        // drawn after everything, unclipped
        if (tip != null && this.drop == null) this.setTooltipForNextRenderPass(tip);
    }

    private void updateHoverGroup(int mouseX, int mouseY) {
        this.hoverGroup = null;
        if (this.panel != Panel.GROUP || this.panelSlide < 1.0D || this.drop != null) return;
        int x = this.panelX, y = this.panelY + 8;
        if (mouseX < x || mouseX >= x + this.panelW || mouseY < y) return;
        int k = (mouseY - y) / ROW_H;
        List<PanelRow> shown = this.shownRows();
        int i = k + this.panelScroll;
        if (k < this.panelRowsVisible() && i >= 0 && i < shown.size()) {
            this.hoverGroup = shown.get(i).group;
        }
    }

    /** the (i) text: the selected car (always: name, kind and length, pack; with Shift: speed, notches) */
    private List<Component> infoLines() {
        List<Component> lines = new ArrayList<>();
        int n = this.plan.cars.size();
        if (this.selected < 0 || this.selected >= n) {
            lines.add(Component.translatable("rtmr.formation.info.empty_slot"));
            return lines;
        }
        String model = this.plan.cars.get(this.selected).model;
        ResourceSet set = FormationPlan.trainSet(model);
        if (set == null) {
            lines.add(Component.literal(model).withStyle(ChatFormatting.RED));
            lines.add(Component.translatable("rtmr.formation.info.missing").withStyle(ChatFormatting.RED));
            return lines;
        }
        TrainConfig cfg = (TrainConfig) set.getConfig();
        lines.add(Component.literal(cfg.getName()).withStyle(ChatFormatting.WHITE));
        lines.add(Component.translatable("rtmr.formation.info.kind_length",
                Component.translatable("rtmr.formation.kind." + cfg.getSubType().toLowerCase(Locale.ROOT)),
                String.format(Locale.ROOT, "%.2f", cfg.trainDistance * 2.0F)).withStyle(ChatFormatting.GRAY));
        lines.add(Component.literal(ModelPacks.packName(set)).withStyle(ChatFormatting.BLUE));
        boolean powered = "EC".equals(cfg.getSubType()) || "DC".equals(cfg.getSubType());
        if (powered) {
            if (Screen.hasShiftDown()) {
                lines.add(Component.translatable("rtmr.formation.info.speed", Math.round(cfg.maxSpeed[cfg.maxSpeed.length - 1] * 72.0F)).withStyle(ChatFormatting.GRAY));
                lines.add(Component.translatable("rtmr.formation.info.notches", cfg.getPowerNotchCount(), cfg.deccelerations.length - 1).withStyle(ChatFormatting.GRAY));
            } else {
                lines.add(Component.translatable("rtmr.formation.info.shift").withStyle(ChatFormatting.DARK_GRAY));
            }
        }
        return lines;
    }

    // ------------------------------------------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (this.carSettings.mouseClicked(mx, my, button)) return true;
        if (this.drop != null) return this.clickDrop(mx, my);
        if (super.mouseClicked(mx, my, button)) return true;
        int x0 = this.pvX(), y0 = this.pvY();
        if (mx >= x0 && mx < x0 + PV_W && my >= y0 && my < y0 + PV_H) {
            int car = this.carAt(mx, my);
            if (car >= 0 && (button == 0 || button == 1)) {
                this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                if (button == 1) {
                    this.select(car);
                    this.openPanel(Panel.CAR);
                } else if (button == 0) {
                    if (car == this.selected && !this.picker.isOpen()) {
                        this.openPickerReplace(car);
                    } else {
                        this.select(car);
                    }
                }
                return true;
            }
        }
        int by = this.top + BAR_Y;
        if (button == 0 && mx >= x0 && mx < x0 + PV_W && my >= by && my < by + BAR_H) {
            this.barDrag = true;
            this.selectAtBar(mx);
            return true;
        }
        return false;
    }

    /** the bar: the place under the mouse becomes the selected one */
    private void selectAtBar(double mx) {
        int n = this.plan.cars.size();
        int slot = (int) Math.floor((mx - this.pvX() - 1) / ((PV_W - 2) / (double) (n + 2))) - 1;
        slot = Math.max(n == 0 ? 0 : -1, Math.min(n == 0 ? 0 : n, slot));
        if (slot != this.selected) this.select(slot);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (this.carSettings.mouseDragged(mx, my, button, dx, dy)) return true;
        if (this.barDrag && button == 0) {
            this.selectAtBar(mx);
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (this.carSettings.mouseReleased(mx, my, button)) return true;
        if (this.barDrag && button == 0) {
            this.barDrag = false;
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    /** the car under the mouse in the preview (its body as a thick line between its couplers), -1 for none */
    private int carAt(double mx, double my) {
        PreviewTrain p = this.preview;
        if (p == null || Double.isNaN(this.scale)) return -1;
        Matrix4f m = this.view(this.scale);
        int best = -1;
        double bestD = Double.MAX_VALUE;
        for (int i = 0; i < p.cars.size(); ++i) {
            PreviewTrain.Car c = p.cars.get(i);
            float[] a = this.project(m, c.s + c.half * 0.95D, BODY_MID), b = this.project(m, c.s - c.half * 0.95D, BODY_MID);
            double d = segmentDistance(mx, my, a, b);
            double thick = this.scale * 1.9D;
            if (d < thick && d < bestD) {
                bestD = d;
                best = i;
            }
        }
        return best;
    }

    private static double segmentDistance(double px, double py, float[] a, float[] b) {
        double vx = b[0] - a[0], vy = b[1] - a[1];
        double len2 = vx * vx + vy * vy;
        double t = len2 < 1.0E-6 ? 0.0D : Math.max(0.0D, Math.min(1.0D, ((px - a[0]) * vx + (py - a[1]) * vy) / len2));
        double dx = px - (a[0] + vx * t), dy = py - (a[1] + vy * t);
        return Math.sqrt(dx * dx + dy * dy);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (this.carSettings.mouseScrolled(mx, my, delta)) return true;
        if (this.drop != null) {
            this.dropList.scroll(delta);
            return true;
        }
        if (this.panelSlide >= 1.0D && this.panel != Panel.NONE && mx >= this.panelX && mx < this.panelX + this.panelW && my >= this.panelY && my < this.panelY + this.panelH) {
            // the wheel scrolls the panel, never a value
            this.panelScroll -= (int) Math.signum(delta);
            this.layoutPanel();
            return true;
        }
        int x0 = this.pvX(), y0 = this.pvY();
        if (mx >= x0 && mx < x0 + PV_W && my >= y0 && my < y0 + PV_H + 14) {
            if (Screen.hasShiftDown()) this.zoomBy(Math.signum(delta) * ZOOM_STEP);
            else this.slideView(delta);
            return true;
        }
        return super.mouseScrolled(mx, my, delta);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (this.carSettings.keyPressed(key, scan, mods)) return true;
        if (this.drop != null && key == GLFW.GLFW_KEY_ESCAPE) {
            this.drop = null;
            return true;
        }
        if (this.picker.isOpen() && key == GLFW.GLFW_KEY_ESCAPE) {
            this.picker.close();
            return true;
        }
        // a text field (the list's search, a car's name or parameters) takes the keys, not the screen's shortcuts
        if (key != GLFW.GLFW_KEY_ESCAPE && this.getFocused() instanceof EditBox box && box.isFocused()) return super.keyPressed(key, scan, mods);
        if (FormationClient.KEY_PREV.matches(key, scan)) {
            this.select(this.selected - 1);
            return true;
        }
        if (FormationClient.KEY_NEXT.matches(key, scan)) {
            this.select(this.selected + 1);
            return true;
        }
        if (key == GLFW.GLFW_KEY_DELETE) {
            this.delete();
            return true;
        }
        if (key == GLFW.GLFW_KEY_D && Screen.hasControlDown()) {
            this.copy();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        return this.carSettings.charTyped(c, mods) || super.charTyped(c, mods);
    }

    @Override
    public void tick() {
        if (this.preview != null) this.preview.tick();
        this.picker.tick();
        this.carSettings.tick();
        if (this.minecraft.player == null || !ItemFormationTool.isTool(this.minecraft.player.getItemInHand(this.hand))) {
            this.onClose();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        this.syncAll();
        this.picker.dispose();
        if (this.preview != null) {
            this.preview.dispose();
            this.preview = null;
        }
        this.store();
    }

    /** the formation into the tool (server), when it changed */
    void store() {
        if (!this.dirty) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !ItemFormationTool.isTool(mc.player.getItemInHand(this.hand))) return;
        this.plan.writeTo(mc.player.getItemInHand(this.hand));
        RTMCore.NETWORK_WRAPPER.sendToServer(PacketFormationTool.set(this.hand, this.plan));
        this.dirty = false;
    }
}
