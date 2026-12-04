import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/**
 * Generates the SRG link table that lets pack scripts written for 1.7.10 / 1.12.2 use any SRG member name
 * (func_xxx / field_xxx) on 1.20.1 objects, and the legacy class name table.
 *
 * <p>How a name is linked: SRG ids were carried over by MCPConfig from 1.12.2 to 1.16.5 for every member that still
 * existed, and 1.16.5 is the first version with official Mojang mappings. So an id found in the 1.16.5 MCPConfig
 * gives the member's 1.16.5 Mojang name, which is then looked up (with the class hierarchy) in 1.20.1. Ids that did
 * not survive, or whose Mojang member is gone in 1.20.1, are linked by hand in tools/legacy-links/renames.tsv; the
 * rest are marked UNMAPPED and the runtime answers them with a default value and a one-time log line.
 *
 * <p>Output (both read at runtime by LegacySrgLinks, both meant to be committed):
 * <ul>
 *   <li>common/src/main/resources/rtm/legacy-srg-links.tsv: srg, kind, status, target owner, target name,
 *       legacy owner, MCP name, legacy return type</li>
 *   <li>common/src/main/resources/rtm/legacy-class-links.tsv: legacy class, 1.20.1 Mojang class</li>
 * </ul>
 * Kind: m method, f field, g legacy field read through a 1.20.1 getter method.
 * Status: AUTO (same member, same parameter count), SIG (same member, parameter count changed), RENAMED (hand link),
 * ADAPTER (a hand-written Java adapter in LegacyMappings*.java handles the name; the link is only the fallback),
 * UNMAPPED (no 1.20.1 member). A RENAMED target that does not exist in 1.20.1 fails the generator.
 *
 * <p>usage: java tools/GenLegacyLinks.java &lt;repo root&gt; &lt;1.16.5 obf_to_srg.tsrg&gt; &lt;1.16.5 client_mappings.txt&gt;
 * &lt;1.20.1 Loom mappings.tiny (intermediary, named, official)&gt; &lt;1.20.1 minecraft-merged.jar (official names)&gt;
 * &lt;1.7.10 merged obf jar&gt; &lt;1.12.2 joined obf jar&gt; [pack inventory srg-members.tsv for a coverage report]
 * <br>tools/gen-legacy-links.sh runs it with the files ForgeGradle / Loom / RetroFuturaGradle keep in ~/.gradle/caches.
 * <br>Porting to another Minecraft version: replace the last two inputs with that version's files, run, and add hand
 * links for the members reported as gone.
 */
public class GenLegacyLinks {
    record Mem(String owner, String name, String desc) {}

    record Legacy(String kind, String owner, String mcp, String desc, String ver) {}

    record Target(String owner, String name, String desc, String status) {}

    // 1.20.1 (Mojang names)
    static final Map<String, String> SUPER = new HashMap<>();
    static final Map<String, List<String>> IFACES = new HashMap<>();
    static final Map<String, Map<String, List<String>>> METHODS_1201 = new HashMap<>(); // class -> name -> descs
    static final Map<String, Map<String, String>> FIELDS_1201 = new HashMap<>();
    static final Map<String, String> NAMED2INTER = new HashMap<>();

