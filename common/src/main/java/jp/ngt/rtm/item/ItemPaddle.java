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

package jp.ngt.rtm.item;

import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.item.ItemArgHolderBase.ItemArgHolder;
import jp.ngt.ngtlib.item.ItemCustom;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.rtm.entity.fluid.EntityFluid;
import jp.ngt.rtm.entity.fluid.FluidType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * 1.12: max stack 1, max damage ToolMaterial.IRON.getMaxUses() (250). Used on EntityFluid (pushPull / stir) and to
 * fire an artillery (EntityArtillery).
 * 1.12 bug kept: the furnace check message format "HeatSource:s%" (prints "s" and the heat source state is dropped).
 */
public final class ItemPaddle extends ItemCustom {
    /**
     * [[煙突始点],[煙突終点],[天井始点],[天井終点],[熱源始点],[熱源終点]]
     */
    private static final int[][][] FURNACE_PATTERN = {
            {{-3, 1, 0}, {-2, 1, 0}, {0, 1, 0}, {3, 1, 0}, {2, -1, 0}, {3, 0, 0}},
            {{2, 1, 0}, {3, 1, 0}, {-3, 1, 0}, {0, 1, 0}, {-3, -1, 0}, {-2, 0, 0}},
            {{0, 1, -3}, {0, 1, -2}, {0, 1, 0}, {0, 1, 3}, {0, -1, 2}, {0, 0, 3}},
            {{0, 1, 2}, {0, 1, 3}, {0, 1, -3}, {0, 1, 0}, {0, -1, -3}, {0, 0, -2}}
    };
    //▲▲□※□■■
    //▲▲□□□□□
    //※銑鉄、▲熱源、■煙突

    public ItemPaddle() {
        super(new Item.Properties().durability(250)); // 1.12 maxStackSize 1, setMaxDamage(ToolMaterial.IRON.getMaxUses())
    }

    @Override
    protected InteractionResultHolder<ItemStack> onItemRightClick(ItemArgHolder holder) {
        return holder.setItemStack(holder.getItemStack().copy()).success();//サバイバルで右クリック動作を強制させる
    }

    /** 1.12 canDestroyBlockInCreative false (survival players still break blocks, without drops: canHarvestBlock false) */
    @Override
    public boolean canAttackBlock(BlockState state, Level world, BlockPos pos, Player player) {
        return !player.getAbilities().instabuild;
    }

    // 1.12 canHarvestBlock false: Item#isCorrectToolForDrops default (false)

    private static boolean stir(Player player, EntityFluid fluid) {
        BlockPos pos = fluid.blockPosition();
        float temp = checkFurnaceEnv(fluid.level(), player, pos.getX(), pos.getY(), pos.getZ());
        if (temp > 0.0F) {
            if (temp > fluid.getTemperature()) {
                fluid.setTemperture(temp);
            }

            if (temp >= FluidType.STEEL.meltingPoint && !tw.com.c_trec.rtmr.api.RtmSteelmaking.isEnabled()) {
                // port addition (RtmSteelmaking): an add-on replaced RTM's steelmaking
                NGTLog.sendChatMessage(player, "message.rtm.steelmaking_disabled", tw.com.c_trec.rtmr.api.RtmSteelmaking.disabledBy());
                return false;
            }
            if (temp >= FluidType.STEEL.meltingPoint) {
                if (player.level().random.nextInt(4) == 0) {
                    NGTLog.sendChatMessage(player, "message.paddle.get_steel");
                    fluid.setFluidType(FluidType.STEEL);
                    return true;
                }
            } else {
                // port: 1.20 translatable messages only take %s; 1.12 used "Low temperature (%5.1f)"
                NGTLog.sendChatMessage(player, "message.rtm.paddle.low_temperature", String.format("%.1f", temp));
            }
        }
        //NGTLog.sendChatMessage(player, "message.paddle.incorrect_design", new Object[]{});
        return false;
    }

