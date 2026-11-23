package tw.com.c_trec.rtmr.compat.rei;

import dev.architectury.event.EventResult;
import tw.com.c_trec.rtmr.ngtlib.item.craft.LegacyRecipe;
import jp.ngt.rtm.RTMCore;
import tw.com.c_trec.rtmr.compat.recipeview.RTMRecipeViews;
import tw.com.c_trec.rtmr.compat.recipeview.RTMRecipeViews.Kind;
import tw.com.c_trec.rtmr.compat.recipeview.RTMRecipeViews.View;
import jp.ngt.rtm.gui.GuiRTMWorkBench;
import me.shedaniel.math.Rectangle;
import me.shedaniel.rei.api.client.plugins.REIClientPlugin;
import me.shedaniel.rei.api.client.registry.category.CategoryRegistry;
import me.shedaniel.rei.api.client.registry.display.DisplayRegistry;
import me.shedaniel.rei.api.client.registry.screen.ScreenRegistry;
import me.shedaniel.rei.api.common.category.CategoryIdentifier;
import me.shedaniel.rei.api.common.entry.EntryIngredient;
import me.shedaniel.rei.api.common.entry.comparison.ItemComparatorRegistry;
import me.shedaniel.rei.api.common.util.EntryIngredients;
import me.shedaniel.rei.api.common.util.EntryStacks;
import me.shedaniel.rei.plugin.common.BuiltinPlugin;
import me.shedaniel.rei.plugin.common.displays.crafting.DefaultCraftingDisplay;
import me.shedaniel.rei.plugin.common.displays.crafting.DefaultCustomShapedDisplay;
import me.shedaniel.rei.plugin.common.displays.crafting.DefaultCustomShapelessDisplay;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * port: optional REI plugin (fabric.mod.json entrypoint "rei_client", only loaded by REI; compiled against the REI
 * API + default plugin). Same content as the JEI plugin ({@code compat.jei.RTMJeiPlugin}): RTM workbench / rail
 * workbench categories, the 3x3-fitting RTM recipes in REI's crafting category, click area on the workbench arrow,
 * RTM items compared by damage (1.12 metadata). REI's own filler turns every crafting recipe it does not know into a
 * display from getIngredients(), which is empty for the 1.12 recipes (no recipe book entry): those input-less
 * displays are hidden. No recipe transfer (REI's needs a server-side menu info).
 */
public class RTMReiPlugin implements REIClientPlugin {
    public static final CategoryIdentifier<WorkbenchDisplay> WORKBENCH = CategoryIdentifier.of(RTMCore.MODID, "workbench");
    public static final CategoryIdentifier<WorkbenchDisplay> RAIL_WORKBENCH = CategoryIdentifier.of(RTMCore.MODID, "rail_workbench");

    /** dev self test (-PrtmReitest): what this plugin registered */
    public static volatile int registeredWorkbench = -1;
    public static volatile int registeredRail = -1;
    public static volatile int registeredVanilla = -1;
    public static volatile int hiddenDefault = 0;

    @Override
    public void registerCategories(CategoryRegistry registry) {
        registry.add(new WorkbenchCategory(WORKBENCH, Kind.WORKBENCH), new WorkbenchCategory(RAIL_WORKBENCH, Kind.RAIL_WORKBENCH));
        // both workbench types craft every recipe; only the rail workbench makes rails
        registry.addWorkstations(WORKBENCH, EntryStacks.of(RTMRecipeViews.workbench(0)), EntryStacks.of(RTMRecipeViews.workbench(1)));
        registry.addWorkstations(RAIL_WORKBENCH, EntryStacks.of(RTMRecipeViews.workbench(1)));
    }

    @Override
    public void registerDisplays(DisplayRegistry registry) {
        int workbench = 0;
        int rail = 0;
        int vanilla = 0;
        List<View> views = RTMRecipeViews.collect(registry.getRecipeManager());
        for (View view : views) {
            registry.add(new WorkbenchDisplay(view, view.kind() == Kind.RAIL_WORKBENCH ? RAIL_WORKBENCH : WORKBENCH));
            if (view.kind() == Kind.RAIL_WORKBENCH) ++rail; else ++workbench;
            if (view.vanilla() != null) {
                List<EntryIngredient> inputs = new ArrayList<>();
                for (List<ItemStack> cell : view.vanilla().cells()) {
                    inputs.add(EntryIngredients.ofItemStacks(cell));
                }
                List<EntryIngredient> outputs = List.of(EntryIngredients.of(view.output()));
                // no recipe holder: the holder of the id is the input-less default display hidden below; the id is kept
                // as the display location (the default displays take it from the holder, the location argument is unused)
                Optional<ResourceLocation> displayId = Optional.of(view.id()); // not "location": BasicDisplay has a field of that name
                // port: two statements instead of a ?: of the two anonymous classes, so the bytecode needs no common
                // super class of them (the Architectury dev transformer recomputes frames without REI on the class path)
                if (view.vanilla().shapeless()) {
                    registry.add(new DefaultCustomShapelessDisplay(view.id(), null, inputs, outputs) {
                        @Override
                        public Optional<ResourceLocation> getDisplayLocation() {
                            return displayId;
                        }
                    });
                } else {
                    registry.add(new DefaultCustomShapedDisplay(view.id(), null, inputs, outputs, view.vanilla().width(), view.vanilla().height()) {
                        @Override
                        public Optional<ResourceLocation> getDisplayLocation() {
                            return displayId;
                        }
                    });
                }
                ++vanilla;
            }
        }
        registry.registerVisibilityPredicate((category, display) -> {
            if (display instanceof DefaultCraftingDisplay<?> crafting && crafting.getOptionalRecipe().isPresent()
                    && crafting.getOptionalRecipe().get() instanceof LegacyRecipe) {
                ++hiddenDefault;
                return EventResult.interruptFalse();
            }
            return EventResult.pass();
        });
        registeredWorkbench = workbench;
        registeredRail = rail;
        registeredVanilla = vanilla;
        RTMCore.LOGGER.info("[recipeview] REI: {} workbench, {} rail workbench, {} crafting table recipes", workbench, rail, vanilla);
    }

    @Override
    public void registerScreens(ScreenRegistry registry) {
        // the arrow of the crafting page (not on the item list / recipe pages of the same screen)
        registry.registerContainerClickArea(screen -> screen.pageIndex == 0 ? new Rectangle(104, 37, 20, 17) : new Rectangle(),
                GuiRTMWorkBench.class, WORKBENCH, RAIL_WORKBENCH);
    }

    /** dev self test: entries removed by registerEntries */
    public static volatile int hiddenEntries = -1;

    /** legacy safety-net items, placeholder, rifle_5_56mm kinds: not in the creative tabs, not in the entry list */
    @Override
    public void registerEntries(me.shedaniel.rei.api.client.registry.entry.EntryRegistry registry) {
        int[] n = {0};
        registry.removeEntryIf(entry -> {
            if (entry.getValue() instanceof ItemStack stack && RTMRecipeViews.isHiddenItem(stack.getItem())) {
                ++n[0];
                return true;
            }
            return false;
        });
        hiddenEntries = n[0];
    }

    @Override
    public void registerItemComparators(ItemComparatorRegistry registry) {
        RTMRecipeViews.forEachMetaItem(item -> registry.register((context, stack) -> stack.getDamageValue(), item));
    }

    /** dev self test: the BuiltinPlugin crafting category id (keeps the default plugin class referenced here only) */
    public static CategoryIdentifier<?> craftingCategory() {
        return BuiltinPlugin.CRAFTING;
    }
}
