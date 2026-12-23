package tw.com.c_trec.rtmr.formation.client;

import jp.ngt.rtm.modelpack.state.DataEntry;
import jp.ngt.rtm.modelpack.state.DataMap;
import jp.ngt.rtm.modelpack.state.ResourceState;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;
import tw.com.c_trec.rtmr.gui.selectmodel.ColorPanel;
import tw.com.c_trec.rtmr.gui.selectmodel.DataMapPanel;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Formation tool: one car's colour and DataMap, edited with the model screen's
 * panels (they slide in from the right over the data panel). The values go into the preview car's state, which the
 * formation keeps; the car's name and parameters are plain fields of the data panel.
 */
@Environment(EnvType.CLIENT)
final class FormationCarSettings {
    private static final int MARGIN = 4;

    private final FormationScreen screen;
    private final DataMapPanel dataMap = new DataMapPanel(this::dataMapDone);
    private final ColorPanel color = new ColorPanel(this::colorDone);
    /** the car (plan index) the open panel edits */
    int car = -1;

    FormationCarSettings(FormationScreen screen) {
        this.screen = screen;
    }

    void place(int width, int height) {
        int maxW = width - 2 * MARGIN;
        this.dataMap.place(width - MARGIN, MARGIN, height - MARGIN, maxW);
        this.color.place(width - MARGIN, MARGIN, height - MARGIN, maxW);
    }

    void openColor(int car) {
        ResourceState state = this.screen.carState(car);
        if (state == null) return;
        this.car = car;
        this.dataMap.close();
        this.color.open(state.color);
    }

    void openDataMap(int car) {
        ResourceState state = this.screen.carState(car);
        if (state == null) return;
        this.car = car;
        List<DataMapPanel.Value> inMap = new ArrayList<>();
        Map<String, DataEntry> sorted = new TreeMap<>(state.getDataMap().getEntries());
        for (Map.Entry<String, DataEntry> e : sorted.entrySet()) {
            inMap.add(new DataMapPanel.Value(e.getKey(), e.getValue().getTypeName(), e.getValue().toString()));
        }
        this.color.close();
        this.dataMap.open(inMap, List.of(), state.getResourceSet().dataFormatter);
    }

    void colorDone(int rgb) {
        ResourceState state = this.screen.carState(this.car);
        if (state == null) return;
        state.color = rgb;
        this.screen.carEdited(this.car);
    }

    void dataMapDone(List<DataMapPanel.Value> changed) {
        ResourceState state = this.screen.carState(this.car);
        if (state == null) return;
        // the preview car's DataMap is local (nothing is sent); the formation keeps it with the car
        for (DataMapPanel.Value v : changed) {
            state.getDataMap().set(v.key(), String.format("(%s)%s", v.type(), v.value()), DataMap.SAVE_FLAG);
        }
        this.screen.carEdited(this.car);
    }

    boolean isOpen() {
        return this.dataMap.isOpen() || this.color.isOpen();
    }

    void close() {
        this.dataMap.close();
        this.color.close();
    }

    void render(GuiGraphics g, int mouseX, int mouseY, float partialTicks) {
        this.dataMap.render(g, mouseX, mouseY, partialTicks);
        this.color.render(g, mouseX, mouseY, partialTicks);
    }

    void tick() {
        this.dataMap.tick();
        this.color.tick();
    }

    boolean contains(double mx, double my) {
        return this.dataMap.contains(mx, my) || this.color.contains(mx, my);
    }

    boolean mouseClicked(double mx, double my, int button) {
        if (this.color.mouseClicked(mx, my, button) || this.dataMap.mouseClicked(mx, my, button)) return true;
        this.color.unfocus();
        this.dataMap.unfocus();
        return false;
    }

    boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        return this.color.mouseDragged(mx, my, button, dx, dy) || this.dataMap.mouseDragged(mx, my, button, dx, dy);
    }

    boolean mouseReleased(double mx, double my, int button) {
        boolean a = this.color.mouseReleased(mx, my, button);
        boolean b = this.dataMap.mouseReleased(mx, my, button);
        return a || b;
    }

    boolean mouseScrolled(double mx, double my, double delta) {
        if (this.color.contains(mx, my)) return this.color.mouseScrolled(mx, my, delta);
        if (this.dataMap.contains(mx, my)) return this.dataMap.mouseScrolled(mx, my, delta);
        return false;
    }

    /** keys for an open panel; Esc closes it (or what is open inside it first) */
    boolean keyPressed(int key, int scan, int mods) {
        if (!this.isOpen()) return false;
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (this.color.isOpen() && !this.color.escapeInside()) this.color.close();
            if (this.dataMap.isOpen() && !this.dataMap.escapeInside()) this.dataMap.close();
            return true;
        }
        if (!this.color.keyPressed(key, scan, mods)) this.dataMap.keyPressed(key, scan, mods);
        // an open panel keeps the keys from the screen behind it (Delete there would remove the car)
        return true;
    }

    boolean charTyped(char c, int mods) {
        return this.isOpen() && (this.color.charTyped(c, mods) || this.dataMap.charTyped(c, mods));
    }
}
