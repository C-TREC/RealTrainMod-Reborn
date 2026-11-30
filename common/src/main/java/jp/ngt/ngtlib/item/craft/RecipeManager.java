/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.ngtlib.item.craft;

import tw.com.c_trec.rtmr.ngtlib.item.craft.LegacyIngredient;
import tw.com.c_trec.rtmr.ngtlib.item.craft.LegacyRecipe;

import com.google.common.collect.ImmutableMap;
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.rtm.RTMCore;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import java.util.*;

public final class RecipeManager {
    public static final RecipeManager INSTANCE = new RecipeManager();

    private List<LegacyRecipe> recipes = new ArrayList<>();
    private final Map<ResourceLocation, Integer> listOrder = new HashMap<>();

    private RecipeManager() {
    }

    /** port: 1.12 RecipeSorter names ("rtm:shaped55", "rtm:repair") as the 1.20 serializer ids (client sync) */
    public static void registerSerializers() {
        tw.com.c_trec.rtmr.platform.RtmRegistry.register(net.minecraft.core.registries.Registries.RECIPE_SERIALIZER, new ResourceLocation("rtm", "shaped55"), ShapedRecipes55.SERIALIZER);
        tw.com.c_trec.rtmr.platform.RtmRegistry.register(net.minecraft.core.registries.Registries.RECIPE_SERIALIZER, new ResourceLocation("rtm", "repair"), RepairRecipe.SERIALIZER);
    }

    /**
     * 1.12 {@code registerRecipes(RegistryEvent.Register<IRecipe>)}: the recipes go into the vanilla registry after
     * the vanilla ones. port: called by {@code RecipeManagerMixin} at the end of every data pack (re)load with the
     * maps the vanilla RecipeManager just built; a data pack recipe with the same id wins (data packs can override).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void addToVanilla(Map<RecipeType<?>, Map<ResourceLocation, Recipe<?>>>[] recipesRef, Map<ResourceLocation, Recipe<?>>[] byNameRef) {
        Map<RecipeType<?>, Map<ResourceLocation, Recipe<?>>> recipes = recipesRef[0];
        Map<ResourceLocation, Recipe<?>> byName = byNameRef[0];
        ImmutableMap.Builder<ResourceLocation, Recipe<?>> crafting = ImmutableMap.builder();
        Map<ResourceLocation, Recipe<?>> vanillaCrafting = recipes.getOrDefault(RecipeType.CRAFTING, Map.of());
        crafting.putAll(vanillaCrafting);
        ImmutableMap.Builder<ResourceLocation, Recipe<?>> names = ImmutableMap.builder();
        names.putAll(byName);
        int added = 0;
        for (Map.Entry<ResourceLocation, LegacyRecipe> e : this.getRegisteredRecipes().entrySet()) {
            ResourceLocation id = e.getKey();
            if (byName.containsKey(id)) {
                continue;
            }
            LegacyRecipe recipe = e.getValue();
            Recipe<?> holder = recipe; // 1.20.1: the recipe itself (getId() = its registry name = id)
            crafting.put(id, holder);
            names.put(id, holder);
            ++added;
        }
        Map<RecipeType<?>, Map<ResourceLocation, Recipe<?>>> newRecipes = new LinkedHashMap<>(recipes);
        newRecipes.put(RecipeType.CRAFTING, crafting.build());
        recipesRef[0] = ImmutableMap.copyOf(newRecipes);
        byNameRef[0] = names.build();
        RTMCore.LOGGER.debug("[recipe] added {} RTM recipes", added);
    }

    /**
     * 1.12 addRecipe(output, pattern..., char, Item / Block / ItemStack ...).
     * port: an ingredient may also be a {@link LegacyIngredient} (a 1.12 stack that is several 1.20 items).
     * A Block is the 1.12 {@code new ItemStack(block, 1, 32767)} (any meta of its item).
     */
    public static ShapedRecipes55 addRecipe(ItemStack output, Object... objs) {
        String pattern = "";
        List<String> rows = new ArrayList<>();
        int i = 0;
        int w = 0;
        int h = 0;

        if (objs[i] instanceof String[]) {
            String[] astring = (String[]) ((String[]) objs[i++]);

            for (int l = 0; l < astring.length; ++l) {
                String s1 = astring[l];
                ++h;
                w = s1.length();
                pattern = pattern + s1;
                rows.add(s1);
            }
        } else {
            while (objs[i] instanceof String) {
                String s2 = (String) objs[i++];
                ++h;
                w = s2.length();
                pattern = pattern + s2;
                rows.add(s2);
            }
        }

        Map<Character, LegacyIngredient> map = new LinkedHashMap<>();
        for (; i < objs.length; i += 2) {
            Character character = (Character) objs[i];
            LegacyIngredient itemstack1 = null;

            if (objs[i + 1] instanceof Item) {
                itemstack1 = LegacyIngredient.of(new ItemStack((Item) objs[i + 1]));
            } else if (objs[i + 1] instanceof Block) {
                // port (item flattening): any meta of a flattened block item = any of its kind items
                tw.com.c_trec.rtmr.item.flattening.ItemFlattening.Family family = tw.com.c_trec.rtmr.item.flattening.ItemFlattening.familyOf(((Block) objs[i + 1]).asItem());
                itemstack1 = family != null ? LegacyIngredient.anyOf(family.items().toArray(new Item[0]))
                        : LegacyIngredient.of(ItemUtil.create((Block) objs[i + 1], 1, 32767));
            } else if (objs[i + 1] instanceof ItemStack) {
                itemstack1 = LegacyIngredient.of((ItemStack) objs[i + 1]);
            } else if (objs[i + 1] instanceof LegacyIngredient) {
                itemstack1 = (LegacyIngredient) objs[i + 1];
            }

            map.put(character, itemstack1);
        }

        LegacyIngredient[] stacks = new LegacyIngredient[w * h];

        for (int i1 = 0; i1 < w * h; ++i1) {
            char c0 = pattern.charAt(i1);

            if (map.containsKey(c0)) {
                stacks[i1] = map.get(c0);
            } else {
                stacks[i1] = LegacyIngredient.EMPTY;
            }
        }

        ShapedRecipes55 recipe = new ShapedRecipes55(w, h, stacks, output).setSource(rows.toArray(new String[0]), map);
        RecipeManager.INSTANCE.addRecipeToManager(recipe);
        return recipe;
    }

