/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge); the screen redesigned (models grouped by pack, 3D preview, settings drawer, DataMap and colour panels inside the game).
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package tw.com.c_trec.rtmr.gui.selectmodel;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import jp.ngt.ngtlib.gui.GuiScreenCustom;
import jp.ngt.rtm.gui.GuiSelectModel;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.modelpack.IResourceSelector;
import jp.ngt.rtm.modelpack.ModelPackManager;
import jp.ngt.rtm.modelpack.cfg.IConfigWithType;
import jp.ngt.rtm.modelpack.modelset.ModelSetBase;
import jp.ngt.rtm.modelpack.modelset.ModelSetConnector;
import jp.ngt.rtm.modelpack.modelset.ModelSetRail;
import jp.ngt.rtm.modelpack.modelset.ModelSetSignal;
import jp.ngt.rtm.modelpack.modelset.ModelSetVehicleBase;
import jp.ngt.rtm.modelpack.modelset.ModelSetWire;
import jp.ngt.rtm.modelpack.modelset.ResourceSet;
import jp.ngt.rtm.modelpack.state.DataEntry;
import jp.ngt.rtm.modelpack.state.DataMap;
import jp.ngt.rtm.modelpack.state.ResourceState;
import jp.ngt.rtm.network.PacketSelectResource;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.lwjgl.glfw.GLFW;
import tw.com.c_trec.rtmr.compat.gui.LegacyGui;
import tw.com.c_trec.rtmr.formation.client.FormationWidgets;
import tw.com.c_trec.rtmr.formation.client.FormationWidgets.FramedButton;
import tw.com.c_trec.rtmr.gui.ModelList;
import tw.com.c_trec.rtmr.modelpack.LazyConstruct;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL12;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.Keyboard;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.Project;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.RenderHelper;
import tw.com.c_trec.rtmr.render.gpu.GpuState;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * RTM's model screen (every model item, block and vehicle), redesigned: on the left the
 * models grouped by pack (tw.com.c_trec.rtmr.gui.ModelList) under a fuzzy search, with "done and close" at the bottom;
 * in the middle a 3D preview of the model under the mouse (else the chosen one) that turns when dragged and can fill
 * the screen; on the right a drawer with the name, custom parameters, colour and DataMap, whose DataMap and colour
 * panels are drawn in the game (RTM opens Swing windows). A left click on a model chooses it and sends it at once, as
 * RTM does, but the screen stays open; the name, parameters, colour and DataMap are kept in the screen and sent when it
 * closes (done and close, or Esc). Esc steps back: an open panel, then the full-screen preview, then the screen.
 */
@Environment(EnvType.CLIENT)
public class ModelSelectScreen extends GuiScreenCustom implements ModelList.Listener {

    private static final int MARGIN = 10, PAD = 5, LIST_W = 186, SEARCH_H = 14, DONE_H = 18;
    private static final int STRIP_W = 14, DRAWER_W = 152, FIELD_H = 14, LABEL_H = 10;
    private static final double DRAWER_MS = 350.0D, FADE_MS = 300.0D, FULL_MS = 450.0D;
    private static final long DOUBLE_CLICK_MS = 250L;
    private static final float DRAG_DEG_PER_PX = 1.0F;
    /** one wheel notch over the preview zooms by this factor, between these */
    private static final float PREVIEW_ZOOM_STEP = 1.15F, PREVIEW_ZOOM_MIN = 0.3F, PREVIEW_ZOOM_MAX = 6.0F;

    public final IResourceSelector selector;
    private final List<ResourceSet> modelListAll;

    // the parts; built again when the window size changes (the values below stay)
    private ModelList list;
    private final WidgetGroup widgets = new WidgetGroup();
    private EditBox searchField, nameField;
    protected EditBox argField;
    private Button doneButton, dataMapButton;
    private final DataMapPanel dataMapPanel = new DataMapPanel(this::dataMapDone);
    private final ColorPanel colorPanel = new ColorPanel(this::colorDone);

    // the values kept in the screen until it closes
    private String query = "", name, arg;
    private int color;
    private boolean argEdited, settingArg, extraChanged;
    /** DataMap values changed in the panel, by key, set when the screen sends */
    private final Map<String, DataMapPanel.Value> pendingData = new LinkedHashMap<>();
    private String sentName;
    private int sentColor;

