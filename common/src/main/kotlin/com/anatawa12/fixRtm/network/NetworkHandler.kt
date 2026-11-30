/// Copyright (c) 2019 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.network

import tw.com.c_trec.rtmr.compat.net.IMessage
import tw.com.c_trec.rtmr.compat.net.IMessageHandler
import tw.com.c_trec.rtmr.compat.net.SimpleNetworkWrapper
import tw.com.c_trec.rtmr.compat.net.TargetPoint
import net.fabricmc.api.EnvType
import net.minecraft.resources.ResourceKey
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.level.Level


object NetworkHandler {
    @JvmStatic
    private val INSTANCE = SimpleNetworkWrapper("fix-rtm")

    @JvmStatic
    fun init() {
        registerMessage(SentAllModels, SentAllModels::class.java, 0x01, EnvType.CLIENT)
        registerMessage(NotifyUntracked, NotifyUntracked::class.java, 0x02, EnvType.SERVER)
        registerMessage(RequestFormation, RequestFormation::class.java, 0x03, EnvType.SERVER)
    }

    @JvmStatic
    private fun <REQ : IMessage, REPLY : IMessage?> registerMessage(
        messageHandler: IMessageHandler<REQ, REPLY>,
        requestMessageType: Class<REQ>,
        discriminator: Int,
        sendTo: EnvType,
    ) {
        INSTANCE.registerMessage(messageHandler, requestMessageType, discriminator, sendTo)
    }

    @JvmStatic
    fun sendPacketServer(message: IMessage) {
        INSTANCE.sendToServer(message)
    }

    @JvmStatic
    fun sendPacketAll(message: IMessage) {
        INSTANCE.sendToAll(message)
    }

    @JvmStatic
    fun sendPacketEPM(message: IMessage, EPM: ServerPlayer) {
        INSTANCE.sendTo(message, EPM)
    }

    /** port: the 1.12 int dimension id became a level key */
    @JvmStatic
    fun sendPacketAround(message: IMessage, dimension: ResourceKey<Level>, x: Double, y: Double, z: Double, range: Double) {
        INSTANCE.sendToAllAround(message, TargetPoint(dimension, x, y, z, range))
    }
}
