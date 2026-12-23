package tw.com.c_trec.rtmr.gui.selectmodel;

import jp.ngt.rtm.modelpack.state.DataEntry;
import jp.ngt.rtm.modelpack.state.DataFormatter;
import jp.ngt.rtm.modelpack.state.DataType;
import jp.ngt.rtm.modelpack.state.IDataFilter;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import tw.com.c_trec.rtmr.formation.client.FormationWidgets.FramedButton;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Model screen: the DataMap editor inside the game, in place of RTM's Swing window. As there, a key that
 * is already in the DataMap keeps its key and type and only its value is edited; the value must pass the key's filter
 * from the model's DataFormatter (min / max, pattern) and the model's suggestions are offered as a list (true / false
 * for booleans). New keys can be added with any of RTM's types. Done hands the changed and new values back; they are
 * set with the same flags as RTM's editor (sync and save) when the model screen sends its settings.
 */
@Environment(EnvType.CLIENT)
public final class DataMapPanel extends SlidePanel {
    private static final int ROW_H = 17, BOX_H = 14, HEAD_H = 12, TYPE_W = 52, DEL_W = 14, BTN_H = 16;
    private static final List<String> TYPES = Arrays.stream(DataType.values()).map(t -> t.key).toList();

    /** a key, its type and value as RTM's DataMap strings write them: key=(type)value */
    public record Value(String key, String type, String value) {
    }

    /** one row; orig = the value in the DataMap (null for a new key) */
    private static final class Row {
        final Value orig;
        String key, type, value;
        String error;

        Row(Value orig, Value now) {
            this.orig = orig;
            this.key = now.key();
            this.type = now.type();
            this.value = now.value();
        }

        boolean isNew() {
            return this.orig == null;
        }

        Value now() {
            return new Value(this.key, this.type, this.value);
        }
    }

    private final Consumer<List<Value>> onDone;
    private final List<Row> rows = new ArrayList<>();
    private DataFormatter formatter;
    private int scroll;
    private Dropdown drop;
    private String message;
    private Button add, done;

    public DataMapPanel(Consumer<List<Value>> onDone) {
        super(300);
        this.onDone = onDone;
    }

    /**
     * @param inMap   the DataMap's values, sorted by key
     * @param pending values changed or added before (shown instead of / after those of the DataMap)
     */
    public void open(List<Value> inMap, List<Value> pending, DataFormatter formatter) {
        this.formatter = formatter;
        this.rows.clear();
        Set<String> keys = new HashSet<>();
        for (Value v : inMap) {
            keys.add(v.key());
            Value now = v;
            for (Value p : pending) if (p.key().equals(v.key())) now = p;
            this.rows.add(new Row(v, now));
        }
        for (Value p : pending) if (!keys.contains(p.key())) this.rows.add(new Row(null, p));
        this.scroll = 0;
        this.drop = null;
        this.message = null;
        this.rows.forEach(this::check);
        this.build();
        super.open();
    }

    // ------------------------------------------------------------------------------------------------- widgets

    private int listTop() {
        return this.y + PAD + HEAD_H;
    }

    private int listBottom() {
        return this.y + this.h - PAD - BTN_H - 14;
    }

    private int visibleRows() {
        return Math.max(1, (this.listBottom() - this.listTop()) / ROW_H);
    }

    private int keyW() {
        return (this.w - 2 * PAD - TYPE_W - DEL_W - 6) * 2 / 5;
    }

    @Override
    protected void layout() {
        if (this.formatter != null) this.build();
    }

