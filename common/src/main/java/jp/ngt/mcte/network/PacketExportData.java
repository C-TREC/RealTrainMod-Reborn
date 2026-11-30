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
import jp.ngt.ngtlib.block.NGTObject;
import jp.ngt.ngtlib.event.TickProcessEntry;
import jp.ngt.ngtlib.event.TickProcessQueue;
import net.minecraft.world.level.Level;
import tw.com.c_trec.rtmr.compat.net.ByteBufUtils;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;
import net.fabricmc.api.EnvType;

import java.io.File;

/**
 * NGTObjectをClientのファイルへ出力
 */
public class PacketExportData implements IMessage, IMessageHandler<PacketExportData, IMessage> {
    private String fileName;
    private NGTObject blocksData;

    public PacketExportData() {
    }

    public PacketExportData(String par1, NGTObject par2) {
        this.fileName = par1;
        this.blocksData = par2;
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        ByteBufUtils.writeUTF8String(buffer, this.fileName);
        ByteBufUtils.writeTag(buffer, this.blocksData.writeToNBT());
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        this.fileName = ByteBufUtils.readUTF8String(buffer);
        this.blocksData = NGTObject.readFromNBT(ByteBufUtils.readTag(buffer));
    }

    @Override
    public IMessage onMessage(PacketExportData message, MessageContext ctx) {
        TickProcessQueue.getInstance(EnvType.CLIENT).add(new TickProcessEntry() {
            @Override
            public boolean process(Level world) {
                File file = new File(message.fileName);
                message.blocksData.exportToFile(file);
                return true;
            }
        });
        return null;
    }
}