    public LegacyRecipe addRecipeToManager(LegacyRecipe recipe) {
        this.recipes.add(recipe);
        return recipe;
    }

    /** the recipes added with {@link #addRecipe} / {@link #addRecipeToManager} (other mods; RTM's own are data pack JSON) */
    public List<LegacyRecipe> getRecipeList() {
        return this.recipes;
    }

    /** port: the order of the workbench recipe list for these ids (RTMRecipe: the 1.12 registration order) */
    public void setListOrder(List<ResourceLocation> order) {
        this.listOrder.clear();
        for (ResourceLocation id : order) {
            this.listOrder.putIfAbsent(id, this.listOrder.size());
        }
    }

    /**
     * port: every NGTLib recipe of the world (data pack JSON + the ones added with {@link #addRecipe}), as the 1.12
     * workbench recipe page listed them: the ids of {@link #setListOrder} in that order, then the others by id.
     * Without a world: {@link #getRecipeList()}.
     */
    public List<LegacyRecipe> getRecipeList(Level world) {
        if (world == null) {
            return this.recipes;
        }
        List<LegacyRecipe> list = new ArrayList<>();
        for (Recipe<?> recipe : world.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            if (recipe instanceof LegacyRecipe legacy && recipe.getId() != null) {
                list.add(legacy);
            }
        }
        list.sort(Comparator.<LegacyRecipe>comparingInt(r -> this.listOrder.getOrDefault(r.getId(), Integer.MAX_VALUE))
                .thenComparing(r -> r.getId().toString()));
        return list;
    }

