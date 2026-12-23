package tw.com.c_trec.rtmr.compat.pack.gui;

import com.mojang.blaze3d.platform.NativeImage;
import jp.ngt.rtm.RTMConfig;
import jp.ngt.rtm.RTMCore;
import tw.com.c_trec.rtmr.compat.pack.PackLoadMode;
import tw.com.c_trec.rtmr.compat.pack.PackLoadReport;
import tw.com.c_trec.rtmr.compat.pack.PackSelection;
import tw.com.c_trec.rtmr.compat.pack.RtmPackManager;
import jp.ngt.rtm.modelpack.ModelPackManager;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * "RTM ModelPackManager", the same controls as vanilla's resource pack screen
 * (PackSelectionScreen / TransferableSelectionList): available packs on the left, enabled packs on the right (top =
 * highest priority, see PackSelection); a 32x32 icon per pack whose hover overlay has vanilla's arrows (select on the
 * left list; unselect, move up, move down on the right), Enter / Shift+Up / Shift+Down like vanilla; two description
 * lines (model count, failed models in red: hover lists them, click opens the details). Bottom: Open folder, Rescan,
 * Done (apply), Cancel. In mods mode the packs of the mods folder are shown read-only with a button to switch to
 * resourcepacks mode. Opened from the pause menu, the title screen and a key ({@link PackManagerEntryPoints}).
 * <p>
 * RTMR server packs: on a server that handed out packs they are listed too (id {@code server:<name>}): turned off they
 * stay downloaded but do not load; in resourcepacks mode they can be put anywhere among the local packs (in mods mode
 * they stay on top); packs the server requires cannot be turned off; the 1.12 / KaizPatchX toggle is the player's choice
 * for this server (marked when it differs from the server's). Kept per server ({@code ServerPackSettings}).
 */
@Environment(EnvType.CLIENT)
public class PackManagerScreen extends Screen {
    static final int ITEM_HEIGHT = 36;
    private static final int LIST_WIDTH = 200;
    // vanilla TransferableSelectionList sprites
    /** 1.20.1 TransferableSelectionList.PackEntry ICON_OVERLAY_LOCATION */
    private static final ResourceLocation ICON_OVERLAY = new ResourceLocation("textures/gui/resource_packs.png");
    private static final ResourceLocation DEFAULT_ICON = new ResourceLocation("rtm", "icon.png");

    private final Screen parent;
    private final boolean modsMode;
    private final Map<String, RtmPackManager.PackInfo> infos = new HashMap<>();
    /** pack icons (pack.png of the pack) loaded for this screen, released when it closes */
    final Map<String, ResourceLocation> icons = new HashMap<>();
    /** working copy, top first */
    final List<String> enabled = new ArrayList<>();
    private final List<String> savedEnabled = new ArrayList<>();
    /** KaizPatchX compatibility: working copy of rtm.cfg Script/kaizPatchXPersonaPacks (PackPersona) */
    String personaList = tw.com.c_trec.rtmr.compat.script.PackPersona.packs();
    /** RTMR server packs: working copy of the player's settings for this server's packs (null: not on such a server) */
    private final tw.com.c_trec.rtmr.serverpack.ServerPackSettings.Server serverSettings;
    private final List<String> savedServerOrder = new ArrayList<>();
    PackList availableList;
    PackList enabledList;
    /** filters both lists by pack name / file name (kept across re-inits such as a window resize) */
    private EditBox search;
    private String query = "";

    public PackManagerScreen(Screen parent) {
        super(Component.translatable("rtm.packmgr.title"));
        this.parent = parent;
        this.modsMode = PackLoadMode.current() == PackLoadMode.MODS;
        boolean onServer = !tw.com.c_trec.rtmr.serverpack.ServerPacks.received().isEmpty();
        this.serverSettings = onServer ? tw.com.c_trec.rtmr.serverpack.ServerPacks.settings() : null;
        List<String> active = new ArrayList<>();
        for (tw.com.c_trec.rtmr.serverpack.VirtualServerPack p : tw.com.c_trec.rtmr.serverpack.ServerPacks.active()) active.add(p.name());
        if (!this.modsMode) {
            // the server packs (the ones that load) where they load among the local packs
            this.enabled.addAll(onServer ? tw.com.c_trec.rtmr.serverpack.ServerPackSettings.mix(PackSelection.enabled(), active, this.serverSettings)
                    : PackSelection.enabled());
        } else {
            for (String n : active) this.enabled.add(tw.com.c_trec.rtmr.serverpack.ServerPackSettings.SERVER + n); // mods mode: only the server packs are in the list
        }
        this.savedEnabled.addAll(this.enabled);
        if (onServer) this.savedServerOrder.addAll(this.serverSettings.order);
        this.refreshInfos();
    }

    private void refreshInfos() {
        this.infos.clear();
        for (RtmPackManager.PackInfo p : RtmPackManager.listPacks()) {
            this.infos.put(p.id(), p);
        }
    }

    private List<String> availableIds() {
        List<String> list = new ArrayList<>();
        // RTMR server packs turned off: first
        for (tw.com.c_trec.rtmr.serverpack.VirtualServerPack p : tw.com.c_trec.rtmr.serverpack.ServerPacks.received()) {
            String id = tw.com.c_trec.rtmr.serverpack.ServerPackSettings.SERVER + p.name();
            if (this.serverSettings != null && !this.enabled.contains(id)) list.add(id);
        }
        if (this.modsMode) return list;
        for (String id : PackSelection.folderPacks()) {
            if (!this.enabled.contains(id)) list.add(id);
        }
        return list;
    }

    private List<String> enabledIds() {
        List<String> list = new ArrayList<>();
        if (this.modsMode) {
            list.addAll(this.enabled); // the server packs that load, on top
            for (RtmPackManager.PackInfo p : RtmPackManager.listPacks()) {
                if (!p.serverPack()) list.add(p.id());
            }
            return list;
        }
        list.addAll(this.enabled);
        list.add("builtin");
        return list;
    }

    @Override
    protected void init() {
        this.closed = false;
        int listW = Math.min(LIST_WIDTH, this.width / 2 - 12);
        int top = 46; // title, folder note and the list headers above the lists
        // whole rows only (the list scrolls for more): no row cut by the bottom edge; below: search box and buttons
        int listH = Math.max(ITEM_HEIGHT + 4, (this.height - top - 60 - 4) / ITEM_HEIGHT * ITEM_HEIGHT + 4);
        this.availableList = new PackList(listW, listH, top, Component.translatable("rtm.packmgr.available"), false);
        this.availableList.setLeftPos(this.width / 2 - 4 - listW);
        this.enabledList = new PackList(listW, listH, top, Component.translatable("rtm.packmgr.enabled"), true);
        this.enabledList.setLeftPos(this.width / 2 + 4);
        this.addRenderableWidget(this.availableList);
        this.addRenderableWidget(this.enabledList);

        int y = this.height - 28;
        int w = Math.min(76, (this.width - 20 - 4 * 4) / 5);
        int rowW = w * 5 + 4 * 4;
        int x = this.width / 2 - rowW / 2;
        // the search box spans the button row exactly (its border is drawn 1 px outside its bounds)
        this.search = new EditBox(this.font, x + 1, y - 24 + 1, rowW - 2, 18, Component.translatable("rtm.packmgr.search"));
        this.search.setHint(Component.translatable("rtm.packmgr.search").withStyle(ChatFormatting.ITALIC, ChatFormatting.GRAY));
        this.search.setValue(this.query);
        this.search.setResponder(s -> {
            this.query = s;
            this.fillLists(null);
        });
        this.addRenderableWidget(this.search);
        this.fillLists(null);
        if (this.modsMode) {
            this.addRenderableWidget(Button.builder(Component.translatable("rtm.packmgr.switch_mode"), b -> this.switchMode())
                    .bounds(x, y, w * 2 + 4, 20).build());
        } else {
            this.addRenderableWidget(Button.builder(Component.translatable("rtm.packmgr.open_folder"), b -> {
                        PackSelection.ensureDir();
                        Util.getPlatform().openFile(PackSelection.packDir());
                    }).bounds(x, y, w, 20)
                    // the absolute folder only as a tooltip (the header shows the path relative to the game directory)
                    .tooltip(Tooltip.create(Component.literal(PackSelection.packDir().getPath()))).build());
            this.addRenderableWidget(Button.builder(Component.translatable("rtm.packmgr.rescan"), b -> this.rescan()).bounds(x + w + 4, y, w, 20).build());
        }
        // saves the selection and reloads with Minecraft's full resource reload
        this.addRenderableWidget(Button.builder(Component.translatable("rtm.packmgr.full_reload"), b -> this.fullReload())
                .bounds(x + 2 * (w + 4), y, w, 20)
                .tooltip(Tooltip.create(Component.translatable("rtm.packmgr.full_reload.tooltip"))).build());
        this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> this.done()).bounds(x + 3 * (w + 4), y, w, 20).build());
        this.addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> this.onClose()).bounds(x + 4 * (w + 4), y, w, 20).build());
    }

    private void fillLists(String select) {
        this.availableList.set(this.filtered(this.availableIds()), select);
        this.enabledList.set(this.filtered(this.enabledIds()), select);
    }

    private List<String> filtered(List<String> ids) {
        if (this.query.isBlank()) return ids;
        List<String> out = new ArrayList<>();
        for (String id : ids) {
            if (this.matches(id)) out.add(id);
        }
        return out;
    }

    /** the search: the shown pack name or the file name contains the text, ignoring case */
    boolean matches(String id) {
        String q = this.query.strip().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return true;
        RtmPackManager.PackInfo info = this.infos.get(id);
        String name = info != null && info.builtin() ? Component.translatable("rtm.packmgr.builtin").getString()
                : info == null ? id : info.displayName();
        return name.toLowerCase(Locale.ROOT).contains(q) || id.toLowerCase(Locale.ROOT).contains(q);
    }

    /** the index in the enabled list of the nearest shown pack above (dir -1) / below (dir 1), -1 = none */
    int shownNeighbor(String id, int dir) {
        for (int j = this.enabled.indexOf(id) + dir; j >= 0 && j < this.enabled.size(); j += dir) {
            if (this.matches(this.enabled.get(j))) return j;
        }
        return -1;
    }

    static boolean isServerId(String id) {
        return id.startsWith(tw.com.c_trec.rtmr.serverpack.ServerPackSettings.SERVER);
    }

    /** enable (to the top, like vanilla's select) or disable a pack */
    void move(String id, boolean enable) {
        if (this.modsMode && !isServerId(id)) return;
        RtmPackManager.PackInfo info = this.infos.get(id);
        if (!enable && info != null && info.required()) return; // the server requires it
        if (enable && !this.enabled.contains(id)) {
            this.enabled.add(0, id);
        } else if (!enable) {
            this.enabled.remove(id);
        }
        this.fillLists(id);
    }

    /**
     * moves the pack past the next shown pack in that direction (without a search: its neighbour); packs hidden by the
     * search keep their order relative to the others
     */
    void order(String id, int dir) {
        int i = this.enabled.indexOf(id);
        int j = this.shownNeighbor(id, dir);
        if (i < 0 || j < 0) return;
        this.enabled.remove(i);
        this.enabled.add(j, id); // up: before the neighbour (still at j); down: after it (now at j - 1)
        this.fillLists(id);
    }

    private void rescan() {
        this.refreshInfos();
        this.releaseIcons();
        this.fillLists(null);
    }

    void details(RtmPackManager.PackInfo info) {
        if (info != null && info.errorCount() > 0) {
            this.minecraft.setScreen(new FailedModelsScreen(this, info));
        }
    }

    private void switchMode() {
        this.minecraft.setScreen(new ConfirmScreen(ok -> {
            if (ok) {
                RTMConfig.cfg.get("ModelPack", "packLoadMode", PackLoadMode.RESOURCEPACKS.configValue).set(PackLoadMode.RESOURCEPACKS.configValue);
                RTMConfig.syncConfig(); // reloads (RtmPackManager.onModeChanged)
                this.minecraft.setScreen(new PackReloadProgressScreen(new PackManagerScreen(this.parent), null));
            } else {
                this.minecraft.setScreen(this);
            }
        }, Component.translatable("rtm.packmgr.switch_mode"), Component.translatable("rtm.packmgr.switch_mode.confirm")));
    }

    void done() {
        tw.com.c_trec.rtmr.compat.script.gui.KaizPatchXClient.save(this.personaList); // applies at the next pack load
        boolean serverChanged = this.serverSettingsChanged();
        if ((this.modsMode || this.enabled.equals(this.savedEnabled)) && !serverChanged) {
            this.onClose();
            return;
        }
        if (serverChanged && this.enabled.equals(this.savedEnabled)) {
            // only the persona of a server pack: kept for the next pack load, like the local packs' toggle
            tw.com.c_trec.rtmr.serverpack.ServerPacks.saveSettings(this.workingServerSettings());
            this.onClose();
            return;
        }
        this.checkMemoryThen(this::apply);
    }

    /** RTMR server packs: the settings for this server as the lists now are */
    private tw.com.c_trec.rtmr.serverpack.ServerPackSettings.Server workingServerSettings() {
        tw.com.c_trec.rtmr.serverpack.ServerPackSettings.Server s = this.serverSettings;
        s.disabled.clear();
        for (tw.com.c_trec.rtmr.serverpack.VirtualServerPack p : tw.com.c_trec.rtmr.serverpack.ServerPacks.received()) {
            if (!this.enabled.contains(tw.com.c_trec.rtmr.serverpack.ServerPackSettings.SERVER + p.name())) s.disabled.add(p.name());
        }
        if (!this.modsMode) {
            s.order.clear();
            s.order.addAll(this.enabled);
        }
        return s;
    }

    private boolean serverSettingsChanged() {
        if (this.serverSettings == null) return false;
        tw.com.c_trec.rtmr.serverpack.ServerPackSettings.Server now = tw.com.c_trec.rtmr.serverpack.ServerPacks.settings();
        tw.com.c_trec.rtmr.serverpack.ServerPackSettings.Server w = this.workingServerSettings();
        return !now.disabled.equals(w.disabled) || !now.persona.equals(w.persona) || !this.enabled.equals(this.savedEnabled);
    }

    /** the selection saved, packs reloaded with the full resource reload (also in mods mode) */
    private void fullReload() {
        tw.com.c_trec.rtmr.compat.script.gui.KaizPatchXClient.save(this.personaList); // applies at the next pack load
        this.checkMemoryThen(() -> this.apply(true));
    }

    private void checkMemoryThen(Runnable action) {
        Minecraft mc = this.minecraft;
        Runtime rt = Runtime.getRuntime();
        long free = rt.maxMemory() - (rt.totalMemory() - rt.freeMemory());
        long need = ModelPackManager.INSTANCE.estimateModelDataBytes();
        if (mc.level != null && free < need) {
            // an in-game reload keeps the current sets until the new ones are built: about twice the model data
            mc.setScreen(new ConfirmScreen(ok -> {
                if (ok) action.run();
                else mc.setScreen(this);
            }, Component.translatable("rtm.packmgr.memory.title").withStyle(ChatFormatting.YELLOW),
                    Component.translatable("rtm.packmgr.memory", free >> 20, need >> 20),
                    Component.translatable("rtm.packmgr.memory.apply"), CommonComponents.GUI_BACK));
            return;
        }
        action.run();
    }

    /** saves and reloads; the progress screen returns to the parent */
    void apply() {
        this.apply(false);
    }

    private void apply(boolean full) {
        if (this.serverSettings != null) {
            tw.com.c_trec.rtmr.serverpack.ServerPacks.saveSettings(this.workingServerSettings()); // RTMR server packs: per server
        }
        if (this.modsMode) {
            // nothing to save: the packs come from the mods folder
            this.minecraft.setScreen(new PackReloadProgressScreen(this.parent, RtmPackManager.reload(null, full)));
            return;
        }
        List<String> local = new ArrayList<>();
        for (String id : this.enabled) {
            if (!isServerId(id)) local.add(id);
        }
        RtmPackManager.setEnabledPacks(local);
        this.minecraft.setScreen(new PackReloadProgressScreen(this.parent, RtmPackManager.apply(null, full)));
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }

    @Override
    public void removed() {
        this.closed = true;
        this.releaseIcons();
    }

    private void releaseIcons() {
        for (ResourceLocation rl : this.icons.values()) {
            if (!rl.equals(DEFAULT_ICON)) this.minecraft.getTextureManager().release(rl);
        }
        this.icons.clear();
    }

    /** icons being read on the background executor (render thread only) */
    private final java.util.Set<String> iconsLoading = new java.util.HashSet<>();
    private boolean closed;

    /**
     * The pack's icon: {@code pack.png} at the pack root, as vanilla's pack screen (PackSelectionScreen#loadPackIcon):
     * it must be square (else a warning and the default icon), drawn into the 32x32 slot. Read on the background
     * executor into memory (the zip is opened and closed at once: a disabled pack is never kept open), registered as a
     * DynamicTexture on the render thread; released when this screen closes or rescans. RTM's icon until then / else.
     */
    ResourceLocation icon(String id, RtmPackManager.PackInfo info) {
        ResourceLocation rl = this.icons.get(id);
        if (rl != null) return rl;
        if (info == null || info.builtin() || !info.present()) {
            this.icons.put(id, DEFAULT_ICON);
            return DEFAULT_ICON;
        }
        if (this.iconsLoading.add(id)) {
            File f = info.file();
            Util.backgroundExecutor().execute(() -> {
                NativeImage loaded = readIcon(id, f);
                this.minecraft.execute(() -> {
                    this.iconsLoading.remove(id);
                    if (this.closed || loaded == null) {
                        if (loaded != null) loaded.close();
                        if (!this.closed) this.icons.put(id, DEFAULT_ICON);
                        return;
                    }
                    ResourceLocation tex = new ResourceLocation("rtm", "packmgr/icon/" + Integer.toHexString(id.toLowerCase(Locale.ROOT).hashCode()));
                    this.minecraft.getTextureManager().register(tex, new DynamicTexture(loaded));
                    this.icons.put(id, tex);
                });
            });
        }
        return DEFAULT_ICON;
    }

    /** vanilla rules: pack.png at the root, square; null = default icon */
    static NativeImage readIcon(String id, File f) {
        try {
            byte[] data = null;
            if (f.isDirectory()) {
                File png = new File(f, "pack.png");
                if (png.isFile()) data = Files.readAllBytes(png.toPath());
            } else if (f.isFile()) {
                try (ZipFile zip = new ZipFile(f)) {
                    ZipEntry e = zip.getEntry("pack.png");
                    if (e != null) try (InputStream in = zip.getInputStream(e)) {
                        data = in.readAllBytes();
                    }
                }
            }
            if (data == null) return null;
            // the stream variant (heap buffer): read(byte[]) copies to the 64 KB LWJGL stack and fails for larger icons
            NativeImage img = NativeImage.read(new java.io.ByteArrayInputStream(data));
            if (img.getWidth() != img.getHeight()) {
                RTMCore.LOGGER.warn("[packmgr] invalid icon of pack {}: must be square ({}x{})", id, img.getWidth(), img.getHeight());
                img.close();
                return null;
            }
            return img;
        } catch (IOException | RuntimeException e) {
            // a pack file from anywhere: zip and image readers also throw runtime exceptions for broken data
            RTMCore.LOGGER.warn("[packmgr] failed to load the icon of pack {}: {}", id, e.toString());
            return null;
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(g); // Screen#render does not draw the background
        super.render(g, mouseX, mouseY, partialTick);
        g.drawCenteredString(this.font, fit(this.font, this.title.getString(), this.width - 8), this.width / 2, 8, 0xFFFFFF);
        Component note = this.modsMode ? Component.translatable("rtm.packmgr.mods_mode_note")
                : Component.translatable("rtm.packmgr.folder_note", "resourcepacks/rtm/");
        g.drawCenteredString(this.font, fit(this.font, note.getString(), this.width - 8), this.width / 2, 20, 0xA0A0A0);
    }

    /** text trimmed with an ellipsis to fit maxWidth (long pack names, paths, translations) */
    public static String fit(Font font, String s, int maxWidth) {
        if (font.width(s) <= maxWidth) return s;
        return font.plainSubstrByWidth(s, Math.max(0, maxWidth - font.width("…"))) + "…";
    }

    // ------------------------------------------------------------------ lists (vanilla TransferableSelectionList)

    final class PackList extends ObjectSelectionList<PackEntry> {
        private final Component header;
        final boolean enabledSide;

        PackList(int w, int h, int top, Component header, boolean enabledSide) {
            super(PackManagerScreen.this.minecraft, w, h, top, top + h, ITEM_HEIGHT);
            this.header = header;
            this.enabledSide = enabledSide;
            // both lists alike: no own background, the panel and header are drawn in render
            this.setRenderBackground(false);
            // no dirt bands above / below the list (1.20.4 lists have none)
            this.setRenderTopAndBottom(false);
        }

        void set(List<String> ids, String select) {
            double scroll = this.getScrollAmount();
            this.clearEntries();
            PackEntry sel = null;
            for (String id : ids) {
                PackEntry e = new PackEntry(this, id, PackManagerScreen.this.infos.get(id));
                this.addEntry(e);
                if (id.equals(select)) sel = e;
            }
            this.setSelected(sel);
            // keep the scroll position; scroll only as far as needed to show the moved pack whole (no half rows)
            this.setScrollAmount(scroll);
            if (sel != null) this.ensureVisible(sel);
        }

        // the list is not a widget yet (render, x0 / y0 / y1 instead of renderWidget, getX / getY)
        @Override
        public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            // the same translucent panel for both lists; the header sits above the list area
            g.fill(this.x0, this.y0, this.x0 + this.width, this.y1, 0x90000000);
            Font font = PackManagerScreen.this.font;
            String h = fit(font, this.header.getString(), this.width);
            g.drawString(font, Component.literal(h).withStyle(ChatFormatting.UNDERLINE, ChatFormatting.BOLD),
                    this.x0 + this.width / 2 - font.width(h) / 2, this.y0 - 11, 0xFFFFFF, false);
            super.render(g, mouseX, mouseY, partialTick);
        }

        @Override
        public int getRowWidth() {
            return this.width;
        }

        @Override
        protected int getScrollbarPosition() {
            return this.x0 + this.width - 6;
        }

        int rowTop(PackEntry e) {
            return this.getRowTop(this.children().indexOf(e));
        }

        /** right end of a row's text: left of the scrollbar (kept free also when the list does not scroll) */
        int textRight() {
            return this.getScrollbarPosition() - 2;
        }

        @Override
        public boolean keyPressed(int key, int scan, int mods) {
            PackEntry sel = this.getSelected();
            if (sel != null && sel.keyPressed(key, scan, mods)) return true;
            return super.keyPressed(key, scan, mods);
        }
    }

    final class PackEntry extends ObjectSelectionList.Entry<PackEntry> {
        final PackList list;
        final String id;
        final RtmPackManager.PackInfo info;
        final boolean builtin;
        private long lastClick;

        PackEntry(PackList list, String id, RtmPackManager.PackInfo info) {
            this.list = list;
            this.id = id;
            this.info = info;
            this.builtin = info != null && info.builtin();
        }

        boolean server() {
            return this.info != null && this.info.serverPack();
        }

        boolean required() {
            return this.info != null && this.info.required();
        }

        boolean editable() {
            return (!PackManagerScreen.this.modsMode || this.server()) && !this.builtin;
        }

        boolean canSelect() {
            return this.editable() && !this.list.enabledSide;
        }

        boolean canUnselect() {
            return this.editable() && this.list.enabledSide && !this.required();
        }

        /** on the enabled side and may move (a required server pack too; in mods mode nothing moves) */
        boolean canMove() {
            return this.editable() && this.list.enabledSide && !PackManagerScreen.this.modsMode;
        }

        boolean canMoveUp() {
            return this.canMove() && PackManagerScreen.this.shownNeighbor(this.id, -1) >= 0;
        }

        boolean canMoveDown() {
            return this.canMove() && PackManagerScreen.this.shownNeighbor(this.id, 1) >= 0;
        }

        @Override
        public Component getNarration() {
            return Component.translatable("narrator.select", this.id);
        }

        /** RTMR server packs: the received pack of this row, null for other rows */
        tw.com.c_trec.rtmr.serverpack.VirtualServerPack serverPack() {
            if (!this.server()) return null;
            String name = this.id.substring(tw.com.c_trec.rtmr.serverpack.ServerPackSettings.SERVER.length());
            for (tw.com.c_trec.rtmr.serverpack.VirtualServerPack p : tw.com.c_trec.rtmr.serverpack.ServerPacks.received()) {
                if (p.name().equals(name)) return p;
            }
            return null;
        }

        /** the pack's file name when its scripts check for KaizPatchX, else null */
        String personaFile() {
            if (this.server()) {
                tw.com.c_trec.rtmr.serverpack.VirtualServerPack p = this.serverPack();
                return p != null && p.checksKaizPatchX() ? p.name() : null;
            }
            if (this.builtin || this.info == null || this.info.file() == null || !this.info.present()) return null;
            return tw.com.c_trec.rtmr.compat.script.KaizPatchXPacks.hasCheck(this.info.file()) ? this.info.file().getName() : null;
        }

        /** whether the pack gets the KaizPatchX persona as the screen now stands */
        boolean persona(String f) {
            if (this.server()) {
                Boolean own = PackManagerScreen.this.serverSettings == null ? null : PackManagerScreen.this.serverSettings.persona.get(f);
                return own != null ? own : tw.com.c_trec.rtmr.compat.script.PackPersona.isServerPersonaPack(f);
            }
            return tw.com.c_trec.rtmr.compat.script.PackPersona.isPersonaPack(PackManagerScreen.this.personaList, f);
        }

        /** RTMR server packs: the player chose another persona than the server's for this pack */
        boolean personaDiffers(String f) {
            return this.server() && this.persona(f) != tw.com.c_trec.rtmr.compat.script.PackPersona.isServerPersonaPack(f);
        }

        Component personaLabel() {
            String f = this.personaFile();
            if (f == null) return null;
            boolean kpx = this.persona(f);
            Component l = Component.literal(this.personaDiffers(f) ? "[!" : "[")
                    .append(Component.translatable(kpx ? "rtm.kpx.mode.kpx" : "rtm.kpx.mode.112")).append("]");
            return l.copy().withStyle(this.personaDiffers(f) ? ChatFormatting.YELLOW : kpx ? ChatFormatting.GREEN : ChatFormatting.GRAY);
        }

        /** toggles this pack between the 1.12 and the KaizPatchX persona (working copy) */
        void togglePersona() {
            String f = this.personaFile();
            if (f == null) return;
            if (this.server()) {
                // the player's choice for this server; back to the server's choice: no own setting
                boolean next = !this.persona(f);
                if (next == tw.com.c_trec.rtmr.compat.script.PackPersona.isServerPersonaPack(f)) PackManagerScreen.this.serverSettings.persona.remove(f);
                else PackManagerScreen.this.serverSettings.persona.put(f, next);
                return;
            }
            String l = PackManagerScreen.this.personaList;
            PackManagerScreen.this.personaList = tw.com.c_trec.rtmr.compat.script.PackPersona.withPack(l, f,
                    !tw.com.c_trec.rtmr.compat.script.PackPersona.isPersonaPack(l, f));
        }

        @Override
        public void render(GuiGraphics g, int index, int top, int left, int width, int height, int mouseX, int mouseY, boolean hovered, float partialTick) {
            Font font = PackManagerScreen.this.font;
            boolean present = this.info == null || this.info.present();
            g.blit(PackManagerScreen.this.icon(this.id, this.info), left, top, 0.0F, 0.0F, 32, 32, 32, 32);
            if (this.editable() && (PackManagerScreen.this.minecraft.options.touchscreen().get() || hovered
                    || this.list.getSelected() == this && this.list.isFocused())) {
                g.fill(left, top, left + 32, top + 32, 0xA0909090);
                int i = mouseX - left;
                int j = mouseY - top;
                // TransferableSelectionList draws these from textures/gui/resource_packs.png (1.20.2+: sprites)
                if (this.canSelect()) {
                    g.blit(ICON_OVERLAY, left, top, 0.0F, i < 32 ? 32.0F : 0.0F, 32, 32, 256, 256);
                } else {
                    if (this.canUnselect()) g.blit(ICON_OVERLAY, left, top, 32.0F, i < 16 ? 32.0F : 0.0F, 32, 32, 256, 256);
                    if (this.canMoveUp()) g.blit(ICON_OVERLAY, left, top, 96.0F, i < 32 && i > 16 && j < 16 ? 32.0F : 0.0F, 32, 32, 256, 256);
                    if (this.canMoveDown()) g.blit(ICON_OVERLAY, left, top, 64.0F, i < 32 && i > 16 && j > 16 ? 32.0F : 0.0F, 32, 32, 256, 256);
                }
            }
            String name = this.builtin ? Component.translatable("rtm.packmgr.builtin").getString()
                    : this.info == null ? this.id : this.info.displayName();
            int textX = left + 32 + 2;
            int right = this.list.textRight();
            int textW = right - textX;
            // KaizPatchX compatibility: a "1.12 / KaizPatchX" toggle on packs whose scripts check for it
            Component kpx = this.personaLabel();
            if (kpx != null) {
                int kw = font.width(kpx);
                int kx = right - kw;
                g.drawString(font, kpx, kx, top + 1, 0xFFFFFF);
                textW = Math.max(10, kx - 4 - textX);
                if (mouseX >= kx && mouseX < kx + kw && mouseY >= top && mouseY < top + 10) {
                    List<FormattedCharSequence> tip = new ArrayList<>();
                    for (String l : Component.translatable("rtm.packmgr.kpx_tip").getString().split("\n")) tip.add(Component.literal(l).getVisualOrderText());
                    String f = this.personaFile();
                    if (this.personaDiffers(f)) {
                        Component theirs = Component.translatable(tw.com.c_trec.rtmr.compat.script.PackPersona.isServerPersonaPack(f) ? "rtm.kpx.mode.kpx" : "rtm.kpx.mode.112");
                        for (String l : Component.translatable("rtm.packmgr.kpx_differs", theirs).getString().split("\n")) {
                            tip.add(Component.literal(l).withStyle(ChatFormatting.YELLOW).getVisualOrderText());
                        }
                    }
                    PackManagerScreen.this.setTooltipForNextRenderPass(tip);
                }
            }
            g.drawString(font, fit(font, name, textW), textX, top + 1, present ? 0xFFFFFF : 0x808080);
            // description lines (vanilla: two lines of grey text)
            String line2;
            if (!present) line2 = Component.translatable("rtm.packmgr.missing_file").getString();
            else if (this.info == null) line2 = "";
            else if (this.server()) line2 = !this.list.enabledSide ? Component.translatable("rtm.packmgr.server_pack_off").getString()
                    : Component.translatable("rtm.packmgr.server_pack", this.info.modelCount()).getString();
            else if (!this.list.enabledSide) line2 = Component.translatable("rtm.packmgr.not_loaded").getString();
            else line2 = Component.translatable("rtm.packmgr.count", this.info.modelCount()).getString();
            g.drawString(font, fit(font, line2, textW), textX, top + 12, !present ? 0xFF5555 : this.server() ? 0x6FA8DC : 0x808080);
            // RTMR server packs: required by the server / models a pack above replaces (when there is no error line)
            List<String> covered = this.server() && this.list.enabledSide && (this.info == null || this.info.errorCount() == 0)
                    ? tw.com.c_trec.rtmr.serverpack.ServerPacks.coveredModels(this.id.substring(tw.com.c_trec.rtmr.serverpack.ServerPackSettings.SERVER.length())) : List.of();
            if (!covered.isEmpty()) {
                g.drawString(font, fit(font, Component.translatable("rtm.packmgr.covered_line", covered.size()).getString(), textW), textX, top + 22, 0xFFFF55);
                if (mouseX >= textX && mouseX < left + width && mouseY >= top + 21 && mouseY < top + 32) {
                    List<FormattedCharSequence> tip = new ArrayList<>();
                    tip.add(Component.translatable("rtm.packmgr.covered_tip").withStyle(ChatFormatting.YELLOW).getVisualOrderText());
                    for (int n = 0; n < covered.size(); n++) {
                        if (n == 10) {
                            tip.add(Component.literal("…").getVisualOrderText());
                            break;
                        }
                        tip.add(Component.literal(covered.get(n)).getVisualOrderText());
                    }
                    PackManagerScreen.this.setTooltipForNextRenderPass(tip);
                }
            } else if (this.required() && (this.info.errorCount() == 0)) {
                g.drawString(font, fit(font, Component.translatable("rtm.packmgr.server_required").getString(), textW), textX, top + 22, 0x6FA8DC);
                if (mouseX >= textX && mouseX < left + width && mouseY >= top + 21 && mouseY < top + 32) {
                    List<FormattedCharSequence> tip = new ArrayList<>();
                    for (String l : Component.translatable("rtm.packmgr.server_required_tip").getString().split("\n")) tip.add(Component.literal(l).getVisualOrderText());
                    PackManagerScreen.this.setTooltipForNextRenderPass(tip);
                }
            }
            if (this.info != null && this.info.errorCount() > 0) {
                String line3 = Component.translatable("rtm.packmgr.errors_line", this.info.errorCount()).getString();
                g.drawString(font, fit(font, line3, textW), textX, top + 22, 0xFF5555);
                if (mouseX >= textX && mouseX < left + width && mouseY >= top + 21 && mouseY < top + 32) {
                    List<FormattedCharSequence> tip = new ArrayList<>();
                    tip.add(Component.translatable("rtm.packmgr.failed_models", this.info.displayName()).withStyle(ChatFormatting.YELLOW).getVisualOrderText());
                    int n = 0;
                    for (PackLoadReport.Failure f : this.info.failedModels()) {
                        if (++n > 10) {
                            tip.add(Component.literal("…").getVisualOrderText());
                            break;
                        }
                        tip.add(Component.literal(f.model() + " (" + f.type() + ")").getVisualOrderText());
                    }
                    PackManagerScreen.this.setTooltipForNextRenderPass(tip);
                }
            }
        }

        /** vanilla TransferableSelectionList.PackEntry#mouseClicked: the arrow quarters of the icon; error line opens the details */
        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            double x = mouseX - this.list.getRowLeft();
            double y = mouseY - this.list.rowTop(this);
            Component kpx = this.personaLabel();
            int kx = this.list.textRight() - (kpx == null ? 0 : PackManagerScreen.this.font.width(kpx));
            if (kpx != null && y < 10.0D && mouseX >= kx && mouseX < this.list.textRight()) {
                this.togglePersona();
                return true;
            }
            if (this.editable() && x <= 32.0D) {
                if (this.canSelect()) {
                    PackManagerScreen.this.move(this.id, true);
                    return true;
                }
                if (x < 16.0D && this.canUnselect()) {
                    PackManagerScreen.this.move(this.id, false);
                    return true;
                }
                if (x > 16.0D && y < 16.0D && this.canMoveUp()) {
                    PackManagerScreen.this.order(this.id, -1);
                    return true;
                }
                if (x > 16.0D && y > 16.0D && this.canMoveDown()) {
                    PackManagerScreen.this.order(this.id, 1);
                    return true;
                }
            }
            if (x > 32.0D && y >= 21.0D && this.info != null && this.info.errorCount() > 0) {
                PackManagerScreen.this.details(this.info);
                return true;
            }
            this.list.setSelected(this);
            long now = Util.getMillis();
            if (now - this.lastClick < 250L && this.editable()) {
                PackManagerScreen.this.move(this.id, !this.list.enabledSide); // double click
            }
            this.lastClick = now;
            return true;
        }

        /** vanilla: Enter selects / unselects, Shift+Up / Shift+Down moves */
        public boolean keyPressed(int key, int scan, int mods) {
            if (!this.editable()) return false;
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                PackManagerScreen.this.move(this.id, !this.list.enabledSide);
                return true;
            }
            if (Screen.hasShiftDown() && this.list.enabledSide) {
                if (key == GLFW.GLFW_KEY_UP && this.canMoveUp()) {
                    PackManagerScreen.this.order(this.id, -1);
                    return true;
                }
                if (key == GLFW.GLFW_KEY_DOWN && this.canMoveDown()) {
                    PackManagerScreen.this.order(this.id, 1);
                    return true;
                }
            }
            return false;
        }
    }
}
