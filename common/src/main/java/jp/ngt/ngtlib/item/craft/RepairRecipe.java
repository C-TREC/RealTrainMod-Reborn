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

import tw.com.c_trec.rtmr.ngtlib.item.craft.LegacyRecipe;

import jp.ngt.ngtlib.item.ItemUtil;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * 1.12 "rtm:repair" (shapeless): a damaged tool (magazine) and the material (bullet) anywhere in the grid -> the tool
 * with damage - 1. Other items in the grid do not prevent the match (1.12).
 * <p>Data pack format (port): {@code {"type": "rtm:repair", "tool": item id, "material": {"item": id, "damage": n (optional, default 0)}}};
 * the material is compared by item + metadata (1.12; a flattened kind item has its meta in its id).
 */
public class RepairRecipe extends LegacyRecipe {
    public static final RecipeSerializer<RepairRecipe> SERIALIZER = new RecipeSerializer<>() {
        @Override
        public RepairRecipe fromJson(net.minecraft.resources.ResourceLocation id, com.google.gson.JsonObject json) {
            return (RepairRecipe) RepairRecipe.fromJson(json).setRegistryName(id);
        }

        @Override
        public RepairRecipe fromNetwork(net.minecraft.resources.ResourceLocation id, FriendlyByteBuf buf) {
            return (RepairRecipe) this.read(buf).setRegistryName(id);
        }

        private RepairRecipe read(FriendlyByteBuf buf) {
            Item tool = buf.readById(BuiltInRegistries.ITEM);
            return new RepairRecipe(tool, buf.readItem());
        }

        @Override
        public void toNetwork(FriendlyByteBuf buf, RepairRecipe recipe) {
            buf.writeId(BuiltInRegistries.ITEM, recipe.toolItem);
            buf.writeItem(recipe.materialItem);
        }
    };

    public static RepairRecipe fromJson(com.google.gson.JsonObject json) {
        Item tool = tw.com.c_trec.rtmr.ngtlib.item.craft.LegacyIngredient.itemFromJson(json, "tool");
        com.google.gson.JsonObject material = net.minecraft.util.GsonHelper.getAsJsonObject(json, "material");
        Item item = tw.com.c_trec.rtmr.ngtlib.item.craft.LegacyIngredient.itemFromJson(material, "item");
        // not ItemUtil.create(kind item, 1, 0): that is the family's meta 0 kind
        ItemStack stack = new ItemStack(item);
        if (material.has("damage")) {
            ItemUtil.setMetadata(stack, net.minecraft.util.GsonHelper.getAsInt(material, "damage"));
        }
        return new RepairRecipe(tool, stack);
    }

    /** port (data export) */
    public com.google.gson.JsonObject toJson() {
        com.google.gson.JsonObject o = new com.google.gson.JsonObject();
        o.addProperty("type", "rtm:repair");
        o.addProperty("tool", BuiltInRegistries.ITEM.getKey(this.toolItem).toString());
        com.google.gson.JsonObject material = new com.google.gson.JsonObject();
        material.addProperty("item", BuiltInRegistries.ITEM.getKey(this.materialItem.getItem()).toString());
        int meta = ItemUtil.getMetadata(this.materialItem);
        if (meta != 0 && tw.com.c_trec.rtmr.item.flattening.ItemFlattening.kind(this.materialItem.getItem()) == null) {
            material.addProperty("damage", meta);
        }
        o.add("material", material);
        return o;
    }

    private Item toolItem;
    private ItemStack materialItem;

    public RepairRecipe(Item par1, ItemStack par2) {
        this.toolItem = par1;
        this.materialItem = par2;
    }

    @Override
    public RepairRecipe setRegistryName(ResourceLocation name) {
        super.setRegistryName(name);
        return this;
    }

    @Override
    public ItemStack getRecipeOutput() {
        return ItemUtil.create(this.toolItem, 1, 1);
    }

    /**
     * Used to check if a recipe matches current crafting inventory
     */
    @Override
    public boolean matches(CraftingContainer inventory, Level world) {
        ItemStack[] stacks = this.getToolAndMaterial(inventory);
        if (stacks[0] != null && stacks[1] != null) {
            return true;
        }

        return false;
    }

    /**
     * Returns an Item that is the result of this recipe (1.12 getCraftingResult)
     */
    @Override
    public ItemStack assemble(CraftingContainer par1, RegistryAccess registryAccess) {
        ItemStack[] stacks = this.getToolAndMaterial(par1);
        if (stacks[0] != null && stacks[1] != null) {
            ItemStack tool = stacks[0].copy();
            ItemUtil.setMetadata(tool, ItemUtil.getMetadata(tool) - 1);
            return tool;
        }
        // 1.12 returned null here (only called after matches)
        return ItemStack.EMPTY;
    }

    /**
     * {tool, material}
     */
    private ItemStack[] getToolAndMaterial(CraftingContainer par1) {
        ItemStack[] stacks = new ItemStack[2];
        for (int i = 0; i < par1.getContainerSize(); ++i) {
            ItemStack stack = par1.getItem(i);
            if (stack.getItem() == this.toolItem && ItemUtil.getMetadata(stack) > 0) {
                stacks[0] = stack;
                break;
            }
        }

        for (int i = 0; i < par1.getContainerSize(); ++i) {
            ItemStack stack = par1.getItem(i);
            if (stack.getItem() == this.materialItem.getItem() && ItemUtil.getMetadata(stack) == ItemUtil.getMetadata(this.materialItem)) {
                stacks[1] = stack;
                break;
            }
        }

        return stacks;
    }

    /**
     * port: 1.12 left the other cells null, which made the workbench recipe page throw a NullPointerException while
     * drawing (crash); they are EMPTY here.
     */
    public ItemStack[] getToolAndMaterial(int par1) {
        ItemStack[] stacks = ItemUtil.getEmptyArray(par1);
        stacks[0] = ItemUtil.create(this.toolItem, 1, 2);
        stacks[1] = this.materialItem.copy();
        return stacks;
    }

    /** port: recipe viewers (jp.ngt.rtm.compat.recipeview) */
    public Item getToolItem() {
        return this.toolItem;
    }

    public ItemStack getMaterialItem() {
        return this.materialItem.copy();
    }

    // 1.12 getRemainingItems (ForgeHooks.getContainerItem of each slot) = the 1.20 default

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return SERIALIZER;
    }
}
