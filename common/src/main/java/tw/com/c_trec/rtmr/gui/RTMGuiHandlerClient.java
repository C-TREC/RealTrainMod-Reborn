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

package tw.com.c_trec.rtmr.gui;

import jp.ngt.rtm.gui.ContainerTrainControlPanel;
import jp.ngt.rtm.gui.GuiCamera;
import jp.ngt.rtm.gui.GuiConvertModel;
import jp.ngt.rtm.gui.GuiDecorationBlock;
import jp.ngt.rtm.gui.GuiFreightCar;
import jp.ngt.rtm.gui.GuiItemContainer;
import jp.ngt.rtm.gui.GuiMarkerItemSettings;
import jp.ngt.rtm.gui.GuiMotorman;
import jp.ngt.rtm.gui.GuiNPC;
import jp.ngt.rtm.gui.GuiPaintTool;
import jp.ngt.rtm.gui.GuiRailItemSettings;
import jp.ngt.rtm.gui.GuiRailMarker;
import jp.ngt.rtm.gui.GuiRTMWorkBench;
import jp.ngt.rtm.gui.GuiSalesperson;
import jp.ngt.rtm.gui.GuiSelectModel;
import jp.ngt.rtm.gui.GuiSelectTexture;
import jp.ngt.rtm.gui.GuiSignalConverter;
import jp.ngt.rtm.gui.GuiSignboard;
import jp.ngt.rtm.gui.GuiSpeaker;
import jp.ngt.rtm.gui.GuiStation;
import jp.ngt.rtm.gui.GuiVehicleControlPanel;
import jp.ngt.rtm.gui.RTMGuiHandler;
import jp.ngt.rtm.gui.GuiDataForm;

import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.block.tileentity.TileEntityStation;
import jp.ngt.rtm.electric.TileEntitySignalConverter;
import jp.ngt.rtm.electric.TileEntitySpeaker;
import jp.ngt.rtm.entity.train.EntityFreightCar;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import jp.ngt.rtm.modelpack.IResourceSelector;
import jp.ngt.rtm.rail.TileEntityMarker;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/** client half of 1.12 {@link RTMGuiHandler#getClientGuiElement} (same branches) */
@Environment(EnvType.CLIENT)
public final class RTMGuiHandlerClient {
    private RTMGuiHandlerClient() {
    }

