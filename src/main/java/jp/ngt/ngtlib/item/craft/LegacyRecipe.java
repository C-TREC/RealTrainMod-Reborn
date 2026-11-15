package jp.ngt.ngtlib.item.craft;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingRecipe;

/**
 * port: the 1.12 {@code IRecipe} parts NGTLib recipes use (registry name, {@code getRecipeOutput}) on a 1.20 crafting
 * recipe. 1.12 registered {@link RecipeManager}'s recipes into the vanilla recipe registry (RegistryEvent.Register),
 * so they were found by the vanilla crafting table / player grid as well as the RTM workbench; the port adds them to
 * the vanilla {@link net.minecraft.world.item.crafting.RecipeManager} after each data pack (re)load
 * ({@code RecipeManagerMixin}) and syncs them to clients with their serializer like data pack recipes.
 */
public abstract class LegacyRecipe implements CraftingRecipe {
    private ResourceLocation registryName;

    public LegacyRecipe setRegistryName(ResourceLocation name) {
        this.registryName = name;
        return this;
    }

    public ResourceLocation getRegistryName() {
        return this.registryName;
    }

    /** 1.12 IRecipe#getRecipeOutput */
    public abstract ItemStack getRecipeOutput();

    @Override
    public ItemStack getResultItem(RegistryAccess registryAccess) {
        return this.getRecipeOutput();
    }

    @Override
    public CraftingBookCategory category() {
        return CraftingBookCategory.MISC;
    }

    /**
     * Recipes of these types are created by code (RTMRecipe), not by data packs: a data pack recipe of this type is
     * rejected with an error like any invalid recipe file.
     */
    static <T> Codec<T> codeOnlyCodec(String type) {
        return Codec.STRING.fieldOf("type").codec().flatXmap(
                s -> DataResult.error(() -> type + " recipes are built into RTM and cannot be loaded from data packs"),
                r -> DataResult.error(() -> type + " recipes cannot be written as JSON"));
    }
}
