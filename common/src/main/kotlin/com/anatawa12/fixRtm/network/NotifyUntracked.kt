/// Copyright (c) 2021 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.network

import io.netty.buffer.ByteBuf
import tw.com.c_trec.rtmr.compat.net.IMessage
import tw.com.c_trec.rtmr.compat.net.IMessageHandler
import tw.com.c_trec.rtmr.compat.net.MessageContext

/**
 * The packet to notify the entity was unloaded on client.
 *
 * port (bug fix 2026-11-15; user report: after a train left the view and came back, its cars flickered between the
 * default 223 and the selected model, or a "ghost train" stayed where the client last saw it; the same race is in
 * 1.12 fixRTM): clients no longer send this, and the server ignores it (clients of older versions still send it).
 * 1.12 sent it when the client unloaded an RTM vehicle by itself (client chunk unload) while the server still
 * tracked it, and the server dropped the player from the tracking set so the entity was spawned again later. In
 * 1.20 the client removes an entity only on the server's orders (ClientLevel#removeEntity: the remove packet, or a
 * spawn packet that replaces the entity with the same id), so the server already knows, and the notice is late:
 * <ol>
 * <li>the player leaves and re-enters the range within one round trip: the server sends remove + spawn, the
 * client answers the remove with this notice, the server drops the player that it just started tracking again
 * for;</li>
 * <li>the server no longer sends movement (PacketVehicleMovement goes to the tracking players), entity data or
 * the remove packet to that player: the car stops where the client last saw it and stays there after the train left
 * or was removed (ghost train);</li>
 * <li>the next tracking check (player or train moving to another chunk section) starts tracking again: a spawn
 * packet replaces the client entity with a new one (default model until its PacketNBT arrives), the replaced entity
 * sends this notice again, and so on (model flicker every few frames while anything moves).</li>
 * </ol>
 * (Also, a notice for an entity the server had already removed logged "entry for #id not found".)
 */
class NotifyUntracked : IMessage {
    var entityId: Int = 0

    @Deprecated("", level = DeprecationLevel.HIDDEN)
    constructor()

    constructor(entityId: Int) {
        this.entityId = entityId
    }

    override fun fromBytes(buf: ByteBuf) {
        entityId = buf.readInt()
    }

    override fun toBytes(buf: ByteBuf) {
        buf.writeInt(entityId)
    }

    companion object : IMessageHandler<NotifyUntracked, IMessage?> {
        override fun onMessage(message: NotifyUntracked, ctx: MessageContext): IMessage? {
            // ignored (see above); 1.12 removed the player from the entity's tracking set here
            return null
        }
    }
}
