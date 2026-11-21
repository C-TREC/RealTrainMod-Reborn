package tw.com.c_trec.rtmr.ngtlib.item.craft;

import jp.ngt.ngtlib.item.craft.ShapedRecipes55;

import jp.ngt.ngtlib.item.ItemUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * port: one cell of a 1.12 {@link ShapedRecipes55}. 1.12 compared a cell with
 * {@code ShapedRecipes55#itemMatches}: item + metadata ({@link ItemUtil#isItemEqual}, 32767 = any meta), Forge ore
 * dictionary ids if both stacks had some, dyes by exact meta.
 * <ul>
 *   <li>{@link #of(ItemStack)}: the 1.12 item + meta rule (meta = the 1.20 damage value, as everywhere in the port).</li>
 *   <li>{@link #anyOf}: one 1.12 stack that is several 1.20 items: a block with meta 32767 whose variants were split
 *       into items by the 1.13 flattening (stone / granite / diorite ...), or an ore dictionary name with several
 *       vanilla members (blockGlass = glass + stained glass ...).</li>
 *   <li>{@link #of(TagKey)}: an ore dictionary name that has a 1.20 item tag (plankWood = #minecraft:planks).</li>
 *   <li>{@link #of(TagKey, ItemStack)}: the 1.12 stack or any item of a tag (port, user decision 2026-11-14: RTM steel
 *       ingot = #rtm:steel_ingots, open to the common tags of other mods); the stack is shown first.</li>
 * </ul>
 * The first item is what the workbench recipe page shows (1.12 showed the stack of the recipe).
 */
public final class LegacyIngredient {
    public static final LegacyIngredient EMPTY = new LegacyIngredient(ItemStack.EMPTY, null, null);

    private final ItemStack stack;
    private final Item[] items;
    private final TagKey<Item> tag;

    private LegacyIngredient(ItemStack stack, Item[] items, TagKey<Item> tag) {
        this.stack = stack;
        this.items = items;
        this.tag = tag;
    }

    public static LegacyIngredient of(ItemStack stack) {
        return stack.isEmpty() ? EMPTY : new LegacyIngredient(stack, null, null);
    }

    public static LegacyIngredient anyOf(ItemLike... items) {
        Item[] array = new Item[items.length];
        for (int i = 0; i < items.length; ++i) {
            array[i] = items[i].asItem();
        }
        return new LegacyIngredient(new ItemStack(array[0]), array, null);
    }

    public static LegacyIngredient of(TagKey<Item> tag) {
        return new LegacyIngredient(null, null, tag);
    }

    /** the 1.12 stack (item + meta rule) or any item of the tag; the stack is the one shown */
    public static LegacyIngredient of(TagKey<Item> tag, ItemStack stack) {
        return new LegacyIngredient(stack, null, tag);
    }

    /** 1.12 ShapedRecipes55#itemMatches(target, inInventory) */
    public boolean test(ItemStack inInventory) {
        if (this.items != null) {
            return !inInventory.isEmpty() && Arrays.asList(this.items).contains(inInventory.getItem());
        } else if (this.tag != null) {
            return !inInventory.isEmpty() && (inInventory.is(this.tag) || this.stack != null && ItemUtil.isItemEqual(this.stack, inInventory));
        }
        // 1.12: an empty cell matches an empty slot only (isItemEqual(EMPTY, x) compares the item)
        return ItemUtil.isItemEqual(this.stack, inInventory);
    }

    /** the stack shown for this cell (1.12 ShapedRecipes55#getRecipeItems) */
    public ItemStack getDisplayStack() {
        if (this.tag != null && this.stack == null) {
            for (var holder : BuiltInRegistries.ITEM.getTagOrEmpty(this.tag)) {
                return new ItemStack(holder.value());
            }
            return ItemStack.EMPTY;
        }
        return this.stack;
    }

    public List<ItemStack> getMatchingStacks() {
        List<ItemStack> list = new ArrayList<>();
        if (this.items != null) {
            for (Item item : this.items) {
                list.add(new ItemStack(item));
            }
        } else if (this.tag != null) {
            if (this.stack != null && !this.stack.isEmpty()) {
                list.add(this.stack);
            }
            BuiltInRegistries.ITEM.getTagOrEmpty(this.tag).forEach(h -> {
                if (this.stack == null || h.value() != this.stack.getItem()) {
                    list.add(new ItemStack(h.value()));
                }
            });
        } else if (!this.stack.isEmpty()) {
            list.add(this.stack);
        }
        return list;
    }

    public void write(FriendlyByteBuf buf) {
        if (this.items != null) {
            buf.writeByte(1);
            buf.writeVarInt(this.items.length);
            for (Item item : this.items) {
                buf.writeId(BuiltInRegistries.ITEM, item);
            }
        } else if (this.tag != null && this.stack != null) {
            buf.writeByte(3);
            buf.writeResourceLocation(this.tag.location());
            buf.writeItem(this.stack);
        } else if (this.tag != null) {
            buf.writeByte(2);
            buf.writeResourceLocation(this.tag.location());
        } else {
            buf.writeByte(0);
            buf.writeItem(this.stack);
        }
    }

    public static LegacyIngredient read(FriendlyByteBuf buf) {
        int kind = buf.readByte();
        if (kind == 1) {
            Item[] items = new Item[buf.readVarInt()];
            for (int i = 0; i < items.length; ++i) {
                items[i] = buf.readById(BuiltInRegistries.ITEM);
            }
            return anyOf(items);
        } else if (kind == 2) {
            return of(TagKey.create(Registries.ITEM, buf.readResourceLocation()));
        } else if (kind == 3) {
            TagKey<Item> tag = TagKey.create(Registries.ITEM, buf.readResourceLocation());
            return of(tag, buf.readItem());
        }
        return of(buf.readItem());
    }
}
