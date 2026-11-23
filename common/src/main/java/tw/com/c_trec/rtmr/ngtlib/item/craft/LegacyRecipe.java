package tw.com.c_trec.rtmr.ngtlib.item.craft;

import jp.ngt.ngtlib.item.craft.RecipeManager;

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
 * so they were found by the vanilla crafting table / player grid as well as the RTM workbench. port: RTM's own recipes
 * are data pack JSON ({@code data/rtm/recipes}, types rtm:shaped55 / rtm:repair); recipes other mods still add with
 * {@link RecipeManager#addRecipe} are added to the vanilla {@link net.minecraft.world.item.crafting.RecipeManager}
 * after each data pack (re)load ({@code RecipeManagerMixin}); both sync to clients with their serializer.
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

    /** 1.20.1 recipes carry their id (1.20.2+ RecipeHolder): the registry name */
    @Override
    public ResourceLocation getId() {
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
}
