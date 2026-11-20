/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.apple.appleextended.arse.network;

import io.netty.buffer.ByteBuf;
import jp.apple.appleextended.arse.tileentity.TileEntitySounder;
import jp.ngt.rtm.compat.net.IMessage;
import jp.ngt.rtm.compat.net.IMessageHandler;
import jp.ngt.rtm.compat.net.MessageContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Client -> server: the Sounder GUI's settings (1.12: no permission or distance check) */
public class PacketArseSetSound implements IMessage {
    private BlockPos pos;
    private String sound1;
    private String sound2;
    private boolean loop;
    private boolean useRSIF;

    public PacketArseSetSound() {
    }

    public PacketArseSetSound(BlockPos pos, String sound1, String sound2, boolean loop, boolean useRSIF) {
        this.pos = pos;
        this.sound1 = sound1;
        this.sound2 = sound2;
        this.loop = loop;
        this.useRSIF = useRSIF;
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeLong(pos.asLong());
        writeString(buffer, sound1);
        writeString(buffer, sound2);
        buffer.writeBoolean(loop);
        buffer.writeBoolean(useRSIF);
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        // port: 1.12 BlockPos#toLong / fromLong used another bit layout (26/12/26 bits, x high); both sides use the
        // 1.20 one here (the value never leaves the connection)
        this.pos = BlockPos.of(buffer.readLong());
        this.sound1 = readString(buffer);
        this.sound2 = readString(buffer);
        this.loop = buffer.readBoolean();
        this.useRSIF = buffer.readBoolean();
    }

    private void writeString(ByteBuf buffer, String s) {
        byte[] bytes = s.getBytes();
        buffer.writeInt(bytes.length);
        buffer.writeBytes(bytes);
    }

    private String readString(ByteBuf buffer) {
        int len = buffer.readInt();
        byte[] bytes = new byte[len];
        buffer.readBytes(bytes);
        return new String(bytes);
    }

    public static class Handler implements IMessageHandler<PacketArseSetSound, IMessage> {
        @Override
        public IMessage onMessage(PacketArseSetSound message, MessageContext ctx) {
            ServerPlayer player = ctx.getServerHandler().player;
            // 1.12 getServerWorld().addScheduledTask
            player.server.execute(() -> apply(message, player));
            return null;
        }

        /**
         * port (security, user decision 2026-11-14): GuiSounder is opened by right-clicking the sounder; only a sounder
         * within reach (1.12 accepted any coordinate, loading its chunk). Public for the server self-test.
         */
        public static boolean apply(PacketArseSetSound message, ServerPlayer player) {
            if (!jp.ngt.rtm.network.PacketGuard.inReach(player, message.pos)) {
                jp.ngt.rtm.network.PacketGuard.refuse("ARSE sounder settings (out of reach)", player, message.pos);
                return false;
            }
            BlockEntity te = player.level().getBlockEntity(message.pos);
            if (te instanceof TileEntitySounder) {
                TileEntitySounder s = (TileEntitySounder) te;
                s.setSelectedSound(message.sound1);
                s.setSelectedSound2(message.sound2);
                s.setLoop(message.loop);
                s.setUseRSIF(message.useRSIF);
                return true;
            }
            return false;
        }
    }
}
