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

package jp.ngt.rtm.event;

import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import net.minecraft.world.entity.player.Player;

import java.util.Arrays;
import java.util.Objects;

public final class RTMKeyHandlerServer {
    public static final RTMKeyHandlerServer INSTANCE = new RTMKeyHandlerServer();

    private RTMKeyHandlerServer() {
    }

    public void onKeyDown(Player player, byte keyCode, String sound) {
        switch (keyCode) {
            case RTMCore.KEY_JUMP:
                this.setVehicleState(player, 1);
                break;
            case RTMCore.KEY_SNEAK:
                this.setVehicleState(player, -1);
                break;
            case RTMCore.KEY_Horn:
                this.playSound(player, sound, 6.0F, false);
                break;
            case RTMCore.KEY_Chime:
                this.playSound(player, sound, 1.0F, true);
                break;
            case RTMCore.KEY_ControlPanel:
                tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler.openGui(player, RTMCore.MODID, RTMCore.guiIdTrainControlPanel, player.level(), player.getVehicle().getId(), 0, 0);
                break;
            case RTMCore.KEY_Fire:
                if (player.getVehicle() instanceof jp.ngt.rtm.entity.train.parts.EntityArtillery) {
                    ((jp.ngt.rtm.entity.train.parts.EntityArtillery) player.getVehicle()).onFireKeyDown(player);
                }
                break;
            case RTMCore.KEY_ATS:
                this.setATS(player);
                break;
        }
    }

    private void setVehicleState(Player player, int updown) {
        if (player.isPassenger() && player.getVehicle() instanceof jp.ngt.rtm.entity.vehicle.EntityVehicle) {
            jp.ngt.rtm.entity.vehicle.EntityVehicle vehicle = (jp.ngt.rtm.entity.vehicle.EntityVehicle) player.getVehicle();
            vehicle.setUpDown(updown);
        }
    }

    private void playSound(Player player, String sound, float vol, boolean allCar) {
        EntityTrainBase entitytrainbase = this.getRidingTrain(player);
        if (entitytrainbase != null && sound != null) {
            if (allCar && entitytrainbase.getFormation() != null) {
                Arrays.stream(entitytrainbase.getFormation().entries)
                        .filter(Objects::nonNull)
                        .map(formationEntry -> formationEntry.train)
                        .filter(Objects::nonNull)
                        .forEach(entryTrain -> RTMCore.proxy.playSound(entryTrain, sound, vol, 1.0F));
            } else {
                RTMCore.proxy.playSound(entitytrainbase, sound, vol, 1.0F);
            }
        }
    }

    private void setATS(Player player) {
        EntityTrainBase train = this.getRidingTrain(player);
        if (train != null) {
            int signal = train.getSignal();
            if (signal == 1) {
                train.setSignal2(-1);
            } else if (signal == -1 && train.getNotch() == train.getResourceState().getResourceSet().getConfig().getEmergencyNotch()) { // port: the car's EB (1.12: -8)
                train.setSignal2(0);
            }
        }
    }

    private EntityTrainBase getRidingTrain(Player player) {
        if (player.isPassenger() && player.getVehicle() instanceof EntityTrainBase) {
            return (EntityTrainBase) player.getVehicle();
        }
        return null;
    }
}