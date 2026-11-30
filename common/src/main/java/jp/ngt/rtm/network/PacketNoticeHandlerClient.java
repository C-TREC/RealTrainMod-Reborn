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

package jp.ngt.rtm.network;

import com.anatawa12.fixRtm.ThreadUtil;
import jp.ngt.ngtlib.util.NGTUtil;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;
import jp.ngt.rtm.modelpack.state.DataMap;
import jp.ngt.rtm.rail.TileEntityTurnTableCore;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

public class PacketNoticeHandlerClient implements IMessageHandler<PacketNotice, IMessage> {
    @Override
    public IMessage onMessage(PacketNotice message, MessageContext ctx) {
        if (message.notice != null && message.notice.startsWith("MM")) {
            // port: the moving machine start / stop notice is run in order with the vanilla packets (block updates).
            //  On the start the client captures the blocks before the server removal reaches it; with the fixRTM tick
            //  queue that depended on timing (1.12 had the same race, which the notice usually won).
            jp.ngt.ngtlib.util.NGTUtilClient.getMinecraft().execute(() -> doMessage(message));
            return null;
        }
        ThreadUtil.runOnClientThread(() -> doMessage(message));
        return null;
    }

    private void doMessage(PacketNotice message) {
        String msg = message.notice;

        if ((message.type & 1) == PacketNotice.Side_CLIENT) {
            Level world = NGTUtil.getClientWorld();

            if (msg.equals("setConnected")) {
                jp.ngt.rtm.RTMCore.proxy.setConnectionState((byte) 1);
            } else if (msg.startsWith("changeDisplayList")) {
                ;
            } else if (msg.startsWith("fire")) {
                net.minecraft.world.entity.Entity entity = message.getEntity(world);
                if (entity instanceof jp.ngt.rtm.entity.train.parts.EntityArtillery) {
                    ((jp.ngt.rtm.entity.train.parts.EntityArtillery) entity).onFirePacket(msg);
                }
            } else if (msg.startsWith("MM")) {
                String[] sa0 = msg.split(",");
                int v = Integer.parseInt(sa0[1]);
                BlockEntity tile = message.getTileEntity(world);
                if (tile instanceof jp.ngt.rtm.block.tileentity.TileEntityMovingMachine) {
                    ((jp.ngt.rtm.block.tileentity.TileEntityMovingMachine) tile).setMovement((byte) v);
                }
            } else if (msg.startsWith("TRec")) {
                if (jp.ngt.rtm.entity.npc.macro.MacroRecorder.INSTANCE.isRecording()) {
                    jp.ngt.rtm.entity.npc.macro.MacroRecorder.INSTANCE.stop(world);
                } else {
                    jp.ngt.rtm.entity.npc.macro.MacroRecorder.INSTANCE.start(world);
                }
            } else if (msg.startsWith("DM")) {
                if (world == null) {
                    return;
                }
                DataMap.receivePacket(msg, message, world, true);
            } else if (msg.startsWith("TT")) {
                BlockEntity tile = message.getTileEntity(world);
                if (tile instanceof TileEntityTurnTableCore) {
                    float f0 = Float.valueOf(msg.split(":")[1]);
                    ((TileEntityTurnTableCore) tile).setRotation(f0);
                }
            } else if (message.notice.startsWith("decoration")) {
                String json = message.notice.replace("decoration:", "");
                jp.ngt.rtm.block.decoration.DecorationStore.INSTANCE.setModel(json);
            } else if (msg.startsWith("speaker")) {
                jp.ngt.rtm.sound.SpeakerSounds.getInstance(false).onGetPacket(msg, false);
            } else if (msg.startsWith("flySpeed")) {
                String[] sa0 = msg.split(",");
                float speed = Float.parseFloat(sa0[1]);
                // 1.12 set PlayerCapabilities.flySpeed (field_75096_f) by reflection
                NGTUtil.getClientPlayer().getAbilities().setFlyingSpeed(speed * 0.05F);
            }
        }
    }
}
