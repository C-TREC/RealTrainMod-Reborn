/// Copyright (c) 2020 anatawa12 and other contributors
/// Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
/// This file is part of fixRTM, released under GNU LGPL v3 with few exceptions
/// See LICENSE at https://github.com/fixrtm/fixRTM for more details

package com.anatawa12.fixRtm.scripting.sai

import com.anatawa12.sai.Function
import com.anatawa12.sai.Scriptable
import com.anatawa12.sai.ScriptableObject
import java.io.Reader
import javax.script.*

class FIXSaiScriptEngine : ScriptEngine, Invocable {
    lateinit var scope: ScriptableObject

    override fun createBindings(): Bindings {
        TODO("Not yet implemented")
    }

    override fun setContext(context: ScriptContext?) {
        TODO("Not yet implemented")
    }

    override fun eval(script: String?, context: ScriptContext?): Any {
        TODO("Not yet implemented")
    }

    override fun eval(reader: Reader?, context: ScriptContext?): Any {
        TODO("Not yet implemented")
    }

    override fun eval(script: String?): Any {
        TODO("Not yet implemented")
    }

    override fun eval(reader: Reader?): Any {
        TODO("Not yet implemented")
    }

    override fun eval(script: String?, n: Bindings?): Any {
        TODO("Not yet implemented")
    }

    override fun eval(reader: Reader?, n: Bindings?): Any {
        TODO("Not yet implemented")
    }

    override fun getBindings(scope: Int): Bindings {
        TODO("Not yet implemented")
    }

    override fun put(key: String, value: Any?) {
        // port: wrapped like every Java value a script gets (SaiCompat wrap factory)
        usingContext { cx -> scope.put(key, scope, cx.wrapFactory.wrap(cx, scope, value, null)) }
    }

    // port: values as Nashorn's engine returns them (undefined -> null, JS strings -> String, wrapped Java objects
    //  unwrapped; SaiCompat.toJavaResult); 1.12 returned sai's own values (ConsString, Undefined, NativeJavaObject)
    override fun get(key: String): Any? = usingContext {
        tw.com.c_trec.rtmr.compat.script.SaiCompat.toJavaResult(ScriptableObject.getProperty(scope, key).takeIf { it != Scriptable.NOT_FOUND })
    }

    override fun getFactory(): ScriptEngineFactory {
        TODO("Not yet implemented")
    }

    override fun setBindings(bindings: Bindings?, scope: Int) {
        TODO("Not yet implemented")
    }

    override fun getContext(): ScriptContext {
        TODO("Not yet implemented")
    }

    override fun invokeMethod(thiz: Any, name: String, vararg args: Any?): Any {
        TODO("Not yet implemented")
    }

    override fun invokeFunction(name: String?, vararg args: Any?): Any? {
        usingContext { ctx ->
            // port: the function looked up through the scope chain (1.12: own properties only) like Nashorn's global
            val func = (ScriptableObject.getProperty(scope, name) as? Function)
                ?: throw NoSuchMethodException("No such function $name")
            // port: the Java primitive wrapping is the context's (SaiCompat.WRAP_FACTORY, never wrapped); 1.12 switched
            //  the shared wrap factory here. `this` is the script's global like a Nashorn invokeFunction (1.12: null).
            val wrapped = arrayOfNulls<Any>(args.size)
            for (i in args.indices) wrapped[i] = ctx.wrapFactory.wrap(ctx, scope, args[i], null)
            return tw.com.c_trec.rtmr.compat.script.SaiCompat.toJavaResult(func.call(ctx, scope, scope, wrapped))
        }
    }

    override fun <T : Any?> getInterface(clasz: Class<T>?): T {
        TODO("Not yet implemented")
    }

    override fun <T : Any?> getInterface(thiz: Any?, clasz: Class<T>?): T {
        TODO("Not yet implemented")
    }
}
