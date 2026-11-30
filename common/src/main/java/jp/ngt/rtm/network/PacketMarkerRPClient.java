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
import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.ngtlib.network.PacketCustom;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.protection.ProtectionManager;
import jp.ngt.rtm.RTMBlock;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.rail.BlockMarker;
import jp.ngt.rtm.rail.TileEntityMarker;
import jp.ngt.rtm.rail.util.RailPosition;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.Level;
import tw.com.c_trec.rtmr.compat.net.ByteBufUtils;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;

public class PacketMarkerRPClient extends PacketCustom implements IMessageHandler<PacketMarkerRPClient, IMessage> {
    private RailPosition[] railPositions;

    public PacketMarkerRPClient() {
    }

    public PacketMarkerRPClient(TileEntityMarker marker) {
        super(marker);
        this.railPositions = marker.getAllRP();
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        super.toBytes(buffer);
        buffer.writeByte(this.railPositions.length);
        for (RailPosition rp : this.railPositions) {
            ByteBufUtils.writeTag(buffer, rp.writeToNBT());
        }
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        super.fromBytes(buffer);
        byte size = buffer.readByte();
        if (size > 0) {
            this.railPositions = new RailPosition[size];
            for (int i = 0; i < size; ++i) {
                CompoundTag nbt = ByteBufUtils.readTag(buffer);
                this.railPositions[i] = RailPosition.readFromNBT(nbt);
            }
        }
    }

    @Override
    public IMessage onMessage(PacketMarkerRPClient message, MessageContext ctx) {
        Level world = ctx.getServerHandler().player.level();
        ServerPlayer player = ctx.getServerHandler().player;
        ThreadUtil.runOnServerThread(() -> {
            this.some(message, player, world);
        });
        return null;
    }

    /**
     * port (security, user decision 2026-11-12): how far from the player a marker the packet edits may be. The two
     * senders are GuiRailMarker (opened by right-clicking the marker, so within reach) and RenderMarkerBlock anchor
     * dragging, which sends the group's core marker after the player dragged the anchor of any marker of the group
     * that is rendered: markers render up to the 1.12 TileEntity#getMaxRenderDistanceSquared (64 blocks from the
     * camera), plus slack for the third-person camera and movement while the packet travels.
     */
    public static final double EDIT_RANGE = 64.0D + 8.0D;

    private static boolean loggedRejection;

    /**
     * 1.12 wrote every RailPosition of the packet into the marker at its coordinates and recomputed the rail maps of
     * the target marker, for any coordinates (loading/generating chunks) and with no distance or permission check.
     * port (security, user decision 2026-11-12): the target must be a marker in a loaded chunk that the player may
     * modify (spawn protection / world border as vanilla block interaction, and not locked uneditable by NGTLib
     * protection); a RailPosition is written only into a loaded, modifiable marker at its own position that can be
     * in the target's marker group (searchAllMarker: ±railGeneratingDistance and below railGeneratingHeight from
     * a group member, so at most twice that from the target); and the player must be within {@link #EDIT_RANGE} of
     * the target or of one of those markers. Otherwise the packet (or that RailPosition) is ignored (logged once at
     * debug). Rail permission is still checked by onMarkerActivated (hasRail, editRail) as before.
     *
     * @return the number of RailPositions written, or -1 when the whole packet was ignored
     */
    public int some(PacketMarkerRPClient message, ServerPlayer player, Level world) {
        BlockPos target = message.getTargetPos();
        if (target == null || !isModifiableMarker(world, player, target)) {
            reject(player, "target " + target);
            return -1;
        }

        List<RailPosition> accepted = new ArrayList<>();
        boolean inRange = isInRange(player, target);
        int maxDist = RTMCore.railGeneratingDistance * 2;
        int maxHeight = RTMCore.railGeneratingHeight * 2;
        if (message.railPositions != null) {
            for (RailPosition rp : message.railPositions) {
                if (rp == null) {
                    continue;
                }
                BlockPos pos = new BlockPos(rp.blockX, rp.blockY, rp.blockZ);
                if (Math.abs(pos.getX() - target.getX()) > maxDist || Math.abs(pos.getZ() - target.getZ()) > maxDist
                        || Math.abs(pos.getY() - target.getY()) > Math.min(maxDist, maxHeight)
                        || !isModifiableMarker(world, player, pos)) {
                    reject(player, "rail position " + pos);
                    continue;
                }
                accepted.add(rp);
                inRange |= isInRange(player, pos);
            }
        }
        if (!inRange) {
            reject(player, "out of range " + target);
            return -1;
        }

        for (RailPosition rp : accepted) {
            BlockEntity tile = BlockUtil.getTileEntity(world, rp.blockX, rp.blockY, rp.blockZ);
            if (tile instanceof TileEntityMarker) {
                ((TileEntityMarker) tile).setMarkerRP(rp);
            }
        }

        BlockEntity tile = world.getBlockEntity(target);
        if (tile instanceof TileEntityMarker) {
            TileEntityMarker marker = (TileEntityMarker) tile;
            ((BlockMarker) RTMBlock.marker).onMarkerActivated(world, marker.getBlockPos().getX(), marker.getBlockPos().getY(), marker.getBlockPos().getZ(), player, false);
        }
        return accepted.size();
    }

    private static boolean isModifiableMarker(Level world, ServerPlayer player, BlockPos pos) {
        return world.isLoaded(pos)
                && world.getBlockEntity(pos) instanceof TileEntityMarker
                && player.mayInteract(world, pos)
                && !ProtectionManager.INSTANCE.isUneditable(world, pos.getX(), pos.getY(), pos.getZ());
    }

    private static boolean isInRange(ServerPlayer player, BlockPos pos) {
        return player.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) <= EDIT_RANGE * EDIT_RANGE;
    }

    private static void reject(ServerPlayer player, String what) {
        if (!loggedRejection) {
            loggedRejection = true;
            NGTLog.debug("[RTM] Ignored PacketMarkerRPClient from %s (%s)", player.getName().getString(), what);
        }
    }
}