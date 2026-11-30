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

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.TagParser;
import net.minecraft.util.GsonHelper;

import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * 1.12 5x5 shaped recipe ({@code "type": "rtm:shaped55"}; RTM's own are data pack JSON, see {@link #fromJson}). It also matches in smaller grids (the vanilla crafting table, the player's 2x2 grid) when
 * its pattern fits, as in 1.12 where it was in the vanilla recipe registry.
 * port: the cells are {@link LegacyIngredient}s (1.12: ItemStack + Forge ore dictionary, see there).
 */
public class ShapedRecipes55 extends LegacyRecipe {
    public static final RecipeSerializer<ShapedRecipes55> SERIALIZER = new RecipeSerializer<>() {
        @Override
        public ShapedRecipes55 fromJson(net.minecraft.resources.ResourceLocation id, com.google.gson.JsonObject json) {
            return (ShapedRecipes55) ShapedRecipes55.fromJson(json).setRegistryName(id);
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
    /** port: the pattern rows and key of {@link RecipeManager#addRecipe} / the JSON (data export), null if unknown */
    private String[] sourcePattern;
    private Map<Character, LegacyIngredient> sourceKey;

    public ShapedRecipes55(int width, int height, ItemStack[] items, ItemStack output) {
        this(width, height, Arrays.stream(items).map(LegacyIngredient::of).toArray(LegacyIngredient[]::new), output);
    }

    public ShapedRecipes55(int width, int height, LegacyIngredient[] items, ItemStack output) {
        this.recipeWidth = width;
        this.recipeHeight = height;
        this.recipeItems = items;
        this.recipeOutput = output;
    }

    /** port: remembers the pattern and key it was made from (written back by {@link #toJson}) */
    public ShapedRecipes55 setSource(String[] pattern, Map<Character, LegacyIngredient> key) {
        this.sourcePattern = pattern.clone();
        this.sourceKey = new LinkedHashMap<>(key);
        return this;
    }

    /**
     * Data pack format (port):
     * <pre>{"type": "rtm:shaped55", "pattern": ["SSS", "S S"], "key": {"S": {"item": "rtm:steel_sheet"}},
     *  "result": {"item": id, "count": n, "nbt": "{SNBT}" or object}}</pre>
     * The pattern is 1-5 rows of 1-5 characters, all rows of one width; it is <b>not</b> trimmed: blank rows / columns
     * are part of the size and so limit where the pattern fits in the 5x5 grid (1.12 placement, plain or mirrored).
     * {@code ' '} is an empty cell; every other character must be in {@code key} and every key must be used (unlike
     * 1.12 code recipes, where an undefined character silently meant empty). Key values: {@link LegacyIngredient#fromJson}.
     */
    public static ShapedRecipes55 fromJson(JsonObject json) {
        JsonArray rows = GsonHelper.getAsJsonArray(json, "pattern");
        if (rows.isEmpty() || rows.size() > 5) {
            throw new JsonParseException("Invalid pattern: 1 to 5 rows");
        }
        String[] pattern = new String[rows.size()];
        for (int i = 0; i < pattern.length; ++i) {
            pattern[i] = GsonHelper.convertToString(rows.get(i), "pattern[" + i + "]");
            if (pattern[i].isEmpty() || pattern[i].length() > 5) {
                throw new JsonParseException("Invalid pattern: 1 to 5 columns");
            }
            if (pattern[i].length() != pattern[0].length()) {
                throw new JsonParseException("Invalid pattern: each row must be the same width");
            }
        }
        Map<Character, LegacyIngredient> key = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> e : GsonHelper.getAsJsonObject(json, "key").entrySet()) {
            if (e.getKey().length() != 1) {
                throw new JsonParseException("Invalid key entry: '" + e.getKey() + "' is an invalid symbol (must be 1 character only).");
            }
            if (" ".equals(e.getKey())) {
                throw new JsonParseException("Invalid key entry: ' ' is a reserved symbol.");
            }
            key.put(e.getKey().charAt(0), LegacyIngredient.fromJson(e.getValue()));
        }
        int w = pattern[0].length();
        int h = pattern.length;
        LegacyIngredient[] cells = new LegacyIngredient[w * h];
        Set<Character> unused = new HashSet<>(key.keySet());
        for (int i = 0; i < cells.length; ++i) {
            char c = pattern[i / w].charAt(i % w);
            if (c == ' ') {
                cells[i] = LegacyIngredient.EMPTY;
                continue;
            }
            LegacyIngredient ingredient = key.get(c);
            if (ingredient == null) {
                throw new JsonParseException("Pattern references symbol '" + c + "' but it's not defined in the key");
            }
            unused.remove(c);
            cells[i] = ingredient;
        }
        if (!unused.isEmpty()) {
            throw new JsonParseException("Key defines symbols that aren't used in pattern: " + unused);
        }
        return new ShapedRecipes55(w, h, cells, resultFromJson(GsonHelper.getAsJsonObject(json, "result"))).setSource(pattern, key);
    }

    /** {"item", "count" (default 1), "nbt" (optional: SNBT string or JSON object)} */
    public static ItemStack resultFromJson(JsonObject json) {
        ItemStack stack = new ItemStack(LegacyIngredient.itemFromJson(json, "item"), GsonHelper.getAsInt(json, "count", 1));
        if (json.has("nbt")) {
            JsonElement nbt = json.get("nbt");
            try {
                stack.setTag(TagParser.parseTag(nbt.isJsonObject() ? nbt.toString() : GsonHelper.convertToString(nbt, "nbt")));
            } catch (CommandSyntaxException e) {
                throw new JsonParseException("Invalid nbt tag: " + e.getMessage());
            }
        }
        return stack;
    }

    public static JsonObject resultToJson(ItemStack stack) {
        JsonObject o = new JsonObject();
        o.addProperty("item", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        if (stack.getCount() != 1) {
            o.addProperty("count", stack.getCount());
        }
        if (stack.getTag() != null && !stack.getTag().isEmpty()) {
            o.addProperty("nbt", stack.getTag().toString());
        }
        return o;
    }

    /**
     * port (data export): this recipe as rtm:shaped55 JSON with the pattern / key it was made from as they are (an
     * undefined character or an unused key of a code recipe is written as it is and makes the JSON invalid on purpose)
     */
    public JsonObject toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("type", "rtm:shaped55");
        JsonArray rows = new JsonArray();
        JsonObject key = new JsonObject();
        if (this.sourcePattern != null) {
            for (String row : this.sourcePattern) {
                rows.add(row);
            }
            for (Map.Entry<Character, LegacyIngredient> e : this.sourceKey.entrySet()) {
                key.add(String.valueOf(e.getKey()), e.getValue() == null ? com.google.gson.JsonNull.INSTANCE : e.getValue().toJson());
            }
        } else {
            // no source: one symbol per distinct cell
            Map<String, Character> symbols = new LinkedHashMap<>();
            for (int y = 0; y < this.recipeHeight; ++y) {
                StringBuilder row = new StringBuilder();
                for (int x = 0; x < this.recipeWidth; ++x) {
                    LegacyIngredient cell = this.recipeItems[x + y * this.recipeWidth];
                    if (cell.isEmpty()) {
                        row.append(' ');
                        continue;
                    }
                    String json = cell.toJson().toString();
                    Character c = symbols.get(json);
                    if (c == null) {
                        c = (char) ('A' + symbols.size());
                        symbols.put(json, c);
                        key.add(String.valueOf(c), cell.toJson());
                    }
                    row.append(c);
                }
                rows.add(row.toString());
            }
        }
        o.add("pattern", rows);
        o.add("key", key);
        o.add("result", resultToJson(this.recipeOutput));
        return o;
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
