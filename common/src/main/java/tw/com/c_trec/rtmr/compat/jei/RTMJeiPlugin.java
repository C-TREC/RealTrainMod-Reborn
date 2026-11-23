package tw.com.c_trec.rtmr.compat.jei;

import tw.com.c_trec.rtmr.ngtlib.item.craft.LegacyRecipe;
import jp.ngt.ngtlib.item.craft.RepairRecipe;
import jp.ngt.ngtlib.item.craft.ShapedRecipes55;
import jp.ngt.rtm.RTMCore;
import tw.com.c_trec.rtmr.compat.recipeview.RTMRecipeViews;
import tw.com.c_trec.rtmr.compat.recipeview.RTMRecipeViews.Kind;
import tw.com.c_trec.rtmr.compat.recipeview.RTMRecipeViews.View;
import jp.ngt.rtm.gui.ContainerRTMWorkBench;
import jp.ngt.rtm.gui.GuiRTMWorkBench;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.handlers.IGuiClickableArea;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.gui.ingredient.ICraftingGridHelper;
import mezz.jei.api.ingredients.subtypes.IIngredientSubtypeInterpreter;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.extensions.vanilla.crafting.ICraftingCategoryExtension;
import mezz.jei.api.recipe.transfer.IRecipeTransferInfo;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import mezz.jei.api.registration.IVanillaCategoryExtensionRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * port: optional JEI plugin (fabric.mod.json entrypoint "jei_mod_plugin", only loaded by JEI; compiled against the
 * JEI API only). RTM's 5x5 workbench recipes and the rail workbench recipe get own categories; RTM recipes that also
 * match in a 3x3 grid are added to the vanilla crafting category; the coke smelting recipe is a data pack recipe
 * (data/rtm/recipes/coke.json) JEI shows by itself. RTM items with 1.12 metadata subtypes are told apart by damage.
 * Recipe transfer ("+") fills the workbench grid (JEI's server half moves the items, so JEI is needed on the server).
 */
@mezz.jei.api.JeiPlugin // Forge: found by this annotation (Fabric: the "jei_mod_plugin" entrypoint)
public class RTMJeiPlugin implements IModPlugin {
    public static final RecipeType<View> WORKBENCH = RecipeType.create(RTMCore.MODID, "workbench", View.class);
    public static final RecipeType<View> RAIL_WORKBENCH = RecipeType.create(RTMCore.MODID, "rail_workbench", View.class);

    /** dev self test (-PrtmJeitest): what this plugin registered */
    public static volatile int registeredWorkbench = -1;
    public static volatile int registeredRail = -1;
    public static volatile int registeredVanilla = -1;
    public static volatile IJeiRuntime runtime;

    /** views of the recipes last registered, by id (the vanilla crafting category extension looks them up) */
    private static final Map<ResourceLocation, View> VIEWS = new HashMap<>();

    @Override
    public ResourceLocation getPluginUid() {
        return new ResourceLocation(RTMCore.MODID, "jei_plugin");
    }

    @Override
    public void registerItemSubtypes(ISubtypeRegistration registration) {
        IIngredientSubtypeInterpreter<net.minecraft.world.item.ItemStack> byDamage = (stack, context) ->
                stack.getDamageValue() == 0 ? IIngredientSubtypeInterpreter.NONE : String.valueOf(stack.getDamageValue());
        RTMRecipeViews.forEachMetaItem(item -> registration.registerSubtypeInterpreter(item, byDamage));
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        var guiHelper = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(new WorkbenchCategory(guiHelper, WORKBENCH, Kind.WORKBENCH),
                new WorkbenchCategory(guiHelper, RAIL_WORKBENCH, Kind.RAIL_WORKBENCH));
    }

    @Override
    public void registerVanillaCategoryExtensions(IVanillaCategoryExtensionRegistration registration) {
        // JEI 15 (1.20.1): one extension per recipe (JEI 16+: one shared extension that gets the RecipeHolder)
        registration.getCraftingCategory().addCategoryExtension(ShapedRecipes55.class, VanillaExtension::new);
        registration.getCraftingCategory().addCategoryExtension(RepairRecipe.class, VanillaExtension::new);
    }

    @Override
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void registerRecipes(IRecipeRegistration registration) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        List<View> views = RTMRecipeViews.collect(mc.level.getRecipeManager());
        List<View> workbench = new ArrayList<>();
        List<View> rail = new ArrayList<>();
        List<CraftingRecipe> vanilla = new ArrayList<>();
        synchronized (VIEWS) {
            VIEWS.clear();
            for (View view : views) {
                VIEWS.put(view.id(), view);
                (view.kind() == Kind.RAIL_WORKBENCH ? rail : workbench).add(view);
                if (view.vanilla() != null) {
                    mc.level.getRecipeManager().byKey(view.id()).ifPresent(h -> vanilla.add((CraftingRecipe) h));
                }
            }
        }
        registration.addRecipes(WORKBENCH, workbench);
        registration.addRecipes(RAIL_WORKBENCH, rail);
        // JEI skips these in the crafting category by itself: 1.12 getIngredients() is empty (no recipe book entry)
        registration.addRecipes(RecipeTypes.CRAFTING, vanilla);
        registeredWorkbench = workbench.size();
        registeredRail = rail.size();
        registeredVanilla = vanilla.size();
        RTMCore.LOGGER.info("[recipeview] JEI: {} workbench, {} rail workbench, {} crafting table recipes", workbench.size(), rail.size(), vanilla.size());
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        // both workbench types craft every recipe; only the rail workbench makes rails
        registration.addRecipeCatalyst(RTMRecipeViews.workbench(0), WORKBENCH);
        registration.addRecipeCatalyst(RTMRecipeViews.workbench(1), WORKBENCH, RAIL_WORKBENCH);
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        // the arrow of the crafting page (not on the item list / recipe pages of the same screen)
        registration.addGuiContainerHandler(GuiRTMWorkBench.class, new IGuiContainerHandler<GuiRTMWorkBench>() {
            @Override
            public Collection<IGuiClickableArea> getGuiClickableAreas(GuiRTMWorkBench screen, double mouseX, double mouseY) {
                if (screen.pageIndex != 0) {
                    return List.of();
                }
                return List.of(IGuiClickableArea.createBasic(104, 37, 20, 17, WORKBENCH, RAIL_WORKBENCH));
            }
        });
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        registration.addRecipeTransferHandler(new Transfer(WORKBENCH));
        registration.addRecipeTransferHandler(new Transfer(RAIL_WORKBENCH));
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        runtime = jeiRuntime;
        // legacy safety-net items, placeholder, rifle_5_56mm kinds: not in the creative tabs, not in the list
        List<net.minecraft.world.item.ItemStack> hidden = RTMRecipeViews.hiddenStacks();
        if (!hidden.isEmpty()) {
            jeiRuntime.getIngredientManager().removeIngredientsAtRuntime(mezz.jei.api.constants.VanillaTypes.ITEM_STACK, hidden);
        }
        hiddenItems = hidden.size();
    }

    /** dev self test: how many items onRuntimeAvailable removed from the ingredient list */
    public static volatile int hiddenItems = -1;

    @Override
    public void onRuntimeUnavailable() {
        runtime = null;
    }

    /** RTM recipes in the vanilla crafting category (only the ones registered above: they fit 3x3) */
    private static final class VanillaExtension implements ICraftingCategoryExtension {
        private final LegacyRecipe recipe;

        VanillaExtension(LegacyRecipe recipe) {
            this.recipe = recipe;
        }

        @Override
        public net.minecraft.resources.ResourceLocation getRegistryName() {
            return this.recipe.getId();
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder builder, ICraftingGridHelper grid, IFocusGroup focuses) {
            View view;
            synchronized (VIEWS) {
                view = VIEWS.get(this.recipe.getId());
            }
            if (view == null || view.vanilla() == null) {
                return;
            }
            grid.createAndSetOutputs(builder, List.of(view.output()));
            List<List<net.minecraft.world.item.ItemStack>> cells = new ArrayList<>(view.vanilla().cells());
            grid.createAndSetInputs(builder, (List) cells, view.vanilla().width(), view.vanilla().height());
            if (view.vanilla().shapeless()) {
                builder.setShapeless();
            }
        }

        @Override
        public int getWidth() {
            View view;
            synchronized (VIEWS) {
                view = VIEWS.get(this.recipe.getId());
            }
            return view != null && view.vanilla() != null ? view.vanilla().width() : 3;
        }

        @Override
        public int getHeight() {
            View view;
            synchronized (VIEWS) {
                view = VIEWS.get(this.recipe.getId());
            }
            return view != null && view.vanilla() != null ? view.vanilla().height() : 3;
        }
    }

    /**
     * "+" in the recipe view: the 25 grid slots of ContainerRTMWorkBench (slot 0 result, 1 sample, 2..26 grid), the
     * player inventory slots of the menu (the rail workbench shows the hotbar only).
     */
    private record Transfer(RecipeType<View> type) implements IRecipeTransferInfo<ContainerRTMWorkBench, View> {
        @Override
        public Class<? extends ContainerRTMWorkBench> getContainerClass() {
            return ContainerRTMWorkBench.class;
        }

        @Override
        public Optional<MenuType<ContainerRTMWorkBench>> getMenuType() {
            return Optional.empty();
        }

        @Override
        public RecipeType<View> getRecipeType() {
            return this.type;
        }

        @Override
        public boolean canHandle(ContainerRTMWorkBench container, View recipe) {
            return true;
        }

        @Override
        public List<Slot> getRecipeSlots(ContainerRTMWorkBench container, View recipe) {
            return new ArrayList<>(container.slots.subList(2, 27));
        }

        @Override
        public List<Slot> getInventorySlots(ContainerRTMWorkBench container, View recipe) {
            List<Slot> list = new ArrayList<>();
            for (Slot slot : container.slots) {
                if (slot.container instanceof Inventory) {
                    list.add(slot);
                }
            }
            return list;
        }
    }
}
