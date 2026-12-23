package tw.com.c_trec.rtmr.gui;

import com.mojang.blaze3d.systems.RenderSystem;
import jp.ngt.rtm.modelpack.modelset.ModelSetBase;
import jp.ngt.rtm.modelpack.modelset.ResourceSet;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import tw.com.c_trec.rtmr.compat.pack.AsyncPackTexture;
import tw.com.c_trec.rtmr.compat.pack.PackPaths;
import tw.com.c_trec.rtmr.compat.pack.PackTextures;
import tw.com.c_trec.rtmr.modelpack.LazyConstruct;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * The model list of RTM's model screens and of the
 * formation tool. Models are grouped by their pack (white title rows that fold with an eased animation), optionally
 * under a first level of kinds (the formation tool: EC / DC / CC / TC / Test). Each model is its pack's button picture,
 * as RTM shows it. The mouse over a model is reported (preview), a left click chooses it. The search is fuzzy (the
 * letters in order) and ignores case; groups with a match open by themselves.
 */
@Environment(EnvType.CLIENT)
public class ModelList extends AbstractWidget {
    /** RTM's button pictures: 160 x 32 at the top left of a 256 x 256 texture */
    public static final int ITEM_W = 160, ITEM_H = 32;
    private static final int KIND_H = 16, PACK_H = 14, GAP = 2, INDENT = 8, BAR_W = 6;
    private static final double FOLD_MS = 300.0D;
    private static final ResourceLocation CONSTRUCTING = new ResourceLocation("rtm", "textures/gui/button_constructing.png");
    /** the list's own look (resource packs replace it): title rows, arrows, the scroll bar, the frames */
    private static final ResourceLocation TEX = new ResourceLocation("rtm", "textures/gui/model_list.png");
    private static final GuiTextures.Part KIND_TITLE = part(0, 0, 32, 16), PACK_TITLE = part(32, 0, 32, 14);
    private static final GuiTextures.Part ARROW_OPEN = part(0, 16, 8, 8), ARROW_CLOSED = part(8, 16, 8, 8), BRANCH = part(16, 16, 8, 8);
    private static final GuiTextures.Part TRACK = part(24, 16, 6, 16), HANDLE = part(30, 16, 6, 16);
    private static final GuiTextures.Part CHOSEN_FRAME = part(36, 16, 12, 12), HOVER_FRAME = part(48, 16, 14, 14);

    private static GuiTextures.Part part(int u, int v, int w, int h) {
        return new GuiTextures.Part(TEX, 64, 32, u, v, w, h);
    }

    /** what the owner hears from the list */
    public interface Listener {
        /** the model under the mouse changed (null: none) */
        void hovered(ResourceSet<?> set);

        /** a model was chosen with a left click */
        void chosen(ResourceSet<?> set);
    }

    /** a folding group: a kind (holding packs) or a pack (holding models) */
    private static final class Group {
        final String title;
        final boolean kind;
        final int color;
        final List<Group> packs = new ArrayList<>();
        final List<ResourceSet<?>> models = new ArrayList<>();
        boolean open;
        /** 0 = folded .. 1 = open (linear; drawn eased) */
        double openness;
        /** the search hides it */
        boolean hidden;

        Group(String title, boolean kind, int color) {
            this.title = title;
            this.kind = kind;
            this.color = color;
        }
    }

    private final List<Group> top = new ArrayList<>();
    private final Map<ResourceLocation, ResourceLocation> textures = new HashMap<>();
    private final Listener listener;
    private String query = "";
    private ResourceSet<?> selected;
    private ResourceSet<?> hovered;
    private double scroll;
    private boolean barDrag;
    private long lastFrame;

