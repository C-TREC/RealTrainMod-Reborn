package tw.com.c_trec.rtmr.compat.recipeview;

import jp.ngt.ngtlib.item.ItemUtil;
import tw.com.c_trec.rtmr.ngtlib.item.craft.LegacyIngredient;
import tw.com.c_trec.rtmr.ngtlib.item.craft.LegacyRecipe;
import jp.ngt.ngtlib.item.craft.RepairRecipe;
import jp.ngt.ngtlib.item.craft.ShapedRecipes55;
import jp.ngt.rtm.RTMBlock;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.item.ItemRail;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * port: the RTM (NGTLib) recipes as plain data for the optional recipe viewers (JEI: {@code compat.jei}, REI:
 * {@code compat.rei}); no JEI / REI classes here. The recipes come from the client's recipe manager (synced like data
 * pack recipes, see {@link LegacyRecipe}), so a server's recipe set (incl. data pack overrides of an id) is shown.
 * <ul>
 *   <li>{@link Kind#WORKBENCH}: every {@link ShapedRecipes55} and the magazine refills ({@link RepairRecipe}) in the
 *       5x5 grid of the RTM workbench (both workbench types craft them).</li>
 *   <li>{@link Kind#RAIL_WORKBENCH}: the rail recipe (output {@code RTMItem.itemLargeRail}); the RTM workbench clears
 *       that output, only the rail workbench makes it, with 5 equal ballast blocks (ContainerRTMWorkBench).</li>
 *   <li>{@link View#vanilla}: the recipes that also match in the 3x3 crafting table / 2x2 player grid (1.12 put them
 *       into the vanilla recipe registry) with the cell layout that matches there.</li>
 * </ul>
 */
public final class RTMRecipeViews {
    public static final ResourceLocation RAIL_RECIPE = new ResourceLocation(RTMCore.MODID, "rail");

    public enum Kind {WORKBENCH, RAIL_WORKBENCH}

    /** the cells that match in a 3x3 grid ({@code width * height} cells, row-major) */
    public record Grid(int width, int height, List<List<ItemStack>> cells, boolean shapeless) {
    }

    /**
     * @param grid 25 cells (5x5, row-major) as the 1.12 workbench recipe page lays them out; an empty list = empty cell
     */
    public record View(ResourceLocation id, Kind kind, List<List<ItemStack>> grid, ItemStack output, boolean shapeless,
                       @Nullable Grid vanilla) {
        public List<ItemStack> inputsFlat() {
            List<ItemStack> list = new ArrayList<>();
            this.grid.forEach(list::addAll);
            return list;
        }
    }

    private RTMRecipeViews() {
    }

    public static ItemStack workbench(int meta) {
        return ItemUtil.create(RTMBlock.trainWorkBench, 1, meta);
    }

    public static Component title(Kind kind) {
        return kind == Kind.WORKBENCH
                ? Component.translatableWithFallback("rtm.recipeview.workbench", "RTM Workbench (5x5)")
                : Component.translatableWithFallback("rtm.recipeview.rail_workbench", "Rail Workbench");
    }

    public static Component ballastNote() {
        return Component.translatableWithFallback("rtm.recipeview.ballast", "+ 5 equal ballast blocks");
    }

    /** every RTM recipe of the recipe manager, in its order */
    public static List<View> collect(RecipeManager manager) {
        List<View> list = new ArrayList<>();
        for (Recipe<?> holder : manager.getAllRecipesFor(RecipeType.CRAFTING)) {
            View view = of(holder.getId(), holder);
            if (view != null) {
                list.add(view);
            }
        }
        return list;
    }

    /** a view of one recipe, null for a recipe that is not an RTM one */
    @Nullable
    public static View of(ResourceLocation id, Object recipe) {
        try {
            if (recipe instanceof ShapedRecipes55 shaped) {
                return shaped(id, shaped);
            } else if (recipe instanceof RepairRecipe repair) {
                return repair(id, repair);
            }
        } catch (RuntimeException e) {
            RTMCore.LOGGER.warn("[recipeview] recipe {} skipped", id, e);
        }
        return null;
    }

    private static View shaped(ResourceLocation id, ShapedRecipes55 recipe) {
        int w = recipe.getRecipeWidth();
        int h = recipe.getRecipeHeight();
        List<List<ItemStack>> cells = new ArrayList<>();
        for (int i = 0; i < w * h; ++i) {
            cells.add(stacks(recipe.getCell(i)));
        }
        List<List<ItemStack>> grid = new ArrayList<>(25);
        for (int i = 0; i < 25; ++i) {
            int x = i % 5;
            int y = i / 5;
            grid.add(x < w && y < h ? cells.get(x + y * w) : List.of());
        }
        boolean rail = recipe.getRecipeOutput().getItem() == RTMItem.itemLargeRail;
        ItemStack output = recipe.getRecipeOutput().copy();
        if (rail) {
            // the rail workbench output: the rail item of the selected model / ballast (default: 1067mm_Wood)
            try {
                ItemStack railItem = ItemRail.getRailItem(ItemRail.getDefaultProperty());
                if (!railItem.isEmpty()) {
                    railItem.setCount(output.getCount());
                    output = railItem;
                }
            } catch (RuntimeException ignored) {
                // model packs not ready: the recipe's template output
            }
        }
        return new View(id, rail ? Kind.RAIL_WORKBENCH : Kind.WORKBENCH, Collections.unmodifiableList(grid), output, false,
                rail ? null : fit3x3(w, h, cells));
    }

    /**
     * 1.12 ShapedRecipes55#matches in a 3x3 grid: the pattern at an offset (0 .. 5 - size) in a 5x5 frame, plain or
     * mirrored; cells outside the grid must be empty. The first placement that fits (same order as matches) or null.
     */
    @Nullable
    private static Grid fit3x3(int w, int h, List<List<ItemStack>> cells) {
        for (int sx = 0; sx <= 5 - w; ++sx) {
            for (int sy = 0; sy <= 5 - h; ++sy) {
                for (int m = 0; m < 2; ++m) {
                    boolean mirror = m == 1; // plain placement first (matches() tries mirrored first; both match)
                    List<List<ItemStack>> out = new ArrayList<>(9);
                    for (int i = 0; i < 9; ++i) {
                        out.add(List.of());
                    }
                    boolean ok = true;
                    for (int k = 0; k < w && ok; ++k) {
                        for (int l = 0; l < h; ++l) {
                            List<ItemStack> cell = cells.get((mirror ? w - k - 1 : k) + l * w);
                            if (cell.isEmpty()) continue;
                            int x = sx + k;
                            int y = sy + l;
                            if (x >= 3 || y >= 3) {
                                ok = false;
                                break;
                            }
                            out.set(x + y * 3, cell);
                        }
                    }
                    if (ok) {
                        return new Grid(3, 3, Collections.unmodifiableList(out), false);
                    }
                }
            }
        }
        return null;
    }

    private static View repair(ResourceLocation id, RepairRecipe recipe) {
        // 1.12 workbench recipe page: the tool at damage 2, the material; result = damage - 1
        ItemStack tool = ItemUtil.create(recipe.getToolItem(), 1, 2);
        ItemStack material = clean(recipe.getMaterialItem());
        List<List<ItemStack>> grid = new ArrayList<>(25);
        grid.add(List.of(tool));
        grid.add(List.of(material));
        for (int i = 2; i < 25; ++i) {
            grid.add(List.of());
        }
        Grid vanilla = new Grid(2, 1, List.of(List.of(tool), List.of(material)), true);
        return new View(id, Kind.WORKBENCH, Collections.unmodifiableList(grid), ItemUtil.create(recipe.getToolItem(), 1, 1), true, vanilla);
    }

    /** every item one cell accepts (all of a tag / of a 1.12 ore name / of a flattened block) */
    private static List<ItemStack> stacks(LegacyIngredient ingredient) {
        List<ItemStack> list = new ArrayList<>();
        for (ItemStack stack : ingredient.getMatchingStacks()) {
            list.add(clean(stack));
        }
        return Collections.unmodifiableList(list);
    }

    /** 1.12 meta 32767 (any) = the plain item (the viewers compare RTM items by damage = 1.12 meta) */
    private static ItemStack clean(ItemStack stack) {
        if (!stack.isEmpty() && ItemUtil.getMetadata(stack) == 32767) {
            return new ItemStack(stack.getItem(), stack.getCount());
        }
        return stack.copy();
    }

    /**
     * port (item flattening): RTM items the viewers' item lists leave out, as the creative tabs do: the hidden legacy
     * safety-net items (old ids, turned into their kind in the inventory), {@code rtm:legacy_placeholder} and the
     * rifle_5_56mm bullet kinds (1.12 ItemAmmunition#getSubItems skipped them).
     */
    public static boolean isHiddenItem(Item item) {
        if (tw.com.c_trec.rtmr.item.flattening.ItemFlattening.isLegacyItem(item)) {
            return true;
        }
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
        return RTMCore.MODID.equals(key.getNamespace()) && (key.toString().equals(tw.com.c_trec.rtmr.item.flattening.ItemFlattening.PLACEHOLDER_ID)
                || key.getPath().matches("(ammo|bullet|case)_rifle_5_56mm"));
    }

    public static List<ItemStack> hiddenStacks() {
        List<ItemStack> list = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (isHiddenItem(item)) {
                list.add(new ItemStack(item));
            }
        }
        return list;
    }

    /**
     * RTM items whose damage value still tells stacks apart (ticket / ticketbook uses, bucket_liquid amount): the viewers
     * keep them apart by damage. Damageable items (magazines, guns) use damage as durability. port (item flattening):
     * the kinds of the 1.12 meta items are items of their own (no damage); the hidden legacy items are left out too.
     */
    public static void forEachMetaItem(Consumer<Item> consumer) {
        for (Item item : BuiltInRegistries.ITEM) {
            ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
            if (RTMCore.MODID.equals(key.getNamespace()) && !item.canBeDepleted()
                    && tw.com.c_trec.rtmr.item.flattening.ItemFlattening.familyOf(item) == null) {
                consumer.accept(item);
            }
        }
    }
}
