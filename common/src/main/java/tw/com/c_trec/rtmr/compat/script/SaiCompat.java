package tw.com.c_trec.rtmr.compat.script;

import com.anatawa12.sai.BaseFunction;
import com.anatawa12.sai.Context;
import com.anatawa12.sai.Function;
import com.anatawa12.sai.ImporterTopLevel;
import com.anatawa12.sai.NativeArray;
import com.anatawa12.sai.NativeJavaClass;
import com.anatawa12.sai.NativeJavaObject;
import com.anatawa12.sai.NativeJavaPackage;
import com.anatawa12.sai.NativeObject;
import com.anatawa12.sai.ScriptRuntime;
import com.anatawa12.sai.Scriptable;
import com.anatawa12.sai.ScriptableObject;
import com.anatawa12.sai.Undefined;
import com.anatawa12.sai.WrapFactory;
import com.anatawa12.sai.Wrapper;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * The script compatibility of the Nashorn path for the sai runtime (fixRTM scripting mode cache-with-sai, a Rhino fork):
 * <ul>
 * <li>legacy SRG / MCP member names on 1.20.1 objects and classes ({@link LegacyMembers}, production: Mojang names
 * through {@link MojmapIndex}), looked up before the object's own members like {@link LegacyMemberLinker} (a dynalink
 * linker ahead of Nashorn's bean linker) does: {@link WrapFactoryImpl} wraps such objects / classes in
 * {@link LegacyJavaObject} / {@link LegacyJavaClass};</li>
 * <li>Java values like Nashorn hands them to scripts: Java strings, numbers and booleans are JS primitives
 * ({@code typeof s == "string"}, {@code s === "x"}), not wrapped Java objects;</li>
 * <li>the Nashorn {@code Java} object ({@code type}, {@code from}, {@code to}, {@code extend}, {@code isType},
 * {@code isJavaObject}, {@code typeName}) and mozilla_compat's {@code importPackage} / {@code importClass}
 * ({@link ScriptScope}: imported packages searched in import order on a global name miss, the found class kept on the
 * global; a string or a non-package argument is accepted like Nashorn instead of throwing).</li>
 * </ul>
 * Legacy class names (1.7.10 / 1.12.2, LWJGL2) come from the sai class loader (ScriptCompiledClassCache.Loader), which
 * answers {@link LegacyClassAliases} like the Nashorn {@code Context#findClass} mixin.
 */
public final class SaiCompat {
    private SaiCompat() {
    }

    public static final WrapFactory WRAP_FACTORY = new WrapFactoryImpl();

    private static final Object NONE = new Object();

    /** legacy instance member (LegacyMembers.Field / Method) by class and name; NONE = the name is not a legacy one */
    private static final ClassValue<Map<String, Object>> INSTANCE = new ClassValue<>() {
        @Override
        protected Map<String, Object> computeValue(Class<?> type) {
            return new ConcurrentHashMap<>();
        }
    };
    /** legacy static member (Supplier = field, LegacyMembers.StaticInvoker = method) by class and name */
    private static final ClassValue<Map<String, Object>> STATIC = new ClassValue<>() {
        @Override
        protected Map<String, Object> computeValue(Class<?> type) {
            return new ConcurrentHashMap<>();
        }
    };
    /** objects of this class may have legacy members (the Nashorn linker answers for them) */
    private static final ClassValue<Boolean> INSTANCE_CAPABLE = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> c) {
            return LegacyMembers.hasAnyFor(c) || srgCapable(c) || (MojmapIndex.active() && (MojmapIndex.isMinecraftClass(c) || LegacyMemberLinker.isMinecraftSubclass(c)));
        }
    };
    private static final ClassValue<Boolean> STATIC_CAPABLE = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> c) {
            return LegacyMembers.hasAnyStaticFor(c) || srgCapable(c) || (MojmapIndex.active() && MojmapIndex.isMinecraftClass(c));
        }
    };

    /** classes a script can use SRG names on (LegacySrgLinks): Minecraft's, and RTM's / RTMR's (the legacy shims) */
    private static boolean srgCapable(Class<?> c) {
        String n = c.getName();
        return MojmapIndex.isMinecraftClass(c) || LegacyMemberLinker.isMinecraftSubclass(c) || n.startsWith("tw.com.c_trec.rtmr.") || n.startsWith("jp.ngt.");
    }

    /** same order as LegacyMemberLinker: the legacy table, the SRG links, then (production, Minecraft classes) the Mojang-name index */
    static Object instanceMember(Class<?> cls, String name) {
        Map<String, Object> m = INSTANCE.get(cls);
        Object r = m.get(name);
        if (r == null) {
            LegacyMembers.Field f = LegacyMembers.findField(cls, name);
            LegacyMembers.Method mt = LegacyMembers.findMethod(cls, name);
            if (f == null && mt == null && LegacySrgLinks.isSrgName(name)) {
                f = LegacySrgLinks.field(cls, name);
                mt = LegacySrgLinks.method(cls, name);
            }
            if (f == null && mt == null && MojmapIndex.active() && (MojmapIndex.isMinecraftClass(cls) || LegacyMemberLinker.isMinecraftSubclass(cls))) {
                f = LegacyMemberLinker.mojmapField(cls, name);
                mt = LegacyMemberLinker.mojmapMethod(cls, name);
            }
            // a plain property read (Rhino cannot tell a read from a call): the field, else the method, like the
            // Nashorn linker for GET without the METHOD namespace
            r = f != null ? f : mt != null ? mt : NONE;
            m.put(name, r);
        }
        return r == NONE ? null : r;
    }

    static Object staticMember(Class<?> cls, String name) {
        Map<String, Object> m = STATIC.get(cls);
        Object r = m.get(name);
        if (r == null) {
            Supplier<Object> sf = LegacyMembers.findStaticField(cls, name);
            LegacyMembers.StaticInvoker sm = LegacyMembers.findStaticMethod(cls, name);
            if (sf == null && sm == null && LegacySrgLinks.isSrgName(name)) {
                sf = LegacySrgLinks.staticField(cls, name);
                sm = LegacySrgLinks.staticMethod(cls, name);
            }
            if (sf == null && sm == null && MojmapIndex.active() && MojmapIndex.isMinecraftClass(cls)) {
                java.lang.reflect.Method[] ms = MojmapIndex.methods(cls, name, true);
                java.lang.reflect.Field fl = MojmapIndex.field(cls, name);
                if (fl != null && java.lang.reflect.Modifier.isStatic(fl.getModifiers())) sf = () -> ReflectiveCall.get(fl, null);
                if (ms.length > 0) sm = args -> ReflectiveCall.invoke(ms, null, args);
            }
            r = sf != null ? sf : sm != null ? sm : NONE;
            m.put(name, r);
        }
        return r == NONE ? null : r;
    }

    /**
     * a script value as the Nashorn path hands it to the legacy table's accessors (undefined as Nashorn's undefined,
     * JS strings as String, wrapped Java objects unwrapped); JS objects stay sai objects (a JS array is a java.util.List,
     * an object a java.util.Map) - sai's own JSObject mirror needs an entered context for every access
     */
    static Object toJava(Object v) {
        if (v instanceof Wrapper w) return w.unwrap();
        if (v == Undefined.instance) return jp.ngt.rtm.libs.nashorn.internal.runtime.ScriptRuntime.UNDEFINED;
        if (v instanceof CharSequence cs && !(v instanceof String)) return cs.toString();
        return v;
    }

    /**
     * a value returned to Java by the sai engine (invokeFunction, engine.get) as Nashorn's engine returns it:
     * undefined -> null, JS strings -> String, wrapped Java objects unwrapped; JS objects as in {@link #toJava}
     */
    public static Object toJavaResult(Object v) {
        if (v == null || v == Undefined.instance) return null;
        if (v instanceof Wrapper w) return w.unwrap();
        if (v instanceof CharSequence cs && !(v instanceof String)) return cs.toString();
        return v;
    }

    static Object wrap(Scriptable scope, Object v) {
        Context cx = Context.getCurrentContext();
        return cx.getWrapFactory().wrap(cx, ScriptableObject.getTopLevelScope(scope), v, null);
    }

    static final class WrapFactoryImpl extends WrapFactory {
        WrapFactoryImpl() {
            // Nashorn: Java String / numbers / Boolean are JS primitives
            setJavaPrimitiveWrap(false);
        }

        @Override
        public Scriptable wrapAsJavaObject(Context cx, Scriptable scope, Object javaObject, Class<?> staticType) {
            // List / Map keep sai's index / key access; Nashorn JSObjects their adapters
            if (!(javaObject instanceof List) && !(javaObject instanceof Map) && INSTANCE_CAPABLE.get(javaObject.getClass())) {
                return new LegacyJavaObject(scope, javaObject, staticType);
            }
            return super.wrapAsJavaObject(cx, scope, javaObject, staticType);
        }

        @Override
        public Scriptable wrapJavaClass(Context cx, Scriptable scope, Class<?> javaClass) {
            if (STATIC_CAPABLE.get(javaClass) || LegacyInstanceof.handles(javaClass)) {
                return new LegacyJavaClass(scope, javaClass);
            }
            return super.wrapJavaClass(cx, scope, javaClass);
        }
    }

    /** a Java object whose class has legacy members: those first (Nashorn linker order), then sai's own members */
    public static final class LegacyJavaObject extends NativeJavaObject {
        private static final long serialVersionUID = 1L;

        public LegacyJavaObject() {
        }

        LegacyJavaObject(Scriptable scope, Object javaObject, Class<?> staticType) {
            super(scope, javaObject, staticType);
        }

        @Override
        public boolean has(String name, Scriptable start) {
            return (this.javaObject != null && instanceMember(this.javaObject.getClass(), name) != null) || super.has(name, start);
        }

        @Override
        public Object get(String name, Scriptable start) {
            if (this.javaObject != null) {
                Object m = instanceMember(this.javaObject.getClass(), name);
                if (m instanceof LegacyMembers.Field f) {
                    return SaiCompat.wrap(this, f.getter().apply(this.javaObject));
                }
                if (m instanceof LegacyMembers.Method mt) {
                    return new LegacyFunction(this, this.javaObject, mt.invoker(), null, name);
                }
            }
            return super.get(name, start);
        }

        @Override
        public void put(String name, Scriptable start, Object value) {
            if (this.javaObject != null && instanceMember(this.javaObject.getClass(), name) instanceof LegacyMembers.Field f && f.setter() != null) {
                f.setter().accept(this.javaObject, toJava(value));
                return;
            }
            super.put(name, start, value);
        }
    }

    /** a Java class with legacy static members (or, in production, a Minecraft class) */
    public static final class LegacyJavaClass extends NativeJavaClass {
        private static final long serialVersionUID = 1L;

        public LegacyJavaClass() {
        }

        LegacyJavaClass(Scriptable scope, Class<?> cls) {
            super(scope, cls);
        }

        @Override
        public boolean has(String name, Scriptable start) {
            return staticMember(getClassObject(), name) != null || super.has(name, start);
        }

        /** {@code x instanceof} this class: the 1.12 answer for legacy blocks / marker classes (LegacyInstanceof) */
        @Override
        public boolean hasInstance(Scriptable value) {
            if (value instanceof Wrapper w && !(value instanceof NativeJavaClass)) {
                Boolean r = LegacyInstanceof.test(getClassObject(), w.unwrap());
                if (r != null) return r;
            }
            return super.hasInstance(value);
        }

        @Override
        @SuppressWarnings("unchecked")
        public Object get(String name, Scriptable start) {
            Object m = staticMember(getClassObject(), name);
            if (m instanceof LegacyMembers.ScriptStatic ss) {
                // a value per reading script (PackPersona): this wrapper belongs to the script whose Packages /
                // Java.type / importPackage made it (its top-level scope; //include runs in the including scope)
                return SaiCompat.wrap(this, ss.get(ScriptableObject.getTopLevelScope(this)));
            }
            if (m instanceof Supplier<?> sf) {
                return SaiCompat.wrap(this, ((Supplier<Object>) sf).get());
            }
            if (m instanceof LegacyMembers.StaticInvoker sm) {
                return new LegacyFunction(this, null, null, sm, name);
            }
            return super.get(name, start);
        }
    }

    /** a legacy method looked up on an object or class (the Nashorn path's LegacyMemberLinker.Callable) */
    static final class LegacyFunction extends BaseFunction {
        private static final long serialVersionUID = 1L;
        private final transient Object self;
        private final transient LegacyMembers.Invoker<Object> invoker;
        private final transient LegacyMembers.StaticInvoker staticInvoker;
        private final String name;

        LegacyFunction(Scriptable parent, Object self, LegacyMembers.Invoker<Object> invoker, LegacyMembers.StaticInvoker staticInvoker, String name) {
            this.self = self;
            this.invoker = invoker;
            this.staticInvoker = staticInvoker;
            this.name = name;
            setParentScope(ScriptableObject.getTopLevelScope(parent));
        }

        @Override
        public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
            Object[] a = new Object[args.length];
            for (int i = 0; i < args.length; i++) a[i] = toJava(args[i]);
            Object r;
            try {
                r = this.invoker != null ? this.invoker.invoke(this.self, a) : this.staticInvoker.invoke(a);
            } catch (RuntimeException | Error e) {
                throw e;
            } catch (Throwable t) {
                // a checked exception of the Java call (Class.forName's ClassNotFoundException): what sai's own Java
                // method calls give a script's catch (a WrappedException; Nashorn hands the exception itself)
                throw new com.anatawa12.sai.WrappedException(t);
            }
            return cx.getWrapFactory().wrap(cx, getParentScope(), r, null);
        }

        @Override
        public String getFunctionName() {
            return this.name;
        }
    }

    // ---------------------------------------------------------------- Java object, importPackage / importClass

    /** a class by name for Java.type / importPackage: aliases and misses answered by the sai class loader */
    static Class<?> findClass(Context cx, String name) {
        switch (name) {
            case "boolean": return boolean.class;
            case "byte": return byte.class;
            case "char": return char.class;
            case "short": return short.class;
            case "int": return int.class;
            case "long": return long.class;
            case "float": return float.class;
            case "double": return double.class;
            case "void": return void.class;
            default:
        }
        if (name.endsWith("[]")) {
            Class<?> c = findClass(cx, name.substring(0, name.length() - 2));
            return c == null ? null : c.arrayType();
        }
        try {
            return cx.getApplicationClassLoader().loadClass(name);
        } catch (ClassNotFoundException | NoClassDefFoundError | IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * the class wrapper the script's own {@code Packages} object gives for a dotted class name (the same object as
     * {@code Packages.a.b.C}: lookups, aliases and misses of the sai class loader, wrapper cached per package object);
     * null when there is no such class
     */
    static Scriptable classFromPackages(Scriptable top, String name) {
        Object cur = ScriptableObject.getProperty(top, "Packages");
        int start = 0;
        while (true) {
            if (!(cur instanceof NativeJavaPackage pkg)) return null;
            int dot = name.indexOf('.', start);
            String part = dot < 0 ? name.substring(start) : name.substring(start, dot);
            if (part.isEmpty()) return null;
            cur = pkg.get(part, pkg);
            if (dot < 0) break;
            start = dot + 1;
        }
        return cur instanceof NativeJavaClass c ? c : null;
    }

    private static Class<?> classArg(Context cx, Object o) {
        if (o instanceof NativeJavaClass c) return c.getClassObject();
        if (o instanceof Wrapper w && w.unwrap() instanceof Class<?> c) return c;
        if (o instanceof CharSequence s) {
            Class<?> c = findClass(cx, s.toString());
            if (c == null) throw ScriptRuntime.typeError("Unknown class " + s);
            return c;
        }
        throw ScriptRuntime.typeError(Context.toString(o) + " is not a Java class");
    }

    private abstract static class Fn extends BaseFunction {
        private static final long serialVersionUID = 1L;
        private final String name;

        Fn(Scriptable scope, String name) {
            this.name = name;
            ScriptRuntime.setFunctionProtoAndParent(this, scope);
        }

        @Override
        public String getFunctionName() {
            return this.name;
        }
    }

    /** defines Nashorn's {@code Java} object on the shared base scope */
    public static void defineJava(Context cx, ScriptableObject scope) {
        LegacyMappings.init();
        ScriptableObject java = (ScriptableObject) cx.newObject(scope);
        java.defineProperty("type", new Fn(scope, "type") {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                if (args.length < 1) throw ScriptRuntime.typeError("Java.type needs a class name");
                String name = Context.toString(args[0]);
                Scriptable top = ScriptableObject.getTopLevelScope(scope);
                // the script's own Packages wrapper (Nashorn: Java.type(n) === Packages.n); primitives / arrays wrapped here
                Class<?> c = findClass(cx, name);
                if (c == null) throw new RuntimeException(new ClassNotFoundException(name));
                if (!c.isPrimitive() && !c.isArray()) {
                    Scriptable viaPackages = classFromPackages(top, name);
                    if (viaPackages != null) return viaPackages;
                }
                return cx.getWrapFactory().wrapJavaClass(cx, top, c);
            }
        }, ScriptableObject.DONTENUM | ScriptableObject.READONLY);
        java.defineProperty("from", new Fn(scope, "from") {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                Object o = args.length > 0 ? args[0] : null;
                if (o instanceof Wrapper w) o = w.unwrap();
                Object[] elems;
                if (o != null && o.getClass().isArray()) {
                    elems = new Object[Array.getLength(o)];
                    for (int i = 0; i < elems.length; i++) elems[i] = Array.get(o, i);
                } else if (o instanceof Collection<?> c) {
                    elems = c.toArray();
                } else if (o instanceof NativeArray a) {
                    return a;
                } else {
                    throw ScriptRuntime.typeError("Java.from: " + Context.toString(args.length > 0 ? args[0] : null) + " is not a Java array or collection");
                }
                Scriptable top = ScriptableObject.getTopLevelScope(scope);
                for (int i = 0; i < elems.length; i++) elems[i] = cx.getWrapFactory().wrap(cx, top, elems[i], null);
                return cx.newArray(top, elems);
            }
        }, ScriptableObject.DONTENUM | ScriptableObject.READONLY);
        java.defineProperty("to", new Fn(scope, "to") {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                Object o = args.length > 0 ? args[0] : null;
                Class<?> type = args.length > 1 && args[1] != Undefined.instance ? classArg(cx, args[1]) : Object[].class;
                if (!(o instanceof Scriptable s)) throw ScriptRuntime.typeError("Java.to: " + Context.toString(o) + " is not a script object");
                long len = ScriptRuntime.toUint32(ScriptableObject.getProperty(s, "length"));
                Scriptable top = ScriptableObject.getTopLevelScope(scope);
                if (type.isArray()) {
                    Class<?> ct = type.getComponentType();
                    Object arr = Array.newInstance(ct, (int) len);
                    for (int i = 0; i < len; i++) {
                        Object e = ScriptableObject.getProperty(s, i);
                        Array.set(arr, i, Context.jsToJava(e == Scriptable.NOT_FOUND ? Undefined.instance : e, ct));
                    }
                    return cx.getWrapFactory().wrap(cx, top, arr, type);
                }
                if (type == List.class || type == Collection.class || type == ArrayList.class) {
                    List<Object> l = new ArrayList<>();
                    for (int i = 0; i < len; i++) l.add(toJavaResult(ScriptableObject.getProperty(s, i)));
                    return cx.getWrapFactory().wrap(cx, top, l, type);
                }
                throw ScriptRuntime.typeError("Java.to: unsupported target type " + type.getName());
            }
        }, ScriptableObject.DONTENUM | ScriptableObject.READONLY);
        java.defineProperty("extend", new Fn(scope, "extend") {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                List<Object> types = new ArrayList<>();
                Object impl = null;
                for (Object a : args) {
                    if (a instanceof NativeJavaClass) types.add(a);
                    else if (a instanceof NativeObject) impl = a;
                    else throw ScriptRuntime.typeError("Java.extend: " + Context.toString(a) + " is not a Java class");
                }
                if (types.isEmpty()) throw ScriptRuntime.typeError("Java.extend needs at least one type");
                final Object classImpl = impl;
                // a constructor like Nashorn's adapter class: new X(implementation, ctorArgs...) -> JavaAdapter(types..., implementation, ctorArgs...)
                return new Fn(scope, "extend") {
                    @Override
                    public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                        return construct(cx, scope, args);
                    }

                    @Override
                    public Scriptable construct(Context cx, Scriptable scope, Object[] args) {
                        List<Object> a = new ArrayList<>(types);
                        if (classImpl != null) a.add(classImpl);
                        for (Object x : args) a.add(x);
                        Scriptable top = ScriptableObject.getTopLevelScope(scope);
                        Function adapter = (Function) ScriptableObject.getProperty(top, "JavaAdapter");
                        return adapter.construct(cx, top, a.toArray());
                    }
                };
            }
        }, ScriptableObject.DONTENUM | ScriptableObject.READONLY);
        java.defineProperty("isType", new Fn(scope, "isType") {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                return args.length > 0 && args[0] instanceof NativeJavaClass;
            }
        }, ScriptableObject.DONTENUM | ScriptableObject.READONLY);
        java.defineProperty("isJavaObject", new Fn(scope, "isJavaObject") {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                if (args.length == 0) return false;
                Object o = args[0];
                return (o instanceof Wrapper && !(o instanceof NativeJavaClass)) || (o != null && !(o instanceof Scriptable) && !(o instanceof CharSequence)
                        && !(o instanceof Number) && !(o instanceof Boolean) && o != Undefined.instance);
            }
        }, ScriptableObject.DONTENUM | ScriptableObject.READONLY);
        java.defineProperty("typeName", new Fn(scope, "typeName") {
            @Override
            public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                return args.length > 0 && args[0] instanceof NativeJavaClass c ? c.getClassObject().getName() : Undefined.instance;
            }
        }, ScriptableObject.DONTENUM | ScriptableObject.READONLY);
        scope.defineProperty("Java", java, ScriptableObject.DONTENUM | ScriptableObject.READONLY);
    }

    /**
     * the global scope of one pack script: sai's ImporterTopLevel (Packages, JavaImporter, the standard objects) with
     * mozilla_compat's importPackage / importClass, as the Nashorn path loads them ("nashorn:mozilla_compat.js")
     */
    public static final class ScriptScope extends ImporterTopLevel {
        private static final long serialVersionUID = 1L;
        private static final String PKG_PREFIX = "[JavaPackage ";
        private static final String[] NO_PACKAGES = new String[0];
        private static final ThreadLocal<int[]> RESOLVING = ThreadLocal.withInitial(() -> new int[1]);
        /**
         * imported package names in import order (mozilla_compat: the first package with the class wins); replaced,
         * never changed in place. Not initialized by a field initializer: ImporterTopLevel's constructor already reads
         * globals through {@link #get}.
         */
        private volatile String[] packages;
        /** names no imported package has (dropped by importPackage: a later import may have them) */
        private transient volatile java.util.Set<String> missing;

        public ScriptScope() {
        }

        public ScriptScope(Context cx) {
            super(cx, false);
            defineProperty("importPackage", new Fn(this, "importPackage") {
                @Override
                public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                    ScriptScope.this.importPackages(args);
                    return Undefined.instance;
                }
            }, DONTENUM);
            defineProperty("importClass", new Fn(this, "importClass") {
                @Override
                public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
                    for (Object a : args) {
                        if (!(a instanceof NativeJavaClass c)) throw ScriptRuntime.typeError(Context.toString(a) + " is not a Java class");
                        String n = c.getClassObject().getName();
                        ScriptScope.this.put(n.substring(n.lastIndexOf('.') + 1), ScriptScope.this, c);
                    }
                    return Undefined.instance;
                }
            }, DONTENUM);
        }

        private synchronized void importPackages(Object[] args) {
            List<String> l = new ArrayList<>(java.util.Arrays.asList(this.packages != null ? this.packages : NO_PACKAGES));
            for (Object a : args) {
                // mozilla_compat: String(arg) with the "[JavaPackage x]" prefix taken off; anything else is kept as it
                // is (a class argument then never matches, as in Nashorn)
                String n = Context.toString(a);
                if (a instanceof NativeJavaPackage && n.startsWith(PKG_PREFIX)) n = n.substring(PKG_PREFIX.length(), n.length() - 1);
                l.add(n);
            }
            this.packages = l.toArray(NO_PACKAGES);
            this.missing = null;
        }

        /**
         * a global name: own property, else (not on the prototype, i.e. the shared base scope) a class of an
         * imported package - mozilla_compat's __noSuchProperty__, which Nashorn consults for reads only after the
         * whole global chain missed (has() / declarations do not look into the packages)
         */
        @Override
        public Object get(String name, Scriptable start) {
            Object r = super.get(name, start);
            if (r != NOT_FOUND) return r;
            String[] pk = this.packages;
            if (pk == null || pk.length == 0) return NOT_FOUND;
            java.util.Set<String> miss = this.missing;
            if (miss != null && miss.contains(name)) return NOT_FOUND;
            Scriptable proto = getPrototype();
            if (proto != null && ScriptableObject.hasProperty(proto, name)) return NOT_FOUND;
            Context cx = Context.getCurrentContext();
            // a lookup made while resolving one (sai looks up "JavaPackage" for a new package object) is not imported
            if (cx == null || RESOLVING.get()[0] != 0) return NOT_FOUND;
            int[] depth = RESOLVING.get();
            depth[0]++;
            try {
                for (String p : pk) {
                    // the class loader first (misses are remembered there), then the script's Packages wrapper of it
                    String full = p + "." + name;
                    if (findClass(cx, full) == null) continue;
                    Scriptable type = classFromPackages(this, full);
                    if (type != null) {
                        // mozilla_compat: global[name] = type
                        put(name, this, type);
                        return type;
                    }
                }
            } finally {
                depth[0]--;
            }
            synchronized (this) {
                if (this.packages == pk) {
                    if (this.missing == null) this.missing = ConcurrentHashMap.newKeySet();
                    this.missing.add(name);
                }
            }
            return NOT_FOUND;
        }
    }
}
