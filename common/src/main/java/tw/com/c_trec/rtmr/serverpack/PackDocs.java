package tw.com.c_trec.rtmr.serverpack;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Server packs: the pack's own document (readme, terms of use) that players are shown before they agree to the packs.
 * A pack's .txt / .md files in the folder that holds its {@code assets/} or in a folder above it count (files further
 * down are not looked at); of those one is shown: a readme first, then a licence / terms of use, then the others, the
 * shallower and then the first by name. Plain Java (no Minecraft).
 */
final class PackDocs {
    /** a document: its path in the pack and its text ("" / "" = none) */
    record Doc(String name, String text) {
        static final Doc NONE = new Doc("", "");
    }

    /** longest text shown (characters); longer ones are cut */
    static final int MAX_CHARS = 64 * 1024;
    /** larger files are not read as a document */
    static final int MAX_BYTES = 512 * 1024;
    private static final Charset MS932 = Charset.forName("MS932");

    private PackDocs() {
    }

    /** a file that may be the document: .txt / .md, not inside an assets folder and not deep in the pack */
    static boolean candidate(String path, long size) {
        String p = path.toLowerCase(Locale.ROOT);
        if (size > MAX_BYTES || !(p.endsWith(".txt") || p.endsWith(".md"))) {
            return false;
        }
        return !(p.startsWith("assets/") || p.contains("/assets/")) && depth(p) <= 4;
    }

    /**
     * the document of a pack
     *
     * @param paths      every file of the pack
     * @param candidates the bytes of its files that {@link #candidate} took
     */
    static Doc pick(Collection<String> paths, Map<String, byte[]> candidates) {
        if (candidates.isEmpty()) {
            return Doc.NONE;
        }
        // the folder holding assets/ (the shallowest when there are several); the root when there is none
        String base = null;
        for (String path : paths) {
            int i;
            if (path.startsWith("assets/")) {
                i = 0;
            } else {
                int j = path.indexOf("/assets/");
                if (j < 0) {
                    continue;
                }
                i = j + 1;
            }
            String dir = path.substring(0, i);
            if (base == null || depth(dir) < depth(base)) {
                base = dir;
            }
        }
        if (base == null) {
            base = "";
        }
        Set<String> allowed = new HashSet<>();
        for (String d = base; ; d = parent(d)) {
            allowed.add(d);
            if (d.isEmpty()) {
                break;
            }
        }
        String best = null;
        for (String path : candidates.keySet()) {
            if (!allowed.contains(parent(path))) {
                continue;
            }
            if (best == null || compare(path, best) < 0) {
                best = path;
            }
        }
        return best == null ? Doc.NONE : new Doc(best, text(candidates.get(best)));
    }

    private static int compare(String a, String b) {
        int c = Integer.compare(rank(a), rank(b));
        if (c == 0) {
            c = Integer.compare(depth(a), depth(b));
        }
        return c != 0 ? c : a.compareTo(b);
    }

    /** 0 readme, 1 licence / terms of use, 2 others */
    private static int rank(String path) {
        String n = path.substring(path.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
        if (n.contains("readme") || n.contains("read me") || n.contains("read_me") || n.contains("お読み") || n.contains("読んで")
                || n.contains("説明") || n.contains("說明") || n.contains("说明")) {
            return 0;
        }
        if (n.contains("licen") || n.contains("規約") || n.contains("规约") || n.contains("規範") || n.contains("规范") || n.contains("terms")
                || n.contains("利用") || n.contains("使用條款") || n.contains("使用条款") || n.contains("copyright") || n.contains("著作")) {
            return 1;
        }
        return 2;
    }

    private static int depth(String path) {
        int n = 0;
        for (int i = 0; i < path.length(); i++) {
            if (path.charAt(i) == '/') {
                n++;
            }
        }
        return n;
    }

    /** the folder of a path, "" at the root, with its trailing slash */
    private static String parent(String path) {
        String p = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
        int i = p.lastIndexOf('/');
        return i < 0 ? "" : p.substring(0, i + 1);
    }

    /** the text of a document file: UTF-8 / UTF-16 with a BOM, UTF-8, else Shift_JIS (older Japanese packs) */
    static String text(byte[] b) {
        String s;
        if (b.length >= 3 && (b[0] & 0xFF) == 0xEF && (b[1] & 0xFF) == 0xBB && (b[2] & 0xFF) == 0xBF) {
            s = new String(b, 3, b.length - 3, StandardCharsets.UTF_8);
        } else if (b.length >= 2 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xFE) {
            s = new String(b, 2, b.length - 2, StandardCharsets.UTF_16LE);
        } else if (b.length >= 2 && (b[0] & 0xFF) == 0xFE && (b[1] & 0xFF) == 0xFF) {
            s = new String(b, 2, b.length - 2, StandardCharsets.UTF_16BE);
        } else {
            try {
                s = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                        .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b)).toString();
            } catch (CharacterCodingException e) {
                s = new String(b, MS932);
            }
        }
        StringBuilder out = new StringBuilder(Math.min(s.length(), MAX_CHARS + 16));
        boolean cut = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\r') {
                if (i + 1 < s.length() && s.charAt(i + 1) == '\n') {
                    continue;
                }
                c = '\n';
            }
            if (c == '\t') {
                out.append("    ");
            } else if (c == '\n' || (c >= ' ' && c != 0x7F && c != '\u00A7')) { // § would start a Minecraft format code
                out.append(c);
            }
            if (out.length() >= MAX_CHARS) {
                cut = i + 1 < s.length();
                break;
            }
        }
        String t = out.toString().strip();
        return cut ? t + "\n…" : t;
    }
}
