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

package jp.ngt.mcte.network;

import io.netty.buffer.ByteBuf;
import jp.ngt.mcte.editor.EntityEditor;
import jp.ngt.ngtlib.block.NGTObject;
import jp.ngt.ngtlib.util.NGTUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import tw.com.c_trec.rtmr.compat.net.ByteBufUtils;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;

public class PacketRenderBlocks implements IMessage, IMessageHandler<PacketRenderBlocks, IMessage> {
    private int entityId;
    private byte flag;
    private NGTObject blocksData;

    public PacketRenderBlocks() {
    }

    public PacketRenderBlocks(EntityEditor par1, NGTObject ngto) {
        this.entityId = par1.getId();

        if (ngto == null) {
            this.flag = 0;
        } else {
            this.blocksData = ngto;
            this.flag = 1;
        }
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeInt(this.entityId);
        buffer.writeByte(this.flag);
        if (this.flag == 1) {
            ByteBufUtils.writeTag(buffer, this.blocksData.writeToNBT());
        }
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        this.entityId = buffer.readInt();
        this.flag = buffer.readByte();
        if (this.flag == 1) {
            //サイズ制限:NbtAccounter(2097152L=2MB)
            this.blocksData = NGTObject.readFromNBT(ByteBufUtils.readTag(buffer));
        }
    }

    @Override
    public IMessage onMessage(PacketRenderBlocks message, MessageContext ctx) {
        // port: on the client thread (1.20 client entities must not be read from the network thread)
        com.anatawa12.fixRtm.ThreadUtil.runOnClientThread(() -> handleClient(message));
        return null;
    }

    private static void handleClient(PacketRenderBlocks message) {
        Level world = NGTUtil.getClientWorld();
        Entity entity = world.getEntity(message.entityId);
        if (entity instanceof EntityEditor) {
            EntityEditor editor = (EntityEditor) entity;
            if (message.flag == 1) {
                editor.blocksForRenderer = message.blocksData;
                editor.setUpdate(true);
            } else {
                editor.blocksForRenderer = null;
            }
        }
    }
}