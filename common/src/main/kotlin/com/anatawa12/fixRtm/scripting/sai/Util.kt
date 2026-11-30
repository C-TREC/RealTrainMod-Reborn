/// Copyright (c) 2020 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.scripting.sai

import com.anatawa12.sai.Context
import com.anatawa12.sai.ContextFactory

inline fun <T> usingContext(script: (Context) -> T): T {
    // port (perf, same result): a thread keeps its sai context entered once it has one (see below); 1.12
    //  made and released a new Context for every script call (each render script function call of every frame)
    val current = Context.getCurrentContext()
    if (current != null && current.factory == FixRTMContextFactory) return script(current)
    var oldContext: Context? = null
    return try {
        oldContext = Context.getCurrentContext()
        if (oldContext != null && oldContext.factory != FixRTMContextFactory)
            Context.exit()
        val context = FixRTMContextFactory.enterContext()
        // no other script engine's context on this thread: enter once more, so the context stays after this call
        if (oldContext == null) FixRTMContextFactory.enterContext()
        script(context)
    } finally {
        Context.exit()
        if (oldContext != null && oldContext.factory != FixRTMContextFactory)
            oldContext.factory.enterContext(oldContext)
    }
}

object FixRTMContextFactory : ContextFactory() {
    init {
        // port: every context resolves Java classes with ScriptCompiledClassCache.Loader (1.12: only the contexts that
        //  ran ScriptCompiledClassCache.initContext; the others used the thread context loader = the same mod classes).
        //  The Loader also answers the 1.7.10 / 1.12.2 class names of pack scripts (see Loader.loadClass).
        initApplicationClassLoader(ScriptCompiledClassCache.Loader)
    }

    // port: every context wraps Java values like the Nashorn path (legacy member names, Java primitives as JS values;
    //  see tw.com.c_trec.rtmr.compat.script.SaiCompat). 1.12 only set isJavaPrimitiveWrap = false in invokeFunction.
    override fun makeContext(): Context = super.makeContext().also {
        it.wrapFactory = tw.com.c_trec.rtmr.compat.script.SaiCompat.WRAP_FACTORY
    }

    override fun hasFeature(cx: Context?, featureIndex: Int): Boolean {
        return when (featureIndex) {
            Context.FEATURE_NATIVE_PRIMITIVES_HAVE_JAVA_METHODS -> true
            Context.FEATURE_FUNCTION_TO_STRING_RETURN_REAL_SOURCE -> true
            Context.FEATURE_E4X -> false
            else -> super.hasFeature(cx, featureIndex)
        }
    }
}
