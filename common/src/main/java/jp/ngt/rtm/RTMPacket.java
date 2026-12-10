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

import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import jp.ngt.rtm.network.*;
import tw.com.c_trec.rtmr.network.*;
import net.fabricmc.api.EnvType;

public final class RTMPacket {
    private static short packetId;

    public static void init() {
        registerPacket(PacketLargeRailBase.class, PacketLargeRailBase.class, EnvType.CLIENT);
        registerPacket(PacketModelSet.class, PacketModelSet.class, EnvType.CLIENT);
        registerPacket(PacketPlaySound.class, PacketPlaySound.class, EnvType.CLIENT);
        registerPacket(PacketLargeRailCore.class, PacketLargeRailCore.class, EnvType.CLIENT);
        registerPacket(PacketNoticeHandlerClient.class, PacketNotice.class, EnvType.CLIENT);
        registerPacket(PacketNoticeHandlerServer.class, PacketNotice.class, EnvType.SERVER);
        registerPacket(PacketRTMKey.class, PacketRTMKey.class, EnvType.SERVER);
        registerPacket(PacketSelectResource.class, PacketSelectResource.class, EnvType.SERVER);
        registerPacket(PacketSignal.class, PacketSignal.class, EnvType.CLIENT);
        registerPacket(PacketWire.class, PacketWire.class, EnvType.CLIENT);
        registerPacket(PacketSetTrainState.class, PacketSetTrainState.class, EnvType.SERVER);
        registerPacket(PacketModelPack.class, PacketModelPack.class, EnvType.CLIENT);
        registerPacket(PacketVehicleMovement.class, PacketVehicleMovement.class, EnvType.CLIENT);
        registerPacket(PacketMarker.class, PacketMarker.class, EnvType.CLIENT);
        registerPacket(PacketMarkerRPClient.class, PacketMarkerRPClient.class, EnvType.SERVER);
        registerPacket(PacketFormation.class, PacketFormation.class, EnvType.CLIENT);
        registerPacket(PacketSignalConverter.class, PacketSignalConverter.class, EnvType.SERVER);
        registerPacket(jp.ngt.rtm.network.PacketMovingMachine.class, jp.ngt.rtm.network.PacketMovingMachine.class, EnvType.SERVER);
        registerPacket(jp.ngt.rtm.network.PacketMoveMM.class, jp.ngt.rtm.network.PacketMoveMM.class, EnvType.CLIENT);
        registerPacket(PacketCollisionObj.class, PacketCollisionObj.class, EnvType.SERVER);
        registerPacket(PacketSyncItem.class, PacketSyncItem.class, EnvType.SERVER);
        // KaizPatchX behavior (user decision 2026-11-11): K-only packets, after the 1.12 ids (which stay unchanged)
        registerPacket(jp.ngt.rtm.network.PacketRailItemSettings.class, jp.ngt.rtm.network.PacketRailItemSettings.class, EnvType.SERVER);
        registerPacket(jp.ngt.rtm.network.PacketMarkerItemSettings.class, jp.ngt.rtm.network.PacketMarkerItemSettings.class, EnvType.SERVER);
        registerPacket(jp.ngt.rtm.network.PacketStationData.class, jp.ngt.rtm.network.PacketStationData.class, EnvType.SERVER);
        registerPacket(jp.ngt.rtm.network.PacketDataForm.class, jp.ngt.rtm.network.PacketDataForm.class, EnvType.SERVER);
        // port additions, after every 1.12 / K packet
        registerPacket(tw.com.c_trec.rtmr.network.PacketServerSettings.class, tw.com.c_trec.rtmr.network.PacketServerSettings.class, EnvType.CLIENT);
        registerPacket(tw.com.c_trec.rtmr.network.PacketStandingReport.class, tw.com.c_trec.rtmr.network.PacketStandingReport.class, EnvType.SERVER);
        registerPacket(tw.com.c_trec.rtmr.network.PacketStandingSync.class, tw.com.c_trec.rtmr.network.PacketStandingSync.class, EnvType.CLIENT);
        registerPacket(tw.com.c_trec.rtmr.network.PacketVehicleMovementBatch.class, tw.com.c_trec.rtmr.network.PacketVehicleMovementBatch.class, EnvType.CLIENT);
    }

    public static <REQ extends IMessage, REPLY extends IMessage> void registerPacket(Class<? extends IMessageHandler<REQ, REPLY>> messageHandler, Class<REQ> requestMessageType, EnvType side) {
        RTMCore.NETWORK_WRAPPER.registerMessage(messageHandler, requestMessageType, packetId++, side);
    }
}