    /**
     * The recipes as the 1.12 vanilla registry held them: a later recipe with the same registry name overrides the
     * earlier one in its place (Forge registry override). 1.12 RTMRecipe registered the magazine refill recipes under the
     * names of four magazine recipes (rtm:magazine_handgun / _rifle / _smg / _amr), so in 1.12 those four magazines
     * could only be refilled, not crafted; the port gives the refills own ids (*_refill, user decision 2026-11-13).
     */
    public Map<ResourceLocation, LegacyRecipe> getRegisteredRecipes() {
        Map<ResourceLocation, LegacyRecipe> map = new LinkedHashMap<>();
        for (LegacyRecipe recipe : this.recipes) {
            if (recipe.getRegistryName() != null) {
                map.put(recipe.getRegistryName(), recipe);
            }
        }
        return map;
    }

    /**
     * 1.12: the first recipe of the vanilla registry (vanilla recipes, then these) whose output is {@code par1}.
     * port: the world's other crafting recipes first, then its NGTLib recipes in {@link #getRecipeList(Level)} order
     * (without a world: the registered recipes in registration order).
     */
    public Recipe<?> getRecipe(Level world, ItemStack par1) {
        if (world != null) {
            for (Recipe<?> holder : world.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
                Recipe<?> recipe = holder;
                if (recipe instanceof LegacyRecipe) {
                    continue;
                }
                ItemStack output = recipe.getResultItem(world.registryAccess());
                if (output != null && ItemUtil.isItemEqual(output, par1)) {
                    return recipe;
                }
            }
        }
        for (LegacyRecipe recipe : world != null ? this.getRecipeList(world) : this.getRegisteredRecipes().values()) {
            ItemStack output = recipe.getRecipeOutput();
            if (output != null && ItemUtil.isItemEqual(output, par1)) {
                return recipe;
            }
        }
        return null;
    }

    public ItemStack[] getRecipeItems(Recipe<?> par1) {
        ItemStack[] items = ItemUtil.getEmptyArray(25);

        if (par1 instanceof ShapedRecipes55) {
            ShapedRecipes55 recipe = (ShapedRecipes55) par1;
            return recipe.getRecipeItems();
        } else if (par1 instanceof RepairRecipe) {
            RepairRecipe recipe = (RepairRecipe) par1;
            return recipe.getToolAndMaterial(25);
        } else if (par1 instanceof ShapedRecipe) {
            ShapedRecipe recipe = (ShapedRecipe) par1;
            for (int i = 0; i < 5; ++i) {
                if (i < recipe.getHeight()) {
                    for (int j = 0; j < 5; ++j) {
                        if (j < recipe.getWidth()) {
                            int index = i * recipe.getWidth() + j;
                            items[i * 5 + j] = firstStack(recipe.getIngredients().get(index));
                        }
                    }
                }
            }
            return items;
        } else if (par1 instanceof ShapelessRecipe) {
            // port: 1.12 cast the Ingredient list elements to ItemStack here (ClassCastException); the first stack of
            //  each ingredient is shown like the shaped branch does
            ShapelessRecipe recipe = (ShapelessRecipe) par1;
            List<Ingredient> arraylist = new ArrayList<>(recipe.getIngredients());

            for (int i = 0; i < 5; ++i) {
                for (int j = 0; j < 5; ++j) {
                    if (arraylist.isEmpty()) {
                        return items;
                    }

                    int k = i * 5 + j;
                    items[k] = firstStack(arraylist.get(0));
                    arraylist.remove(0);
                }
            }
        }
        // 1.12 ShapedOreRecipe / ShapelessOreRecipe (Forge): no 1.20 counterpart, data pack recipes are the two above

        return items;
    }

    /** 1.12 Ingredient#getMatchingStacks()[0] (port: EMPTY for an empty ingredient instead of an exception) */
    private static ItemStack firstStack(Ingredient ingredient) {
        ItemStack[] stacks = ingredient.getItems();
        return stacks.length > 0 ? stacks[0] : ItemStack.EMPTY;
    }

    /** port helper for RTMRecipe: several 1.20 items for one 1.12 ingredient */
    public static LegacyIngredient anyOf(ItemLike... items) {
        return LegacyIngredient.anyOf(items);
    }
}