    public static void main(String[] a) throws Exception {
        Path root = Paths.get(a[0]);
        Path maps = root.resolve("tools/mappings"), hand = root.resolve("tools/legacy-links");

        // ---- legacy: SRG id -> owner, MCP name, descriptor (1.12.2 wins over 1.7.10 for the shared ids)
        Map<String, Legacy> legacy = new TreeMap<>();
        Map<String, String> legacyClasses = new TreeMap<>(); // legacy class (dotted) -> "1.7.10" / "1.12.2" / both
        readLegacy(maps.resolve("mcp-1.7.10-srg/joined.srg"), Paths.get(a[5]), names(maps.resolve("mcp_stable-12-1.7.10")), "1.7.10", legacy, legacyClasses);
        readLegacy(maps.resolve("mcp-1.12.2-srg/joined.srg"), Paths.get(a[6]), names(maps.resolve("mcp_stable-39-1.12")), "1.12.2", legacy, legacyClasses);

        // ---- 1.16.5: SRG id -> obf member; obf -> Mojang
        // an id is listed under every class that declares or overrides the member
        Map<String, List<Mem>> srg1165 = new HashMap<>();
        Map<String, String> srgClass1165 = new HashMap<>(); // MCPConfig class name -> obf
        String cls = null;
        for (String l : Files.readAllLines(Paths.get(a[1]))) {
            if (l.isEmpty()) continue;
            String[] p = l.trim().split(" ");
            if (!l.startsWith("\t")) {
                cls = p[0];
                srgClass1165.put(p[1], p[0]);
            } else if (p.length == 2) {
                srg1165.computeIfAbsent(p[1], k -> new ArrayList<>()).add(new Mem(cls, p[0], null));
            } else {
                srg1165.computeIfAbsent(p[2], k -> new ArrayList<>()).add(new Mem(cls, p[0], p[1]));
            }
        }
        Map<String, String> moj2obf = new HashMap<>(), obf2moj = new HashMap<>();
        List<String> pg = Files.readAllLines(Paths.get(a[2]));
        for (String l : pg) {
            if (l.startsWith("#") || l.startsWith(" ")) continue;
            String[] p = l.substring(0, l.length() - 1).split(" -> ");
            moj2obf.put(p[0], p[1]);
            obf2moj.put(p[1], p[0]);
        }
        Map<String, String> mojMember1165 = new HashMap<>(); // obfOwner + " " + obfName + " " + obfDesc(or "") -> Mojang name
        Pattern mline = Pattern.compile("\\s+(?:\\d+:\\d+:)?(\\S+) ([^ (]+)\\(([^)]*)\\) -> (\\S+)");
        Pattern fline = Pattern.compile("\\s+(\\S+) (\\S+) -> (\\S+)");
        String owner = null;
        for (String l : pg) {
            if (l.startsWith("#")) continue;
            if (!l.startsWith(" ")) {
                owner = l.substring(l.indexOf(" -> ") + 4, l.length() - 1);
                continue;
            }
            Matcher m = mline.matcher(l);
            if (m.matches()) {
                StringBuilder d = new StringBuilder("(");
                if (!m.group(3).isEmpty()) for (String t : m.group(3).split(",")) d.append(desc(t, moj2obf));
                d.append(')').append(desc(m.group(1), moj2obf));
                mojMember1165.put(owner + " " + m.group(4) + " " + d, m.group(2));
                continue;
            }
            m = fline.matcher(l);
            if (m.matches()) mojMember1165.put(owner + " " + m.group(3) + " ", m.group(2));
        }

        // ---- 1.20.1 Mojang names, members and hierarchy
        Map<String, String> official2named = readTiny(Paths.get(a[3]));
        readHierarchy(Paths.get(a[4]), official2named);

        // ---- hand data
        Map<String, String> classRenames = new HashMap<>(); // 1.16.5 Mojang class -> 1.20.1 Mojang class
        for (String[] p : tsv(hand.resolve("classes.tsv"))) classRenames.put(p[0], p[1]);
        Map<String, String[]> renames = new LinkedHashMap<>(); // srg -> target owner, target name
        for (String[] p : tsv(hand.resolve("renames.tsv"))) renames.put(p[0], p);
        Set<String> adapters = adapterNames(root.resolve("common/src/main/java"));
        Set<String> getters = new HashSet<>(); // legacy fields linked to a 1.20.1 getter method

        // ---- link every id
        List<String> errors = new ArrayList<>();
        Map<String, Target> links = new LinkedHashMap<>();
        Map<String, Integer> counts = new TreeMap<>();
        for (Map.Entry<String, Legacy> e : legacy.entrySet()) {
            String srg = e.getKey();
            Legacy lg = e.getValue();
            Target t = null;
            String[] r = renames.get(srg);
            if (r != null) {
                if (r[2].equals("-")) {
                    t = new Target(r[1], "-", null, "UNMAPPED");
                } else {
                    String o = r[1].replace('.', '/');
                    String d = lookup(o, r[2], lg.kind.equals("f") && r.length > 3 && r[3].equals("m") ? "m" : lg.kind);
                    if (d == null) errors.add(srg + ": hand link target " + r[1] + "#" + r[2] + " is not in 1.20.1");
                    t = new Target(o, r[2], d, "RENAMED");
                    if (lg.kind.equals("f") && r.length > 3 && r[3].equals("m")) getters.add(srg);
                }
            } else {
                // the class the legacy owner became first (same MCPConfig class name), then the other declarers
                List<Mem> ms = new ArrayList<>(srg1165.getOrDefault(srg, List.of()));
                String ownObf = srgClass1165.get(lg.owner.replace('.', '/'));
                ms.sort(Comparator.comparing(m -> !m.owner().equals(ownObf)));
                for (Mem m : ms) {
                    String mojOwner = obf2moj.get(m.owner());
                    String mojName = mojMember1165.get(m.owner() + " " + m.name() + " " + (m.desc() == null ? "" : m.desc()));
                    if (mojOwner == null || mojName == null) continue;
                    String owner1201 = classRenames.getOrDefault(mojOwner, mojOwner).replace('.', '/');
                    String d = lookup(owner1201, mojName, lg.kind);
                    if (d != null) {
                        boolean same = lg.kind.equals("f") || hasArity(owner1201, mojName, paramCount(lg.desc));
                        t = new Target(owner1201, mojName, d, same ? "AUTO" : "SIG");
                        break;
                    }
                }
            }
            if (t == null) t = new Target("-", "-", null, "UNMAPPED");
            // net.minecraft.init.Blocks.field_xxx: LegacyBlockMappings registers every one (LegacyVanillaFields, LegacyBlocks)
            if (adapters.contains(srg) || lg.owner.equals("net.minecraft.init.Blocks") && lg.kind.equals("f")) t = new Target(t.owner, t.name, t.desc, "ADAPTER");
            links.put(srg, t);
            counts.merge(lg.kind + " " + t.status, 1, Integer::sum);
        }
        if (!errors.isEmpty()) {
            errors.forEach(System.err::println);
            System.exit(1);
        }

        // ---- legacy class names (1.12.2 names only: RTMR answers scripts as 1.12.2, and a script that probes a
        // 1.7.10-only class to tell the versions apart must keep failing that probe). Same MCPConfig class name in
        // 1.16.5, else the class a clear majority of its members moved to. Render classes (legacy
        // net.minecraft.client.renderer.*, Mojang com.mojang.blaze3d.*) only by hand: scripts draw through the legacy
        // GL shims, never through Mojang's tesselator.
        Map<String, String> classLinks = new TreeMap<>();
        Map<String, Map<String, Integer>> votes = new HashMap<>();
        for (Map.Entry<String, Legacy> e : legacy.entrySet()) {
            Target t = links.get(e.getKey());
            if (t.owner.equals("-") || t.status.equals("RENAMED")) continue;
            votes.computeIfAbsent(e.getValue().owner, k -> new HashMap<>()).merge(t.owner, 1, Integer::sum);
        }
        Set<String> handClasses = new HashSet<>();
        for (String[] p : tsv(hand.resolve("legacy-classes.tsv"))) {
            handClasses.add(p[0]);
            if (!p[1].equals("-")) {
                if (!SUPER.containsKey(p[1].replace('.', '/'))) errors.add("legacy-classes.tsv: " + p[1] + " is not in 1.20.1");
                classLinks.put(p[0], p[1]);
            }
        }
        for (Map.Entry<String, String> lce : legacyClasses.entrySet()) {
            String lc = lce.getKey();
            if (handClasses.contains(lc) || !lce.getValue().contains("1.12.2") || lc.startsWith("net.minecraft.client.renderer.")) continue;
            String obf = srgClass1165.get(lc.replace('.', '/'));
            String moj = obf == null ? null : obf2moj.get(obf);
            if (moj != null) moj = classRenames.getOrDefault(moj, moj).replace('.', '/');
            if (moj == null || !SUPER.containsKey(moj)) {
                moj = null;
                Map<String, Integer> v = votes.get(lc);
                if (v != null) {
                    Map.Entry<String, Integer> best = Collections.max(v.entrySet(), Map.Entry.comparingByValue());
                    int all = v.values().stream().mapToInt(Integer::intValue).sum();
                    if (best.getValue() >= 3 && best.getValue() * 10 >= all * 7) moj = best.getKey();
                }
            }
            if (moj != null && SUPER.containsKey(moj) && !moj.startsWith("com/mojang/blaze3d/")) classLinks.put(lc, moj.replace('/', '.'));
        }
        if (!errors.isEmpty()) {
            errors.forEach(System.err::println);
            System.exit(1);
        }

        // ---- write
        StringBuilder sb = new StringBuilder();
        sb.append("# GENERATED by tools/GenLegacyLinks.java; hand links go to tools/legacy-links/. Do not edit.\n");
        sb.append("# srg\tkind\tstatus\ttarget owner\ttarget name\tlegacy owner\tmcp name\tlegacy return\n");
        for (Map.Entry<String, Target> e : links.entrySet()) {
            Legacy lg = legacy.get(e.getKey());
            Target t = e.getValue();
            String ret = lg.kind.equals("f") ? lg.desc : lg.desc.substring(lg.desc.indexOf(')') + 1);
            sb.append(e.getKey()).append('\t').append(getters.contains(e.getKey()) ? "g" : lg.kind).append('\t').append(t.status).append('\t')
                    .append(t.owner.replace('/', '.')).append('\t').append(t.name).append('\t')
                    .append(lg.owner).append('\t').append(lg.mcp).append('\t').append(ret == null || ret.isEmpty() ? "?" : ret.substring(0, 1)).append('\n');
        }
        Path res = root.resolve("common/src/main/resources/rtm");
        Files.writeString(res.resolve("legacy-srg-links.tsv"), sb.toString(), StandardCharsets.UTF_8);
        sb.setLength(0);
        sb.append("# GENERATED by tools/GenLegacyLinks.java; hand links go to tools/legacy-links/legacy-classes.tsv. Do not edit.\n");
        sb.append("# legacy class\t1.20.1 Mojang class\tFabric intermediary class\n");
        classLinks.forEach((k, v) -> sb.append(k).append('\t').append(v).append('\t')
                .append(NAMED2INTER.getOrDefault(v.replace('.', '/'), v.replace('.', '/')).replace('/', '.')).append('\n'));
        Files.writeString(res.resolve("legacy-class-links.tsv"), sb.toString(), StandardCharsets.UTF_8);
        System.out.println("members " + links.size() + " " + counts);
        System.out.println("classes " + classLinks.size() + " of " + legacyClasses.size());

        // ---- coverage of the names real packs use
        if (a.length > 7) {
            int used = 0, ok = 0, weighted = 0, okWeighted = 0;
            List<String> missing = new ArrayList<>();
            for (String l : Files.readAllLines(Paths.get(a[7]))) {
                String[] p = l.split("\t");
                if (p.length < 2 || !p[0].matches("(func|field)_.*")) continue;
                int packs = Integer.parseInt(p[1]);
                used++;
                weighted += packs;
                Target t = links.get(p[0]);
                if (t != null && !t.status.equals("UNMAPPED")) {
                    ok++;
                    okWeighted += packs;
                } else {
                    Legacy lg = legacy.get(p[0]);
                    missing.add(packs + "\t" + p[0] + "\t" + (lg == null ? "?" : lg.owner + "#" + lg.mcp));
                }
            }
            System.out.println("pack coverage: " + ok + "/" + used + " names, " + okWeighted + "/" + weighted + " pack uses");
            missing.sort(Comparator.comparingInt((String s) -> Integer.parseInt(s.split("\t")[0])).reversed());
            missing.stream().limit(40).forEach(s -> System.out.println("  unmapped " + s));
        }
    }

