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

package jp.ngt.rtm.gui;

import tw.com.c_trec.rtmr.gui.RTMGuiHandlerClient;

import jp.ngt.rtm.RTMCore;
import tw.com.c_trec.rtmr.compat.gui.IGuiHandler;
import jp.ngt.rtm.entity.train.EntityFreightCar;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * 1.12 RTMGuiHandler. port: the client elements are created by {@link RTMGuiHandlerClient} (client-only class, so a
 * dedicated server never loads GUI classes); ids and branches are the 1.12 ones.
 */
public class RTMGuiHandler implements IGuiHandler {
    @Override
    public Object getServerGuiElement(int ID, Player player, Level world, int x, int y, int z) {
        if (ID == RTMCore.guiIdFreightCar) {
            Entity entity = world.getEntity(x);
            if (entity instanceof EntityFreightCar) {
                return new ContainerFreightCar(player, (EntityFreightCar) entity);
            }
        } else if (ID == RTMCore.guiIdItemContainer) {
            Entity entity = world.getEntity(x);
            if (entity instanceof jp.ngt.rtm.entity.train.parts.EntityContainer) {
                return new ContainerItemContainer(player, (jp.ngt.rtm.entity.train.parts.EntityContainer) entity);
            }
        } else if (ID == RTMCore.guiIdTrainControlPanel) {
            Entity entity0 = world.getEntity(x);
            // KaizPatchX behavior (user decision 2026-11-11): the control panel is for trains only (K RTMGuiHandler:
            //  entity0 instanceof EntityTrainBase); AppleExtended accepted any EntityVehicleBase
            if (entity0 instanceof jp.ngt.rtm.entity.train.EntityTrainBase) {
                EntityVehicleBase vehicle = (EntityVehicleBase) entity0;
                if (vehicle.getFirstPassenger() instanceof Player) {
                    return new ContainerTrainControlPanel(vehicle, (Player) vehicle.getFirstPassenger());
                }
            }
        } else if (ID == RTMCore.guiIdTrainWorkBench) {
            jp.ngt.rtm.block.tileentity.TileEntityTrainWorkBench tile = (jp.ngt.rtm.block.tileentity.TileEntityTrainWorkBench) jp.ngt.ngtlib.block.BlockUtil.getTileEntity(world, x, y, z);
            return new ContainerRTMWorkBench(player.getInventory(), world, tile, player.getAbilities().instabuild);
        } else if (ID == RTMCore.guiIdTicketVendor) {
            net.minecraft.world.level.block.entity.BlockEntity tile = jp.ngt.ngtlib.block.BlockUtil.getTileEntity(world, x, y, z);
            if (tile instanceof jp.ngt.rtm.electric.TileEntityTicketVendor) {
                return new jp.ngt.rtm.gui.vendor.ContainerTicketVendor(player.getInventory(), (jp.ngt.rtm.electric.TileEntityTicketVendor) tile);
            }
        } else if (ID == tw.com.c_trec.rtmr.KaizGuiIds.guiIdRailItemSettings) {
            // KaizPatchX behavior (user decision 2026-11-11): K rail item settings container
            return new ContainerRailItemSettings(player.getInventory());
        } else if (ID == RTMCore.guiIdNPC) {
            return new ContainerNPC(player, (jp.ngt.rtm.entity.npc.EntityNPC) world.getEntity(x));
        }
        return null;
    }

    @Override
    public Object getClientGuiElement(int ID, Player player, Level world, int x, int y, int z) {
        return RTMGuiHandlerClient.getClientGuiElement(ID, player, world, x, y, z);
    }
}
