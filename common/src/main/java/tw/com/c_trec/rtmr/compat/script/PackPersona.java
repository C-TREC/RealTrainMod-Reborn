package tw.com.c_trec.rtmr.compat.script;

import jp.ngt.rtm.RTMCore;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.regex.Pattern;

/**
 * Per-pack KaizPatchX persona: the scripts of the packs listed in rtm.cfg
 * {@code Script/kaizPatchXPersonaPacks} read {@code RTMCore.VERSION} as {@link #KPX_VERSION} ("2.4.24 KaizPatchX/1.10.4":
 * contains "2.4" / "2.4.24" and "KaizPatch", not "1.7.10"), so their KaizPatchX branches run (E259: brake notches
 * from the train config, 9 instead of 8); all other scripts, and every Java caller (the constant), see "2.4.24".
 * <p>
 * Pack identifier: the pack's file / folder name as in mods/ or resourcepacks/rtm/ (fixRTM's FIXModelPack#file), * and ?
 * allowed. Decided by the calling script's pack: each script's global (Nashorn {@code Global}, sai {@code ScriptScope})
 * is marked when the script is set up, before its top-level code runs ({@code ScriptUtil#doScript}, fixRTM's
 * {@code getScriptAndDoScript} through {@link #loading}), from the pack the script file was loaded from. An access to
 * {@code RTMCore.VERSION} then asks for the global it runs in: Nashorn's current global (set for every call into the
 * script, Java adapters included), sai: the top-level scope of the class wrapper (Packages / Java.type /
 * importPackage give each script its own). Scripts pulled in with {@code //include} run in the including script's
 * global (pasted into it, or fixRTM's import function evaluating them with the including scope), so the including
 * script's pack decides, whichever pack the included file comes from.
 * <p>
 * The list in effect when a script is set up counts: a change applies when the packs load next (restart, pack reload).
 * On a server the server's list counts for the client too (PacketServerSettings): scripts run on both sides.
 * <p>
 * Dev override: {@code -Drtm.persona.kpx=true} every pack / {@code false} none; {@code -Drtm.persona.kpx.version=<text>}
 * the persona text.
 */
public final class PackPersona {
    private PackPersona() {
    }

    public static final String KPX_VERSION = System.getProperty("rtm.persona.kpx.version", RTMCore.VERSION + " KaizPatchX/1.10.4");

    /** the rtm.cfg default: the E259 pack ("E259-1.7.10.zip") */
    public static final String DEFAULT_PACKS = "E259-1.7.10*";

    /** packs verified to work better with the persona (marked "recommended" on the screens) */
    private static final List<Pattern> RECOMMENDED = compile("E259-1.7.10*");

    /** -Drtm.persona.kpx: null = rtm.cfg, true = every pack, false = none */
    private static final Boolean OVERRIDE = System.getProperty("rtm.persona.kpx") == null ? null : Boolean.getBoolean("rtm.persona.kpx");

    /** the pack list of rtm.cfg (RTMConfig#syncConfig) */
    private static volatile String packs = DEFAULT_PACKS;
    private static volatile List<Pattern> patterns = compile(DEFAULT_PACKS);
    /** the server's list while this client is on a server (PacketServerSettings), null = none */
    private static volatile List<Pattern> serverPatterns;
    private static volatile String serverPacks;

    /** script globals of persona packs (weak: a global is dropped with its script) */
    private static final Map<Object, Boolean> KPX_GLOBALS = Collections.synchronizedMap(new WeakHashMap<>());
    private static volatile boolean any;

    /** the pack of the script being set up on this thread (fixRTM runtimes: exec does not get the pack) */
    private static final ThreadLocal<String> LOADING = new ThreadLocal<>();

    public static void setPacks(String list) {
        String l = list == null ? "" : list;
        if (!l.equals(packs)) {
            patterns = compile(l);
            packs = l;
            RTMCore.LOGGER.info("[persona] KaizPatchX persona packs: {}", l.isEmpty() ? "(none)" : l);
        }
    }

    public static String packs() {
        return packs;
    }

    /** a client on a server: the server's list (null = left the server) */
    public static void setServerPacks(String list) {
        serverPacks = list;
        serverPatterns = list == null ? null : compile(list);
    }

    public static String serverPacks() {
        return serverPacks;
    }

    /** list entries: names of the pack file / folder, separated by "," or ";", with * and ?, case ignored */
    static List<Pattern> compile(String list) {
        List<Pattern> out = new ArrayList<>();
        for (String g : entries(list)) {
            StringBuilder re = new StringBuilder();
            for (char c : g.toCharArray()) {
                if (c == '*') re.append(".*");
                else if (c == '?') re.append('.');
                else re.append(Pattern.quote(String.valueOf(c)));
            }
            out.add(Pattern.compile(re.toString(), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE));
        }
        return out;
    }

    static List<String> entries(String list) {
        List<String> out = new ArrayList<>();
        if (list == null) return out;
        for (String s : list.split("[,;]")) {
            if (!s.trim().isEmpty()) out.add(s.trim());
        }
        return out;
    }

    private static boolean matches(List<Pattern> ps, String packName) {
        if (packName == null) return false;
        for (Pattern p : ps) {
            if (p.matcher(packName).matches()) return true;
        }
        return false;
    }

