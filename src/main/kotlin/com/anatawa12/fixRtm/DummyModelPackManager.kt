/// Copyright (c) 2019 anatawa12 and other contributors
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm

import com.anatawa12.fixRtm.asm.config.MainConfig.dummyModelPackEnabled
import com.anatawa12.fixRtm.rtm.modelpack.modelset.dummies.*
import jp.ngt.ngtlib.util.NGTUtil
import jp.ngt.rtm.modelpack.ModelPackManager
import jp.ngt.rtm.modelpack.ResourceType
import jp.ngt.rtm.modelpack.cfg.ResourceConfig
import jp.ngt.rtm.modelpack.modelset.ResourceSet
import net.fabricmc.api.EnvType
import net.fabricmc.loader.api.FabricLoader
import java.lang.reflect.Constructor
import java.util.*

object DummyModelPackManager {
    private val modelSetMap = WeakHashMap<ResourceType<*, *>, MutableMap<String, ResourceSet<*>>>()
    private val dummyClassMap = mutableMapOf<Class<out ResourceSet<*>>, ModelPackCreator<*, *>>()

    init {
        // FixRtm.preInit (1.12)
        registerDummyClass(DummyModelSetConnector::class.java)
        registerDummyClass(DummyModelSetContainer::class.java)
        registerDummyClass(DummyModelSetFirearm::class.java)
        registerDummyClass(DummyModelSetNPC::class.java)
        registerDummyClass(DummyModelSetRail::class.java)
        registerDummyClass(DummyModelSetSignal::class.java)
        registerDummyClass(DummyModelSetTrain::class.java)
        registerDummyClass(DummyModelSetVehicle::class.java)
        registerDummyClass(DummyModelSetWire::class.java)
        registerDummyClass(DummyModelSetMechanism::class.java)
        registerDummyClass(DummyTextureSetRRS::class.java)
        registerDummyClass(DummyTextureSetSignboard::class.java)
        registerDummyClass(DummyTextureSetFlag::class.java)

        registerDummyClass(DummyModelSetOrnament)
        registerDummyClass(DummyModelSetMachine)
    }

    @Suppress("UNCHECKED_CAST")
    private fun <S : ResourceSet<C>, C : ResourceConfig> getModelSetMap(type: ResourceType<C, S>): MutableMap<String, S> {
        return modelSetMap.getOrPut(type, ::mutableMapOf) as MutableMap<String, S>
    }

    fun <S : ResourceSet<C>, C : ResourceConfig> registerResourceSet(type: ResourceType<C, S>, name: String): S {
        @Suppress("UNCHECKED_CAST")
        val creator = requireNotNull(dummyClassMap[type.setClass] as? ModelPackCreator<S, C>) {
            "there is not dummy class for ${type.setClass}"
        }
        val dummySet = creator.make(name, type)
        require(type.setClass.isInstance(dummySet)) { "dummy class is not valid instance. type mismatch" }
        getModelSetMap(type)[name] = dummySet
        if (FabricLoader.getInstance().environmentType == EnvType.CLIENT) { // port: FMLCommonHandler.instance().side.isClient
            dummySet.constructOnClient()
        } else {
            dummySet.constructOnServer()
        }
        return dummySet
    }

    @JvmStatic
    fun <S : ResourceSet<C>, C : ResourceConfig> getSet(type: ResourceType<C, S>, name: String): S {
        @Suppress("UNCHECKED_CAST")
        if (!useDummyModelSet()) return ModelPackManager.INSTANCE.dummyMap[type.subType ?: type.name]!! as S
        // port: a set class without a fixRTM dummy (fixRTM threw IllegalArgumentException here) uses RTM's own dummy set
        // instead: the throw made tile entities / entities with a model that is not installed fail to load, and they
        // were dropped on save. The model name stays in the ResourceState and resolves once installed.
        if (!dummyClassMap.containsKey(type.setClass)) {
            @Suppress("UNCHECKED_CAST")
            return (ModelPackManager.INSTANCE.dummyMap[type.subType ?: type.name] ?: ModelPackManager.INSTANCE.dummyMap[type.name]!!) as S
        }
        return getModelSetMap(type)[name] ?: registerResourceSet(type, name)
    }

    fun <S : ResourceSet<C>, C : ResourceConfig> registerDummyClass(creator: ModelPackCreator<S, C>) {
        @Suppress("UNCHECKED_CAST")
        dummyClassMap[creator.dummyFor] = creator
    }

    fun <S : ResourceSet<C>, C : ResourceConfig> registerDummyClass(dummyClass: Class<S>) {
        @Suppress("UNCHECKED_CAST")
        val dummyFor = dummyClass.superclass as Class<out ResourceSet<C>>
        require(ResourceSet::class.java.isAssignableFrom(dummyFor)) { "dummyClass is not dummy ModelSet class" }

        val constructor = dummyClass.getConstructor(String::class.java) as Constructor<out S>
        dummyClassMap[dummyFor] = object : ModelPackCreator<S, C> {
            override val dummyFor: Class<out ResourceSet<C>> get() = dummyFor

            override fun make(name: String, type: ResourceType<C, S>): S = constructor.newInstance(name)
        }
    }

    fun getDummyName(id: String) = "dummy_${id}_dummy_anatawa12"

    interface ModelPackCreator<S : ResourceSet<C>, C : ResourceConfig> {
        val dummyFor: Class<out ResourceSet<C>>
        fun make(name: String, type: ResourceType<C, S>): S
    }

    // gotAllModels

    var gotAllModels = true

    fun useDummyModelSet(): Boolean {
        if (!dummyModelPackEnabled) return false // if disabled
        if (NGTUtil.isServer()) return true // if server
        if (!NGTUtil.isSMP()) return true // if single player
        if (gotAllModels) return true // if got all model name
        return false
    }
}
