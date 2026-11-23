package tw.com.c_trec.rtmr.item.flattening;

import jp.ngt.ngtlib.util.NGTRegHandler;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.function.IntUnaryOperator;
import java.util.function.Supplier;

/**
 * Item flattening (docs/ItemFlattening.md): the 14 RTM items whose kind was the 1.12 metadata (kept by the port in the
 * stack's "Damage" tag) are one item per kind. This class is the table shared by everything that meets an old stack:
 * <ul>
 *   <li>{@link jp.ngt.ngtlib.item.ItemUtil#create} / {@link jp.ngt.ngtlib.item.ItemUtil#getMetadata}: family + meta
 *   gives the kind item; a kind item reports its old meta (so the 1.12 code that switches on the meta is unchanged);</li>
 *   <li>the load hook ({@code ItemStack.of}, {@code ItemUtil.readFromNBT}): old id + Damage -> new id
 *   ({@link #convertStackTag});</li>
 *   <li>the 1.12.2 / 1.7.10 world converter ({@link #lookup});</li>
 *   <li>the script layer (family representative, {@link #scriptItem}).</li>
 * </ul>
 * The table is strings only (old id + meta -> new id), so it can convert stacks read before the items are registered
 * (hotbar.nbt); the items are bound when RTM registers them.
 * <p>User decisions (docs/ItemFlattening.md section 10): installed objects get ids of their own (the hidden block items
 * of the placed blocks stay as they are); the 9 old non-block ids stay registered as hidden legacy items that turn into
 * the new item in an inventory; the 5 block items keep their id for meta 0; an unknown meta becomes the kind the code
 * treated it as, or {@code rtm:legacy_placeholder} when it did nothing.
 */
public final class ItemFlattening {
    /** RTMCore.MODID (not referenced: the load hook may run before RTM initialises) */
    private static final String MODID = "rtm";
    public static final String PLACEHOLDER_ID = "rtm:legacy_placeholder";
    /** Legacy.Source of a placeholder made at load time (a stack of a port world, not of a converted old world) */
    public static final String RUNTIME_SOURCE = "port";

    /** one old id with kinds by meta */
    public static final class Family {
        /** the old id ("rtm:material") */
        public final String legacyId;
        /** block item family: the old id is the block's item and stays the meta 0 kind */
        public final boolean block;
        private final TreeMap<Integer, String> ids = new TreeMap<>();
        private final IntUnaryOperator unknown;
        private final Map<Integer, Item> items = new LinkedHashMap<>();
        private Item representative;
        private Item legacyItem;

        private Family(String legacyId, boolean block, IntUnaryOperator unknown) {
            this.legacyId = legacyId;
            this.block = block;
            this.unknown = unknown;
        }

        /** the known meta an old meta stands for, -1 = nothing (legacy placeholder) */
        public int resolve(int meta) {
            if (this.ids.containsKey(meta)) {
                return meta;
            }
            int m = this.unknown.applyAsInt(meta);
            return this.ids.containsKey(m) ? m : -1;
        }

        /** the new id of a known meta ("rtm:steel_sheet") */
        public String id(int meta) {
            return this.ids.get(meta);
        }

        public Collection<Integer> metas() {
            return Collections.unmodifiableSet(this.ids.keySet());
        }

        /** the kind item of a known meta (null before registration) */
        public Item item(int meta) {
            return this.items.get(meta);
        }

        /** the kind items in meta order */
        public List<Item> items() {
            List<Item> l = new ArrayList<>();
            for (int m : this.ids.keySet()) {
                Item i = this.items.get(m);
                if (i != null) l.add(i);
            }
            return l;
        }

        /** the smallest-meta kind: what the RTMItem / RTMBlock field of the family is, and what scripts see */
        public Item representative() {
            return this.representative;
        }

        /** the item registered under the old id (block family: the representative) */
        public Item legacyItem() {
            return this.legacyItem;
        }

