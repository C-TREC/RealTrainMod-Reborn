/// Copyright (c) 2019 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.network

import com.anatawa12.fixRtm.DummyModelPackManager
import io.netty.buffer.ByteBuf
import tw.com.c_trec.rtmr.compat.net.IMessage
import tw.com.c_trec.rtmr.compat.net.IMessageHandler
import tw.com.c_trec.rtmr.compat.net.MessageContext

class SentAllModels() : IMessage {

    override fun fromBytes(buf: ByteBuf) {
    }

    override fun toBytes(buf: ByteBuf) {
    }

    companion object : IMessageHandler<SentAllModels, IMessage?> {
        override fun onMessage(message: SentAllModels, ctx: MessageContext): IMessage? {
            DummyModelPackManager.gotAllModels = true
            // port (pack manager): states resolve against the new list once; chat notice for model sets not installed here
            tw.com.c_trec.rtmr.compat.pack.PackReloadClient.onServerModelListComplete()
            return null
        }
    }
}
