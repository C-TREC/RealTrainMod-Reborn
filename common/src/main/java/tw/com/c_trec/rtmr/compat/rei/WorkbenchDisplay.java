package tw.com.c_trec.rtmr.compat.rei;

import tw.com.c_trec.rtmr.compat.recipeview.RTMRecipeViews.View;
import me.shedaniel.rei.api.common.category.CategoryIdentifier;
import me.shedaniel.rei.api.common.display.basic.BasicDisplay;
import me.shedaniel.rei.api.common.entry.EntryIngredient;
import me.shedaniel.rei.api.common.util.EntryIngredients;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** port: one RTM workbench recipe in REI; the inputs are the 25 grid cells (empty cells = empty ingredients) */
public class WorkbenchDisplay extends BasicDisplay {
    final View view;
    private final CategoryIdentifier<WorkbenchDisplay> category;

    WorkbenchDisplay(View view, CategoryIdentifier<WorkbenchDisplay> category) {
        super(inputs(view), List.of(EntryIngredients.of(view.output())), Optional.of(view.id()));
        this.view = view;
        this.category = category;
    }

    private static List<EntryIngredient> inputs(View view) {
        List<EntryIngredient> list = new ArrayList<>(25);
        for (List<ItemStack> cell : view.grid()) {
            list.add(cell.isEmpty() ? EntryIngredient.empty() : EntryIngredients.ofItemStacks(cell));
        }
        return list;
    }

    @Override
    public CategoryIdentifier<?> getCategoryIdentifier() {
        return this.category;
    }
}