        private void bind(int meta, Item item) {
            this.items.put(meta, item);
            if (meta == this.ids.firstKey()) {
                this.representative = item;
                if (this.block) this.legacyItem = item;
            }
            KINDS.put(item, new Kind(this, meta));
            FAMILY_ITEMS.put(item, this);
        }
    }

    public record Kind(Family family, int meta) {
    }

    private static final Map<String, Family> BY_LEGACY_ID = new LinkedHashMap<>();
    private static final Map<String, Family> BY_PATH = new LinkedHashMap<>();
    private static final Map<Item, Kind> KINDS = new IdentityHashMap<>();
    /** kind items and legacy items -> family */
    private static final Map<Item, Family> FAMILY_ITEMS = new IdentityHashMap<>();

    static {
        // installed objects: own ids (user decision Q1, option B), the 1.12 names of the placed blocks with "istl_"
        family("installed_object", false, m -> -1,
                0, "istl_fluorescent", 1, "istl_plant_ornament", 3, "istl_insulator", 4, "istl_pipe", 5, "istl_crossing",
                6, "istl_rrs", 7, "istl_signal", 8, "istl_connector_in", 9, "istl_connector_out", 10, "istl_atc",
                11, "istl_train_detector", 12, "istl_turnstile", 13, "istl_bumping_post", 14, "istl_linepole", 16, "istl_point",
                17, "istl_signboard", 18, "istl_ticket_vendor", 19, "istl_light_block", 20, "istl_flag", 21, "istl_scaffold_stairs",
                22, "istl_scaffold", 23, "istl_speaker", 24, "istl_mechanism");
        // ItemTrain#getTrain / getModelType: any other meta is a diesel car
        family("item_train", false, m -> 0,
                0, "train_diesel", 1, "train_electric", 2, "train_freight", 3, "train_tanker", 127, "train_test");
        // ItemVehicle: any other meta is a car
        family("item_vehicle", false, m -> 0,
                0, "vehicle_car", 1, "vehicle_ship", 2, "vehicle_plane", 3, "vehicle_trolley", 4, "vehicle_lift");
        // ItemCargo#getModelType: any other meta is a container
        family("item_cargo", false, m -> 0,
                0, "cargo_container", 1, "cargo_artillery", 2, "cargo_tie");
        // ItemNPC: meta 0 spawns the motorman, any other meta an EntityNPC
        family("item_motorman", false, m -> 1,
                0, "motorman", 1, "npc");
        family("material", false, m -> -1,
                0, "shaft", 1, "wheel", 2, "diesel_engine", 3, "motor", 4, "small_gunpowder", 8, "steel_sheet");
        family("money", false, m -> -1,
                0, "money_1", 1, "money_5", 2, "money_10", 3, "money_50", 4, "money_100", 5, "money_500", 6, "money_1000",
                7, "money_5000", 8, "money_10000");
        family("item_mirror", false, m -> -1,
                0, "mirror_pane", 21, "mirror_cube_a6", 23, "mirror_cube_a20", 25, "mirror_cube_a33", 27, "mirror_cube_a46",
                29, "mirror_cube_a60", 31, "mirror_cube_a73", 33, "mirror_cube_a86", 35, "mirror_cube_a100");
        // ItemAmmunition: type * 4 + {0 ammo, 1 bullet, 2 case}; +3 was never used; BulletType#getBulletType(unknown) = 9mm
        String[] bullets = {"cannon_40cm", "handgun_9mm", "rifle_5_56mm", "rifle_7_62mm", "rifle_12_7mm", "cannon_atomic", "rocket"};
        String[] parts = {"ammo_", "bullet_", "case_"};
        Object[] b = new Object[bullets.length * parts.length * 2];
        int n = 0;
        for (int t = 0; t < bullets.length; ++t) {
            for (int p = 0; p < parts.length; ++p) {
                b[n++] = t * 4 + p;
                b[n++] = parts[p] + bullets[t];
            }
        }
        family("bullet", false, m -> m < 0 || (m & 3) == 3 ? -1 : 4 + (m & 3), b);
        // block items: the block item keeps the old id for meta 0 (user decision Q3); other metas place the block meta 0
        family("train_workbench", true, m -> 0, 0, "train_workbench", 1, "rail_workbench");
        family("signal_converter", true, m -> 0,
                0, "signal_converter", 1, "signal_converter_rs_out", 2, "signal_converter_increment", 3, "signal_converter_decrement",
                4, "signal_converter_wireless");
        family("moving_machine", true, m -> 0, 0, "moving_machine", 1, "vehicle_generator");
        // BlockMarker#setPlacedBy: 8 = fixRTM merged, >= 4 diagonal, else straight
        family("marker", true, m -> m == 8 ? 8 : m >= 4 ? 4 : 0, 0, "marker", 4, "marker_diagonal", 8, "marker_merged");
        family("marker_switch", true, m -> m == 8 ? 8 : m >= 4 ? 4 : 0, 0, "marker_switch", 4, "marker_switch_diagonal", 8, "marker_switch_merged");
    }