    /** declared in the class or inherited; returns the 1.20.1 descriptor or null */
    static String lookup(String owner, String name, String kind) {
        Deque<String> todo = new ArrayDeque<>(List.of(owner));
        Set<String> seen = new HashSet<>();
        while (!todo.isEmpty()) {
            String c = todo.poll();
            if (c == null || !seen.add(c)) continue;
            if (kind.equals("f")) {
                Map<String, String> f = FIELDS_1201.get(c);
                if (f != null && f.containsKey(name)) return f.get(name);
            } else {
                Map<String, List<String>> m = METHODS_1201.get(c);
                if (m != null && m.containsKey(name)) return m.get(name).get(0);
            }
            if (SUPER.get(c) != null) todo.add(SUPER.get(c));
            todo.addAll(IFACES.getOrDefault(c, List.of()));
        }
        return null;
    }

    /** an overload of the method (declared or inherited) takes {@code n} parameters */
    static boolean hasArity(String owner, String name, int n) {
        Deque<String> todo = new ArrayDeque<>(List.of(owner));
        Set<String> seen = new HashSet<>();
        while (!todo.isEmpty()) {
            String c = todo.poll();
            if (!seen.add(c)) continue;
            Map<String, List<String>> m = METHODS_1201.get(c);
            if (m != null && m.containsKey(name)) {
                for (String d : m.get(name)) if (paramCount(d) == n) return true;
            }
            if (SUPER.get(c) != null) todo.add(SUPER.get(c));
            todo.addAll(IFACES.getOrDefault(c, List.of()));
        }
        return false;
    }