    /**
     * 炉が規定構造にマッチしているか
     */
    private static float checkFurnaceEnv(Level world, Player player, int x, int y, int z) {
        float temp = 0.0F;
        int chimney = -1;
        int ceiling = -1;
        int coke = -1;
        int heatSource = -1;
        for (int i = 0; i < FURNACE_PATTERN.length; ++i) {
            boolean fChimney = checkChimney(world, x, y, z, FURNACE_PATTERN[i][0], FURNACE_PATTERN[i][1]);
            chimney = (chimney == 1) ? chimney : (fChimney ? 1 : 0);
            if (fChimney) {
                boolean fCeiling = checkCeiling(world, x, y, z, FURNACE_PATTERN[i][2], FURNACE_PATTERN[i][3]);
                ceiling = (ceiling == 1) ? ceiling : (fCeiling ? 1 : 0);
                if (fCeiling) {
                    boolean fCoke = checkCokeNotAdjacent(world, x, y, z);
                    coke = (coke == 1) ? coke : (fCoke ? 1 : 0);
                    if (fCoke) {
                        float tempNew = checkHeatSource(world, x, y, z, FURNACE_PATTERN[i][4], FURNACE_PATTERN[i][5]);
                        boolean fHeatSource = tempNew > 0;
                        heatSource = (heatSource == 1) ? heatSource : (fHeatSource ? 1 : 0);
                        if (fHeatSource) {
                            if (tempNew > temp) {
                                temp = tempNew;
                            }
                        }
                    }
                }
            }
        }

        // port: 1.12 "Chimney:%s, Ceiling:%s, Coke:%s, HeatSource:s%" (the "s%" typo made the whole line print raw); localized
        NGTLog.sendChatMessage(player, "message.rtm.paddle.status",
                getMessage(chimney), getMessage(ceiling), getMessage(coke), getMessage(heatSource));
        return temp;
    }

    private static String getMessage(int state) {
        return state == 1 ? "OK" : (state == 0 ? "NG" : "-");
    }

    /**
     * port (guide book self test): the block part of the furnace check for a pig iron cell at x, y, z: some direction
     * has its chimney open to the sky and its whole ceiling covered (the coke heat source is checked when stirring).
     * @return the FURNACE_PATTERN index, -1 if none
     */
    public static int matchingFurnaceDirection(Level world, int x, int y, int z) {
        for (int i = 0; i < FURNACE_PATTERN.length; ++i) {
            if (checkChimney(world, x, y, z, FURNACE_PATTERN[i][0], FURNACE_PATTERN[i][1])
                    && checkCeiling(world, x, y, z, FURNACE_PATTERN[i][2], FURNACE_PATTERN[i][3])) {
                return i;
            }
        }
        return -1;
    }

    /**
     * コークスに接していないか
     */
    private static boolean checkCokeNotAdjacent(Level world, int x, int y, int z) {
        List<EntityFluid> list = world.getEntitiesOfClass(EntityFluid.class,
                new AABB(x, y, z, x + 1, y + 1, z + 1));
        for (EntityFluid fluid : list) {
            if (fluid.getFluidType() == FluidType.COKE) {
                return false;
            }
        }
        return true;
    }

    /**
     * いずれか1地点が空に面しているか
     */
    private static boolean checkChimney(Level world, int x, int y, int z, int[] start, int[] end) {
        boolean flag = false;
        for (int i = start[0]; i <= end[0]; ++i) {
            for (int j = start[1]; j <= end[1]; ++j) {
                for (int k = start[2]; k <= end[2]; ++k) {
                    flag |= world.canSeeSky(new BlockPos(x + i, y + j, z + k));
                }
            }
        }
        return flag;
    }

    /**
     * すべての地点が空に面していないか
     */
    private static boolean checkCeiling(Level world, int x, int y, int z, int[] start, int[] end) {
        for (int i = start[0]; i <= end[0]; ++i) {
            for (int j = start[1]; j <= end[1]; ++j) {
                for (int k = start[2]; k <= end[2]; ++k) {
                    if (world.canSeeSky(new BlockPos(x + i, y + j, z + k))) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /**
     * 熱源の温度の平均値、ない場合は0.0
     */
    private static float checkHeatSource(Level world, int x, int y, int z, int[] start, int[] end) {
        List<EntityFluid> list = world.getEntitiesOfClass(EntityFluid.class,
                new AABB(x + start[0], y + start[1], z + start[2], x + end[0] + 1, y + end[1] + 1, z + end[2] + 1));
        double sum = 0.0D;
        int count = 0;
        for (EntityFluid fluid : list) {
            if (fluid.getFluidType() == FluidType.COKE) {
                sum += fluid.getTemperature();
                ++count;
            }
        }
        return count > 0 ? (float) (sum / (double) count) : 0.0F;
    }

    /**
     * @param dir +1で押す、-1で引く
     *
     */
    public static void pushPull(Player player, EntityFluid fluid, float dir) {
        if (fluid.getFluidType() == FluidType.PIG_IRON) {
            if (stir(player, fluid)) {
                return;
            }
        }
        double x = fluid.getX() - player.getX();
        double z = fluid.getZ() - player.getZ();
        double len = NGTMath.firstSqrt(x * x + z * z);
        float f0 = dir * 0.1F;
        fluid.setDeltaMovement(fluid.getDeltaMovement().add((x / len) * f0, 0.0D, (z / len) * f0));
    }
}