    /**
     * @param sets   the models listed
     * @param kindOf    the kind of a model (its first level, kinds sorted by it), or null for packs only
     * @param kindTitle the title shown for a kind
     */
    public ModelList(int x, int y, int w, int h, List<? extends ResourceSet<?>> sets, Function<ResourceSet<?>, String> kindOf,
                     Function<String, Component> kindTitle, Listener listener) {
        super(x, y, w, h, Component.empty());
        this.listener = listener;
        Map<String, Map<String, Group>> byKind = new LinkedHashMap<>();
        List<ResourceSet<?>> sorted = new ArrayList<>(sets);
        sorted.sort(Comparator.comparing(s -> s.getConfig().getName()));
        for (ResourceSet<?> set : sorted) {
            String kind = kindOf == null ? "" : kindOf.apply(set);
            String pack = ModelPacks.packName(set);
            byKind.computeIfAbsent(kind, k -> new LinkedHashMap<>())
                    .computeIfAbsent(pack, p -> new Group(p, false, ModelPacks.packColor(p))).models.add(set);
        }
        List<Map.Entry<String, Map<String, Group>>> kinds = new ArrayList<>(byKind.entrySet());
        // kinds in the order of their keys (the owner's kindOf decides it)
        kinds.sort(Map.Entry.comparingByKey());
        for (Map.Entry<String, Map<String, Group>> e : kinds) {
            List<Group> packs = new ArrayList<>(e.getValue().values());
            packs.sort(Comparator.comparing(g -> g.title.toLowerCase(Locale.ROOT)));
            if (kindOf == null) {
                this.top.addAll(packs);
            } else {
                Group k = new Group(kindTitle.apply(e.getKey()).getString(), true, 0);
                k.packs.addAll(packs);
                this.top.add(k);
            }
        }
    }

    // ------------------------------------------------------------------------------------------------- state

    /** the chosen model (yellow frame); its groups open */
    public void select(ResourceSet<?> set) {
        this.selected = set;
        for (Group g : this.top) {
            if (g.kind) {
                for (Group p : g.packs) {
                    if (p.models.contains(set)) {
                        g.open = p.open = true;
                        g.openness = p.openness = 1.0D;
                    }
                }
            } else if (g.models.contains(set)) {
                g.open = true;
                g.openness = 1.0D;
            }
        }
        this.scrollTo(set);
    }

    /** the list's size (1.20.1's widgets have no height setter) */
    public void setSize(int w, int h) {
        this.width = w;
        this.height = h;
    }

    public ResourceSet<?> selected() {
        return this.selected;
    }

    /** the search text: fuzzy, case ignored; groups with a match open, the others are hidden */
    public void setQuery(String q) {
        this.query = q == null ? "" : q.trim();
        for (Group g : this.top) {
            boolean any = false;
            for (Group p : g.kind ? g.packs : List.of(g)) {
                boolean packAny = false;
                for (ResourceSet<?> s : p.models) packAny |= this.matches(s);
                if (g.kind) p.hidden = !packAny;
                any |= packAny;
            }
            g.hidden = !any;
        }
        this.scroll = 0.0D;
    }

    public int modelCount() {
        int n = 0;
        for (Group g : this.top) for (Group p : g.kind ? g.packs : List.of(g)) n += p.models.size();
        return n;
    }

    /** the letters of the search in this order in the model's name (or its tags), case ignored */
    public boolean matches(ResourceSet<?> set) {
        if (this.query.isEmpty()) return true;
        String q = this.query.toLowerCase(Locale.ROOT).replace(" ", "");
        return fuzzy(q, set.getConfig().getName()) || set.getConfig().tags != null && fuzzy(q, set.getConfig().tags);
    }

    static boolean fuzzy(String q, String s) {
        String t = s.toLowerCase(Locale.ROOT);
        int i = 0;
        for (int k = 0; k < t.length() && i < q.length(); ++k) if (t.charAt(k) == q.charAt(i)) ++i;
        return i == q.length();
    }

    private boolean searching() {
        return !this.query.isEmpty();
    }

    private boolean isOpen(Group g) {
        return this.searching() || g.open;
    }

    // ------------------------------------------------------------------------------------------------- layout

    /**
     * a drawn row: a group title or a model, at {@code y} from the list's top (before scrolling); {@code limit} = where
     * a folding group above cuts it off
     */
    private record Row(Group group, ResourceSet<?> model, int indent, int y, int h, int limit) {
    }