    static int paramCount(String desc) {
        if (desc == null || !desc.startsWith("(")) return -1;
        int n = 0;
        for (int i = 1; desc.charAt(i) != ')'; i++) {
            char c = desc.charAt(i);
            if (c == '[') continue;
            if (c == 'L') i = desc.indexOf(';', i);
            n++;
        }
        return n;
    }

    /**
     * reads one legacy version: every SRG id with its MCP name, descriptor (fields: from the obf jar) and the class
     * that first declares it (an id is listed under every class that overrides the member)
     */
    static void readLegacy(Path srg, Path jar, Map<String, String> names, String ver, Map<String, Legacy> out, Map<String, String> classes) throws IOException {
        Map<String, ClassInfo> obf = readClasses(jar);
        Map<String, String> cl = new HashMap<>();
        List<String> lines = Files.readAllLines(srg);
        for (String l : lines) {
            if (!l.startsWith("CL: ")) continue;
            String[] p = l.split(" ");
            cl.put(p[1], p[2]);
            classes.merge(p[2].replace('/', '.'), ver, (x, y) -> x + "," + y);
        }
        // legacy hierarchy in MCP names
        Map<String, List<String>> parents = new HashMap<>();
        for (ClassInfo c : obf.values()) {
            List<String> ps = new ArrayList<>();
            if (c.sup() != null) ps.add(cl.getOrDefault(c.sup(), c.sup()));
            for (String i : c.ifaces()) ps.add(cl.getOrDefault(i, i));
            parents.put(cl.getOrDefault(c.name(), c.name()), ps);
        }
        Map<String, Set<String>> owners = new HashMap<>();
        Map<String, String[]> info = new HashMap<>(); // id -> kind, descriptor
        for (String l : lines) {
            String[] p = l.split(" ");
            String full, desc, kind;
            if (l.startsWith("FD: ")) {
                full = p[2];
                String o = p[1].substring(0, p[1].lastIndexOf('/'));
                ClassInfo c = obf.get(o);
                String d = c == null ? null : c.fields().get(p[1].substring(p[1].lastIndexOf('/') + 1));
                desc = d == null ? "" : remapDesc(d, cl);
                kind = "f";
            } else if (l.startsWith("MD: ")) {
                full = p[3];
                desc = p[4];
                kind = "m";
            } else {
                continue;
            }
            String id = full.substring(full.lastIndexOf('/') + 1);
            if (!id.startsWith("func_") && !id.startsWith("field_")) continue;
            owners.computeIfAbsent(id, k -> new HashSet<>()).add(full.substring(0, full.lastIndexOf('/')));
            info.putIfAbsent(id, new String[]{kind, desc});
        }
        for (Map.Entry<String, Set<String>> e : owners.entrySet()) {
            String root = null;
            for (String o : new TreeSet<>(e.getValue())) {
                if (!hasAncestorIn(o, e.getValue(), parents, new HashSet<>())) {
                    root = o;
                    break;
                }
            }
            if (root == null) root = new TreeSet<>(e.getValue()).first();
            String[] ki = info.get(e.getKey());
            // ids in both versions: the 1.12.2 entry (read last) wins
            out.put(e.getKey(), new Legacy(ki[0], root.replace('/', '.'), names.getOrDefault(e.getKey(), e.getKey()), ki[1], ver));
        }
    }