    /** the widgets of the rows in view, the add and done buttons */
    private void build() {
        this.widgets.clear();
        this.scroll = Math.max(0, Math.min(this.scroll, this.rows.size() - this.visibleRows()));
        int x0 = this.x + PAD, kw = this.keyW(), vw = this.w - 2 * PAD - kw - TYPE_W - DEL_W - 6;
        int tx = x0 + kw + 2, vx = tx + TYPE_W + 2, dx = vx + vw + 2;
        for (int i = this.scroll; i < this.rows.size() && i < this.scroll + this.visibleRows(); ++i) {
            Row r = this.rows.get(i);
            int ry = this.listTop() + (i - this.scroll) * ROW_H;
            if (r.isNew()) {
                EditBox key = this.widgets.add(new EditBox(this.font, x0 + 1, ry + 1, kw - 2, BOX_H - 2, Component.translatable("rtmr.selectmodel.dm.key")));
                key.setMaxLength(128);
                key.setValue(r.key);
                key.setResponder(s -> {
                    r.key = s;
                    this.checkAll();
                });
                this.widgets.add(new FramedButton(tx, ry, TYPE_W, BOX_H, Component.literal(r.type + " \u25BE"),
                        b -> this.openDrop(TYPES, r.type, b, t -> {
                            r.type = t;
                            r.value = t.equals(DataType.BOOLEAN.key) ? "false" : "";
                            this.check(r);
                            this.build();
                        })));
                this.widgets.add(new FramedButton(dx, ry, DEL_W, BOX_H, Component.literal("\u00D7"), b -> {
                    this.rows.remove(r);
                    this.checkAll();
                    this.build();
                }));
            }
            this.addValueWidget(r, vx, ry, vw);
        }
        int bw = (this.w - 2 * PAD - 4) / 2, by = this.y + this.h - PAD - BTN_H;
        this.add = this.widgets.add(new FramedButton(x0, by, bw, BTN_H, Component.translatable("rtmr.selectmodel.dm.add"), b -> this.addRow()));
        this.done = this.widgets.add(new FramedButton(x0 + bw + 4, by, bw, BTN_H, Component.translatable("rtmr.selectmodel.done"), b -> this.finish()));
    }

    private void addValueWidget(Row r, int x, int y, int w) {
        String[] sug = this.suggestions(r);
        if (r.type.equals(DataType.BOOLEAN.key)) {
            this.widgets.add(new FramedButton(x, y, w, BOX_H, Component.literal(r.value), b -> {
                r.value = Boolean.parseBoolean(r.value) ? "false" : "true";
                b.setMessage(Component.literal(r.value));
                this.check(r);
            }));
        } else if (sug != null && sug.length > 0) {
            this.widgets.add(new FramedButton(x, y, w, BOX_H, Component.literal(r.value + " \u25BE"), b -> this.openDrop(Arrays.asList(sug), r.value, b, v -> {
                r.value = v;
                b.setMessage(Component.literal(v + " \u25BE"));
                this.check(r);
            })));
        } else {
            EditBox box = this.widgets.add(new EditBox(this.font, x + 1, y + 1, w - 2, BOX_H - 2, Component.translatable("rtmr.selectmodel.dm.value")));
            box.setMaxLength(32767);
            box.setValue(r.value);
            box.setResponder(s -> {
                r.value = s;
                this.check(r);
            });
        }
    }

    /** RTM's editor: the key's suggestions (booleans always true / false, which the toggle button covers) */
    private String[] suggestions(Row r) {
        return this.formatter == null || r.key.isEmpty() ? null : this.formatter.getSuggestions(r.key);
    }

    private void openDrop(List<String> values, String current, AbstractWidget under, Consumer<String> chosen) {
        this.drop = new Dropdown(values, current, under.getX(), under.getY(), under.getWidth(), under.getHeight(), this.y + this.h - PAD, v -> {
            this.drop = null;
            chosen.accept(v);
        });
    }

    private void addRow() {
        this.rows.add(new Row(null, new Value("", DataType.INT.key, "0")));
        this.scroll = this.rows.size();
        this.checkAll();
        this.build();
    }

    private void finish() {
        this.checkAll();
        for (Row r : this.rows) {
            if (r.error != null) {
                this.message = r.key + ": " + r.error;
                return;
            }
        }
        List<Value> changed = new ArrayList<>();
        for (Row r : this.rows) if (r.isNew() || !r.now().equals(r.orig)) changed.add(r.now());
        this.onDone.accept(changed);
        this.close();
    }

    // ------------------------------------------------------------------------------------------------- checks

    private void checkAll() {
        this.rows.forEach(this::check);
    }

