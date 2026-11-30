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

package jp.ngt.rtm;

import jp.ngt.ngtlib.item.craft.RecipeManager;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * port (item flattening step 7, docs/ItemFlattening.md): RTM's recipes are data pack JSON in
 * {@code data/rtm/recipes/<id>.json} (types {@code rtm:shaped55} / {@code rtm:repair}, same ids as the 1.12 code
 * recipes), exported once from the code recipes this class used to register and checked cell by cell against them.
 * 1.12 ingredients in 1.20 terms, as written there:
 * <ul>
 *   <li>Plain items map 1:1; a 1.12 Block ingredient (any meta) = its item; a flattened RTM item = its kind item.</li>
 *   <li>Steel ingot: {@code [rtm:ingot_steel, #rtm:steel_ingots]} (user decision 2026-11-14: other mods' steel too).</li>
 *   <li>Stone / dirt / sandstone (any meta) and the ore names blockGlass / paneGlass: explicit item
 *       lists of the 1.12 set (the vanilla tags have more members); planks (plankWood) = #minecraft:planks.</li>
 *   <li>Dyes: ink sac or black dye, lapis lazuli or blue dye; red / green / yellow / orange dye items (user decision 2026-11-13).</li>
 *   <li>Full magazines (gun recipes): {@code "damage": 0}; magazine / ticket results carry their Damage as result NBT.</li>
 * </ul>
 * Fixed while exporting (user decision 2026-11-23): rtm_work_bench used the undefined symbol I (1.12: empty, one crafting
 * table made a workbench) = steel ingot; the 9mm ammo recipe (1.12 id ammo_4, overridden by the rocket recipe) is
 * ammo_handgun_9mm; magazine_rifle's unused key and the rail result's meta 5 are gone.
 * <p>{@link RecipeManager#addRecipe} stays for other mods (their recipes are added after each data pack load).
 * 1.12 GameRegistry.addSmelting(coal -> coke) is data/rtm/recipes/coke.json.
 */
public final class RTMRecipe {
    /** the 1.12 registration order: the order of the workbench recipe page's item list (ContainerRecipe) */
    private static final String ORDER = "rtm_work_bench,rail_work_bench,fire_brick,hot_stove_brick,slot,steel_material,framework,"
            + "scaffold,scaffold_stairs,iron_pillor,rail_marker,rail_marker2,rail_marker_switch,rail_marker2_switch,signal_converter_s,"
            + "signal_converter_rs,signal_converter_increment,signal_converter_decrement,bogie,fruorescent,insulator,connector_in,"
            + "conector_out,wire_pillor,crossing_gate,atc,train_detector,turnstile,bumping_post,point,signal,shaft,sheel,engine,motor,"
            + "wire,rail,steel_slab,crowbar,wrench,diesel_car,electric_car,freight_car,motorman,container,artillery,rail_road_sign,"
            + "ticket,iron_hacksaw,paddle,bellows,pipe,signboard,"
            + "moving_machine,bullet_1,bullet_2,bullet_3,bullet_4,case_1,case_2,case_3,case_4,ammo_1,"
            + "ammo_handgun_9mm,ammo_2,ammo_3,ammo_4,magazine_handgun,magazine_rifle,magazine_autoloading_rifle,magazine_sniper_rifle,"
            + "magazine_smg,magazine_amr,handgun,rifle,autoloading_rifle,sniper_rifle,smg,amr,magazine_handgun_refill,"
            + "magazine_rifle_refill,magazine_alr,magazine_sr,magazine_smg_refill,magazine_amr_refill,gun_powder,port_vehicle_car,"
            + "port_vehicle_ship,port_vehicle_plane,port_vehicle_trolley,port_vehicle_lift,port_camera,port_paint_tool,"
            + "port_decoration_block";

    private RTMRecipe() {
    }

    public static void init() {
        // 1.12 RecipeSorter.register("rtm:shaped55" / "rtm:repair"): the serializer ids (RecipeManager.registerSerializers)
        RecipeManager.registerSerializers();
        List<ResourceLocation> order = new ArrayList<>();
        for (String id : ORDER.split(",")) {
            order.add(new ResourceLocation(RTMCore.MODID, id));
        }
        RecipeManager.INSTANCE.setListOrder(order);
    }
}