    private ResourceSet<?> hovered;
    /** the model clicked last, and when */
    private ResourceSet<?> clicked;
    private long clickedAt;
    private float yaw, pitch;
    /** the wheel over the preview: 1 = the whole model fits */
    private float previewZoom = 1.0F;
    private boolean turning;

    private final Anim.Toggle drawer = new Anim.Toggle(DRAWER_MS);
    private final Anim.Toggle fade = new Anim.Toggle(FADE_MS);
    private boolean full;
    private long fullSince;
    private Rect fullFrom;

    /** a rectangle of the screen (GUI coordinates) */
    public record Rect(int x, int y, int w, int h) {
        boolean contains(double mx, double my) {
            return mx >= this.x && mx < this.x + this.w && my >= this.y && my < this.y + this.h;
        }

        static Rect lerp(Rect a, Rect b, double t) {
            return new Rect(Anim.lerp(a.x, b.x, t), Anim.lerp(a.y, b.y, t), Anim.lerp(a.w, b.w, t), Anim.lerp(a.h, b.h, t));
        }
    }

    public ModelSelectScreen(Level par1, IResourceSelector par2) {
        this.selector = par2;

        ResourceState state = par2.getResourceState();
        if (state.type.subType == null) {
            this.modelListAll = ModelPackManager.INSTANCE.getModelListUnconstructed(state.type); // the list constructs what it draws
        } else {
            String subType = state.type.subType;
            List<ResourceSet> all = ModelPackManager.INSTANCE.getModelListUnconstructed(state.type); // the list constructs what it draws
            this.modelListAll = new ArrayList<>();
            for (ResourceSet modelSet : all) {
                if (((IConfigWithType) modelSet.getConfig()).getSubType().equals(subType)) {
                    this.modelListAll.add(modelSet);
                }
            }
        }
        this.name = state.getName();
        this.arg = state.getArg();
        this.color = state.color;
        this.sentName = this.name;
        this.sentColor = this.color;
    }

    // ------------------------------------------------------------------------------------------------- building

    @Override
    public void initGui() {
        super.initGui();
        this.widgets.clear();
        ResourceSet<?> selected = this.list == null ? this.find(this.selector.getResourceState().getResourceName()) : this.list.selected();
        Rect lw = this.listWindow();
        this.searchField = this.widgets.add(new EditBox(this.font, lw.x + PAD + 1, lw.y + PAD + 1, lw.w - 2 * PAD - 2, SEARCH_H - 2, Component.translatable("rtmr.selectmodel.search")));
        this.searchField.setHint(Component.translatable("rtmr.selectmodel.search").withStyle(ChatFormatting.GRAY));
        this.searchField.setMaxLength(256);
        this.searchField.setValue(this.query);
        this.searchField.setResponder(s -> {
            this.query = s;
            this.list.setQuery(s);
        });
        int listTop = lw.y + PAD + SEARCH_H + 3;
        int listH = lw.y + lw.h - PAD - DONE_H - 4 - listTop;
        if (this.list == null) {
            this.list = new ModelList(lw.x + PAD, listTop, lw.w - 2 * PAD, listH, new ArrayList<ResourceSet<?>>((List) this.modelListAll), null, null, this);
            this.list.setQuery(this.query);
            if (selected != null) this.list.select(selected);
        } else {
            // init again (a resize, back from another screen): the open groups and the scroll stay as they were
            this.list.setX(lw.x + PAD);
            this.list.setY(listTop);
            this.list.setSize(lw.w - 2 * PAD, listH);
        }
        this.doneButton = this.widgets.add(new FramedButton(lw.x + PAD, lw.y + lw.h - PAD - DONE_H, lw.w - 2 * PAD, DONE_H,
                Component.translatable("rtmr.selectmodel.done_close"), b -> this.closeAndSend()));

        this.nameField = this.widgets.add(new EditBox(this.font, 0, 0, DRAWER_W - STRIP_W - 10, FIELD_H - 2, Component.translatable("rtmr.selectmodel.name")));
        this.nameField.setMaxLength(32767);
        this.nameField.setValue(this.name);
        this.nameField.setResponder(s -> this.name = s);
        this.argField = this.widgets.add(new EditBox(this.font, 0, 0, DRAWER_W - STRIP_W - 10, FIELD_H - 2, Component.translatable("rtmr.selectmodel.args")));
        this.argField.setMaxLength(32767);
        this.argField.setValue(this.arg);
        this.argField.setResponder(s -> {
            this.arg = s;
            if (!this.settingArg) this.argEdited = true;
        });
        this.dataMapButton = this.widgets.add(new FramedButton(0, 0, DRAWER_W - STRIP_W - 8, 16, Component.translatable("rtmr.selectmodel.edit_datamap"), b -> this.openDataMap()));
        this.addExtraSettings(this.widgets, DRAWER_W - STRIP_W - 8);
        this.placeDrawer();
        this.placePanels();
    }