    /** the rows as drawn this frame, the folding groups taking their eased share of their content's height */
    private List<Row> rows() {
        List<Row> out = new ArrayList<>();
        int y = 0;
        for (Group g : this.top) {
            if (g.hidden) continue;
            out.add(new Row(g, null, 0, y, g.kind ? KIND_H : PACK_H, Integer.MAX_VALUE));
            y += (g.kind ? KIND_H : PACK_H) + GAP;
            List<Row> inner = new ArrayList<>();
            int iy = 0;
            if (g.kind) {
                for (Group p : g.packs) {
                    if (p.hidden) continue;
                    inner.add(new Row(p, null, INDENT, iy, PACK_H, Integer.MAX_VALUE));
                    iy += PACK_H + GAP;
                    iy = this.fold(inner, this.models(p, INDENT * 2), p, iy);
                }
            } else {
                this.fold(inner, this.models(g, INDENT), g, 0);
            }
            y = this.fold(out, inner, g, y);
        }
        return out;
    }

    /** a pack's models matching the search, from 0 */
    private List<Row> models(Group p, int indent) {
        List<Row> rows = new ArrayList<>();
        int y = 0;
        for (ResourceSet<?> s : p.models) {
            if (!this.matches(s)) continue;
            rows.add(new Row(null, s, indent, y, ITEM_H, Integer.MAX_VALUE));
            // the button pictures one under the other, no gap
            y += ITEM_H;
        }
        return rows;
    }

    /** a group's content rows placed from {@code start}, shown up to the group's eased height; returns the y after it */
    private int fold(List<Row> out, List<Row> inner, Group g, int start) {
        int full = 0;
        for (Row r : inner) full = Math.max(full, r.y + r.h + GAP);
        int shown = (int) Math.round(full * ease(g.openness));
        for (Row r : inner) {
            if (r.y >= shown) break;
            int limit = r.limit == Integer.MAX_VALUE ? start + shown : Math.min(start + shown, start + r.limit);
            out.add(new Row(r.group, r.model, r.indent, start + r.y, r.h, limit));
        }
        return start + shown;
    }

    private static double ease(double t) {
        return t < 0.5D ? 4.0D * t * t * t : 1.0D - Math.pow(-2.0D * t + 2.0D, 3.0D) / 2.0D;
    }

    private int contentHeight(List<Row> rows) {
        int h = 0;
        for (Row r : rows) h = Math.max(h, r.y + r.h);
        return h;
    }

    private int maxScroll(List<Row> rows) {
        return Math.max(0, this.contentHeight(rows) - this.height);
    }

    private void scrollTo(ResourceSet<?> set) {
        for (Row r : this.rows()) {
            if (r.model == set) {
                this.scroll = Math.max(0, r.y - (this.height - ITEM_H) / 2);
                return;
            }
        }
    }

    /** the groups' folding one frame on */
    private void animate() {
        long now = Util.getMillis();
        double dt = this.lastFrame == 0L ? 0.0D : Math.min(100L, now - this.lastFrame);
        this.lastFrame = now;
        double step = dt / FOLD_MS;
        for (Group g : this.top) {
            g.openness = towards(g.openness, this.isOpen(g) ? 1.0D : 0.0D, step);
            for (Group p : g.packs) p.openness = towards(p.openness, this.isOpen(p) ? 1.0D : 0.0D, step);
        }
    }

    private static double towards(double v, double target, double step) {
        return target > v ? Math.min(target, v + step) : Math.max(target, v - step);
    }