    static boolean hasAncestorIn(String c, Set<String> set, Map<String, List<String>> parents, Set<String> seen) {
        for (String p : parents.getOrDefault(c, List.of())) {
            if (!seen.add(p)) continue;
            if (set.contains(p) || hasAncestorIn(p, set, parents, seen)) return true;
        }
        return false;
    }

    static Map<String, String> names(Path dir) throws IOException {
        Map<String, String> n = new HashMap<>();
        for (String f : new String[]{"fields.csv", "methods.csv"}) {
            for (String l : Files.readAllLines(dir.resolve(f)).subList(1, Files.readAllLines(dir.resolve(f)).size())) {
                String[] p = l.split(",", 3);
                n.put(p[0], p[1]);
            }
        }
        return n;
    }

    /** proguard type (Mojang names) -> JVM descriptor in obf names */
    static String desc(String t, Map<String, String> moj2obf) {
        StringBuilder arr = new StringBuilder();
        while (t.endsWith("[]")) {
            arr.append('[');
            t = t.substring(0, t.length() - 2);
        }
        String d = switch (t) {
            case "void" -> "V";
            case "boolean" -> "Z";
            case "byte" -> "B";
            case "char" -> "C";
            case "short" -> "S";
            case "int" -> "I";
            case "long" -> "J";
            case "float" -> "F";
            case "double" -> "D";
            default -> "L" + moj2obf.getOrDefault(t, t).replace('.', '/') + ";";
        };
        return arr + d;
    }