    public static Object getClientGuiElement(int ID, Player player, Level world, int x, int y, int z) {
        if (ID == RTMCore.guiIdSelectEntityModel) {
            Entity entity = world.getEntity(x);
            return new GuiSelectModel(world, (IResourceSelector) entity);
        } else if (ID == RTMCore.guiIdSelectTileEntityModel) {
            BlockEntity tile = BlockUtil.getTileEntity(world, x, y, z);
            return new GuiSelectModel(world, (IResourceSelector) tile);
        } else if (ID == RTMCore.guiIdSelectItemModel) {
            throw new IllegalArgumentException("guiIdSelectItemModel for item is disabled by fixRTM");
        } else if (ID == RTMCore.guiIdSelectTileEntityTexture) {
            return new GuiSelectTexture((IResourceSelector) BlockUtil.getTileEntity(world, x, y, z), null);
        } else if (ID == RTMCore.guiIdSelectItemTexture) {
            throw new IllegalArgumentException("guiIdSelectItemTexture for item is disabled by fixRTM");
        } else if (ID == RTMCore.guiIdFreightCar) {
            Entity entity = world.getEntity(x);
            if (entity instanceof EntityFreightCar) {
                return new GuiFreightCar(player, (EntityFreightCar) entity);
            }
        } else if (ID == RTMCore.guiIdItemContainer) {
            Entity entity = world.getEntity(x);
            if (entity instanceof jp.ngt.rtm.entity.train.parts.EntityContainer) {
                return new GuiItemContainer(player, (jp.ngt.rtm.entity.train.parts.EntityContainer) entity);
            }
        } else if (ID == RTMCore.guiIdTrainControlPanel) {
            Entity entity0 = world.getEntity(x);
            // KaizPatchX behavior (user decision 2026-11-11): the control panel is for trains only (K RTMGuiHandler:
            //  entity0 instanceof EntityTrainBase); AppleExtended accepted any EntityVehicleBase
            if (entity0 instanceof jp.ngt.rtm.entity.train.EntityTrainBase) {
                EntityVehicleBase vehicle = (EntityVehicleBase) entity0;
                if (vehicle.getFirstPassenger() instanceof Player) {
                    return new GuiVehicleControlPanel(new ContainerTrainControlPanel(vehicle, (Player) vehicle.getFirstPassenger()));
                }
            }
        } else if (ID == RTMCore.guiIdTrainWorkBench) {
            jp.ngt.rtm.block.tileentity.TileEntityTrainWorkBench tile = (jp.ngt.rtm.block.tileentity.TileEntityTrainWorkBench) BlockUtil.getTileEntity(world, x, y, z);
            return new GuiRTMWorkBench(player.getInventory(), world, tile, player.getAbilities().instabuild);
        } else if (ID == RTMCore.guiIdSignalConverter) {
            return new GuiSignalConverter((TileEntitySignalConverter) BlockUtil.getTileEntity(world, x, y, z));
        } else if (ID == RTMCore.guiIdTicketVendor) {
            BlockEntity tile = BlockUtil.getTileEntity(world, x, y, z);
            if (tile instanceof jp.ngt.rtm.electric.TileEntityTicketVendor) {
                return new jp.ngt.rtm.gui.vendor.GuiTicketVendor(player.getInventory(), (jp.ngt.rtm.electric.TileEntityTicketVendor) tile);
            }
        } else if (ID == RTMCore.guiIdStation) {
            BlockEntity tile = BlockUtil.getTileEntity(world, x, y, z);
            if (tile instanceof TileEntityStation) {
                return new GuiStation((TileEntityStation) tile);
            }
        } else if (ID == RTMCore.guiIdPaintTool) {
            Entity entity = world.getEntity(x);
            if (entity instanceof Player) {
                return new GuiPaintTool((Player) entity);
            }
        } else if (ID == RTMCore.guiIdMovingMachine) {
            BlockEntity tile = BlockUtil.getTileEntity(world, x, y, z);
            if (tile instanceof jp.ngt.rtm.block.tileentity.TileEntityMovingMachine) {
                return new jp.ngt.rtm.gui.GuiMovingMachine((jp.ngt.rtm.block.tileentity.TileEntityMovingMachine) tile);
            }
        } else if (ID == RTMCore.guiIdNPC) {
            jp.ngt.rtm.entity.npc.EntityNPC npc = (jp.ngt.rtm.entity.npc.EntityNPC) world.getEntity(x);
            if (npc.getRole() == jp.ngt.rtm.entity.npc.Role.SALESPERSON || npc.getRole() == jp.ngt.rtm.entity.npc.Role.BUYER) {
                return new GuiSalesperson(player, npc);
            } else {
                return new GuiNPC(player, npc);
            }
        } else if (ID == RTMCore.guiIdMotorman) {
            return GuiMotorman.getGui((jp.ngt.rtm.entity.npc.EntityMotorman) world.getEntity(x));
        } else if (ID == RTMCore.guiIdRailMarker) {
            return new GuiRailMarker((TileEntityMarker) BlockUtil.getTileEntity(world, x, y, z));
        } else if (ID == RTMCore.guiIdCamera) {
            return new GuiCamera(player);
        } else if (ID == RTMCore.guiIdConvertModel) {
            return new GuiConvertModel(player);
        } else if (ID == RTMCore.guiIdDecoration) {
            return new GuiDecorationBlock(player);
        } else if (ID == RTMCore.guiIdSignboard) {
            IResourceSelector selector;
            // 1.12 marked "item" with y < 0; 1.20 blocks can be below 0 (see PacketSelectResource: Integer.MIN_VALUE)
            if (y == Integer.MIN_VALUE) {
                throw new IllegalArgumentException("guiIdSignboard for item is disabled by fixRTM");
            } else {
                selector = (IResourceSelector) BlockUtil.getTileEntity(world, x, y, z);
            }
            return new GuiSignboard(selector);
        } else if (ID == tw.com.c_trec.rtmr.KaizGuiIds.guiIdRailItemSettings) {
            // KaizPatchX behavior (user decision 2026-11-11): K-only GUIs
            return new GuiRailItemSettings(player.getInventory());
        } else if (ID == tw.com.c_trec.rtmr.KaizGuiIds.guiIdMarkerItemSettings) {
            return new GuiMarkerItemSettings(player.getInventory());
        } else if (ID == tw.com.c_trec.rtmr.KaizGuiIds.guiIdDataForm) {
            // KaizPatchX behavior (user decision 2026-11-11): K RTMGuiHandler guiIdDataForm. K: y >= 0 -> tile entity,
            // else entity id in x; here the port's entity marker (PacketSelectResource.ENTITY_Y) since y < 0 is a block height.
            Object target = y != jp.ngt.rtm.network.PacketSelectResource.ENTITY_Y
                    ? BlockUtil.getTileEntity(world, x, y, z) : world.getEntity(x);
            if (target instanceof jp.ngt.rtm.modelpack.DataFormProvider) {
                return new GuiDataForm((jp.ngt.rtm.modelpack.DataFormProvider) target);
            }
        } else if (ID == RTMCore.guiIdSpeaker) {
            return new GuiSpeaker((TileEntitySpeaker) BlockUtil.getTileEntity(world, x, y, z));
        }
        return null;
    }
}
