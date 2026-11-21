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

import jp.ngt.ngtlib.item.craft.RecipeManager;
import jp.ngt.ngtlib.item.craft.RepairRecipe;
import jp.ngt.rtm.RTMItem.MaterialType;
import jp.ngt.rtm.item.ItemAmmunition.BulletType;
import jp.ngt.rtm.item.ItemGun.GunType;
import jp.ngt.rtm.entity.vehicle.VehicleType;
import jp.ngt.rtm.item.ItemInstalledObject.IstlObjType;
import jp.ngt.ngtlib.item.ItemUtil;
import tw.com.c_trec.rtmr.ngtlib.item.craft.LegacyIngredient;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.resources.ResourceLocation;

/**
 * port: 1.12 ingredients in 1.20 terms. 1.12 matched a cell by item + metadata (a Block = any metadata) and by Forge
 * ore dictionary names when both stacks had some (ShapedRecipes55#itemMatches). Plain items map 1:1 (Forge's vanilla
 * ore names of Items.REDSTONE, IRON_INGOT ... have no other vanilla member; RTM's own "ingot_steel" only steel; port, user decision 2026-11-14: the steel ingot cells
 * accept #rtm:steel_ingots, i.e. other mods' steel in the common tag c:steel_ingots).
 * Only where the 1.12 rule matched more than one 1.20 item is it spelled out:
 * <ul>
 *   <li>Blocks.STONE / DIRT (any meta): the 1.13 flattening split their metas into items (granite, coarse dirt ...).</li>
 *   <li>Blocks.SANDSTONE (any meta): ore "sandstone" = sandstone + red sandstone, every meta (smooth -> cut).</li>
 *   <li>Blocks.PLANKS (any meta): ore "plankWood" (open to other mods' planks) = the 1.20 tag #minecraft:planks.</li>
 *   <li>GLASS / GLASS_PANE meta 0 (mirror recipes): ores "blockGlass" / "paneGlass" include all stained colours;
 *       Blocks.GLASS / GLASS_PANE (any meta) elsewhere have no ore id: plain glass only.</li>
 *   <li>Items.DYE: compared by exact meta in 1.12 (0 ink sac, 1 red, 2 green, 4 lapis lazuli, 11 yellow, 14 orange).
 *       The flattening turned the colour metas into the coloured dye items (red / green / yellow / orange dye); the
 *       material metas stayed materials and got their own 1.14 dye items. User decision (2026-11-13, deviation from
 *       1.12): those dye items are accepted too, the old items still are: ink sac or black dye, lapis lazuli or blue
 *       dye (and, if a recipe ever uses them, cocoa beans or brown dye, bone meal or white dye: DYE_* below).</li>
 * </ul>
 */
public final class RTMRecipe {
    private static final LegacyIngredient STONE_ANY = LegacyIngredient.anyOf(Blocks.STONE, Blocks.GRANITE, Blocks.POLISHED_GRANITE,
            Blocks.DIORITE, Blocks.POLISHED_DIORITE, Blocks.ANDESITE, Blocks.POLISHED_ANDESITE);
    private static final LegacyIngredient DIRT_ANY = LegacyIngredient.anyOf(Blocks.DIRT, Blocks.COARSE_DIRT, Blocks.PODZOL);
    private static final LegacyIngredient SANDSTONE_ORE = LegacyIngredient.anyOf(Blocks.SANDSTONE, Blocks.CHISELED_SANDSTONE,
            Blocks.CUT_SANDSTONE, Blocks.RED_SANDSTONE, Blocks.CHISELED_RED_SANDSTONE, Blocks.CUT_RED_SANDSTONE);
    private static final LegacyIngredient PLANKS_ORE = LegacyIngredient.of(ItemTags.PLANKS);
    private static final LegacyIngredient GLASS_ORE = LegacyIngredient.anyOf(Blocks.GLASS,
            Blocks.WHITE_STAINED_GLASS, Blocks.ORANGE_STAINED_GLASS, Blocks.MAGENTA_STAINED_GLASS, Blocks.LIGHT_BLUE_STAINED_GLASS,
            Blocks.YELLOW_STAINED_GLASS, Blocks.LIME_STAINED_GLASS, Blocks.PINK_STAINED_GLASS, Blocks.GRAY_STAINED_GLASS,
            Blocks.LIGHT_GRAY_STAINED_GLASS, Blocks.CYAN_STAINED_GLASS, Blocks.PURPLE_STAINED_GLASS, Blocks.BLUE_STAINED_GLASS,
            Blocks.BROWN_STAINED_GLASS, Blocks.GREEN_STAINED_GLASS, Blocks.RED_STAINED_GLASS, Blocks.BLACK_STAINED_GLASS);
    private static final LegacyIngredient GLASS_PANE_ORE = LegacyIngredient.anyOf(Blocks.GLASS_PANE,
            Blocks.WHITE_STAINED_GLASS_PANE, Blocks.ORANGE_STAINED_GLASS_PANE, Blocks.MAGENTA_STAINED_GLASS_PANE, Blocks.LIGHT_BLUE_STAINED_GLASS_PANE,
            Blocks.YELLOW_STAINED_GLASS_PANE, Blocks.LIME_STAINED_GLASS_PANE, Blocks.PINK_STAINED_GLASS_PANE, Blocks.GRAY_STAINED_GLASS_PANE,
            Blocks.LIGHT_GRAY_STAINED_GLASS_PANE, Blocks.CYAN_STAINED_GLASS_PANE, Blocks.PURPLE_STAINED_GLASS_PANE, Blocks.BLUE_STAINED_GLASS_PANE,
            Blocks.BROWN_STAINED_GLASS_PANE, Blocks.GREEN_STAINED_GLASS_PANE, Blocks.RED_STAINED_GLASS_PANE, Blocks.BLACK_STAINED_GLASS_PANE);

