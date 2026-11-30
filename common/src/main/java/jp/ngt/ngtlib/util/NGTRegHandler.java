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

package jp.ngt.ngtlib.util;

import tw.com.c_trec.rtmr.ngtlib.block.ISubBlocks;
import tw.com.c_trec.rtmr.ngtlib.block.ITickableTileEntity;
import tw.com.c_trec.rtmr.ngtlib.item.ICreativeSubItems;
import net.minecraft.core.NonNullList;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * 1.12.2 registration helper on the 1.20 built-in registries. Registry names are unchanged from 1.12
 * (modid + lower-case name). The 1.12 unlocalized names are kept: blocks translate as
 * {@code "tile." + name + ".name"}, items as {@code "item." + name + ".name"} (BlockDescriptionIdMixin /
 * ItemDescriptionIdMixin), matching the 1.12 .lang files served by LegacyLang.
 * The 1.12 creative tab of every block / item is recorded here; {@code CreativeTabRTM} lists them.
 */
public class NGTRegHandler {
    public static final NGTRegHandler INSTANCE = new NGTRegHandler();

    private final List<Block> blocks = new ArrayList<>();
    private final List<Item> items = new ArrayList<>();
    /** block / item -> 1.12 getUnlocalizedName() ("tile.xxx" / "item.xxx") */
    private static final Map<Object, String> UNLOCALIZED = new IdentityHashMap<>();
    /** item (incl. block items) -> 1.12 creative tab */
    private static final Map<Item, CreativeModeTab> TABS = new IdentityHashMap<>();
    private static final Map<Class<?>, BlockEntityType<?>> TILE_TYPES = new IdentityHashMap<>();
    private static final Set<BlockEntityType<?>> TICKING = Collections.newSetFromMap(new IdentityHashMap<>());

    private NGTRegHandler() {
    }

    private static void checkName(String name) {
        if (name.contains(":")) {
            throw new IllegalArgumentException("Name contains ':' -> " + name);
        }

        String lower = name.toLowerCase();
        if (!lower.equals(name)) {
            throw new IllegalArgumentException("Name has upper case letter ':' -> " + name);
        }
    }

    public static <T extends Block> T register(T block, String name, String unlocalizedName, CreativeModeTab tab, String modID) {
        return register(block, name, unlocalizedName, tab, null, modID);
    }

    /**
     * @param itemFactory 1.12 {@code Class<? extends ItemBlock>} (constructor(Block)); null = plain ItemBlock
     */
    public static <T extends Block> T register(T block, String name, String unlocalizedName, CreativeModeTab tab,
                                               Function<Block, ? extends BlockItem> itemFactory, String modID) {
        checkName(name);
        INSTANCE.blocks.add(block);
        tw.com.c_trec.rtmr.platform.RtmRegistry.register(net.minecraft.core.registries.Registries.BLOCK, new ResourceLocation(modID, name), block);
        UNLOCALIZED.put(block, "tile." + unlocalizedName);

        BlockItem item = itemFactory != null ? itemFactory.apply(block) : new BlockItem(block, new Item.Properties());
        INSTANCE.items.add(item);
        // Items.registerBlock: the item under the block's id, Item.BY_BLOCK (Block#asItem)
        tw.com.c_trec.rtmr.platform.RtmRegistry.registerBlockItem(new ResourceLocation(modID, name), item);
        // 1.12 ItemBlock#getUnlocalizedName returns the block's ("tile." + name); the item tab is the block's
        UNLOCALIZED.put(item, "tile." + unlocalizedName);
        if (tab != null) {
            TABS.put(item, tab);
        }
        return block;
    }

    /**
     * port (item flattening, docs/ItemFlattening.md): a second block item of a block (another 1.12 meta of its item),
     * registered under its own id but not as the block's item (the item must not register itself into Item.BY_BLOCK,
     * see BlockItem#registerBlocks). Translates as {@code "tile." + unlocalizedName}; not in a creative tab (the block's
     * own item lists it, as the 1.12 item listed its metas).
     */
    public static <T extends BlockItem> T registerExtraBlockItem(T item, String name, String unlocalizedName, String modID) {
        checkName(name);
        INSTANCE.items.add(item);
        tw.com.c_trec.rtmr.platform.RtmRegistry.register(net.minecraft.core.registries.Registries.ITEM, new ResourceLocation(modID, name), item);
        UNLOCALIZED.put(item, "tile." + unlocalizedName);
        return item;
    }

    public static <T extends Item> T register(T item, String name, String unlocalizedName, CreativeModeTab tab, String modID) {
        checkName(name);
        INSTANCE.items.add(item);
        tw.com.c_trec.rtmr.platform.RtmRegistry.register(net.minecraft.core.registries.Registries.ITEM, new ResourceLocation(modID, name), item);
        UNLOCALIZED.put(item, "item." + unlocalizedName);
        if (tab != null) {
            TABS.put(item, tab);
        }
        return item;
    }

