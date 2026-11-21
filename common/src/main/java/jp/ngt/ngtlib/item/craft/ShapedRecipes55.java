/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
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

import jp.ngt.ngtlib.item.ItemUtil;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

import java.util.Arrays;

/**
 * 1.12 5x5 shaped recipe. It also matches in smaller grids (the vanilla crafting table, the player's 2x2 grid) when
 * its pattern fits, as in 1.12 where it was in the vanilla recipe registry.
 * port: the cells are {@link LegacyIngredient}s (1.12: ItemStack + Forge ore dictionary, see there).
 */
public class ShapedRecipes55 extends LegacyRecipe {
    public static final RecipeSerializer<ShapedRecipes55> SERIALIZER = new RecipeSerializer<>() {
        @Override
        public ShapedRecipes55 fromJson(net.minecraft.resources.ResourceLocation id, com.google.gson.JsonObject json) {
            throw codeOnly("rtm:shaped55");
        }

        @Override
        public ShapedRecipes55 fromNetwork(net.minecraft.resources.ResourceLocation id, FriendlyByteBuf buf) {
            return (ShapedRecipes55) this.read(buf).setRegistryName(id);
        }

        private ShapedRecipes55 read(FriendlyByteBuf buf) {
            int w = buf.readVarInt();
            int h = buf.readVarInt();
            LegacyIngredient[] items = new LegacyIngredient[w * h];
            for (int i = 0; i < items.length; ++i) {
                items[i] = LegacyIngredient.read(buf);
            }
            return new ShapedRecipes55(w, h, items, buf.readItem());
        }

        @Override
        public void toNetwork(FriendlyByteBuf buf, ShapedRecipes55 recipe) {
            buf.writeVarInt(recipe.recipeWidth);
            buf.writeVarInt(recipe.recipeHeight);
            for (LegacyIngredient item : recipe.recipeItems) {
                item.write(buf);
            }
            buf.writeItem(recipe.recipeOutput);
        }
    };

    private final int recipeWidth;
    private final int recipeHeight;
    private final LegacyIngredient[] recipeItems;
    private final ItemStack recipeOutput;

    public ShapedRecipes55(int width, int height, ItemStack[] items, ItemStack output) {
        this(width, height, Arrays.stream(items).map(LegacyIngredient::of).toArray(LegacyIngredient[]::new), output);
    }

    public ShapedRecipes55(int width, int height, LegacyIngredient[] items, ItemStack output) {
        this.recipeWidth = width;
        this.recipeHeight = height;
        this.recipeItems = items;
        this.recipeOutput = output;
    }

    @Override
    public ShapedRecipes55 setRegistryName(ResourceLocation name) {
        super.setRegistryName(name);
        return this;
    }

    @Override
    public ItemStack getRecipeOutput() {
        return this.recipeOutput;
    }

    // 1.12 getRemainingItems (ForgeHooks.getContainerItem of each slot) = the 1.20 default (crafting remaining item)

    @Override
    public NonNullList<Ingredient> getIngredients() {
        // 1.12: empty (no recipe book entry)
        return NonNullList.create();
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return width >= this.recipeWidth && height >= this.recipeHeight;
    }

    @Override
    public boolean matches(CraftingContainer inv, Level worldIn) {
        for (int i = 0; i <= 5 - this.recipeWidth; ++i) {
            for (int j = 0; j <= 5 - this.recipeHeight; ++j) {
                if (this.checkMatch(inv, i, j, true)) {
                    return true;
                }

                if (this.checkMatch(inv, i, j, false)) {
                    return true;
                }
            }
        }

        return false;
    }

    private boolean checkMatch(CraftingContainer inv, int startX, int startY, boolean mirror) {
        for (int i = 0; i < 5; ++i) {
            for (int j = 0; j < 5; ++j) {
                int k = i - startX;
                int l = j - startY;
                LegacyIngredient target = LegacyIngredient.EMPTY;

                if (k >= 0 && l >= 0 && k < this.recipeWidth && l < this.recipeHeight) {
                    if (mirror) {
                        target = this.recipeItems[this.recipeWidth - k - 1 + l * this.recipeWidth];
                    } else {
                        target = this.recipeItems[k + l * this.recipeWidth];
                    }
                }

                ItemStack itemstack1 = getStackInRowAndColumn(inv, i, j);

                if (!target.test(itemstack1)) {
                    return false;
                }
            }
        }

        return true;
    }

    /** 1.12 InventoryCrafting#getStackInRowAndColumn: EMPTY outside the grid */
    private static ItemStack getStackInRowAndColumn(CraftingContainer inv, int row, int column) {
        if (row >= 0 && row < inv.getWidth() && column >= 0 && column < inv.getHeight()) {
            return inv.getItem(row + column * inv.getWidth());
        }
        return ItemStack.EMPTY;
    }

    /** 1.12 getCraftingResult */
    @Override
    public ItemStack assemble(CraftingContainer inv, RegistryAccess registryAccess) {
        return this.getRecipeOutput().copy();
    }

    /** port: pattern size (recipe viewers, jp.ngt.rtm.compat.recipeview) */
    public int getRecipeWidth() {
        return this.recipeWidth;
    }

    public int getRecipeHeight() {
        return this.recipeHeight;
    }

    /** port: cell {@code x + y * width} of the pattern (recipe viewers: every accepted item, not only the shown one) */
    public LegacyIngredient getCell(int index) {
        return this.recipeItems[index];
    }

    public ItemStack[] getRecipeItems() {
        ItemStack[] aitemstack = ItemUtil.getEmptyArray(25);

        for (int i = 0; i < 5 && i < this.recipeHeight; ++i) {
            for (int j = 0; j < 5 && j < this.recipeWidth; ++j) {
                aitemstack[i * 5 + j] = this.recipeItems[i * this.recipeWidth + j].getDisplayStack();
            }
        }

        return aitemstack;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER;
    }
}