    /** 1.12 dye metas 0 / 4 / 3 / 15: the 1.12 material item or the matching 1.14+ dye (user decision 2026-11-13) */
    private static final LegacyIngredient DYE_BLACK = LegacyIngredient.anyOf(Items.INK_SAC, Items.BLACK_DYE);
    private static final LegacyIngredient DYE_BLUE = LegacyIngredient.anyOf(Items.LAPIS_LAZULI, Items.BLUE_DYE);
    @SuppressWarnings("unused")
    private static final LegacyIngredient DYE_BROWN = LegacyIngredient.anyOf(Items.COCOA_BEANS, Items.BROWN_DYE);
    @SuppressWarnings("unused")
    private static final LegacyIngredient DYE_WHITE = LegacyIngredient.anyOf(Items.BONE_MEAL, Items.WHITE_DYE);

    public static void init() {
        // 1.12 RecipeSorter.register("rtm:shaped55" / "rtm:repair"): the serializer ids (RecipeManager.registerSerializers)
        RecipeManager.registerSerializers();

        // port (user decision 2026-11-14): RTM steel ingot or any item of #rtm:steel_ingots (other mods' steel, c:steel_ingots)
        LegacyIngredient ingotSteel = LegacyIngredient.of(RTMItem.STEEL_INGOTS, ItemUtil.create(RTMItem.steel_ingot, 1, 0));

        ItemStack dyeRed = new ItemStack(Items.RED_DYE);
        LegacyIngredient dyeBlue = DYE_BLUE;
        ItemStack dyeYellow = new ItemStack(Items.YELLOW_DYE);
        ItemStack shaft = ItemUtil.create(RTMItem.material, 1, MaterialType.SHAFT.getId());
        ItemStack wire = ItemUtil.create(RTMItem.itemWire, 1, 0);
        ItemStack sheetSteel = ItemUtil.create(RTMItem.material, 1, MaterialType.STEEL_SHEET.getId());
        ItemStack motor = ItemUtil.create(RTMItem.material, 1, MaterialType.MOTOR.getId());
        ItemStack gunpowder = ItemUtil.create(RTMItem.material, 1, MaterialType.POWDER.getId());

        RecipeManager.addRecipe(ItemUtil.create(RTMBlock.trainWorkBench, 1, 0), new Object[]{
                "III", "ICI", "III",
                Character.valueOf('S'), ingotSteel,
                Character.valueOf('C'), Blocks.CRAFTING_TABLE}).setRegistryName(new ResourceLocation(RTMCore.MODID, "rtm_work_bench"));
        RecipeManager.addRecipe(ItemUtil.create(RTMBlock.trainWorkBench, 1, 1), new Object[]{
                "ISI", "SCS", "ISI",
                Character.valueOf('I'), ingotSteel,
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('C'), Blocks.CRAFTING_TABLE}).setRegistryName(new ResourceLocation(RTMCore.MODID, "rail_work_bench"));
        RecipeManager.addRecipe(ItemUtil.create(RTMBlock.fireBrick, 6, 0), new Object[]{
                "NDN", "DCD", "NDN",
                Character.valueOf('N'), Items.NETHER_BRICK,
                Character.valueOf('D'), DIRT_ANY,
                Character.valueOf('C'), Items.CLAY_BALL}).setRegistryName(new ResourceLocation(RTMCore.MODID, "fire_brick"));
        RecipeManager.addRecipe(ItemUtil.create(RTMBlock.hotStoveBrick, 6, 0), new Object[]{
                "NDN", "DCD", "NDN",
                Character.valueOf('N'), Items.NETHER_BRICK,
                Character.valueOf('D'), Blocks.SOUL_SAND,
                Character.valueOf('C'), Items.CLAY_BALL}).setRegistryName(new ResourceLocation(RTMCore.MODID, "hot_stove_brick"));
        RecipeManager.addRecipe(ItemUtil.create(RTMBlock.slot, 2, 0), new Object[]{
                "SSS", "SDS", "SSS",
                Character.valueOf('S'), Blocks.COBBLESTONE,
                Character.valueOf('D'), Blocks.DISPENSER,}).setRegistryName(new ResourceLocation(RTMCore.MODID, "slot"));
        RecipeManager.addRecipe(ItemUtil.create(RTMBlock.steelMaterial, 2, 0), new Object[]{
                "II", "II",
                Character.valueOf('I'), sheetSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "steel_material"));

        RecipeManager.addRecipe(ItemUtil.create(RTMBlock.framework, 6, 0), new Object[]{
                " I ", "III", " I ",
                Character.valueOf('I'), ingotSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "framework"));
        RecipeManager.addRecipe(ItemUtil.create(RTMBlock.scaffold, 6, 0), new Object[]{
                "S S", "S S", "III",
                Character.valueOf('S'), shaft,
                Character.valueOf('I'), sheetSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "scaffold"));
        RecipeManager.addRecipe(ItemUtil.create(RTMBlock.scaffoldStairs, 6, 0), new Object[]{
                "  I", " I ", "I  ",
                Character.valueOf('I'), sheetSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "scaffold_stairs"));

        RecipeManager.addRecipe(ItemUtil.create(RTMBlock.ironPillar, 25, 0), new Object[]{
                "IIIII", "II II", "I I I", "II II", "IIIII",
                Character.valueOf('I'), ingotSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "iron_pillor"));

        RecipeManager.addRecipe(ItemUtil.create(RTMBlock.marker, 16, 0), new Object[]{
                "GGGGG", "G D G", "G D G", "G D G", "GGGGG",
                Character.valueOf('D'), dyeRed,
                Character.valueOf('G'), Blocks.GLASS}).setRegistryName(new ResourceLocation(RTMCore.MODID, "rail_marker"));
        RecipeManager.addRecipe(ItemUtil.create(RTMBlock.marker, 16, 4), new Object[]{
                "GGGGG", "G  DG", "G D G", "GD  G", "GGGGG",
                Character.valueOf('D'), dyeRed,
                Character.valueOf('G'), Blocks.GLASS}).setRegistryName(new ResourceLocation(RTMCore.MODID, "rail_marker2"));
        RecipeManager.addRecipe(ItemUtil.create(RTMBlock.markerSwitch, 16, 0), new Object[]{
                "GGGGG", "G D G", "G D G", "G D G", "GGGGG",
                Character.valueOf('D'), dyeBlue,
                Character.valueOf('G'), Blocks.GLASS}).setRegistryName(new ResourceLocation(RTMCore.MODID, "rail_marker_switch"));
        RecipeManager.addRecipe(ItemUtil.create(RTMBlock.markerSwitch, 16, 4), new Object[]{
                "GGGGG", "G  DG", "G D G", "GD  G", "GGGGG",
                Character.valueOf('D'), dyeBlue,
                Character.valueOf('G'), Blocks.GLASS}).setRegistryName(new ResourceLocation(RTMCore.MODID, "rail_marker2_switch"));

        RecipeManager.addRecipe(ItemUtil.create(RTMBlock.signalConverter, 1, 0), new Object[]{
                "SSSSS", "SWWWS", "SRIRS", "SWWWS", "SSSSS",
                Character.valueOf('R'), Items.REDSTONE,
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('W'), wire,
                Character.valueOf('I'), shaft}).setRegistryName(new ResourceLocation(RTMCore.MODID, "signal_converter_s"));
        RecipeManager.addRecipe(ItemUtil.create(RTMBlock.signalConverter, 1, 1), new Object[]{
                "SSSSS", "SWWWS", "SRIRS", "SWWWS", "SSSSS",
                Character.valueOf('R'), Blocks.REDSTONE_TORCH,
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('W'), wire,
                Character.valueOf('I'), shaft}).setRegistryName(new ResourceLocation(RTMCore.MODID, "signal_converter_rs"));
        RecipeManager.addRecipe(ItemUtil.create(RTMBlock.signalConverter, 1, 2), new Object[]{
                "SSSSS", "SWIWS", "SWIWS", "SWIWS", "SSSSS",
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('W'), wire,
                Character.valueOf('I'), shaft}).setRegistryName(new ResourceLocation(RTMCore.MODID, "signal_converter_increment"));
        RecipeManager.addRecipe(ItemUtil.create(RTMBlock.signalConverter, 1, 3), new Object[]{
                "SSSSS", "SWWWS", "SIIIS", "SWWWS", "SSSSS",
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('W'), wire,
                Character.valueOf('I'), shaft}).setRegistryName(new ResourceLocation(RTMCore.MODID, "signal_converter_decrement"));


        RecipeManager.addRecipe(ItemUtil.create(RTMItem.bogie, 1, 0), new Object[]{
                " W W ", "PPPPP", " S S ", "PPPPP", " W W ",
                Character.valueOf('W'), ItemUtil.create(RTMItem.material, 1, MaterialType.WHEEL.getId()),
                Character.valueOf('P'), sheetSteel,
                Character.valueOf('S'), shaft}).setRegistryName(new ResourceLocation(RTMCore.MODID, "bogie"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.installedObject, 6, 0), new Object[]{
                "GGG", "ILI", "GGG",
                Character.valueOf('I'), Items.IRON_INGOT,
                Character.valueOf('L'), Items.GLOWSTONE_DUST,
                Character.valueOf('G'), Blocks.GLASS_PANE}).setRegistryName(new ResourceLocation(RTMCore.MODID, "fruorescent"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.installedObject, 2, IstlObjType.INSULATOR.id), new Object[]{
                "   ", " R ", " I ",
                Character.valueOf('R'), SANDSTONE_ORE,
                Character.valueOf('I'), ingotSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "insulator"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.installedObject, 2, IstlObjType.CONNECTOR_IN.id), new Object[]{
                "   ", " RD", " I ",
                Character.valueOf('R'), SANDSTONE_ORE,
                Character.valueOf('D'), DYE_BLUE,
                Character.valueOf('I'), ingotSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "connector_in"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.installedObject, 2, IstlObjType.CONNECTOR_OUT.id), new Object[]{
                "   ", " RD", " I ",
                Character.valueOf('R'), SANDSTONE_ORE,
                Character.valueOf('D'), dyeRed,
                Character.valueOf('I'), ingotSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "conector_out"));

        RecipeManager.addRecipe(ItemUtil.create(RTMItem.installedObject, 6, IstlObjType.LINEPOLE.id), new Object[]{
                "ISI", "ISI", " S ",
                Character.valueOf('S'), STONE_ANY,
                Character.valueOf('I'), ingotSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "wire_pillor"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.installedObject, 1, 5), new Object[]{
                " YIY ", " RIR ", " BIB ", "  I  ", "  I  ",
                Character.valueOf('R'), Items.REDSTONE,
                Character.valueOf('Y'), dyeYellow,
                Character.valueOf('B'), DYE_BLACK,
                Character.valueOf('I'), ingotSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "crossing_gate"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.installedObject, 3, IstlObjType.ATC.id), new Object[]{
                "   ", "PPP", "IRI",
                Character.valueOf('R'), Blocks.REDSTONE_TORCH,
                Character.valueOf('P'), Blocks.STONE_PRESSURE_PLATE,
                Character.valueOf('I'), ingotSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "atc"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.installedObject, 3, IstlObjType.TRAIN_DETECTOR.id), new Object[]{
                "   ", "PPP", "IRI",
                Character.valueOf('R'), Items.REDSTONE,
                Character.valueOf('P'), Blocks.STONE_PRESSURE_PLATE,
                Character.valueOf('I'), ingotSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "train_detector"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.installedObject, 2, 12), new Object[]{
                "SFS", "SRS", "SRS",
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('F'), ingotSteel,
                Character.valueOf('R'), Items.REDSTONE}).setRegistryName(new ResourceLocation(RTMCore.MODID, "turnstile"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.installedObject, 1, 13), new Object[]{
                "ISI", "I I", "I I",
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('I'), shaft}).setRegistryName(new ResourceLocation(RTMCore.MODID, "bumping_post"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.installedObject, 1, IstlObjType.POINT.id), new Object[]{
                "     ", "  M  ", "IISI ", "  S  ", "IISI ",
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('I'), shaft,
                Character.valueOf('M'), Blocks.LEVER}).setRegistryName(new ResourceLocation(RTMCore.MODID, "point"));

        RecipeManager.addRecipe(ItemUtil.create(RTMItem.installedObject, 2, IstlObjType.SIGNAL.id), new Object[]{
                "IGI", "IYI", "IRI", "IYI", "IGI",
                Character.valueOf('R'), dyeRed,
                Character.valueOf('Y'), dyeYellow,
                Character.valueOf('G'), new ItemStack(Items.GREEN_DYE),
                Character.valueOf('I'), sheetSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "signal"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.material, 3, 0), new Object[]{
                "I  ", "I  ", "I  ",
                Character.valueOf('I'), ingotSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "shaft"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.material, 4, 1), new Object[]{
                " III ", "IIIII", "II II", "IIIII", " III ",
                Character.valueOf('I'), ingotSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "sheel"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.material, 2, 2), new Object[]{
                "SSSSS", "SPPRS", "SFFAA", "SPPRS", "SSSSS",
                Character.valueOf('R'), Items.REDSTONE,
                Character.valueOf('P'), Blocks.PISTON,
                Character.valueOf('A'), shaft,
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('F'), Blocks.FURNACE}).setRegistryName(new ResourceLocation(RTMCore.MODID, "engine"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.material, 2, 3), new Object[]{
                "SSSSS", "SWWRS", "SIIAA", "SWWRS", "SSSSS",
                Character.valueOf('I'), ingotSteel,
                Character.valueOf('W'), wire,
                Character.valueOf('R'), Items.REDSTONE,
                Character.valueOf('A'), shaft,
                Character.valueOf('S'), sheetSteel,}).setRegistryName(new ResourceLocation(RTMCore.MODID, "motor"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.itemWire, 5, 0), new Object[]{
                "     ", "RRRRR", "IIIII", "RRRRR", "     ",
                Character.valueOf('R'), Items.REDSTONE,
                Character.valueOf('I'), ingotSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "wire"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.itemLargeRail, 1, 5), new Object[]{
                "WIWIW", " I I ", "WIWIW", " I I ", "WIWIW",
                Character.valueOf('I'), ingotSteel,
                Character.valueOf('W'), PLANKS_ORE}).setRegistryName(new ResourceLocation(RTMCore.MODID, "rail"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.material, 5, 8), new Object[]{
                "     ", "     ", "     ", "     ", "IIIII",
                Character.valueOf('I'), ingotSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "steel_slab"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.crowbar, 1, 0), new Object[]{
                " II  ", "  I  ", "  I  ", "  I  ", "  I  ",
                Character.valueOf('I'), ingotSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "crowbar"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.wrench, 1, 0), new Object[]{
                " I I ", " III ", "  I  ", "  I  ", "  I  ",
                Character.valueOf('I'), ingotSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "wrench"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.itemtrain, 1, 0), new Object[]{
                "FGFGF", "BE EB", "FGFGF",
                Character.valueOf('F'), Blocks.IRON_BLOCK,
                Character.valueOf('G'), Blocks.GLASS,
                Character.valueOf('B'), ItemUtil.create(RTMItem.bogie, 1, 0),
                Character.valueOf('E'), ItemUtil.create(RTMItem.material, 1, 2)}).setRegistryName(new ResourceLocation(RTMCore.MODID, "diesel_car"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.itemtrain, 1, 1), new Object[]{
                "FGFGF", "BE EB", "FGFGF",
                Character.valueOf('F'), Blocks.IRON_BLOCK,
                Character.valueOf('G'), Blocks.GLASS,
                Character.valueOf('B'), ItemUtil.create(RTMItem.bogie, 1, 0),
                Character.valueOf('E'), motor}).setRegistryName(new ResourceLocation(RTMCore.MODID, "electric_car"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.itemtrain, 1, 2), new Object[]{
                "FGFGF", "BE EB", "FGFGF",
                Character.valueOf('F'), Blocks.IRON_BLOCK,
                Character.valueOf('G'), Blocks.GLASS,
                Character.valueOf('B'), ItemUtil.create(RTMItem.bogie, 1, 0),
                Character.valueOf('E'), shaft}).setRegistryName(new ResourceLocation(RTMCore.MODID, "freight_car"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.itemMotorman, 1, 0), new Object[]{
                "  W  ", "IIIII", "  I  ", " I I ", " I I ",
                Character.valueOf('W'), new ItemStack(Items.WITHER_SKELETON_SKULL),
                Character.valueOf('I'), ingotSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "motorman"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.itemCargo, 1, 0), new Object[]{
                "SSSSS", "S   S", "S   S", "S   S", "IIIII",
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('I'), ingotSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "container"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.itemCargo, 1, 1), new Object[]{
                "SSSSS", "    S", "SSSSS", " III ", " III ",
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('I'), ingotSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "artillery"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.installedObject, 2, IstlObjType.RAILLOAD_SIGN.id), new Object[]{
                "   ", " S ", " I ",
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('I'), ingotSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "rail_road_sign"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.ticket, 9, 1), new Object[]{
                "   ", "OBO", "PPP",
                Character.valueOf('O'), new ItemStack(Items.ORANGE_DYE),
                Character.valueOf('B'), DYE_BLACK,
                Character.valueOf('P'), Items.PAPER}).setRegistryName(new ResourceLocation(RTMCore.MODID, "ticket"));
        RecipeManager.addRecipe(new ItemStack(RTMItem.iron_hacksaw), new Object[]{
                "   ", "IIS", "II ",
                Character.valueOf('S'), Items.STICK,
                Character.valueOf('I'), Items.IRON_INGOT}).setRegistryName(new ResourceLocation(RTMCore.MODID, "iron_hacksaw"));
        RecipeManager.addRecipe(new ItemStack(RTMItem.paddle), new Object[]{
                " II", " II", "I  ",
                Character.valueOf('I'), Items.IRON_INGOT}).setRegistryName(new ResourceLocation(RTMCore.MODID, "paddle"));
        RecipeManager.addRecipe(new ItemStack(RTMItem.bellows), new Object[]{
                "SL ", " LG", "SL ",
                Character.valueOf('S'), Items.STICK,
                Character.valueOf('L'), Items.LEATHER,
                Character.valueOf('G'), Items.GOLD_INGOT}).setRegistryName(new ResourceLocation(RTMCore.MODID, "bellows"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.installedObject, 4, IstlObjType.PIPE.id), new Object[]{
                "SSSSS", "S   S", "S   S", "S   S", "SSSSS",
                Character.valueOf('S'), sheetSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "pipe"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.installedObject, 2, 17), new Object[]{
                "     ", "SSSSS", "SFFFS", "SFFFS", "SSSSS",
                Character.valueOf('F'), ItemUtil.create(RTMItem.installedObject, 1, 0),
                Character.valueOf('S'), sheetSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "signboard"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.mirror, 9, 0), new Object[]{
                "GGGGG", "GSSSG", "GSSSG", "GSSSG", "GGGGG",
                Character.valueOf('G'), GLASS_PANE_ORE,
                Character.valueOf('S'), sheetSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "mirror"));
        for (int i = 1; i < 16; i += 2) {
            int meta = 20 + i;
            String s0 = i == 1 ? " M   " : (i == 3 ? " MM  " : " MMM ");
            String s1 = i <= 5 ? "  G  " : (i <= 13 ? "  GM " : " MGM ");
            String s2 = i <= 7 ? "     " : (i == 9 ? "   M " : (i == 11 ? "  MM " : " MMM "));
            RecipeManager.addRecipe(ItemUtil.create(RTMItem.mirror, 1, meta), new Object[]{
                    "     ", s0, s1, s2, "     ",
                    Character.valueOf('M'), ItemUtil.create(RTMItem.mirror, 1, 0),
                    Character.valueOf('G'), GLASS_ORE}).setRegistryName(new ResourceLocation(RTMCore.MODID, "mirror_" + i));
        }
        RecipeManager.addRecipe(ItemUtil.create(RTMBlock.movingMachine, 1, 0), new Object[]{
                "SSS", "SMS", "SSS",
                Character.valueOf('S'), RTMBlock.steelMaterial,
                Character.valueOf('M'), motor}).setRegistryName(new ResourceLocation(RTMCore.MODID, "moving_machine"));

        RecipeManager.addRecipe(ItemUtil.create(RTMItem.bullet, 3, 1), new Object[]{
                "  S  ", " STS ", "SSTSS", "SSTSS", "SSSSS",
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('T'), Blocks.TNT}).setRegistryName(new ResourceLocation(RTMCore.MODID, "bullet_1"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.bullet, 64, 5), new Object[]{
                " S   ", "SSS  ", "SSS  ", "     ", "     ",
                Character.valueOf('S'), sheetSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "bullet_2"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.bullet, 64, 13), new Object[]{
                " S   ", "SSS  ", "SSS  ", "SSS  ", "     ",
                Character.valueOf('S'), sheetSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "bullet_3"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.bullet, 64, 17), new Object[]{
                " S   ", "SSS  ", "SSS  ", "SSS  ", "SSS  ",
                Character.valueOf('S'), sheetSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "bullet_4"));

        RecipeManager.addRecipe(ItemUtil.create(RTMItem.bullet, 5, 2), new Object[]{
                "S   S", "S   S", "S   S", "S   S", "SSISS",
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('I'), ingotSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "case_1"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.bullet, 64, 6), new Object[]{
                "S S  ", "S S  ", "SSS  ", "     ", "     ",
                Character.valueOf('S'), sheetSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "case_2"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.bullet, 64, 14), new Object[]{
                "S S  ", "S S  ", "S S  ", "SSS  ", "     ",
                Character.valueOf('S'), sheetSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "case_3"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.bullet, 64, 18), new Object[]{
                "S S  ", "S S  ", "S S  ", "S S  ", "SSS  ",
                Character.valueOf('S'), sheetSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "case_4"));

        for (int i = 0; i < BulletType.values().length; ++i) {
            if (i == 2) {
                continue;
            }
            int i0 = i * 4;
            if (i == 0) {
                RecipeManager.addRecipe(ItemUtil.create(RTMItem.bullet, 1, i0), new Object[]{
                        " B   ", " T   ", " C   ", "     ", "     ",
                        Character.valueOf('B'), ItemUtil.create(RTMItem.bullet, 1, i0 + 1),
                        Character.valueOf('C'), ItemUtil.create(RTMItem.bullet, 1, i0 + 2),
                        Character.valueOf('T'), Blocks.TNT}).setRegistryName(new ResourceLocation(RTMCore.MODID, "ammo_1"));
            } else if (i == 3) {
                RecipeManager.addRecipe(ItemUtil.create(RTMItem.bullet, 1, i0), new Object[]{
                        " B   ", " PP  ", " C   ", "     ", "     ",
                        Character.valueOf('B'), ItemUtil.create(RTMItem.bullet, 1, i0 + 1),
                        Character.valueOf('C'), ItemUtil.create(RTMItem.bullet, 1, i0 + 2),
                        Character.valueOf('P'), gunpowder}).setRegistryName(new ResourceLocation(RTMCore.MODID, "ammo_2"));
            } else if (i == 4) {
                RecipeManager.addRecipe(ItemUtil.create(RTMItem.bullet, 1, i0), new Object[]{
                        " B   ", "PPP  ", " C   ", "     ", "     ",
                        Character.valueOf('B'), ItemUtil.create(RTMItem.bullet, 1, i0 + 1),
                        Character.valueOf('C'), ItemUtil.create(RTMItem.bullet, 1, i0 + 2),
                        Character.valueOf('P'), gunpowder}).setRegistryName(new ResourceLocation(RTMCore.MODID, "ammo_3"));
            } else if (i == 5) {
                ;
            } else {
                RecipeManager.addRecipe(ItemUtil.create(RTMItem.bullet, 1, i0), new Object[]{
                        " B   ", " P   ", " C   ", "     ", "     ",
                        Character.valueOf('B'), ItemUtil.create(RTMItem.bullet, 1, i0 + 1),
                        Character.valueOf('C'), ItemUtil.create(RTMItem.bullet, 1, i0 + 2),
                        Character.valueOf('P'), gunpowder}).setRegistryName(new ResourceLocation(RTMCore.MODID, "ammo_4"));
            }
        }

        RecipeManager.addRecipe(ItemUtil.create(RTMItem.magazine_handgun, 3, GunType.handgun.maxSize), new Object[]{
                "S S  ", "S S  ", "SIS  ", "     ", "     ",
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('I'), ingotSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "magazine_handgun"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.magazine_rifle, 3, GunType.rifle.maxSize), new Object[]{
                "  S  ", "  S  ", "  S  ", "     ", "     ",
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('I'), ingotSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "magazine_rifle"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.magazine_alr, 3, GunType.autoloading_rifle.maxSize), new Object[]{
                " S  S", " S  S", " S  S", " SIIS", "     ",
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('I'), ingotSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "magazine_autoloading_rifle"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.magazine_sr, 3, GunType.sniper_rifle.maxSize), new Object[]{
                " S  S", " S  S", " SIIS", "     ", "     ",
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('I'), ingotSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "magazine_sniper_rifle"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.magazine_smg, 3, GunType.smg.maxSize), new Object[]{
                " S S ", " S S ", " S S ", " SIS ", "     ",
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('I'), ingotSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "magazine_smg"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.magazine_amr, 3, GunType.amr.maxSize), new Object[]{
                "S   S", "S   S", "SIIIS", "     ", "     ",
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('I'), ingotSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "magazine_amr"));

        RecipeManager.addRecipe(ItemUtil.create(RTMItem.handgun, 1, 0), new Object[]{
                "SSS  ", "  M  ", "     ", "     ", "     ",
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('M'), ItemUtil.create(RTMItem.magazine_handgun, 1, 0)}).setRegistryName(new ResourceLocation(RTMCore.MODID, "handgun"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.rifle, 1, 0), new Object[]{
                "SSSM ", "   WW", "     ", "     ", "     ",
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('W'), PLANKS_ORE,
                Character.valueOf('M'), ItemUtil.create(RTMItem.magazine_rifle, 1, 0)}).setRegistryName(new ResourceLocation(RTMCore.MODID, "rifle"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.autoloading_rifle, 1, 0), new Object[]{
                "SSSS ", " M II", "     ", "     ", "     ",
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('I'), ingotSteel,
                Character.valueOf('M'), ItemUtil.create(RTMItem.magazine_alr, 1, 0)}).setRegistryName(new ResourceLocation(RTMCore.MODID, "autoloading_rifle"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.sniper_rifle, 1, 0), new Object[]{
                " SS  ", "SSSS ", " M II", "     ", "     ",
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('I'), ingotSteel,
                Character.valueOf('M'), ItemUtil.create(RTMItem.magazine_sr, 1, 0)}).setRegistryName(new ResourceLocation(RTMCore.MODID, "sniper_rifle"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.smg, 1, 0), new Object[]{
                "SSSS ", " M II", "     ", "     ", "     ",
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('I'), ingotSteel,
                Character.valueOf('M'), ItemUtil.create(RTMItem.magazine_smg, 1, 0)}).setRegistryName(new ResourceLocation(RTMCore.MODID, "smg"));
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.amr, 1, 0), new Object[]{
                " SS  ", "SSSS ", " M II", "     ", "     ",
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('I'), ingotSteel,
                Character.valueOf('M'), ItemUtil.create(RTMItem.magazine_amr, 1, 0)}).setRegistryName(new ResourceLocation(RTMCore.MODID, "amr"));

        // 1.12 named the handgun / rifle / smg / amr refill recipes like the magazine crafting recipes above, so the
        // registry override left those four magazines refillable but not craftable. User decision (2026-11-13): own ids
        // (*_refill) so both work; alr / sr keep their 1.12 ids (no clash).
        RecipeManager.INSTANCE.addRecipeToManager(new RepairRecipe(RTMItem.magazine_handgun, ItemUtil.create(RTMItem.bullet, 1, 4)).setRegistryName(new ResourceLocation("rtm:magazine_handgun_refill")));
        RecipeManager.INSTANCE.addRecipeToManager(new RepairRecipe(RTMItem.magazine_rifle, ItemUtil.create(RTMItem.bullet, 1, 12)).setRegistryName(new ResourceLocation("rtm:magazine_rifle_refill")));
        RecipeManager.INSTANCE.addRecipeToManager(new RepairRecipe(RTMItem.magazine_alr, ItemUtil.create(RTMItem.bullet, 1, 12)).setRegistryName(new ResourceLocation("rtm:magazine_alr")));
        RecipeManager.INSTANCE.addRecipeToManager(new RepairRecipe(RTMItem.magazine_sr, ItemUtil.create(RTMItem.bullet, 1, 12)).setRegistryName(new ResourceLocation("rtm:magazine_sr")));
        RecipeManager.INSTANCE.addRecipeToManager(new RepairRecipe(RTMItem.magazine_smg, ItemUtil.create(RTMItem.bullet, 1, 4)).setRegistryName(new ResourceLocation("rtm:magazine_smg_refill")));
        RecipeManager.INSTANCE.addRecipeToManager(new RepairRecipe(RTMItem.magazine_amr, ItemUtil.create(RTMItem.bullet, 1, 16)).setRegistryName(new ResourceLocation("rtm:magazine_amr_refill")));

        RecipeManager.addRecipe(ItemUtil.create(RTMItem.material, 64, 4), new Object[]{
                "RG   ", "GG   ", "     ", "     ", "     ",
                Character.valueOf('R'), new ItemStack(Items.REDSTONE),
                Character.valueOf('G'), new ItemStack(Items.GUNPOWDER)}).setRegistryName(new ResourceLocation(RTMCore.MODID, "gun_powder"));

        addPortRecipes(sheetSteel, ingotSteel, shaft);

        // 1.12 GameRegistry.addSmelting(coal meta 0 -> coke, 0.25 xp): data/rtm/recipes/coke.json (1.20 smelting recipes are data)
    }

    /**
     * port: recipes that 1.12 did not have (user request 2026-11-13; these items were creative-only). Own ids under
     * "rtm:port_*"; vehicles are 5x5 (RTM workbench only), the tools fit 3x3 (crafting table and RTM workbench).
     * A crafted vehicle is the creative-tab stack (metadata = VehicleType id, no State tag): ItemWithModel gives it the
     * type's default model on first use, as for the creative item. Sheet = steel sheet (material 8), engine =
     * material 2 (diesel engine), wheel = material 1.
     */
    private static void addPortRecipes(ItemStack sheetSteel, LegacyIngredient ingotSteel, ItemStack shaft) {
        ItemStack engine = ItemUtil.create(RTMItem.material, 1, MaterialType.DE.getId());
        ItemStack wheel = ItemUtil.create(RTMItem.material, 1, MaterialType.WHEEL.getId());
        // car: 8 sheets, 1 glass pane, 1 engine, 2 wheels
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.itemVehicle, 1, VehicleType.CAR.id), new Object[]{
                " SGS ", "SSESS", "WS SW", "     ", "     ",
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('G'), Blocks.GLASS_PANE,
                Character.valueOf('E'), engine,
                Character.valueOf('W'), wheel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "port_vehicle_car"));
        // ship: 10 sheets, 1 glass pane, 1 engine
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.itemVehicle, 1, VehicleType.SHIP.id), new Object[]{
                "  G  ", "S E S", "SSSSS", " SSS ", "     ",
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('G'), Blocks.GLASS_PANE,
                Character.valueOf('E'), engine}).setRegistryName(new ResourceLocation(RTMCore.MODID, "port_vehicle_ship"));
        // plane: 8 sheets, 1 glass pane, 1 engine, 2 wheels
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.itemVehicle, 1, VehicleType.PLANE.id), new Object[]{
                "  G  ", "SSESS", "  S  ", " SSS ", " W W ",
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('G'), Blocks.GLASS_PANE,
                Character.valueOf('E'), engine,
                Character.valueOf('W'), wheel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "port_vehicle_plane"));
        // trolley (on vanilla rails): 5 sheets, 2 steel ingots, 1 shaft, 2 wheels
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.itemVehicle, 1, VehicleType.TROLLEY.id), new Object[]{
                "I   I", "SSSSS", "W A W", "     ", "     ",
                Character.valueOf('I'), ingotSteel,
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('A'), shaft,
                Character.valueOf('W'), wheel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "port_vehicle_trolley"));
        // lift (cage for the pulley mechanism): 14 sheets, 4 glass panes
        RecipeManager.addRecipe(ItemUtil.create(RTMItem.itemVehicle, 1, VehicleType.LIFT.id), new Object[]{
                "SSSSS", "SG GS", "SG GS", "SSSSS", "     ",
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('G'), Blocks.GLASS_PANE}).setRegistryName(new ResourceLocation(RTMCore.MODID, "port_vehicle_lift"));
        // camera: 7 sheets, 1 redstone, 1 glass
        RecipeManager.addRecipe(new ItemStack(RTMItem.camera), new Object[]{
                "SRS", "SGS", "SSS",
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('R'), Items.REDSTONE,
                Character.valueOf('G'), Blocks.GLASS}).setRegistryName(new ResourceLocation(RTMCore.MODID, "port_camera"));
        // paint tool (spray can): 1 steel ingot, 1 sheet, red / yellow / blue dye (lapis lazuli also accepted)
        RecipeManager.addRecipe(new ItemStack(RTMItem.paintTool), new Object[]{
                " I ", "RSY", " B ",
                Character.valueOf('I'), ingotSteel,
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('R'), new ItemStack(Items.RED_DYE),
                Character.valueOf('Y'), new ItemStack(Items.YELLOW_DYE),
                Character.valueOf('B'), DYE_BLUE}).setRegistryName(new ResourceLocation(RTMCore.MODID, "port_paint_tool"));
        // decoration block (a reusable placer, see ItemDecoration): 4 sheets, 4 stone (any 1.12 stone variant), 1 steel ingot
        RecipeManager.addRecipe(new ItemStack(RTMItem.decoration_block), new Object[]{
                "STS", "TIT", "STS",
                Character.valueOf('S'), sheetSteel,
                Character.valueOf('T'), STONE_ANY,
                Character.valueOf('I'), ingotSteel}).setRegistryName(new ResourceLocation(RTMCore.MODID, "port_decoration_block"));
    }
}