    /**
     * whether scripts of this pack (its file / folder name) get the persona (a server's list wins on its clients, the
     * player's choice for a pack of that server wins over the server's list: pack manager)
     */
    public static boolean isPersonaPack(String packName) {
        if (OVERRIDE != null) return OVERRIDE;
        Boolean own = tw.com.c_trec.rtmr.serverpack.ServerPacks.personaOverride(packName);
        if (own != null) return own;
        return isServerPersonaPack(packName);
    }

    /** what the lists alone say (the server's list on a server): the server's choice for its packs */
    public static boolean isServerPersonaPack(String packName) {
        List<Pattern> server = serverPatterns;
        return matches(server != null ? server : patterns, packName);
    }

    /** whether the list {@code list} gives this pack the persona (screens: a working copy) */
    public static boolean isPersonaPack(String list, String packName) {
        return matches(compile(list), packName);
    }

    /** packs verified to benefit (E259) */
    public static boolean isRecommended(String packName) {
        return matches(RECOMMENDED, packName);
    }

    /**
     * {@code list} with the pack turned on (its file name added) or off (every entry matching it removed; other packs
     * an entry pattern matched keep it only if written out again by the caller)
     */
    public static String withPack(String list, String packName, boolean on) {
        Set<String> out = new LinkedHashSet<>();
        for (String e : entries(list)) {
            if (on || !matches(compile(e), packName)) out.add(e);
        }
        if (on && !matches(compile(String.join(",", out)), packName)) out.add(packName);
        return String.join(",", out);
    }

    /** marks a script global (Nashorn Global, sai scope) as one of a script of {@code packName} */
    public static void bind(Object global, String packName) {
        if (global == null || !isPersonaPack(packName)) return;
        KPX_GLOBALS.put(global, Boolean.TRUE);
        any = true;
        RTMCore.LOGGER.debug("[persona] KaizPatchX persona for a script of {}", packName);
    }

    /** the Nashorn global of an engine (ScriptUtil#doScript, fixRTM's Nashorn runtime: its engine-scope bindings) */
    public static void bindNashorn(Object engineScopeBindings, String packName) {
        if (!isPersonaPack(packName) || !(engineScopeBindings instanceof jp.ngt.rtm.libs.nashorn.api.scripting.ScriptObjectMirror m)) return;
        // the Global behind the mirror: ScriptUtils.unwrap only unwraps while that global is current, so a function is
        // called through the mirror (callMember makes its global current) and takes Context.getGlobal() there
        String key = "__rtmr_persona_bind__";
        m.put(key, new jp.ngt.rtm.libs.nashorn.api.scripting.AbstractJSObject() {
            @Override
            public Object call(Object thiz, Object... args) {
                bind(nashornGlobal(), packName);
                return null;
            }

            @Override
            public boolean isFunction() {
                return true;
            }
        });
        try {
            m.callMember(key);
        } finally {
            m.remove(key);
        }
    }

    /** fixRTM getScriptAndDoScript: the pack of the script that {@code runtime.exec} sets up on this thread */
    public static String loading(String packName) {
        String prev = LOADING.get();
        LOADING.set(packName);
        return prev;
    }

    public static void loadingDone(String previous) {
        if (previous == null) LOADING.remove();
        else LOADING.set(previous);
    }

    /** the pack set by {@link #loading} on this thread, null = none */
    public static String loadingPack() {
        return LOADING.get();
    }

    /** script file -> pack name ("" = unknown); one model's script is set up for every model using it */
    private static final Map<String, String> PACK_OF = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * the pack a script file comes from: its file / folder name (fixRTM's file loader, the same lookup that read the
     * script), null when unknown
     */
    public static String packOf(String scriptFile) {
        if (scriptFile == null) return null;
        String p = PACK_OF.computeIfAbsent(scriptFile, f -> {
            String n = lookUpPack(f);
            return n != null ? n : "";
        });
        return p.isEmpty() ? null : p;
    }

    /** the packs were loaded again (ModelPackManager#clearCache): a file may come from another pack now */
    public static void clearPackCache() {
        PACK_OF.clear();
    }

    private static String lookUpPack(String scriptFile) {
        try {
            com.anatawa12.fixRtm.io.FIXResource r = com.anatawa12.fixRtm.io.FIXFileLoader.INSTANCE.getResource(new jp.ngt.ngtlib.io.ResourceLocationCustom(scriptFile));
            try {
                r.getInputStream().close();
            } catch (java.io.IOException ignored) {
                // the stream was opened only to find the file's pack, which is known now
            }
            return r.getPack().getFile().getName();
        } catch (Exception e) {
            // getResource throws an undeclared FileNotFoundException for a file in no pack: the pack is unknown
            return null;
        }
    }

    /** RTMCore.VERSION as the script whose global this is reads it */
    public static String version(Object scriptGlobal) {
        if (any && scriptGlobal != null && KPX_GLOBALS.containsKey(scriptGlobal)) return KPX_VERSION;
        return RTMCore.VERSION;
    }

    /** the current Nashorn global (null outside a Nashorn script call) */
    static Object nashornGlobal() {
        return jp.ngt.rtm.libs.nashorn.internal.runtime.Context.getGlobal();
    }

    static String describe() {
        return OVERRIDE != null ? "-Drtm.persona.kpx=" + OVERRIDE : packs.isEmpty() ? "(none)" : packs;
    }

    static {
        if (OVERRIDE != null) {
            RTMCore.LOGGER.warn("[persona] DEV: -Drtm.persona.kpx={}: {} pack scripts read RTMCore.VERSION as \"{}\"", OVERRIDE, OVERRIDE ? "all" : "no", KPX_VERSION);
        }
    }
}
