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

package jp.ngt.rtm;

import jp.ngt.ngtlib.item.ItemMultiIcon;
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.ngtlib.item.SerializableItemType;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.item.*;
import tw.com.c_trec.rtmr.item.*;
import jp.ngt.rtm.item.ItemGun.GunType;
import jp.ngt.rtm.rail.BlockMarker;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import dev.architectury.registry.client.rendering.ColorHandlerRegistry;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;

/**
 * 1.12 RTMItem: same registry names (rtm:&lt;name&gt;), unlocalized names and creative tabs.
 * 1.12 item metadata = the stack "Damage" value (ItemUtil.getMetadata); the item models select the 1.12
 * per-meta model through the "rtm:meta" item property (meta / 1024, see {@link #META_PROPERTY}).
 */
public final class RTMItem {
    public static Item bogie;
    public static Item installedObject;
    public static Item material;
    public static Item crowbar;
    public static Item itemtrain;
    public static Item itemMotorman;
    public static Item itemCargo;
    public static Item bucketLiquid;
    public static Item ticket;
    public static Item ticketBook;
    public static Item icCard;
    public static Item itemLargeRail;
    public static Item money;
    @Deprecated
    public static Item wrench;
    public static Item mirror;
    public static Item itemVehicle;
    public static Item itemWire;
    public static Item camera;
    public static Item decoration_block;

    public static Item handgun;
    public static Item rifle;
    public static Item autoloading_rifle;
    public static Item sniper_rifle;
    public static Item smg;
    public static Item amr;
    public static Item razer_gun;
    public static Item magazine_handgun;
    public static Item magazine_rifle;
    public static Item magazine_alr;
    public static Item magazine_sr;
    public static Item magazine_smg;
    public static Item magazine_amr;
    public static Item bullet;
    public static Item nvd;

    public static Item iron_hacksaw;
    public static Item steel_ingot;
    public static Item paddle;
    public static Item coke;