    private static void family(String path, boolean block, IntUnaryOperator unknown, Object... metaNames) {
        Family f = new Family(MODID + ":" + path, block, unknown);
        for (int i = 0; i < metaNames.length; i += 2) {
            f.ids.put((Integer) metaNames[i], MODID + ":" + metaNames[i + 1]);
        }
        BY_LEGACY_ID.put(f.legacyId, f);
        BY_PATH.put(path, f);
    }

    private ItemFlattening() {
    }

    // ------------------------------------------------------------------ registration

    /**
     * Registers the kinds of a non-block family in meta order at the family's place (1.12 creative order). Only the
     * representative is in the creative tab: its {@code getSubItems} lists every kind through ItemUtil.create, as the
     * 1.12 item listed its metas. Every kind keeps the family's 1.12 unlocalized name (the translation adds the meta).
     *
     * @return the representative (the RTMItem field)
     */
    public static Item registerItems(String path, Supplier<? extends Item> factory, String unlocalizedName, CreativeModeTab tab) {
        Family f = BY_PATH.get(path);
        for (int meta : f.ids.keySet()) {
            Item item = factory.get();
            boolean rep = meta == f.ids.firstKey();
            NGTRegHandler.register(item, f.ids.get(meta).substring(MODID.length() + 1), unlocalizedName, rep ? tab : null, MODID);
            f.bind(meta, item);
        }
        return f.representative;
    }

    /**
     * The other kinds of a block item family (the block's own item, already registered under the old id, is meta 0).
     * They are block items of the same block that are not the block's item (Item.BY_BLOCK keeps the old id).
     *
     * @param ownNames true: each kind translates by its own name ("tile.rtm:marker_diagonal.name"); false: the
     *                 block's 1.12 name (the item adds the meta, "tile.rtm:signal_converter.1.name")
     */
    public static void registerBlockKinds(Block block, String path, Function<Block, ? extends BlockItem> extraFactory,
                                          String unlocalizedName, boolean ownNames) {
        Family f = BY_PATH.get(path);
        // the block's own item as NGTRegHandler registered it (not Block#asItem: on Forge that would cache the item early)
        Item own = null;
        for (Item i : NGTRegHandler.INSTANCE.getItems()) {
            if (i instanceof BlockItem bi && bi.getBlock() == block) {
                own = i;
            }
        }
        if (own == null) {
            throw new IllegalStateException("no block item for " + path);
        }
        f.bind(f.ids.firstKey(), own);
        for (int meta : f.ids.keySet()) {
            if (meta == f.ids.firstKey()) continue;
            String name = f.ids.get(meta).substring(MODID.length() + 1);
            BlockItem item = extraFactory.apply(block);
            NGTRegHandler.registerExtraBlockItem(item, name, ownNames ? MODID + ":" + name : unlocalizedName, MODID);
            f.bind(meta, item);
        }
    }

