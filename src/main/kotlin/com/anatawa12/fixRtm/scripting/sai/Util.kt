/// Copyright (c) 2020 anatawa12 and other contributors
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.scripting.sai

import com.anatawa12.sai.Context
import com.anatawa12.sai.ContextFactory

inline fun <T> usingContext(script: (Context) -> T): T {
    var oldContext: Context? = null
    return try {
        oldContext = Context.getCurrentContext()
        if (oldContext != null && oldContext.factory != FixRTMContextFactory)
            Context.exit()
        val context = FixRTMContextFactory.enterContext()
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

    override fun hasFeature(cx: Context?, featureIndex: Int): Boolean {
        return when (featureIndex) {
            Context.FEATURE_NATIVE_PRIMITIVES_HAVE_JAVA_METHODS -> true
            Context.FEATURE_FUNCTION_TO_STRING_RETURN_REAL_SOURCE -> true
            Context.FEATURE_E4X -> false
            else -> super.hasFeature(cx, featureIndex)
        }
    }
}
