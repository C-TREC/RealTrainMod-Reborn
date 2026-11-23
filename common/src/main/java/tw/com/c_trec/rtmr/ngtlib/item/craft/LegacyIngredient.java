package tw.com.c_trec.rtmr.ngtlib.item.craft;

import jp.ngt.ngtlib.item.craft.ShapedRecipes55;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import jp.ngt.ngtlib.item.ItemUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * port: one cell of a 1.12 {@link ShapedRecipes55}. 1.12 compared a cell with
 * {@code ShapedRecipes55#itemMatches}: item + metadata ({@link ItemUtil#isItemEqual}, 32767 = any meta), Forge ore
 * dictionary ids if both stacks had some, dyes by exact meta.
 * <p>A cell is a list of alternatives (any of them matches; none = the cell must be empty):
 * <ul>
 *   <li>an item with a fixed metadata (the 1.12 item + meta rule, meta = the 1.20 damage value; a flattened kind item
 *       has its meta in its id), or an item with any metadata;</li>
 *   <li>a 1.20 item tag (an ore dictionary name that has one: plankWood = #minecraft:planks; RTM steel = #rtm:steel_ingots).</li>
 * </ul>
 * Factories of the code API: {@link #of(ItemStack)} (the 1.12 stack), {@link #anyOf} (one 1.12 stack that is several
 * 1.20 items: a flattened block with meta 32767, an ore name with several vanilla members), {@link #of(TagKey)},
 * {@link #of(TagKey, ItemStack)} (the stack or any item of the tag, the stack shown first).
 * <p>Data pack JSON ({@link #fromJson}): vanilla ingredient syntax, an object or an array of objects:
 * {@code {"item": id}} (any damage), {@code {"item": id, "damage": n}} (RTM: exactly that damage, the 1.12 meta rule;
 * used for undamaged = full magazines), {@code {"tag": id}}.
 * The first alternative is what the workbench recipe page shows (1.12 showed the stack of the recipe).
 */
public final class LegacyIngredient {
    public static final LegacyIngredient EMPTY = new LegacyIngredient(List.of());

    /** one alternative: {@code stack} with {@code anyDamage}, or {@code tag} */
    private record Entry(ItemStack stack, boolean anyDamage, TagKey<Item> tag) {
        boolean test(ItemStack in) {
            if (this.tag != null) {
                return in.is(this.tag);
            }
            return in.getItem() == this.stack.getItem() && (this.anyDamage || ItemUtil.isItemEqual(this.stack, in));
        }
    }

    private final List<Entry> entries;

    private LegacyIngredient(List<Entry> entries) {
        this.entries = entries;
    }

    private static Entry item(ItemStack stack) {
        boolean any = ItemUtil.getMetadata(stack) == 32767;
        return new Entry(any ? new ItemStack(stack.getItem()) : stack, any, null);
    }

    private static Entry anyItem(Item item) {
        return new Entry(new ItemStack(item), true, null);
    }

    /** the 1.12 stack: its item with its metadata (32767 = any) */
    public static LegacyIngredient of(ItemStack stack) {
        return stack.isEmpty() ? EMPTY : new LegacyIngredient(List.of(item(stack)));
    }

    /** any of these items (any metadata) */
    public static LegacyIngredient anyOf(ItemLike... items) {
        List<Entry> list = new ArrayList<>();
        for (ItemLike item : items) {
            list.add(anyItem(item.asItem()));
        }
        return new LegacyIngredient(List.copyOf(list));
    }

    public static LegacyIngredient of(TagKey<Item> tag) {
        return new LegacyIngredient(List.of(new Entry(null, false, tag)));
    }

    /** the 1.12 stack (item + meta rule) or any item of the tag; the stack is the one shown */
    public static LegacyIngredient of(TagKey<Item> tag, ItemStack stack) {
        return new LegacyIngredient(List.of(item(stack), new Entry(null, false, tag)));
    }

    public boolean isEmpty() {
        return this.entries.isEmpty();
    }

    /** 1.12 ShapedRecipes55#itemMatches(target, inInventory) */
    public boolean test(ItemStack inInventory) {
        if (this.entries.isEmpty()) {
            // 1.12: an empty cell matches an empty slot only
            return inInventory.isEmpty();
        }
        if (inInventory.isEmpty()) {
            return false;
        }
        for (Entry e : this.entries) {
            if (e.test(inInventory)) {
                return true;
            }
        }
        return false;
    }

    /** the stack shown for this cell (1.12 ShapedRecipes55#getRecipeItems) */
    public ItemStack getDisplayStack() {
        for (Entry e : this.entries) {
            if (e.tag == null) {
                return e.stack;
            }
            for (var holder : BuiltInRegistries.ITEM.getTagOrEmpty(e.tag)) {
                return new ItemStack(holder.value());
            }
        }
        return ItemStack.EMPTY;
    }

    /** every accepted item (tags expanded), in order, each item once */
    public List<ItemStack> getMatchingStacks() {
        List<ItemStack> list = new ArrayList<>();
        Set<Item> seen = new HashSet<>();
        for (Entry e : this.entries) {
            if (e.tag == null) {
                if (seen.add(e.stack.getItem())) {
                    list.add(e.stack);
                }
            } else {
                BuiltInRegistries.ITEM.getTagOrEmpty(e.tag).forEach(h -> {
                    if (seen.add(h.value())) {
                        list.add(new ItemStack(h.value()));
                    }
                });
            }
        }
        return list;
    }

    /**
     * port (recipe data / parity check): the alternatives as strings: {@code #tag}, {@code item} (any damage) or
     * {@code item@damage}; a flattened kind item (meta = id) and a fixed meta 0 on an item that cannot be damaged
     * count as any damage (they accept the same stacks).
     */
    public List<String> describe() {
        List<String> list = new ArrayList<>();
        for (Entry e : this.entries) {
            if (e.tag != null) {
                list.add("#" + e.tag.location());
            } else {
                String id = BuiltInRegistries.ITEM.getKey(e.stack.getItem()).toString();
                int damage = fixedDamage(e);
                list.add(damage < 0 ? id : id + "@" + damage);
            }
        }
        return list;
    }

    /** the damage an entry requires, -1 = any (see {@link #describe}) */
    private static int fixedDamage(Entry e) {
        if (e.anyDamage || tw.com.c_trec.rtmr.item.flattening.ItemFlattening.kind(e.stack.getItem()) != null) {
            return -1;
        }
        int meta = ItemUtil.getMetadata(e.stack);
        return meta == 0 && !e.stack.isDamageableItem() ? -1 : meta;
    }

    // ------------------------------------------------------------------ JSON (data packs)

    /** a key value of an rtm:shaped55 recipe: an object or a non-empty array of objects (see the class comment) */
    public static LegacyIngredient fromJson(JsonElement json) {
        List<Entry> list = new ArrayList<>();
        if (json != null && json.isJsonArray()) {
            JsonArray array = json.getAsJsonArray();
            if (array.isEmpty()) {
                throw new JsonParseException("Item array cannot be empty, at least one item must be defined");
            }
            for (JsonElement e : array) {
                list.add(entryFromJson(GsonHelper.convertToJsonObject(e, "item")));
            }
        } else if (json != null && json.isJsonObject()) {
            list.add(entryFromJson(json.getAsJsonObject()));
        } else {
            throw new JsonParseException("Expected item to be object or array of objects");
        }
        return new LegacyIngredient(List.copyOf(list));
    }

    private static Entry entryFromJson(JsonObject json) {
        if (json.has("item") && json.has("tag")) {
            throw new JsonParseException("An ingredient entry is either a tag or an item, not both");
        }
        if (json.has("tag")) {
            return new Entry(null, false, TagKey.create(Registries.ITEM, new ResourceLocation(GsonHelper.getAsString(json, "tag"))));
        }
        if (!json.has("item")) {
            throw new JsonParseException("An ingredient entry needs either a tag or an item");
        }
        Item item = itemFromJson(json, "item");
        if (json.has("damage")) {
            // not ItemUtil.create: on a kind item that would be the family's kind of that meta
            ItemStack stack = new ItemStack(item);
            ItemUtil.setMetadata(stack, GsonHelper.getAsInt(json, "damage"));
            return new Entry(stack, false, null);
        }
        return anyItem(item);
    }

    public static Item itemFromJson(JsonObject json, String key) {
        String id = GsonHelper.getAsString(json, key);
        Item item = BuiltInRegistries.ITEM.getOptional(new ResourceLocation(id)).orElseThrow(() -> new JsonParseException("Unknown item '" + id + "'"));
        if (item == Items.AIR) {
            throw new JsonParseException("Invalid item: " + id);
        }
        return item;
    }

    /** the JSON of this cell (data export): one object, or an array for several alternatives */
    public JsonElement toJson() {
        JsonArray array = new JsonArray();
        for (Entry e : this.entries) {
            JsonObject o = new JsonObject();
            if (e.tag != null) {
                o.addProperty("tag", e.tag.location().toString());
            } else {
                o.addProperty("item", BuiltInRegistries.ITEM.getKey(e.stack.getItem()).toString());
                int damage = fixedDamage(e);
                if (damage >= 0) {
                    o.addProperty("damage", damage);
                }
            }
            array.add(o);
        }
        return array.size() == 1 ? array.get(0) : array;
    }

    // ------------------------------------------------------------------ network

    public void write(FriendlyByteBuf buf) {
        buf.writeVarInt(this.entries.size());
        for (Entry e : this.entries) {
            if (e.tag != null) {
                buf.writeByte(2);
                buf.writeResourceLocation(e.tag.location());
            } else {
                buf.writeByte(e.anyDamage ? 1 : 0);
                buf.writeItem(e.stack);
            }
        }
    }

    public static LegacyIngredient read(FriendlyByteBuf buf) {
        int n = buf.readVarInt();
        if (n == 0) {
            return EMPTY;
        }
        List<Entry> list = new ArrayList<>(n);
        for (int i = 0; i < n; ++i) {
            int kind = buf.readByte();
            if (kind == 2) {
                list.add(new Entry(null, false, TagKey.create(Registries.ITEM, buf.readResourceLocation())));
            } else {
                list.add(new Entry(buf.readItem(), kind == 1, null));
            }
        }
        return new LegacyIngredient(List.copyOf(list));
    }
}
