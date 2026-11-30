/// Copyright (c) 2021 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.network

import com.anatawa12.fixRtm.Loggers
import io.netty.buffer.ByteBuf
import jp.ngt.rtm.RTMCore
import tw.com.c_trec.rtmr.compat.net.IMessage
import tw.com.c_trec.rtmr.compat.net.IMessageHandler
import tw.com.c_trec.rtmr.compat.net.MessageContext
import jp.ngt.rtm.entity.train.util.FormationManager
import jp.ngt.rtm.network.PacketFormation

/**
 * The packet to notify the entity was unloaded on client.
 */
class RequestFormation : IMessage {
    var formationId: Long = 0

    @Deprecated("", level = DeprecationLevel.HIDDEN)
    constructor()

    constructor(entityId: Long) {
        this.formationId = entityId
    }

    override fun fromBytes(buf: ByteBuf) {
        formationId = buf.readLong()
    }

    override fun toBytes(buf: ByteBuf) {
        buf.writeLong(formationId)
    }

    companion object : IMessageHandler<RequestFormation, IMessage?> {
        override fun onMessage(message: RequestFormation, ctx: MessageContext): IMessage? {
            FormationManager.getInstance().getFormation(message.formationId)
                ?.let { RTMCore.NETWORK_WRAPPER.sendTo(PacketFormation(it), ctx.serverHandler!!.player) }
            return null
        }

        private val logger = Loggers.getLogger(RequestFormation::class.simpleName!!)
    }
}