    /** the hidden safety-net items under the 9 old non-block ids (user decision Q2): not in a creative tab */
    public static void registerLegacyItems() {
        for (Map.Entry<String, Family> e : BY_PATH.entrySet()) {
            Family f = e.getValue();
            if (f.block) continue;
            Item item = new ItemLegacyFlattened(f);
            NGTRegHandler.register(item, e.getKey(), f.legacyId, null, MODID);
            f.legacyItem = item;
            FAMILY_ITEMS.put(item, f);
        }
    }

    // ------------------------------------------------------------------ queries

    public static Collection<Family> families() {
        return Collections.unmodifiableCollection(BY_LEGACY_ID.values());
    }

    /** the family of an old id ("rtm:material"), or null */
    public static Family familyOf(String legacyId) {
        return BY_LEGACY_ID.get(legacyId);
    }

    /** the family of a kind item or a legacy item, or null */
    public static Family familyOf(Item item) {
        return FAMILY_ITEMS.get(item);
    }

    /** the kind of an item, or null (not a flattened kind; legacy items are not kinds) */
    public static Kind kind(Item item) {
        return KINDS.get(item);
    }

    public static boolean isLegacyItem(Item item) {
        Family f = FAMILY_ITEMS.get(item);
        return f != null && !f.block && f.legacyItem == item;
    }

    /**
     * 1.12 {@code stack.getItem() == RTMItem.installedObject} (any meta): the stack is a kind (or the legacy item) of
     * the family of {@code member} (any item of the family, e.g. the RTMItem field), or {@code member} itself.
     */
    public static boolean isFamily(ItemStack stack, ItemLike member) {
        return !stack.isEmpty() && sameFamily(stack.getItem(), member.asItem());
    }

    public static boolean sameFamily(Item a, Item b) {
        if (a == b) return true;
        Family f = FAMILY_ITEMS.get(a);
        return f != null && f == FAMILY_ITEMS.get(b);
    }

    /** the family representative of a kind / legacy item; any other item as it is */
    public static Item representative(Item item) {
        Family f = FAMILY_ITEMS.get(item);
        return f != null && f.representative != null ? f.representative : item;
    }

    /**
     * Script layer (user decision Q11): what a pack script's {@code stack.getItem()} returns. A 1.12 script compares it
     * with {@code RTMItem.installedObject} / {@code Item.getItemFromBlock(RTMBlock.marker)} and reads the kind with
     * {@code getItemDamage()}; the representative is exactly that object.
     */
    public static Item scriptItem(Item item) {
        return representative(item);
    }

    /** ItemUtil.create(family item, count, meta): the kind stack (or a legacy placeholder), null when not a family */
    public static ItemStack create(Item item, int count, int meta) {
        Family f = FAMILY_ITEMS.get(item);
        if (f == null) return null;
        int m = f.resolve(meta);
        if (m < 0 || f.item(m) == null) {
            return placeholderStack(f.legacyId, meta, null, count);
        }
        return new ItemStack(f.item(m), count);
    }

    // ------------------------------------------------------------------ conversion

    /**
     * The world converter: old id + meta -> new id; {@code null} = not a family (keep id and meta); {@link #PLACEHOLDER_ID}
     * = the meta did nothing (legacy placeholder).
     */
    public static String lookup(String legacyId, int meta) {
        Family f = BY_LEGACY_ID.get(legacyId);
        if (f == null) return null;
        int m = f.resolve(meta);
        return m < 0 ? PLACEHOLDER_ID : f.id(m);
    }