    /**
     * tiny v2 with the namespaces official, intermediary and named (any order): fills the 1.20.1 member tables
     * (named) and NAMED2INTER, returns official -> named class
     */
    static Map<String, String> readTiny(Path p) throws IOException {
        List<String> lines = Files.readAllLines(p, StandardCharsets.UTF_8);
        List<String> header = Arrays.asList(lines.get(0).split("\t", -1));
        int nm = header.indexOf("named") - 3, off = header.indexOf("official") - 3, inter = header.indexOf("intermediary") - 3;
        if (nm < 0 || off < 0 || inter < 0) throw new IllegalArgumentException("namespaces " + header);
        // descriptors are written in the first namespace
        Map<String, String> first2named = new HashMap<>(), off2named = new HashMap<>();
        for (String l : lines.subList(1, lines.size())) {
            if (!l.startsWith("c\t")) continue;
            String[] q = l.split("\t", -1);
            first2named.put(q[1], q[1 + nm]);
            NAMED2INTER.put(q[1 + nm], q[1 + inter]);
            off2named.put(q[1 + off], q[1 + nm]);
        }
        String cls = null;
        for (String l : lines.subList(1, lines.size())) {
            String[] q = l.split("\t", -1);
            if (l.startsWith("c\t")) {
                cls = q[1 + nm];
                METHODS_1201.computeIfAbsent(cls, k -> new HashMap<>());
            } else if (l.startsWith("\tm\t")) {
                METHODS_1201.get(cls).computeIfAbsent(q[3 + nm], k -> new ArrayList<>()).add(remapDesc(q[2], first2named));
            } else if (l.startsWith("\tf\t")) {
                FIELDS_1201.computeIfAbsent(cls, k -> new HashMap<>()).put(q[3 + nm], remapDesc(q[2], first2named));
            }
        }
        return off2named;
    }