    // ------------------------------------------------------------------------------------------------- drawing

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTicks) {
        this.animate();
        List<Row> rows = this.rows();
        this.scroll = Math.max(0, Math.min(this.maxScroll(rows), this.scroll));
        Font font = Minecraft.getInstance().font;
        int x0 = this.getX(), y0 = this.getY(), w = this.width - BAR_W - 2;
        boolean inside = this.isMouseOver(mouseX, mouseY) && mouseX < x0 + w;
        ResourceSet<?> over = null;
        g.enableScissor(x0, y0, x0 + w, y0 + this.height);
        for (Row r : rows) {
            int ry = y0 + r.y - (int) this.scroll;
            if (ry + r.h < y0 || ry > y0 + this.height) continue;
            int rx = x0 + r.indent;
            int bottom = this.bottomOf(r, ry);
            boolean hover = inside && mouseX >= rx && mouseX < x0 + w && mouseY >= ry && mouseY < bottom;
            boolean cut = bottom < ry + r.h;
            // a row of a group still folding is cut where the group ends
            if (cut) g.enableScissor(x0, ry, x0 + w, Math.max(ry, bottom));
            if (r.model == null) {
                this.drawTitle(g, font, r.group, rx, ry, w - r.indent, r.h, hover);
            } else {
                this.drawModel(g, font, r.model, rx, ry, hover);
                if (hover) over = r.model;
            }
            if (cut) g.disableScissor();
        }
        g.disableScissor();
        this.drawBar(g, rows);
        if (over != this.hovered) {
            this.hovered = over;
            this.listener.hovered(over);
        }
    }

    /** where row {@code r} drawn at {@code ry} ends on the screen: its bottom, or where its folding group cuts it */
    private int bottomOf(Row r, int ry) {
        if (r.limit == Integer.MAX_VALUE) return ry + r.h;
        return Math.min(ry + r.h, this.getY() + r.limit - (int) this.scroll);
    }

    private void drawTitle(GuiGraphics g, Font font, Group grp, int x, int y, int w, int h, boolean hover) {
        RenderSystem.enableBlend();
        GuiTextures.nine(g, grp.kind ? KIND_TITLE : PACK_TITLE, x, y, w, h, 2);
        int tx = x + 4;
        if (!grp.kind) {
            g.fill(tx, y + (h - 8) / 2, tx + 8, y + (h - 8) / 2 + 8, 0xFF000000 | grp.color);
            tx += 12;
        }
        int count = 0;
        for (Group p : grp.kind ? grp.packs : List.of(grp)) for (ResourceSet<?> s : p.models) if (this.matches(s)) ++count;
        int color = grp.kind ? 0xFFFFFF : (hover ? 0x2040A0 : 0x202020);
        String text = font.plainSubstrByWidth(grp.title + " (" + count + ")", w - (tx - x) - 14);
        g.drawString(font, text, tx, y + (h - 8) / 2, color, false);
        // the arrow drawn white in the texture, here in the title's colour; the owner's fade (shader alpha) is kept
        float[] base = RenderSystem.getShaderColor().clone();
        g.setColor((color >> 16 & 255) / 255.0F * base[0], (color >> 8 & 255) / 255.0F * base[1], (color & 255) / 255.0F * base[2], base[3]);
        (this.isOpen(grp) ? ARROW_OPEN : ARROW_CLOSED).blit(g, x + w - 11, y + (h - 8) / 2);
        g.setColor(base[0], base[1], base[2], base[3]);
    }

    private void drawModel(GuiGraphics g, Font font, ResourceSet<?> set, int x, int y, boolean hover) {
        RenderSystem.enableBlend();
        BRANCH.blit(g, x - INDENT, y + (ITEM_H - 8) / 2);
        // the model is asked for first (a model still to be built in the background has no button picture yet)
        boolean built = LazyConstruct.readyOrRequest(set);
        ResourceLocation tex = built && set instanceof ModelSetBase<?> m && m.buttonTexture != null ? this.packTexture(m.buttonTexture) : null;
        if (tex != null && textureReady(tex)) {
            RenderSystem.enableBlend();
            g.blit(tex, x, y, 0, 0, ITEM_W, ITEM_H, 256, 256);
        } else {
            // being built in the background, or its picture still being decoded: the name on the placeholder
            g.blit(CONSTRUCTING, x, y, 0, 0, ITEM_W, ITEM_H, 256, 256);
            g.drawString(font, font.plainSubstrByWidth(set.getConfig().getName(), ITEM_W - 12), x + 6, y + 12, 0x404040, false);
        }
        if (set == this.selected) GuiTextures.frame(g, CHOSEN_FRAME, x, y, ITEM_W, ITEM_H, 2);
        else if (hover) GuiTextures.frame(g, HOVER_FRAME, x, y, ITEM_W, ITEM_H, 2);
    }

    /** a pack's texture location as Minecraft loads it (the way NGTUtilClient#bindTexture finds it) */
    private ResourceLocation packTexture(ResourceLocation raw) {
        return this.textures.computeIfAbsent(raw, PackPaths::toMinecraftTexture);
    }

    /** registers the picture (pack pictures load in the background) and tells whether it is there yet */
    private static boolean textureReady(ResourceLocation tex) {
        PackTextures.bindId(tex);
        AbstractTexture t = Minecraft.getInstance().getTextureManager().getTexture(tex, null);
        return !(t instanceof AsyncPackTexture a) || a.isReady();
    }

    private void drawBar(GuiGraphics g, List<Row> rows) {
        int total = this.contentHeight(rows);
        if (total <= this.height) return;
        int x = this.getX() + this.width - BAR_W, y = this.getY();
        GuiTextures.nine(g, TRACK, x, y, BAR_W, this.height, 1);
        int th = Math.max(12, this.height * this.height / total);
        int ty = y + (int) ((this.height - th) * this.scroll / Math.max(1, total - this.height));
        GuiTextures.nine(g, HANDLE, x, ty, BAR_W, th, 1);
    }

    // ------------------------------------------------------------------------------------------------- scrolling / lookup

    /** the list scrolled by {@code px} (kept in range when drawn) */
    public void scrollBy(double px) {
        this.scroll = Math.max(0.0D, this.scroll + px);
    }

    /** how far the list is scrolled (px) */
    public double scrollPosition() {
        return this.scroll;
    }

    public void scrollToStart() {
        this.scroll = 0.0D;
    }

    public void scrollToEnd() {
        this.scroll = this.maxScroll(this.rows());
    }

    /** where the model's button is drawn after scrolling it into the middle (null: hidden by the search or a fold) */
    public Box reveal(ResourceSet<?> set) {
        this.scrollTo(set);
        List<Row> rows = this.rows();
        this.scroll = Math.max(0, Math.min(this.maxScroll(rows), this.scroll));
        for (Row r : rows) {
            if (r.model == set) return new Box(this.getX() + r.indent, this.getY() + r.y - (int) this.scroll, ITEM_W, ITEM_H);
        }
        return null;
    }

    /** the models the search lets through, in list order */
    public List<ResourceSet<?>> matchingModels() {
        List<ResourceSet<?>> out = new ArrayList<>();
        for (Group g : this.top) for (Group p : g.kind ? g.packs : List.of(g)) for (ResourceSet<?> s : p.models) if (this.matches(s)) out.add(s);
        return out;
    }

    /** the titles of the first level (kinds, or packs without kinds), hidden ones left out */
    public List<String> groupTitles() {
        List<String> out = new ArrayList<>();
        for (Group g : this.top) if (!g.hidden) out.add(g.title);
        return out;
    }

    /** a box on the screen */
    public record Box(int x, int y, int w, int h) {
    }

    // ------------------------------------------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (!this.isMouseOver(mx, my) || button != 0) return false;
        if (mx >= this.getX() + this.width - BAR_W - 1) {
            this.barDrag = true;
            this.dragBar(my);
            return true;
        }
        for (Row r : this.rows()) {
            int ry = this.getY() + r.y - (int) this.scroll;
            int bottom = this.bottomOf(r, ry);
            if (my < ry || my >= bottom || mx < this.getX() + r.indent) continue;
            this.playDownSound(Minecraft.getInstance().getSoundManager());
            if (r.model != null) {
                this.selected = r.model;
                this.listener.chosen(r.model);
            } else if (!this.searching()) {
                r.group.open = !r.group.open;
            }
            return true;
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (this.barDrag && button == 0) {
            this.dragBar(my);
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (this.barDrag && button == 0) {
            this.barDrag = false;
            return true;
        }
        return false;
    }

    private void dragBar(double my) {
        List<Row> rows = this.rows();
        double t = (my - this.getY()) / Math.max(1.0D, this.height);
        this.scroll = Math.max(0, Math.min(this.maxScroll(rows), t * this.contentHeight(rows) - this.height / 2.0D));
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (!this.isMouseOver(mx, my)) return false;
        this.scroll -= delta * ITEM_H;
        return true;
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput out) {
        this.defaultButtonNarrationText(out);
    }
}
