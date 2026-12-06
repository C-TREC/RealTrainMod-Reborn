package tw.com.c_trec.rtmr.compat.script;

import jdk.dynalink.CallSiteDescriptor;
import jdk.dynalink.NamedOperation;
import jdk.dynalink.NamespaceOperation;
import jdk.dynalink.Operation;
import jdk.dynalink.StandardNamespace;
import jdk.dynalink.StandardOperation;
import jdk.dynalink.beans.StaticClass;
import jdk.dynalink.linker.GuardedInvocation;
import jdk.dynalink.linker.GuardingDynamicLinker;
import jdk.dynalink.linker.LinkRequest;
import jdk.dynalink.linker.LinkerServices;
import jdk.dynalink.linker.support.Guards;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.function.Supplier;

/**
 * dynalink linker that lets pack scripts use legacy SRG / MCP member names on 1.20.4 objects
 * (see {@link LegacyMembers}). It only answers for names in the table and returns null otherwise, so every
 * other access falls through to Nashorn's normal bean linking.
 */
public final class LegacyMemberLinker implements GuardingDynamicLinker {
    private static final MethodHandle FIELD_GET;
    private static final MethodHandle FIELD_SET;
    private static final MethodHandle STATIC_GET;
    private static final MethodHandle BIND;
    private static final MethodHandle BIND_STATIC;
    private static final MethodHandle CALLABLE_CALL;