    static String remapDesc(String d, Map<String, String> map) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < d.length(); i++) {
            char c = d.charAt(i);
            sb.append(c);
            if (c == 'L') {
                int e = d.indexOf(';', i);
                String n = d.substring(i + 1, e);
                sb.append(map.getOrDefault(n, n)).append(';');
                i = e;
            }
        }
        return sb.toString();
    }

    /** super class and interfaces of every class in the official-named jar, in named names */
    record ClassInfo(String name, String sup, List<String> ifaces, Map<String, String> fields) {}

    /** name, super class, interfaces and field descriptors of every class in a jar (names as in the jar) */
    static Map<String, ClassInfo> readClasses(Path jar) throws IOException {
        Map<String, ClassInfo> out = new HashMap<>();
        try (ZipInputStream z = new ZipInputStream(Files.newInputStream(jar))) {
            for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
                if (!e.getName().endsWith(".class") || e.getName().contains("/") && !e.getName().startsWith("net/minecraft/")
                        && !e.getName().startsWith("com/mojang/")) continue;
                DataInputStream in = new DataInputStream(new ByteArrayInputStream(z.readAllBytes()));
                in.readInt();
                in.readUnsignedShort();
                in.readUnsignedShort();
                int n = in.readUnsignedShort();
                Object[] cp = new Object[n];
                for (int i = 1; i < n; i++) {
                    int tag = in.readUnsignedByte();
                    switch (tag) {
                        case 1 -> cp[i] = in.readUTF();
                        case 7, 8, 16, 19, 20 -> cp[i] = in.readUnsignedShort();
                        case 3, 4 -> in.readInt();
                        case 5, 6 -> {
                            in.readLong();
                            i++;
                        }
                        case 9, 10, 11, 12, 17, 18 -> in.readInt();
                        case 15 -> {
                            in.readUnsignedByte();
                            in.readUnsignedShort();
                        }
                        default -> throw new IOException("constant pool tag " + tag + " in " + e.getName());
                    }
                }
                in.readUnsignedShort();
                String self = (String) cp[(Integer) cp[in.readUnsignedShort()]];
                int sup = in.readUnsignedShort();
                int ic = in.readUnsignedShort();
                List<String> is = new ArrayList<>();
                for (int i = 0; i < ic; i++) is.add((String) cp[(Integer) cp[in.readUnsignedShort()]]);
                Map<String, String> fields = new HashMap<>();
                int fc = in.readUnsignedShort();
                for (int i = 0; i < fc; i++) {
                    in.readUnsignedShort();
                    String fname = (String) cp[in.readUnsignedShort()];
                    fields.put(fname, (String) cp[in.readUnsignedShort()]);
                    int ac = in.readUnsignedShort();
                    for (int j = 0; j < ac; j++) {
                        in.readUnsignedShort();
                        in.skipNBytes(in.readInt());
                    }
                }
                out.put(self, new ClassInfo(self, sup == 0 ? null : (String) cp[(Integer) cp[sup]], is, fields));
            }
        }
        return out;
    }

    /** super class and interfaces of every class in the official-named jar, in named names */
    static void readHierarchy(Path jar, Map<String, String> off2named) throws IOException {
        for (ClassInfo c : readClasses(jar).values()) {
            String self = named(c.name(), off2named);
            SUPER.put(self, c.sup() == null ? null : named(c.sup(), off2named));
            List<String> is = new ArrayList<>();
            for (String i : c.ifaces()) is.add(named(i, off2named));
            IFACES.put(self, is);
        }
    }
    static String named(String off, Map<String, String> off2named) {
        return off2named.getOrDefault(off, off);
    }

    /**
     * SRG names hand-written Java already answers: registered by name ("func_xxx" in LegacyMappings*.java and the
     * like) or declared as a method of a shim class (compat GuiScreen#func_73863_a ...). Only the status column uses
     * this (coverage report); at run time the hand-written code is consulted first anyway.
     */
    static Set<String> adapterNames(Path dir) throws IOException {
        Set<String> s = new HashSet<>();
        Pattern p = Pattern.compile("\"((?:func|field)_\\d+_[A-Za-z]+_?)\"|\\s((?:func|field)_\\d+_[A-Za-z]+_?)\\s*\\(");
        try (java.util.stream.Stream<Path> files = Files.walk(dir)) {
            for (Path f : (Iterable<Path>) files.filter(x -> x.toString().endsWith(".java"))::iterator) {
                Matcher m = p.matcher(Files.readString(f));
                while (m.find()) s.add(m.group(1) != null ? m.group(1) : m.group(2));
            }
        }
        return s;
    }

    /** tab-separated rows, '#' comments and blank lines skipped; a missing file is empty */
    static List<String[]> tsv(Path p) throws IOException {
        List<String[]> out = new ArrayList<>();
        if (!Files.exists(p)) return out;
        for (String l : Files.readAllLines(p, StandardCharsets.UTF_8)) {
            if (l.isBlank() || l.startsWith("#")) continue;
            out.add(l.split("\t"));
        }
        return out;
    }
}