    /**
     * subclasses add their own settings to the drawer, under the DataMap button ({@code w} wide; the
     * drawer places them one under another with {@link #placeExtraSettings})
     */
    protected void addExtraSettings(WidgetGroup group, int w) {
    }

    /** places the widgets of {@link #addExtraSettings} from y on, at x; returns the y after them */
    protected int placeExtraSettings(int x, int y) {
        return y;
    }

    /** a subclass's setting was changed by the player (sent when the screen closes) */
    protected void markChanged() {
        this.extraChanged = true;
    }

    private ResourceSet<?> find(String name) {
        for (ResourceSet<?> set : this.modelListAll) if (set.getConfig().getName().equals(name)) return set;
        return null;
    }

    // ------------------------------------------------------------------------------------------------- layout

    private Rect listWindow() {
        return new Rect(MARGIN, MARGIN, LIST_W, this.height - 2 * MARGIN);
    }

    private Rect drawerRect() {
        int w = Anim.lerp(STRIP_W, DRAWER_W, this.drawer.eased());
        return new Rect(this.width - MARGIN - w, MARGIN, w, this.height - 2 * MARGIN);
    }

    private Rect normalPreview() {
        int left = MARGIN + LIST_W + MARGIN;
        int right = Math.max(left + 60, this.drawerRect().x - MARGIN);
        return new Rect(left, MARGIN, right - left, this.height - 2 * MARGIN);
    }

    private Rect fullPreview() {
        int mx = Math.round(this.width * 0.05F), my = Math.round(this.height * 0.05F);
        return new Rect(mx, my, this.width - 2 * mx, this.height - 2 * my);
    }

    /** where the preview is this frame: following the drawer, or growing / shrinking (ease out quint) */
    private Rect previewRect() {
        Rect target = this.full ? this.fullPreview() : this.normalPreview();
        if (this.fullFrom == null) return target;
        double t = Math.min(1.0D, (net.minecraft.Util.getMillis() - this.fullSince) / FULL_MS);
        if (t >= 1.0D) {
            this.fullFrom = null;
            return target;
        }
        return Rect.lerp(this.fullFrom, target, Anim.outQuint(t));
    }

    private Rect fullButton(Rect pv) {
        return new Rect(pv.x + pv.w - 16, pv.y + 4, 12, 12);
    }

    /** the drawer's fields follow its slide */
    private void placeDrawer() {
        Rect d = this.drawerRect();
        int x = d.x + STRIP_W + 4, y = d.y + 6 + LABEL_H;
        this.nameField.setX(x + 1);
        this.nameField.setY(y + 1);
        y += FIELD_H + 4 + LABEL_H;
        this.argField.setX(x + 1);
        this.argField.setY(y + 1);
        y += FIELD_H + 4 + LABEL_H + FIELD_H + 8;
        this.dataMapButton.setX(x);
        this.dataMapButton.setY(y);
        this.placeExtraSettings(x, y + 16 + 6);
    }

    private Rect colorBox() {
        Rect d = this.drawerRect();
        int x = d.x + STRIP_W + 4, y = d.y + 6 + 3 * LABEL_H + 2 * (FIELD_H + 4);
        return new Rect(x, y, DRAWER_W - STRIP_W - 8, FIELD_H);
    }

    private Rect colorSwatch() {
        Rect c = this.colorBox();
        return new Rect(c.x + c.w - 18, c.y, 18, c.h);
    }

