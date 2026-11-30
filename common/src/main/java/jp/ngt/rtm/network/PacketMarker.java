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
import io.netty.buffer.ByteBuf;
import jp.ngt.ngtlib.network.PacketCustom;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.rtm.rail.TileEntityMarker;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;

import java.util.ArrayList;
import java.util.List;

public class PacketMarker extends PacketCustom implements IMessageHandler<PacketMarker, IMessage> {
    private List<BlockPos> list;

    public PacketMarker() {
    }

    public PacketMarker(TileEntityMarker marker, List<BlockPos> par4) {
        super(marker);
        this.list = par4;
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        super.toBytes(buffer);

        buffer.writeInt(this.list.size());
        for (BlockPos pos : this.list) {
            buffer.writeInt(pos.getX());
            buffer.writeInt(pos.getY());
            buffer.writeInt(pos.getZ());
        }
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        super.fromBytes(buffer);

        int size = buffer.readInt();
        this.list = new ArrayList<>();
        for (int i = 0; i < size; ++i) {
            int i0 = buffer.readInt();
            int i1 = buffer.readInt();
            int i2 = buffer.readInt();
            this.list.add(new BlockPos(i0, i1, i2));
        }
    }

    @Override
    public IMessage onMessage(PacketMarker message, MessageContext ctx) {
        ThreadUtil.runOnClientThread(() -> doMessage(message));
        return null;
    }

    private void doMessage(PacketMarker message) {
        Level world = NGTUtil.getClientWorld();
        BlockEntity tile = message.getTileEntity(world);
        if (tile instanceof TileEntityMarker) {
            ((TileEntityMarker) tile).setMarkersPos(message.list);
        }
    }
}