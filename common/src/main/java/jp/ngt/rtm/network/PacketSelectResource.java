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

import tw.com.c_trec.rtmr.network.PacketGuard;

import com.anatawa12.fixRtm.ThreadUtil;
import io.netty.buffer.ByteBuf;
import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.ngtlib.util.PermissionManager;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.modelpack.IResourceSelector;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.Level;
import tw.com.c_trec.rtmr.compat.net.ByteBufUtils;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;

public class PacketSelectResource implements IMessage, IMessageHandler<PacketSelectResource, IMessage> {
    /**
     * port: selectors that are entities report {entityId, ENTITY_Y, 0}. 1.12 used y = -1, which is a valid block
     * height on 1.20.4.
     */
    public static final int ENTITY_Y = Integer.MIN_VALUE;

    private int[] pos;
    private CompoundTag data;

    public PacketSelectResource() {
    }

    public PacketSelectResource(IResourceSelector selector) {
        this.pos = selector.getSelectorPos();
        this.data = selector.getResourceState().writeToNBT();
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        buffer.writeInt(this.pos[0]);
        buffer.writeInt(this.pos[1]);
        buffer.writeInt(this.pos[2]);
        ByteBufUtils.writeTag(buffer, this.data);
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        this.pos = new int[3];
        this.pos[0] = buffer.readInt();
        this.pos[1] = buffer.readInt();
        this.pos[2] = buffer.readInt();
        this.data = ByteBufUtils.readTag(buffer);
    }

    @Override
    public IMessage onMessage(PacketSelectResource message, MessageContext ctx) {
        Player entityplayer = ctx.getServerHandler().player;
        ThreadUtil.runOnServerThread(() -> doMessage(message, entityplayer));
        return null;
    }

    private void doMessage(PacketSelectResource message, Player player) {
        Level world = player.level();
        IResourceSelector selector = null;

        // port (security, user decision 2026-11-14): only a block / entity the sender can see; the block position is
        // checked before the lookup (1.12 loaded, or generated, the chunk of any coordinate)
        if (message.pos[1] != ENTITY_Y && !PacketGuard.canSee(player, new net.minecraft.core.BlockPos(message.pos[0], message.pos[1], message.pos[2]))) {
            PacketGuard.refuse("model selection (block not visible)", player, java.util.Arrays.toString(message.pos));
        } else if (message.pos[1] != ENTITY_Y) {
            try {
                BlockEntity tile = BlockUtil.getTileEntity(world, message.pos[0], message.pos[1], message.pos[2]);
                if (tile instanceof IResourceSelector) {
                    selector = (IResourceSelector) tile;
                }
            } catch (IllegalStateException e) {
                e.printStackTrace();
            }
        } else {
            Entity entity = world.getEntity(message.pos[0]);
            if (entity instanceof IResourceSelector && PacketGuard.canSee(player, entity)) {
                selector = (IResourceSelector) entity;
            }
        }

        if (selector != null) {
            if (PermissionManager.INSTANCE.hasPermission(player, RTMCore.CHANGE_MODEL)) {
                selector.getResourceState().readFromNBT(message.data);
                selector.updateResourceState();
            } else {
                selector.updateResourceState();
            }
        }
    }
}