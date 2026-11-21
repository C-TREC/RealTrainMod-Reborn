import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.GZIPOutputStream;

/**
 * Builds the Mojang name index of the runtime names from Loom's 1.20.1 tiny v2 mappings:
 *   c <runtime class, dotted>
 *   m <named method> <runtime method>
 *   f <named field> <runtime field>
 * Only members whose named name differs from the runtime name. Used at runtime (production only) so pack scripts can
 * call 1.20.1 members whose Mojang name equals the legacy MCP name (see MojmapIndex / LegacyMemberLinker).
 * <ul>
 *   <li>Fabric: runtime namespace "intermediary" (Loom's mappings.tiny) -> common/src/main/resources/rtm/mojmap-index.txt.gz</li>
 *   <li>Forge 1.20.1: runtime namespace "srg" (Mojang class names, SRG m_/f_ member names; Loom's
 *       ...-forge-1.20.1-&lt;ver&gt;/mappings-srg-migrated.tiny) -> rtm/mojmap-index-forge.txt.gz</li>
 * </ul>
 * usage: java tools/GenMojmapIndex.java &lt;mappings.tiny&gt; &lt;out.gz&gt; [runtime namespace, default intermediary]
 */
public class GenMojmapIndex {
    public static void main(String[] a) throws Exception {
        List<String> lines = Files.readAllLines(Paths.get(a[0]), StandardCharsets.UTF_8);
        String runtimeNs = a.length > 2 ? a[2] : "intermediary";
        List<String> header = Arrays.asList(lines.get(0).split("\t", -1));
        // header: tiny 2 0 <ns...>; namespace i is column i on class lines (after "c"), i + 1 on member lines (after desc)
        int rt = header.indexOf(runtimeNs) - 3, nm = header.indexOf("named") - 3;
        if (rt < 0 || nm < 0) throw new IllegalArgumentException("namespaces " + header + " lack " + runtimeNs + " / named");
        StringBuilder sb = new StringBuilder();
        String cls = null;
        StringBuilder members = new StringBuilder();
        int classes = 0, count = 0;
        for (String l : lines.subList(1, lines.size())) {
            String[] p = l.split("\t", -1);
            if (l.startsWith("c\t")) {
                if (cls != null && members.length() > 0) {
                    sb.append("c ").append(cls).append('\n').append(members);
                    classes++;
                }
                cls = p[1 + rt].replace('/', '.');
                members.setLength(0);
            } else if (l.startsWith("\tm\t") || l.startsWith("\tf\t")) {
                // \t m desc ns0 ns1 ...
                String runtime = p[3 + rt], named = p[3 + nm];
                if (runtime.isEmpty() || named.isEmpty() || named.equals(runtime)) continue;
                // members the named mappings left unnamed (intermediary / SRG leftovers)
                if (named.startsWith("method_") || named.startsWith("field_") || named.startsWith("comp_")
                        || named.matches("[mf]_\\d+_")) continue;
                members.append(p[1]).append(' ').append(named).append(' ').append(runtime).append('\n');
                count++;
            }
        }
        if (cls != null && members.length() > 0) {
            sb.append("c ").append(cls).append('\n').append(members);
            classes++;
        }
        Path out = Paths.get(a[1]);
        if (out.getParent() != null) Files.createDirectories(out.getParent());
        try (Writer w = new OutputStreamWriter(new GZIPOutputStream(Files.newOutputStream(out)), StandardCharsets.UTF_8)) {
            w.write(sb.toString());
        }
        System.out.println("runtime=" + runtimeNs + " classes=" + classes + " members=" + count + " bytes=" + Files.size(out));
    }
}