    /**
     * port (user decision 2026-11-14): steel ingots of other mods. #rtm:steel_ingots = rtm:ingot_steel + #c:steel_ingots
     * (the Fabric 1.20.4 common tag, which also lists rtm:ingot_steel) + #c:ingots/steel (the later common name); the
     * RTM recipes accept it (1.12 ore name "ingot_steel" had no other member)
     */
    public static final net.minecraft.tags.TagKey<Item> STEEL_INGOTS = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, new ResourceLocation("rtm", "steel_ingots"));
    /** port: coke of other mods. #rtm:coke = rtm:coke + #c:coal_coke + #c:coke (both list rtm:coke); see {@link #isCoke} */
    public static final net.minecraft.tags.TagKey<Item> COKE = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, new ResourceLocation("rtm", "coke"));

    /** 1.12 {@code stack.getItem() == RTMItem.coke}; port: any item of #rtm:coke */
    public static boolean isCoke(net.minecraft.world.item.ItemStack stack) {
        return !stack.isEmpty() && (stack.getItem() == coke || stack.is(COKE));
    }
    /**
     * port (user decision 2026-11-14): the iron that melts in hot coke / furnace fire. 1.12 took only the iron ore block;
     * #rtm:smeltable_iron = iron ore + deepslate iron ore + raw iron (+ #c:iron_ores, #c:raw_iron_ores), each item as one 1.12 ore
     */
    public static final net.minecraft.tags.TagKey<Item> SMELTABLE_IRON = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, new ResourceLocation("rtm", "smeltable_iron"));

    /** 1.12 {@code stack.getItem() == Item.getItemFromBlock(Blocks.IRON_ORE)}; port: any item of #rtm:smeltable_iron */
    public static boolean isSmeltableIron(net.minecraft.world.item.ItemStack stack) {
        return !stack.isEmpty() && (stack.getItem() == net.minecraft.world.item.Items.IRON_ORE || stack.is(SMELTABLE_IRON));
    }
    public static Item bellows;
    public static Item paintTool;

    public static void init() {
        // port (item flattening, docs/ItemFlattening.md): one item per 1.12 meta, registered here in meta order; the field is the
        // family representative (meta 0 / the smallest meta), ItemUtil.create(field, n, meta) gives the kind of a meta
        installedObject = tw.com.c_trec.rtmr.item.flattening.ItemFlattening.registerItems("installed_object", ItemInstalledObject::new, "rtm:installed_object", CreativeTabRTM.RAILWAY);
        itemtrain = tw.com.c_trec.rtmr.item.flattening.ItemFlattening.registerItems("item_train", ItemTrain::new, "rtm:item_train", CreativeTabRTM.RAILWAY);
        itemMotorman = tw.com.c_trec.rtmr.item.flattening.ItemFlattening.registerItems("item_motorman", ItemNPC::new, "rtm:item_motorman", CreativeTabRTM.RAILWAY);
        itemCargo = tw.com.c_trec.rtmr.item.flattening.ItemFlattening.registerItems("item_cargo", ItemCargo::new, "rtm:item_cargo", CreativeTabRTM.RAILWAY);
        itemLargeRail = NGTRegHandler.register(new ItemRail(), "item_large_rail", "rtm:item_large_rail", CreativeTabRTM.RAILWAY, RTMCore.MODID);
        itemVehicle = tw.com.c_trec.rtmr.item.flattening.ItemFlattening.registerItems("item_vehicle", ItemVehicle::new, "rtm:item_vehicle", CreativeTabRTM.RAILWAY);
        itemWire = NGTRegHandler.register(new ItemWire(), "item_wire", "rtm:item_wire", CreativeTabRTM.RAILWAY, RTMCore.MODID);
        crowbar = NGTRegHandler.register(new ItemCrowbar(), "crowbar", "rtm:crowbar", CreativeTabRTM.TOOLS, RTMCore.MODID);
        // port (user request 2026-11-18): a tool, not stackable (1.12: stacks to 64)
        wrench = NGTRegHandler.register(new Item(new Item.Properties().stacksTo(1)), "wrench", "rtm:wrench", null, RTMCore.MODID);
        bucketLiquid = NGTRegHandler.register(new ItemBucketLiquid(), "bucket_liquid", "rtm:bucket_liquid", CreativeTabRTM.INDUSTRY, RTMCore.MODID);
        iron_hacksaw = NGTRegHandler.register(new ItemHacksaw(), "iron_hacksaw", "rtm:iron_hacksaw", CreativeTabRTM.INDUSTRY, RTMCore.MODID);
        paddle = NGTRegHandler.register(new ItemPaddle(), "paddle", "rtm:paddle", CreativeTabRTM.INDUSTRY, RTMCore.MODID);
        bellows = NGTRegHandler.register(new ItemBellows(), "bellows", "rtm:bellows", CreativeTabRTM.INDUSTRY, RTMCore.MODID);
        paintTool = NGTRegHandler.register(new ItemPaintTool(), "paint_tool", "rtm:paint_tool", CreativeTabRTM.TOOLS, RTMCore.MODID);
        nvd = NGTRegHandler.register(new ItemNVD(), "nvd", "rtm:nvd", CreativeTabRTM.TOOLS, RTMCore.MODID);
        handgun = NGTRegHandler.register(new ItemGun(GunType.handgun), "handgun", "rtm:handgun", CreativeTabRTM.TOOLS, RTMCore.MODID);
        rifle = NGTRegHandler.register(new ItemGun(GunType.rifle), "rifle", "rtm:rifle", CreativeTabRTM.TOOLS, RTMCore.MODID);
        autoloading_rifle = NGTRegHandler.register(new ItemGun(GunType.autoloading_rifle), "autoloading_rifle", "rtm:autoloading_rifle", CreativeTabRTM.TOOLS, RTMCore.MODID);
        sniper_rifle = NGTRegHandler.register(new ItemGun(GunType.sniper_rifle), "sniper_rifle", "rtm:sniper_rifle", CreativeTabRTM.TOOLS, RTMCore.MODID);
        smg = NGTRegHandler.register(new ItemGun(GunType.smg), "smg", "rtm:smg", CreativeTabRTM.TOOLS, RTMCore.MODID);
        amr = NGTRegHandler.register(new ItemGun(GunType.amr), "amr", "rtm:amr", CreativeTabRTM.TOOLS, RTMCore.MODID);
        razer_gun = NGTRegHandler.register(new ItemGun(GunType.razer_gun), "razer_gun", "rtm:razer_gun", CreativeTabRTM.TOOLS, RTMCore.MODID);
        camera = NGTRegHandler.register(new ItemCamera(), "camera", "camera", CreativeTabRTM.TOOLS, RTMCore.MODID);
        decoration_block = NGTRegHandler.register(new ItemDecoration(), "item_decoration", "decoration", CreativeTabRTM.RAILWAY, RTMCore.MODID);
        mirror = tw.com.c_trec.rtmr.item.flattening.ItemFlattening.registerItems("item_mirror", () -> new ItemMirror(MirrorType.values()), "rtm:mirror", null); // 1.12 lang: item.rtm:mirror.*

        bogie = NGTRegHandler.register(new ItemBogie(), "bogie", "rtm:bogie", CreativeTabRTM.RAILWAY, RTMCore.MODID);
        material = tw.com.c_trec.rtmr.item.flattening.ItemFlattening.registerItems("material", () -> new ItemMultiIcon(MaterialType.values()), "rtm:material", CreativeTabRTM.RAILWAY);
        ticket = NGTRegHandler.register(new ItemTicket(0), "ticket", "rtm:ticket", CreativeTabRTM.RAILWAY, RTMCore.MODID);
        ticketBook = NGTRegHandler.register(new ItemTicket(1), "ticketbook", "rtm:ticketbook", CreativeTabRTM.RAILWAY, RTMCore.MODID);
        icCard = NGTRegHandler.register(new ItemTicket(2), "ic_card", "rtm:ic_card", CreativeTabRTM.RAILWAY, RTMCore.MODID);
        money = tw.com.c_trec.rtmr.item.flattening.ItemFlattening.registerItems("money", () -> new ItemMultiIcon(MoneyType.values()), "rtm:money", CreativeTabRTM.TOOLS);
        steel_ingot = NGTRegHandler.register(new Item(new Item.Properties()), "ingot_steel", "rtm:ingot_steel", CreativeTabRTM.INDUSTRY, RTMCore.MODID);
        coke = NGTRegHandler.register(new ItemCoke(), "coke", "rtm:coke", CreativeTabRTM.INDUSTRY, RTMCore.MODID);
        dev.architectury.registry.fuel.FuelRegistry.register(ItemCoke.BURN_TIME, coke);

        magazine_handgun = NGTRegHandler.register(new ItemMagazine(GunType.handgun), "magazine_handgun", "rtm:magazine_handgun", CreativeTabRTM.TOOLS, RTMCore.MODID);
        magazine_rifle = NGTRegHandler.register(new ItemMagazine(GunType.rifle), "magazine_rifle", "rtm:magazine_rifle", CreativeTabRTM.TOOLS, RTMCore.MODID);
        magazine_alr = NGTRegHandler.register(new ItemMagazine(GunType.autoloading_rifle), "magazine_alr", "rtm:magazine_alr", CreativeTabRTM.TOOLS, RTMCore.MODID);
        magazine_sr = NGTRegHandler.register(new ItemMagazine(GunType.sniper_rifle), "magazine_sr", "rtm:magazine_sr", CreativeTabRTM.TOOLS, RTMCore.MODID);
        magazine_smg = NGTRegHandler.register(new ItemMagazine(GunType.smg), "magazine_smg", "rtm:magazine_smg", CreativeTabRTM.TOOLS, RTMCore.MODID);
        magazine_amr = NGTRegHandler.register(new ItemMagazine(GunType.amr), "magazine_amr", "rtm:magazine_amr", CreativeTabRTM.TOOLS, RTMCore.MODID);
        bullet = tw.com.c_trec.rtmr.item.flattening.ItemFlattening.registerItems("bullet", ItemAmmunition::new, "rtm:bullet", CreativeTabRTM.TOOLS);
        // the old ids of the non-block families: hidden safety net (user decision Q2)
        tw.com.c_trec.rtmr.item.flattening.ItemFlattening.registerLegacyItems();

        // 1.12 OreDictionary "ingot_steel" / "fuel_coke" -> item tags #rtm:steel_ingots / #rtm:coke (data/rtm/tags/items; see STEEL_INGOTS / COKE, RTMRecipe)
    }

    /** item property used by the item model overrides: 1.12 metadata / 1024 (ClampedItemPropertyFunction clamps to 0..1) */
    public static final ResourceLocation META_PROPERTY = new ResourceLocation(RTMCore.MODID, "meta");

    /**
     * 1.12 initClient (ModelLoader.setCustomModelResourceLocation per meta) -> one item model per item whose
     * overrides pick the 1.12 model by {@link #META_PROPERTY}.
     */
    @Environment(EnvType.CLIENT)
    public static void initClient() {
        for (Item item : NGTRegHandler.INSTANCE.getItems()) {
            dev.architectury.registry.item.ItemPropertiesRegistry.register(item, META_PROPERTY, (stack, world, entity, seed) -> ItemUtil.getMetadata(stack) / 1024.0F);
        }
    }

    /** the marker block items: each kind of rtm:marker and rtm:marker_switch (item flattening) */
    private static net.minecraft.world.level.ItemLike[] markerItems() {
        java.util.List<Item> l = new java.util.ArrayList<>();
        l.addAll(tw.com.c_trec.rtmr.item.flattening.ItemFlattening.familyOf("rtm:marker").items());
        l.addAll(tw.com.c_trec.rtmr.item.flattening.ItemFlattening.familyOf("rtm:marker_switch").items());
        return l.toArray(new net.minecraft.world.level.ItemLike[0]);
    }

    /** 1.12 initClient2: item colors */
    @Environment(EnvType.CLIENT)
    public static void initClient2() {
        ColorHandlerRegistry.registerItemColors((stack, tintIndex) -> 0, RTMBlock.hotStoveBrick);
        ColorHandlerRegistry.registerItemColors((stack, tintIndex) -> {
            BlockMarker block = (BlockMarker) ((BlockItem) stack.getItem()).getBlock();
            return block.markerType.color;
        }, markerItems());
        ColorHandlerRegistry.registerItemColors((stack, tintIndex) -> 0, RTMBlock.steelSlab);
    }

    public enum MaterialType implements SerializableItemType {
        SHAFT(0),
        WHEEL(1),
        DE(2),
        MOTOR(3),
        POWDER(4),
        STEEL_SHEET(8);

        private final byte id;

        private MaterialType(int par1) {
            this.id = (byte) par1;
        }

        @Override
        public int getId() {
            return this.id;
        }
    }

    public enum MoneyType implements SerializableItemType {
        Y1(0, 1),
        Y5(1, 5),
        Y10(2, 10),
        Y50(3, 50),
        Y100(4, 100),
        Y500(5, 500),
        Y1000(6, 1000),
        Y5000(7, 5000),
        Y10000(8, 10000);

        private final byte id;
        public final short price;

        private MoneyType(int par1, int par2) {
            this.id = (byte) par1;
            this.price = (short) par2;
        }

        @Override
        public int getId() {
            return this.id;
        }

        public static int getPrice(int id) {
            for (MoneyType type : MoneyType.values()) {
                if (type.id == id) {
                    return type.price;
                }
            }
            return 0;
        }
    }

    public enum MirrorType implements SerializableItemType {
        PANE(0),
        CUBE_A6(21),
        CUBE_A20(23),
        CUBE_A33(25),
        CUBE_A46(27),
        CUBE_A60(29),
        CUBE_A73(31),
        CUBE_A86(33),
        CUBE_A100(35);

        private final byte id;

        private MirrorType(int par1) {
            this.id = (byte) par1;
        }

        @Override
        public int getId() {
            return this.id;
        }
    }
}