    static {
        try {
            MethodHandles.Lookup l = MethodHandles.lookup();
            FIELD_GET = l.findStatic(LegacyMemberLinker.class, "fieldGet", MethodType.methodType(Object.class, LegacyMembers.Field.class, Object.class));
            FIELD_SET = l.findStatic(LegacyMemberLinker.class, "fieldSet", MethodType.methodType(void.class, LegacyMembers.Field.class, Object.class, Object.class));
            STATIC_GET = l.findStatic(LegacyMemberLinker.class, "staticGet", MethodType.methodType(Object.class, Supplier.class, Object.class));
            BIND = l.findStatic(LegacyMemberLinker.class, "bind", MethodType.methodType(Object.class, LegacyMembers.Method.class, Object.class));
            BIND_STATIC = l.findStatic(LegacyMemberLinker.class, "bindStatic", MethodType.methodType(Object.class, LegacyMembers.StaticInvoker.class, Object.class));
            CALLABLE_CALL = l.findVirtual(Callable.class, "call", MethodType.methodType(Object.class, Object[].class));
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    /**
     * a legacy method looked up on an object, waiting for Nashorn's CALL. A functional interface object, so that Nashorn
     * treats it as a function (Bootstrap#isCallable): {@code typeof entity.func_70070_b === "function"} as for the 1.12
     * method, which pack scripts check before calling it (the call itself is linked by this linker)
     */
    public static final class Callable implements java.util.function.Function<Object[], Object> {
        private final Object self;
        private final LegacyMembers.Method method;
        private final LegacyMembers.StaticInvoker staticInvoker;

        Callable(Object self, LegacyMembers.Method method, LegacyMembers.StaticInvoker staticInvoker) {
            this.self = self;
            this.method = method;
            this.staticInvoker = staticInvoker;
        }

        public Object call(Object[] args) {
            return this.method != null ? this.method.invoker().invoke(this.self, args) : this.staticInvoker.invoke(args);
        }

        @Override
        public Object apply(Object[] args) {
            return this.call(args);
        }
    }

    @Override
    public GuardedInvocation getGuardedInvocation(LinkRequest request, LinkerServices services) throws Exception {
        Object receiver = request.getReceiver();
        if (receiver == null) return null;
        CallSiteDescriptor desc = request.getCallSiteDescriptor();
        Operation op = desc.getOperation();
        MethodType type = desc.getMethodType();

        if (receiver instanceof Callable && NamedOperation.getBaseOperation(op) == StandardOperation.CALL) {
            int argc = type.parameterCount() - 2; // callee, this, args...
            MethodHandle mh = MethodHandles.dropArguments(CALLABLE_CALL.asCollector(Object[].class, argc), 1, Object.class);
            return new GuardedInvocation(services.asType(mh, type), Guards.isOfClass(Callable.class, type));
        }

        if (!(op instanceof NamedOperation named) || !(named.getName() instanceof String name)) return null;
        Operation base = NamespaceOperation.getBaseOperation(named.getBaseOperation());
        boolean methodFirst = NamespaceOperation.getBaseOperation(named.getBaseOperation()) == StandardOperation.GET
                && named.getBaseOperation() instanceof NamespaceOperation ns && ns.getNamespace(0) == StandardNamespace.METHOD;

        if (receiver instanceof StaticClass sc) {
            Class<?> owner = sc.getRepresentedClass();
            if (base != StandardOperation.GET) return null;
            Supplier<Object> sf = LegacyMembers.findStaticField(owner, name);
            LegacyMembers.StaticInvoker sm = LegacyMembers.findStaticMethod(owner, name);
            if (sf == null && sm == null && LegacySrgLinks.isSrgName(name)) {
                sf = LegacySrgLinks.staticField(owner, name);
                sm = LegacySrgLinks.staticMethod(owner, name);
            }
            if (sf == null && sm == null && MojmapIndex.isMinecraftClass(owner)) {
                java.lang.reflect.Method[] ms = MojmapIndex.methods(owner, name, true);
                java.lang.reflect.Field fl = MojmapIndex.field(owner, name);
                if (fl != null && java.lang.reflect.Modifier.isStatic(fl.getModifiers())) sf = () -> ReflectiveCall.get(fl, null);
                if (ms.length > 0) sm = args -> ReflectiveCall.invoke(ms, null, args);
            }
            MethodHandle mh;
            if (sm != null && (methodFirst || sf == null)) {
                mh = BIND_STATIC.bindTo(sm);
            } else if (sf != null) {
                mh = STATIC_GET.bindTo(sf);
            } else {
                return null;
            }
            return new GuardedInvocation(services.asType(mh, type), Guards.getIdentityGuard(receiver));
        }

        Class<?> cls = receiver.getClass();
        boolean mc = MojmapIndex.isMinecraftClass(cls) || isMinecraftSubclass(cls);
        // SRG names on any Java object (RTMR's legacy shims carry the MCP names); script objects keep their own linking
        boolean srg = LegacySrgLinks.isSrgName(name) && !cls.getName().startsWith("jp.ngt.rtm.libs.nashorn.");
        if (!LegacyMembers.hasAnyFor(cls) && !mc && !srg) return null;
        MethodHandle guard = Guards.getClassGuard(cls);
        if (base == StandardOperation.GET) {
            LegacyMembers.Field f = LegacyMembers.findField(cls, name);
            LegacyMembers.Method m = LegacyMembers.findMethod(cls, name);
            if (f == null && m == null && srg) {
                f = LegacySrgLinks.field(cls, name);
                m = LegacySrgLinks.method(cls, name);
            }
            if (f == null && m == null && mc) {
                f = mojmapField(cls, name);
                m = mojmapMethod(cls, name);
            }
            MethodHandle mh;
            if (m != null && (methodFirst || f == null)) {
                mh = BIND.bindTo(m);
            } else if (f != null) {
                mh = FIELD_GET.bindTo(f);
            } else {
                return null;
            }
            return new GuardedInvocation(services.asType(mh, type), guard.asType(guard.type().changeParameterType(0, type.parameterType(0))));
        }
        if (base == StandardOperation.SET) {
            LegacyMembers.Field f = LegacyMembers.findField(cls, name);
            if (f == null && srg) f = LegacySrgLinks.field(cls, name);
            if (f == null && mc) f = mojmapField(cls, name);
            if (f == null || f.setter() == null) return null;
            MethodHandle mh = FIELD_SET.bindTo(f);
            return new GuardedInvocation(services.asType(mh, type), guard.asType(guard.type().changeParameterType(0, type.parameterType(0))));
        }
        return null;
    }


    /** RTM classes extend MC classes (EntityTrainBase extends Entity ...): inherited members need the index too */
    static boolean isMinecraftSubclass(Class<?> c) {
        for (Class<?> s = c.getSuperclass(); s != null; s = s.getSuperclass()) {
            if (MojmapIndex.isMinecraftClass(s)) return true;
        }
        return false;
    }

    static LegacyMembers.Field mojmapField(Class<?> cls, String name) {
        java.lang.reflect.Field fl = MojmapIndex.field(cls, name);
        if (fl == null || java.lang.reflect.Modifier.isStatic(fl.getModifiers())) return null;
        boolean ro = java.lang.reflect.Modifier.isFinal(fl.getModifiers());
        return new LegacyMembers.Field(o -> ReflectiveCall.get(fl, o), ro ? null : (o, v) -> ReflectiveCall.set(fl, o, v));
    }

    static LegacyMembers.Method mojmapMethod(Class<?> cls, String name) {
        java.lang.reflect.Method[] ms = MojmapIndex.methods(cls, name, false);
        return ms.length == 0 ? null : new LegacyMembers.Method((o, a) -> ReflectiveCall.invoke(ms, o, a));
    }
    private static Object fieldGet(LegacyMembers.Field f, Object self) {
        return f.getter().apply(self);
    }

    private static void fieldSet(LegacyMembers.Field f, Object self, Object value) {
        f.setter().accept(self, value);
    }

    private static Object staticGet(Supplier<Object> s, Object ignoredStaticClass) {
        // a value per reading script (PackPersona): the call site may be shared by scripts (fixRTM's Nashorn runtime
        // runs one compiled script in many globals), so the global is asked on every read, not at link time
        return s instanceof LegacyMembers.ScriptStatic ss ? ss.get(PackPersona.nashornGlobal()) : s.get();
    }

    private static Object bind(LegacyMembers.Method m, Object self) {
        return new Callable(self, m, null);
    }

    private static Object bindStatic(LegacyMembers.StaticInvoker m, Object ignoredStaticClass) {
        return new Callable(null, null, m);
    }
}
