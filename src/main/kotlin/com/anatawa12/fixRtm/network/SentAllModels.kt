/// Copyright (c) 2019 anatawa12 and other contributors
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.network

import com.anatawa12.fixRtm.DummyModelPackManager
import io.netty.buffer.ByteBuf
import jp.ngt.rtm.compat.net.IMessage
import jp.ngt.rtm.compat.net.IMessageHandler
import jp.ngt.rtm.compat.net.MessageContext

class SentAllModels() : IMessage {

    override fun fromBytes(buf: ByteBuf) {
    }

    override fun toBytes(buf: ByteBuf) {
    }

    companion object : IMessageHandler<SentAllModels, IMessage?> {
        override fun onMessage(message: SentAllModels, ctx: MessageContext): IMessage? {
            DummyModelPackManager.gotAllModels = true
            // port (pack manager): states resolve against the new list once; chat notice for model sets not installed here
            jp.ngt.rtm.compat.pack.PackReloadClient.onServerModelListComplete()
            return null
        }
    }
}