    /** a key is needed, once only; the value must make an entry of its type and pass the key's filter */
    private void check(Row r) {
        r.error = null;
        this.message = null;
        if (r.isNew()) {
            if (r.key.isEmpty() || r.key.contains("=") || r.key.contains(",")) {
                r.error = Component.translatable("rtmr.selectmodel.dm.err_key").getString();
                return;
            }
            for (Row o : this.rows) {
                if (o != r && o.key.equals(r.key)) {
                    r.error = Component.translatable("rtmr.selectmodel.dm.err_same_key").getString();
                    return;
                }
            }
        }
        try {
            DataEntry<?> e = DataEntry.getEntry(r.type, r.value, 0);
            IDataFilter filter = this.formatter == null ? null : this.formatter.getFilter(r.key);
            if (e == null || filter != null && !filter.check(r.value)) {
                r.error = Component.translatable("rtmr.selectmodel.dm.err_value").getString();
            }
        } catch (RuntimeException ex) {
            // the parsers of the value types (numbers, vectors, JSON lists) and the filters throw several unchecked
            // types on text they cannot read: as RTM's editor, such a value is not taken
            r.error = Component.translatable("rtmr.selectmodel.dm.err_value").getString();
        }
    }

    // ------------------------------------------------------------------------------------------------- drawing / input

    @Override
    protected void renderContent(GuiGraphics g, int mx, int my, float pt) {
        int x0 = this.x + PAD, kw = this.keyW(), tx = x0 + kw + 2, vx = tx + TYPE_W + 2;
        int vw = this.w - 2 * PAD - kw - TYPE_W - DEL_W - 6;
        g.drawString(this.font, Component.translatable("rtmr.selectmodel.dm.key"), x0, this.y + PAD, 0x555555, false);
        g.drawString(this.font, Component.translatable("rtmr.selectmodel.dm.type"), tx, this.y + PAD, 0x555555, false);
        g.drawString(this.font, Component.translatable("rtmr.selectmodel.dm.value"), vx, this.y + PAD, 0x555555, false);
        for (int i = this.scroll; i < this.rows.size() && i < this.scroll + this.visibleRows(); ++i) {
            Row r = this.rows.get(i);
            int ry = this.listTop() + (i - this.scroll) * ROW_H;
            if (!r.isNew()) {
                g.drawString(this.font, this.font.plainSubstrByWidth(r.key, kw - 2), x0, ry + 3, 0x202020, false);
                g.drawString(this.font, this.font.plainSubstrByWidth(r.type, TYPE_W - 2), tx, ry + 3, 0x404040, false);
            }
            if (r.error != null) SelectModelTextures.draw(g, SelectModelTextures.ERROR_FRAME, vx - 1, ry - 1, vw + 2, BOX_H + 2);
        }
        if (this.rows.size() > this.visibleRows()) {
            int top = this.listTop(), h = this.visibleRows() * ROW_H;
            int th = Math.max(8, h * this.visibleRows() / this.rows.size());
            int ty = top + (h - th) * this.scroll / Math.max(1, this.rows.size() - this.visibleRows());
            SelectModelTextures.draw(g, SelectModelTextures.LIST_BACK, this.x + this.w - 5, top, 4, h);
            SelectModelTextures.draw(g, SelectModelTextures.STRIP, this.x + this.w - 5, ty, 4, th);
        }
        String err = this.message;
        if (err == null) {
            for (Row r : this.rows) {
                if (r.error != null) {
                    err = (r.key.isEmpty() ? "?" : r.key) + ": " + r.error;
                    break;
                }
            }
        }
        if (err != null) {
            g.drawString(this.font, this.font.plainSubstrByWidth(err, this.w - 2 * PAD), x0, this.y + this.h - PAD - BTN_H - 11, 0xC01010, false);
        }
    }

    @Override
    protected void renderOver(GuiGraphics g, int mx, int my, float pt) {
        if (this.drop != null) this.drop.render(g, mx, my);
    }

    @Override
    protected boolean clickOver(double mx, double my, int button) {
        if (this.drop == null) return false;
        if (!this.drop.click(mx, my)) this.drop = null;
        return true;
    }

    @Override
    protected boolean scrollOver(double mx, double my, double delta) {
        if (this.drop != null) {
            this.drop.scroll(delta);
            return true;
        }
        if (my >= this.listTop() && my < this.listBottom() && this.rows.size() > this.visibleRows()) {
            this.scroll -= (int) Math.signum(delta);
            this.build();
            return true;
        }
        return false;
    }

    @Override
    public boolean escapeInside() {
        if (this.drop == null) return false;
        this.drop = null;
        return true;
    }

    @Override
    public void close() {
        this.drop = null;
        super.close();
    }
}