    private void placePanels() {
        int maxW = this.width - 2 * MARGIN;
        this.dataMapPanel.place(this.width - MARGIN, MARGIN, this.height - MARGIN, maxW);
        this.colorPanel.place(this.width - MARGIN, MARGIN, this.height - MARGIN, maxW);
    }

    // ------------------------------------------------------------------------------------------------- choosing / sending

    @Override
    public void hovered(ResourceSet<?> set) {
        this.hovered = set;
    }

    /** a model clicked in the list: chosen and sent at once (RTM), the screen stays open; clicked twice, it closes as with the done button */
    @Override
    public void chosen(ResourceSet<?> set) {
        long now = Util.getMillis();
        boolean twice = set == this.clicked && now - this.clickedAt < DOUBLE_CLICK_MS;
        this.clicked = set;
        this.clickedAt = now;
        if (twice) {
            this.closeAndSend();
            return;
        }
        ResourceState state = this.selector.getResourceState();
        state.setResourceName(set.getConfig().getName());
        state.getResourceSet();//DataMap等初期化
        this.send(state, true);
    }

    /**
     * the screen's values into the state, then the state to the server. A model's own DataMap values (player objects
     * in the world) go to the server as separate messages that are only kept when the server answers, so they are set
     * after the model selection: the selection carries the DataMap the client has, which would otherwise undo them.
     */
    private void send(ResourceState state, boolean chosen) {
        state.color = this.color;
        state.setName(this.name);
        boolean serverData = state.dataMap.isClientCopy();
        if (!serverData) this.applyData(state, chosen);
        if (this.saveData(state)) {
            RTMCore.NETWORK_WRAPPER.sendToServer(new PacketSelectResource(this.selector));
        }
        if (serverData) this.applyData(state, chosen);
        this.sentAll();
        if (chosen && this.minecraft.screen == this) this.refreshArgs(state);
    }

    /** the custom parameters (always with a model choice, as RTM did, else only when typed) and the DataMap panel's values */
    private void applyData(ResourceState state, boolean chosen) {
        if (chosen || this.argEdited) state.setArg(this.arg, true);
        for (DataMapPanel.Value v : this.pendingData.values()) {
            state.dataMap.set(v.key(), String.format("(%s)%s", v.type(), v.value()), DataMap.SYNC_FLAG | DataMap.SAVE_FLAG);
        }
    }

    private void sentAll() {
        this.sentName = this.name;
        this.sentColor = this.color;
        this.argEdited = false;
        this.extraChanged = false;
        this.pendingData.clear();
    }

    private boolean unsent() {
        return !this.name.equals(this.sentName) || this.color != this.sentColor || this.argEdited || this.extraChanged || !this.pendingData.isEmpty();
    }

    /** after a choice the parameters also show the new model's keys (the values typed stay) */
    private void refreshArgs(ResourceState state) {
        this.setArgText(mergeArgs(this.arg, state.getArg()));
    }

    private void setArgText(String text) {
        this.settingArg = true;
        this.argField.setValue(text);
        this.settingArg = false;
    }

    /** RTM's parameter strings (key=(type)value,...): those of {@code first}, then the other keys of {@code second} */
    private static String mergeArgs(String first, String second) {
        String[][] a = DataMap.convertArg(first);
        if (a.length == 0 && !first.isEmpty()) return first; // not RTM's format: left as typed
        Map<String, String[]> rows = new LinkedHashMap<>();
        for (String[] r : a) rows.put(r[0], r);
        for (String[] r : DataMap.convertArg(second)) rows.putIfAbsent(r[0], r);
        return joinArgs(rows.values());
    }

    private static String joinArgs(Iterable<String[]> rows) {
        StringBuilder sb = new StringBuilder();
        for (String[] r : rows) {
            if (sb.length() > 0) sb.append(',');
            sb.append(r[0]).append("=(").append(r[1]).append(')').append(r[2]);
        }
        return sb.toString();
    }