    /**
     * 1.12 {@code GameRegistry.registerTileEntity(clazz, key)}. 1.12 stored such ids as
     * {@code minecraft:<key lower-case>}; 1.20 registers {@code <modid>:<key lower-case>}
     * (the world converter maps the namespace, see docs/block-meta-map.md).
     */
    public static <T extends BlockEntity> BlockEntityType<T> registerTileEntity(Class<T> clazz, BlockEntityType.BlockEntitySupplier<T> factory,
                                                                               String key, String modID, Block... blocks) {
        BlockEntityType<T> type = BlockEntityType.Builder.<T>of(factory, blocks).build(null);
        tw.com.c_trec.rtmr.platform.RtmRegistry.register(net.minecraft.core.registries.Registries.BLOCK_ENTITY_TYPE, new ResourceLocation(modID, key.toLowerCase()), type);
        TILE_TYPES.put(clazz, type);
        if (ITickableTileEntity.class.isAssignableFrom(clazz)) {
            TICKING.add(type);
        }
        return type;
    }

    /** the type registered for a tile entity class (used by the 1.12-style tile entity constructors) */
    @SuppressWarnings("unchecked")
    public static <T extends BlockEntity> BlockEntityType<T> getTileEntityType(Class<T> clazz) {
        BlockEntityType<?> type = TILE_TYPES.get(clazz);
        if (type == null) {
            throw new IllegalStateException("Tile entity not registered: " + clazz.getName());
        }
        return (BlockEntityType<T>) type;
    }

    public static boolean isTickingType(BlockEntityType<?> type) {
        return TICKING.contains(type);
    }

    public static String getUnlocalizedName(Object blockOrItem) {
        return UNLOCALIZED.get(blockOrItem);
    }

    public static boolean isInCreativeTab(Item item, CreativeModeTab tab) {
        return TABS.get(item) == tab;
    }

    public List<Block> getBlocks() {
        return Collections.unmodifiableList(this.blocks);
    }

    public List<Item> getItems() {
        return Collections.unmodifiableList(this.items);
    }

    /** 1.12 creative tab contents: registration order, Item#getSubItems / Block#getSubBlocks */
    public static List<ItemStack> getTabContents(CreativeModeTab tab) {
        NonNullList<ItemStack> list = NonNullList.create();
        for (Item item : INSTANCE.items) {
            if (TABS.get(item) != tab) {
                continue;
            }
            if (item instanceof ICreativeSubItems) {
                ((ICreativeSubItems) item).getSubItems(tab, list);
            } else if (item instanceof BlockItem && ((BlockItem) item).getBlock() instanceof ISubBlocks) {
                ((ISubBlocks) ((BlockItem) item).getBlock()).getSubBlocks(tab, list);
            } else {
                list.add(new ItemStack(item));
            }
        }
        return list;
    }

    private static final java.util.Map<Class<?>, net.minecraft.world.entity.EntityType<?>> ENTITY_TYPES = new java.util.HashMap<>();

    /**
     * 1.12 {@code EntityRegistry.registerModEntity(new ResourceLocation(modID, regName), clazz, name, id, mod, range, freq,
     * velUpdate)}: id {@code <modid>:<regName>}, tracking range in blocks, update frequency, velocity updates.
     * The 1.12 network id and entity name have no 1.20 counterpart (the translation key is entity.<modid>.<regName>).
     * width / height: the 1.12 initial setSize of the entity (1.20 needs it on the type).
     */
    public static <T extends net.minecraft.world.entity.Entity> net.minecraft.world.entity.EntityType<T> register(Class<T> clazz,
            net.minecraft.world.entity.EntityType.EntityFactory<T> factory, String regName, String name, int id, int range,
            int freq, boolean velUpdate, String modID, float width, float height) {
        net.minecraft.world.entity.EntityType<T> type = tw.com.c_trec.rtmr.platform.RtmPlatform.entityType(factory,
                net.minecraft.world.entity.EntityDimensions.scalable(width, height), range, freq, velUpdate, true);
        tw.com.c_trec.rtmr.platform.RtmRegistry.register(net.minecraft.core.registries.Registries.ENTITY_TYPE, new ResourceLocation(modID, regName), type);
        ENTITY_TYPES.put(clazz, type);
        return type;
    }

    /** the type registered for an entity class (used by the 1.12-style entity constructors) */
    @SuppressWarnings("unchecked")
    public static <T extends net.minecraft.world.entity.Entity> net.minecraft.world.entity.EntityType<T> getEntityType(Class<T> clazz) {
        net.minecraft.world.entity.EntityType<?> type = ENTITY_TYPES.get(clazz);
        if (type == null) {
            throw new IllegalStateException("Entity not registered: " + clazz.getName());
        }
        return (net.minecraft.world.entity.EntityType<T>) type;
    }
}