    /**
     * The load hook ({@code ItemStack.of}): an item stack compound with an old id and its meta in {@code tag.Damage}
     * -> a copy with the new id, without the Damage (the tag is removed when nothing else is in it); Count and all other
     * NBT stay. Any other compound is returned as it is (one map lookup).
     */
    public static CompoundTag convertStackTag(CompoundTag stack) {
        if (stack == null) return null;
        Tag idTag = stack.get("id");
        if (!(idTag instanceof StringTag)) return stack;
        Family f = BY_LEGACY_ID.get(idTag.getAsString());
        if (f == null) return stack;
        CompoundTag tag = stack.contains("tag", Tag.TAG_COMPOUND) ? stack.getCompound("tag") : null;
        int damage = tag != null ? tag.getInt("Damage") : 0;
        if (f.block && damage == 0) return stack;
        CompoundTag out = stack.copy();
        CompoundTag rest = null;
        if (tag != null) {
            rest = out.getCompound("tag");
            rest.remove("Damage");
            if (rest.isEmpty()) {
                out.remove("tag");
                rest = null;
            }
        }
        int m = f.resolve(damage);
        if (m < 0) {
            out.putString("id", PLACEHOLDER_ID);
            out.put("tag", placeholderTag(f.legacyId, damage, rest));
        } else {
            out.putString("id", f.id(m));
        }
        return out;
    }

    /**
     * A stack of an old id that got past the load hook (a legacy item; a block family item with Damage): the new
     * stack, or the same stack when there is nothing to convert.
     */
    public static ItemStack convertStack(ItemStack stack) {
        if (stack.isEmpty()) return stack;
        Family f = FAMILY_ITEMS.get(stack.getItem());
        if (f == null || f.legacyItem != stack.getItem()) return stack;
        if (f.block && stack.getDamageValue() == 0) return stack;
        CompoundTag c = convertStackTag(stack.save(new CompoundTag()));
        ItemStack r = ItemStack.of(c);
        if (r.isEmpty()) return stack;
        r.setCount(stack.getCount());
        return r;
    }

    /**
     * Safety net (inventoryTick of a legacy item / block family item): replaces the stack in the player's inventory
     * with its converted stack. Server side only. True when replaced.
     */
    public static boolean convertInInventory(ItemStack stack, Player player) {
        if (player == null || player.level().isClientSide) return false;
        ItemStack c = convertStack(stack);
        if (c == stack) return false;
        net.minecraft.world.entity.player.Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); ++i) {
            if (inv.getItem(i) == stack) {
                inv.setItem(i, c);
                return true;
            }
        }
        return false;
    }

    /** a legacy placeholder stack for a family meta that does nothing (user decision Q4) */
    public static ItemStack placeholderStack(String legacyId, int meta, CompoundTag tag, int count) {
        CompoundTag c = new CompoundTag();
        c.putString("id", PLACEHOLDER_ID);
        c.putByte("Count", (byte) Math.max(1, Math.min(count, 127)));
        c.put("tag", placeholderTag(legacyId, meta, tag));
        ItemStack s = ItemStack.of(c);
        s.setCount(count);
        return s;
    }

    /** the tag of rtm:legacy_placeholder (same keys as the world converter's placeholder items) */
    private static CompoundTag placeholderTag(String legacyId, int meta, CompoundTag tag) {
        CompoundTag legacy = new CompoundTag();
        legacy.putString(tw.com.c_trec.rtmr.compat.world.convert.LegacyConverter.PLACEHOLDER_KEY_NAME, legacyId);
        legacy.putInt("Meta", meta);
        legacy.putString("Source", RUNTIME_SOURCE);
        if (tag != null && !tag.isEmpty()) legacy.put("Tag", tag.copy());
        CompoundTag nt = new CompoundTag();
        nt.put(tw.com.c_trec.rtmr.compat.world.convert.LegacyConverter.PLACEHOLDER_KEY, legacy);
        CompoundTag display = new CompoundTag();
        display.putString("Name", Component.Serializer.toJson(Component.literal("Legacy RTM item: " + legacyId + ":" + meta)));
        nt.put("display", display);
        return nt;
    }
}
