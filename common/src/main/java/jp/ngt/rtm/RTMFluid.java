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

import jp.ngt.ngtlib.block.BlockLiquidBase;
import tw.com.c_trec.rtmr.ngtlib.block.LegacyLiquidFluid;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.block.BlockFurnaceFire;
import jp.ngt.rtm.block.BlockMeltedMetal;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

/**
 * 1.12 RTMFluid (Forge FluidRegistry + BlockFluidClassic blocks).
 * <p>
 * port: the 1.12 {@code Fluid} objects become {@link LegacyLiquidFluid} (registered as 1.20 fluids with the same names,
 * {@code rtm:furnace_fire} ...); the blocks keep the 1.12 registry names and their ItemBlock (1.12 NGTRegHandler
 * registered one, no creative tab). Textures as in 1.12: still {@code rtm:blocks/<still>}, flowing
 * {@code rtm:blocks/<flow>} (see {@link #initClient}).
 */
public final class RTMFluid {
    public static LegacyLiquidFluid fluidFurnaceFire;
    public static LegacyLiquidFluid fluidExhaustGas;
    public static LegacyLiquidFluid fluidLiquefiedPigIron;
    public static LegacyLiquidFluid fluidLiquefiedSteel;
    public static LegacyLiquidFluid fluidSlag;

    public static BlockLiquidBase furnaceFire;
    public static BlockLiquidBase exhaustGas;
    public static BlockLiquidBase liquefiedPigIron;
    public static BlockLiquidBase liquefiedSteel;
    public static BlockLiquidBase slag;

    public static void init() {
        // Material: BlockFurnaceFire = RTMMaterial.melted, BlockMeltedMetal = Material.LAVA
        fluidFurnaceFire = registerFluid("furnace_fire", false);
        fluidExhaustGas = registerFluid("exhaust_gas", false);
        fluidLiquefiedPigIron = registerFluid("pig_iron_l", true);
        fluidLiquefiedSteel = registerFluid("steel_l", true);
        fluidSlag = registerFluid("slag", true);

        furnaceFire = NGTRegHandler.register(new BlockFurnaceFire(fluidFurnaceFire, true), "furnace_fire", "rtm:furnace_fire", null, RTMCore.MODID);
        exhaustGas = NGTRegHandler.register(new BlockFurnaceFire(fluidExhaustGas, false), "exhaust_gas", "rtm:exhaust_gas", null, RTMCore.MODID);
        liquefiedPigIron = NGTRegHandler.register(new BlockMeltedMetal(fluidLiquefiedPigIron), "pig_iron_l", "rtm:pig_iron_l", null, RTMCore.MODID);
        liquefiedSteel = NGTRegHandler.register(new BlockMeltedMetal(fluidLiquefiedSteel), "steel_l", "rtm:steel_l", null, RTMCore.MODID);
        slag = NGTRegHandler.register(new BlockMeltedMetal(fluidSlag), "slag", "rtm:slag", null, RTMCore.MODID);
    }

    public static LegacyLiquidFluid registerFluid(String name, boolean lavaMaterial) {
        LegacyLiquidFluid fluid = tw.com.c_trec.rtmr.platform.RtmRegistry.register(net.minecraft.core.registries.Registries.FLUID, new ResourceLocation(RTMCore.MODID, name), new LegacyLiquidFluid(name, lavaMaterial));
        // vanilla fills Fluid.FLUID_STATE_REGISTRY for its own fluids only (Fluids static init)
        for (FluidState state : fluid.getStateDefinition().getPossibleStates()) {
            if (Fluid.FLUID_STATE_REGISTRY.getId(state) < 0) {
                Fluid.FLUID_STATE_REGISTRY.add(state);
            }
        }
        return fluid;
    }

    /**
     * 1.12 initClient: Forge fluid models ("forge:fluid") with the textures of
     * {@code registerFluid(name, stillIcon, flowIcon)}: furnace_fire = blocks/furnace_fire + blocks/furnaceF_fire,
     * the others blocks/&lt;name&gt; for both. As in 1.12 the textures that AppleExtended does not ship
     * (furnaceF_fire, steel_l) are the missing texture.
     */
    @Environment(EnvType.CLIENT)
    public static void initClient() {
        tw.com.c_trec.rtmr.client.RTMWorldClient.initFluids();
    }
}
