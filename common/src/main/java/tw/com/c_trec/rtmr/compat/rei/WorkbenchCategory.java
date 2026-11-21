package tw.com.c_trec.rtmr.compat.rei;

import tw.com.c_trec.rtmr.compat.recipeview.RTMRecipeViews;
import tw.com.c_trec.rtmr.compat.recipeview.RTMRecipeViews.Kind;
import me.shedaniel.math.Point;
import me.shedaniel.math.Rectangle;
import me.shedaniel.rei.api.client.gui.Renderer;
import me.shedaniel.rei.api.client.gui.widgets.Widget;
import me.shedaniel.rei.api.client.gui.widgets.Widgets;
import me.shedaniel.rei.api.client.registry.display.DisplayCategory;
import me.shedaniel.rei.api.common.category.CategoryIdentifier;
import me.shedaniel.rei.api.common.util.EntryStacks;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** port: REI category of the RTM workbench 5x5 grid (and the rail workbench: the same grid + ballast note) */
final class WorkbenchCategory implements DisplayCategory<WorkbenchDisplay> {
    private final CategoryIdentifier<WorkbenchDisplay> id;
    private final Kind kind;

    WorkbenchCategory(CategoryIdentifier<WorkbenchDisplay> id, Kind kind) {
        this.id = id;
        this.kind = kind;
    }

    @Override
    public CategoryIdentifier<? extends WorkbenchDisplay> getCategoryIdentifier() {
        return this.id;
    }

    @Override
    public Component getTitle() {
        return RTMRecipeViews.title(this.kind);
    }

    @Override
    public Renderer getIcon() {
        return EntryStacks.of(RTMRecipeViews.workbench(this.kind == Kind.RAIL_WORKBENCH ? 1 : 0));
    }

    @Override
    public int getDisplayHeight() {
        return 5 * 18 + 10 + (this.kind == Kind.RAIL_WORKBENCH ? 12 : 0);
    }

    @Override
    public int getDisplayWidth(WorkbenchDisplay display) {
        return 160;
    }

    @Override
    public List<Widget> setupDisplay(WorkbenchDisplay display, Rectangle bounds) {
        List<Widget> widgets = new ArrayList<>();
        widgets.add(Widgets.createRecipeBase(bounds));
        int x0 = bounds.x + 5;
        int y0 = bounds.y + 5;
        for (int i = 0; i < 25; ++i) {
            widgets.add(Widgets.createSlot(new Point(x0 + 1 + (i % 5) * 18, y0 + 1 + (i / 5) * 18))
                    .entries(display.getInputEntries().get(i)).markInput());
        }
        widgets.add(Widgets.createArrow(new Point(x0 + 98, y0 + 37)));
        widgets.add(Widgets.createResultSlotBackground(new Point(x0 + 131, y0 + 37)));
        widgets.add(Widgets.createSlot(new Point(x0 + 131, y0 + 37)).entries(display.getOutputEntries().get(0))
                .disableBackground().markOutput());
        if (display.view.shapeless()) {
            widgets.add(Widgets.createShapelessIcon(new Point(bounds.getMaxX() - 4, bounds.y + 4)));
        }
        if (this.kind == Kind.RAIL_WORKBENCH) {
            widgets.add(Widgets.createLabel(new Point(x0, y0 + 5 * 18 + 3), RTMRecipeViews.ballastNote())
                    .leftAligned().noShadow().color(0xFF404040, 0xFFBBBBBB));
        }
        return widgets;
    }
}