    /** done and close, or Esc with nothing else open: the kept values are sent (when changed), then the screen closes */
    private void closeAndSend() {
        if (this.unsent()) {
            this.send(this.selector.getResourceState(), false);
        }
        if (this.minecraft.screen != this) return; // the selector opened its own screen (RTM work bench)
        try {
            // RTM's Esc: subclasses written for RTM's screen take Esc in keyTyped (the formation tool's car list)
            this.keyTyped('\0', Keyboard.KEY_ESCAPE);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    protected boolean saveData(ResourceState state) {
        return this.selector.closeGui(state);
    }

    // ------------------------------------------------------------------------------------------------- panels

    private void openDataMap() {
        ResourceState state = this.selector.getResourceState();
        List<DataMapPanel.Value> inMap = new ArrayList<>();
        Map<String, DataEntry> sorted = new TreeMap<>(state.dataMap.getEntries());//ソート用
        for (Map.Entry<String, DataEntry> e : sorted.entrySet()) {
            inMap.add(new DataMapPanel.Value(e.getKey(), e.getValue().getTypeName(), e.getValue().toString()));
        }
        this.colorPanel.close();
        this.dataMapPanel.open(inMap, new ArrayList<>(this.pendingData.values()), state.getResourceSet().dataFormatter);
    }

    private void dataMapDone(List<DataMapPanel.Value> changed) {
        this.pendingData.clear();
        for (DataMapPanel.Value v : changed) this.pendingData.put(v.key(), v);
        // the parameters show the edited values too (RTM's editor wrote the DataMap's parameters back into the field)
        String[][] a = DataMap.convertArg(this.arg);
        if (a.length > 0 || this.arg.isEmpty()) {
            Map<String, String[]> rows = new LinkedHashMap<>();
            for (String[] r : a) rows.put(r[0], r);
            for (DataMapPanel.Value v : changed) rows.put(v.key(), new String[]{v.key(), v.type(), v.value()});
            this.setArgText(joinArgs(rows.values()));
        }
    }

    private void openColor() {
        this.dataMapPanel.close();
        this.colorPanel.open(this.color);
    }

    private void colorDone(int rgb) {
        this.color = rgb;
    }

    private boolean anyPanelOpen() {
        return this.dataMapPanel.isOpen() || this.colorPanel.isOpen();
    }

    // ------------------------------------------------------------------------------------------------- full screen / drawer

    private void setFull(boolean f) {
        if (this.full == f) return;
        this.fullFrom = this.previewRect();
        this.fullSince = net.minecraft.Util.getMillis();
        this.full = f;
        this.fade.set(f);
        this.dataMapPanel.close();
        this.colorPanel.close();
        this.widgets.focus(null);
    }

    private void toggleDrawer() {
        if (this.full) return;
        this.drawer.set(!this.drawer.on());
        if (!this.drawer.on()) {
            this.widgets.focus(null);
            this.dataMapPanel.close();
            this.colorPanel.close();
        }
    }

    // ------------------------------------------------------------------------------------------------- drawing

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTicks) {
        this.drawer.step();
        float shown = 1.0F - (float) Anim.inOutCubic(this.fade.step());
        this.placeDrawer();
        this.renderBackground(g);
        boolean partsLive = !this.full;
        boolean overPanel = this.dataMapPanel.contains(mouseX, mouseY) || this.colorPanel.contains(mouseX, mouseY);
        int mx = overPanel ? -1 : mouseX, my = overPanel ? -1 : mouseY;

        Rect pv = this.previewRect();
        this.renderPreview(g, pv, mx, my);

        if (shown > 0.0F) {
            int px = partsLive ? mx : -1, py = partsLive ? my : -1;
            RenderSystem.enableBlend();
            g.setColor(1.0F, 1.0F, 1.0F, shown);
            Rect lw = this.listWindow();
            FormationWidgets.nine(g, FormationWidgets.WINDOW, lw.x, lw.y, lw.w, lw.h, 4);
            if (this.modelListAll.isEmpty()) {
                g.drawString(this.font, "Can't get list", this.list.getX() + 2, this.list.getY() + 4, 0xFF0000, false);
            }
            this.list.render(g, px, py, partialTicks);
            this.renderDrawer(g, px, py, shown);
            g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
            this.renderWidgets(g, px, py, partialTicks, shown, false);
        } else if (this.hovered != null) {
            this.hovered = null; // the list is not drawn: nothing is under the mouse
        }
        this.dataMapPanel.render(g, mouseX, mouseY, partialTicks);
        this.colorPanel.render(g, mouseX, mouseY, partialTicks);
    }

    private void renderDrawer(GuiGraphics g, int mx, int my, float alpha) {
        Rect d = this.drawerRect();
        FormationWidgets.nine(g, FormationWidgets.WINDOW, d.x, d.y, d.w, d.h, 4);
        boolean overStrip = mx >= d.x && mx < d.x + STRIP_W && my >= d.y && my < d.y + d.h;
        SelectModelTextures.draw(g, overStrip ? SelectModelTextures.STRIP_HOVER : SelectModelTextures.STRIP, d.x + 2, d.y + 2, STRIP_W - 2, d.h - 4);
        SelectModelTextures.draw(g, this.drawer.on() ? SelectModelTextures.ARROW_CLOSE : SelectModelTextures.ARROW_OPEN, d.x + (STRIP_W - 8) / 2 + 1, d.y + d.h / 2 - 4);
        if (d.w <= STRIP_W + 4) {
            this.showDrawerWidgets(false);
            return;
        }
        this.showDrawerWidgets(true);
        g.enableScissor(d.x + STRIP_W, d.y, d.x + d.w, d.y + d.h);
        int x = d.x + STRIP_W + 4, y = d.y + 6;
        g.drawString(this.font, Component.translatable("rtmr.selectmodel.name"), x, y, 0x404040, false);
        y += LABEL_H + FIELD_H + 4;
        g.drawString(this.font, Component.translatable("rtmr.selectmodel.args"), x, y, 0x404040, false);
        y += LABEL_H + FIELD_H + 4;
        g.drawString(this.font, Component.translatable("rtmr.selectmodel.color"), x, y, 0x404040, false);
        Rect c = this.colorBox(), sw = this.colorSwatch();
        SelectModelTextures.draw(g, SelectModelTextures.FIELD, c.x, c.y, sw.x - 2 - c.x, c.h);
        g.drawString(this.font, SavedColors.hex(this.color), c.x + 4, c.y + 3, 0xE0E0E0, false);
        g.fill(sw.x, sw.y, sw.x + sw.w, sw.y + sw.h, 0xFF000000 | this.color);
        SelectModelTextures.draw(g, sw.contains(mx, my) ? SelectModelTextures.HOVER_FRAME : SelectModelTextures.SWATCH_FRAME, sw.x, sw.y, sw.w, sw.h);
        // the scissor also keeps the drawer's widgets inside while it slides
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        this.renderWidgets(g, mx, my, 0.0F, alpha, true);
        g.disableScissor();
    }

    private boolean inDrawer(AbstractWidget w) {
        return w != this.searchField && w != this.doneButton;
    }

    /** the drawer's widgets are drawn (clipped) by the drawer, the list window's after it; faded with the full screen */
    private void renderWidgets(GuiGraphics g, int mx, int my, float pt, float alpha, boolean drawerPart) {
        for (AbstractWidget w : this.widgets.widgets()) {
            if (this.inDrawer(w) != drawerPart || !w.visible) continue;
            w.setAlpha(alpha);
            g.setColor(1.0F, 1.0F, 1.0F, alpha);
            w.render(g, mx, my, pt);
        }
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** a closed drawer's widgets take no clicks */
    private void showDrawerWidgets(boolean drawerOpen) {
        for (AbstractWidget w : this.widgets.widgets()) {
            if (this.inDrawer(w)) w.visible = drawerOpen;
        }
    }

    private void renderPreview(GuiGraphics g, Rect pv, int mx, int my) {
        SelectModelTextures.draw(g, SelectModelTextures.PREVIEW_FRAME, pv.x, pv.y, pv.w, pv.h);
        ResourceSet<?> shown = this.hovered != null ? this.hovered : this.list.selected();
        if (shown instanceof ModelSetBase<?> set && pv.w > 4 && pv.h > 4) {
            this.renderModelIn(g, set, new Rect(pv.x + 2, pv.y + 2, pv.w - 4, pv.h - 4));
        }
        Rect fb = this.fullButton(pv);
        // hovered: drawn yellowish (the icon is white)
        if (fb.contains(mx, my)) g.setColor(1.0F, 1.0F, 0.4F, 1.0F);
        SelectModelTextures.draw(g, this.full ? SelectModelTextures.FULL_SHRINK : SelectModelTextures.FULL_GROW, fb.x, fb.y);
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** the model in RTM's preview angle (KaizPatchX), its whole size fitted to the middle of the box, turned by dragging */
    private void renderModelIn(GuiGraphics g, ModelSetBase<?> set, Rect box) {
        Window win = this.minecraft.getWindow();
        double scale = win.getGuiScale();
        int fx = (int) Math.round(box.x * scale), fw = (int) Math.round(box.w * scale), fh = (int) Math.round(box.h * scale);
        int fy = win.getHeight() - (int) Math.round((box.y + box.h) * scale);
        g.enableScissor(box.x, box.y, box.x + box.w, box.y + box.h);
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        LegacyGui.begin(g);
        try {
            GL11.glViewport(fx, fy, fw, fh);
            float aspect = fw / (float) Math.max(1, fh);
            // the wheel's zoom narrows the view (moving the model closer would cut it at the near plane)
            float fov = (float) Math.toDegrees(2.0D * Math.atan(Math.tan(Math.toRadians(GuiSelectModel.PREVIEW_FOV / 2.0D)) / this.previewZoom));
            GuiSelectModel.drawPreview(set, this.minecraft, fov, aspect, () -> this.fitPose(set, aspect));
        } finally {
            // drawPreview returns at once for a model still being built: the rest of the screen must not be drawn into the box
            GL11.glViewport(0, 0, win.getWidth(), win.getHeight());
            LegacyGui.end();
        }
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        g.disableScissor();
    }

    /**
     * K's angle and turn, then the model scaled so its bounding sphere fills the view and moved so the middle of its
     * size box is at the centre (K's fixed place cut long cars off and left them off centre). Models without a size box
     * keep K's place, moved back in boxes narrower than high so they keep their width.
     */
    private void fitPose(ModelSetBase<?> set, float aspect) {
        GuiSelectModel.PreviewPose p = GuiSelectModel.previewPose(set);
        float[] box = set.modelObj == null ? null : set.modelObj.model.getSize();
        boolean sized = box != null && box[3] > box[0] && box[4] > box[1] && box[5] > box[2];
        if (!sized) {
            GL11.glTranslatef(0.0F, p.ty(), p.tz() / Math.min(1.0F, aspect));
            GL11.glRotatef(this.pitch, 1.0F, 0.0F, 0.0F);
            GL11.glRotatef(this.yaw, 0.0F, 1.0F, 0.0F);
            p.turn();
            return;
        }
        double dx = box[3] - box[0], dy = box[4] - box[1], dz = box[5] - box[2];
        double radius = 0.5D * Math.sqrt(dx * dx + dy * dy + dz * dz);
        // the narrower side of the 80 degree view; the sphere's edge at FIT of it
        double half = Math.atan(Math.tan(Math.toRadians(GuiSelectModel.PREVIEW_FOV / 2.0D)) * Math.min(1.0D, aspect));
        float scale = (float) (PREVIEW_DISTANCE * Math.sin(half) * PREVIEW_FIT / radius);
        GL11.glTranslatef(0.0F, 0.0F, -PREVIEW_DISTANCE);
        GL11.glRotatef(this.pitch, 1.0F, 0.0F, 0.0F);
        GL11.glRotatef(this.yaw, 0.0F, 1.0F, 0.0F);
        if (p.roll() != 0.0F) GL11.glRotatef(p.roll(), 0.0F, 0.0F, 1.0F);
        GL11.glRotatef(p.yaw(), 0.0F, 1.0F, 0.0F);
        GL11.glScalef(scale, scale, scale);
        GL11.glTranslatef(-(box[0] + box[3]) / 2.0F, -(box[1] + box[4]) / 2.0F, -(box[2] + box[5]) / 2.0F);
    }

    /** where a fitted model stands: far enough from the near plane (5) */
    private static final float PREVIEW_DISTANCE = 20.0F;
    /** a fitted model's bounding sphere fills this share of the narrower side */
    private static final double PREVIEW_FIT = 0.92D;

    // ------------------------------------------------------------------------------------------------- input

    @Override
    public void tick() {
        super.tick();
        this.widgets.tick();
        this.dataMapPanel.tick();
        this.colorPanel.tick();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (this.colorPanel.mouseClicked(mx, my, button) || this.dataMapPanel.mouseClicked(mx, my, button)) {
            this.widgets.focus(null);
            return true;
        }
        this.colorPanel.unfocus();
        this.dataMapPanel.unfocus();
        Rect pv = this.previewRect();
        if (button == 0 && this.fullButton(pv).contains(mx, my)) {
            this.setFull(!this.full);
            return true;
        }
        if (!this.full) {
            if (this.widgets.mouseClicked(mx, my, button)) return true;
            if (this.list.mouseClicked(mx, my, button)) return true;
            Rect d = this.drawerRect();
            if (button == 0 && mx >= d.x && mx < d.x + STRIP_W && d.contains(mx, my)) {
                this.toggleDrawer();
                return true;
            }
            if (button == 0 && this.drawer.on() && this.colorSwatch().contains(mx, my)) {
                this.openColor();
                return true;
            }
            if (d.contains(mx, my) || this.listWindow().contains(mx, my)) return true;
        }
        if (button == 0 && pv.contains(mx, my)) {
            this.turning = true;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (this.turning) {
            this.yaw += (float) dx * DRAG_DEG_PER_PX;
            this.pitch = Math.max(-80.0F, Math.min(80.0F, this.pitch + (float) dy * DRAG_DEG_PER_PX));
            return true;
        }
        return this.colorPanel.mouseDragged(mx, my, button, dx, dy) || this.dataMapPanel.mouseDragged(mx, my, button, dx, dy)
                || this.widgets.mouseDragged(mx, my, button, dx, dy) || this.list.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        this.turning = false;
        boolean a = this.colorPanel.mouseReleased(mx, my, button);
        boolean b = this.dataMapPanel.mouseReleased(mx, my, button);
        boolean c = this.widgets.mouseReleased(mx, my, button);
        boolean d = this.list.mouseReleased(mx, my, button);
        return a || b || c || d;
    }

    @Override
    public void mouseMoved(double mx, double my) {
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (this.colorPanel.contains(mx, my)) return this.colorPanel.mouseScrolled(mx, my, delta);
        if (this.dataMapPanel.contains(mx, my)) return this.dataMapPanel.mouseScrolled(mx, my, delta);
        if (this.previewRect().contains(mx, my)) {
            this.previewZoom = Math.max(PREVIEW_ZOOM_MIN, Math.min(PREVIEW_ZOOM_MAX, this.previewZoom * (float) Math.pow(PREVIEW_ZOOM_STEP, Math.signum(delta))));
            return true;
        }
        return !this.full && this.list.mouseScrolled(mx, my, delta);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            this.escape();
            return true;
        }
        if (this.colorPanel.keyPressed(key, scan, mods) || this.dataMapPanel.keyPressed(key, scan, mods)) return true;
        if (this.widgets.keyPressed(key, scan, mods)) return true;
        // KaizPatchX behavior: Home / End / Page Up / Page Down / Up / Down scroll the list
        // (Home / End move in a text box while one is being typed in)
        int page = this.list.getHeight() - ModelList.ITEM_H;
        switch (key) {
            case GLFW.GLFW_KEY_HOME -> this.list.scrollToStart();
            case GLFW.GLFW_KEY_END -> this.list.scrollToEnd();
            case GLFW.GLFW_KEY_PAGE_UP -> this.list.scrollBy(-page);
            case GLFW.GLFW_KEY_PAGE_DOWN -> this.list.scrollBy(page);
            case GLFW.GLFW_KEY_UP -> this.list.scrollBy(-ModelList.ITEM_H);
            case GLFW.GLFW_KEY_DOWN -> this.list.scrollBy(ModelList.ITEM_H);
            default -> {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        return false;
    }

    @Override
    public boolean charTyped(char c, int mods) {
        return this.colorPanel.charTyped(c, mods) || this.dataMapPanel.charTyped(c, mods) || this.widgets.charTyped(c, mods);
    }

    /** Esc steps back: an open list in a panel, the panel, the full-screen preview, then the screen (sending) */
    private void escape() {
        if (this.colorPanel.isOpen()) {
            if (!this.colorPanel.escapeInside()) this.colorPanel.close();
        } else if (this.dataMapPanel.isOpen()) {
            if (!this.dataMapPanel.escapeInside()) this.dataMapPanel.close();
        } else if (this.full) {
            this.setFull(false);
        } else {
            this.closeAndSend();
        }
    }
}
