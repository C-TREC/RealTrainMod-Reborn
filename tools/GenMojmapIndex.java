import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.GZIPOutputStream;

/**
 * Builds src/main/resources/rtm/mojmap-index.txt.gz from Loom's 1.20.1 tiny v2 mappings (official/intermediary/named):
 *   c <intermediary class, dotted>
 *   m <named method> <intermediary method>
 *   f <named field> <intermediary field>
 * Only members whose named name differs from intermediary. Used at runtime (production only) so pack scripts can
 * call 1.20.1 members whose Mojang name equals the legacy MCP name (see MojmapIndex / LegacyMemberLinker).
 * usage: java tools/GenMojmapIndex.java <mappings.tiny> <out.gz>
 */
public class GenMojmapIndex {
    public static void main(String[] a) throws Exception {
        List<String> lines = Files.readAllLines(Paths.get(a[0]), StandardCharsets.UTF_8);
        StringBuilder sb = new StringBuilder();
        String cls = null;
        StringBuilder members = new StringBuilder();
        int classes = 0, count = 0;
        for (String l : lines) {
            String[] p = l.split("\t", -1);
            if (l.startsWith("c\t")) {
                if (cls != null && members.length() > 0) {
                    sb.append("c ").append(cls).append('\n').append(members);
                    classes++;
                }
                cls = p[2].replace('/', '.');
                members.setLength(0);
            } else if (l.startsWith("\tm\t") || l.startsWith("\tf\t")) {
                // \t m desc official intermediary named
                String inter = p[4], named = p[5];
                if (named.equals(inter) || named.startsWith("method_") || named.startsWith("field_") || named.startsWith("comp_")) continue;
                members.append(p[1]).append(' ').append(named).append(' ').append(inter).append('\n');
                count++;
            }
        }
        if (cls != null && members.length() > 0) {
            sb.append("c ").append(cls).append('\n').append(members);
            classes++;
        }
        Path out = Paths.get(a[1]);
        Files.createDirectories(out.getParent());
        try (Writer w = new OutputStreamWriter(new GZIPOutputStream(Files.newOutputStream(out)), StandardCharsets.UTF_8)) {
            w.write(sb.toString());
        }
        System.out.println("classes=" + classes + " members=" + count + " bytes=" + Files.size(out));
    }
}
