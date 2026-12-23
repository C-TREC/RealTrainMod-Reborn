package tw.com.c_trec.rtmr.compat.pack;

import net.minecraft.resources.ResourceLocation;

import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Turns raw add-on pack paths (mixed case, spaces, brackets, non-ASCII) into paths 1.20.4 accepts in a
 * ResourceLocation ([a-z0-9_.-/]).
 * <ul>
 *   <li>valid paths are unchanged;</li>
 *   <li>otherwise the path is lower-cased (what 1.12 ResourceLocation did) and every remaining invalid char
 *       becomes {@code _uXXXX_}.</li>
 * </ul>
 * The mapping works per character, so {@code sanitize(prefix + name + suffix) == prefix + sanitize(name) + suffix}
 * whenever prefix/suffix are valid; sounds.json rewriting relies on that.
 * Use it everywhere RTM builds a ResourceLocation from pack-provided names.
 */
public final class PackPaths {
    private PackPaths() {
    }

    public static boolean isValidPathChar(char c) {
        return c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_' || c == '.' || c == '-' || c == '/';
    }

    public static boolean isValidPath(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (!isValidPathChar(s.charAt(i))) return false;
        }
        return true;
    }

    public static String sanitize(String raw) {
        if (isValidPath(raw)) return raw;
        String lower = raw.toLowerCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder(lower.length() + 8);
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (c == '\\') c = '/';
            if (isValidPathChar(c)) {
                sb.append(c);
            } else {
                sb.append("_u").append(String.format("%04x", (int) c)).append('_');
            }
        }
        return sb.toString();
    }

    /**
     * Like {@link #sanitize} but keeps the case of A-Z: an upper-case letter becomes {@code _uXXXX_} instead of its
     * lower-case letter. 1.7.10 resource names were case-sensitive, so "textures/machine/Point.png" of one pack and
     * RTM's own "textures/machine/point.png" are two textures there; lower-cased they were one name and the pack
     * first in the list replaced the other's texture everywhere. {@code fold(sanitizeCase(raw)) == sanitize(raw)}.
     */
    public static String sanitizeCase(String raw) {
        if (isValidPath(raw)) return raw;
        StringBuilder sb = null;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c >= 'A' && c <= 'Z') {
                if (sb == null) sb = new StringBuilder(raw.length() + 16).append(raw, 0, i);
                sb.append("_u").append(String.format("%04x", (int) c)).append('_');
            } else if (sb != null) {
                sb.append(c);
            }
        }
        return sanitize(sb == null ? raw : sb.toString());
    }

    /** a {@link #sanitizeCase} path with its upper-case letters lower-cased: the {@link #sanitize} path */
    public static String fold(String path) {
        int i = path.indexOf("_u00");
        if (i < 0) return path;
        StringBuilder sb = new StringBuilder(path.length());
        int from = 0;
        while (i >= 0) {
            int end = i + 7;
            if (end <= path.length() && path.charAt(end - 1) == '_') {
                int c = parseHex(path, i + 2, i + 6);
                if (c >= 'A' && c <= 'Z') {
                    sb.append(path, from, i).append((char) (c + ('a' - 'A')));
                    from = end;
                    i = path.indexOf("_u00", end);
                    continue;
                }
            }
            i = path.indexOf("_u00", i + 1);
        }
        return sb.append(path, from, path.length()).toString();
    }

    private static int parseHex(String s, int from, int to) {
        int v = 0;
        for (int i = from; i < to; i++) {
            int d = Character.digit(s.charAt(i), 16);
            if (d < 0) return -1;
            v = v * 16 + d;
        }
        return v;
    }

    /**
     * Location for a lookup through Minecraft (TextureManager / SoundManager / resource manager) built from a raw
     * pack name, e.g. a {@link jp.ngt.ngtlib.io.ResourceLocationCustom} from {@code ModelPackManager.getResource}.
     * RTM's own lookups (FIXFileLoader / NGTFileLoader) keep using the raw location. Sound names (events in
     * sounds.json, sound files) use this lower-cased form; textures use {@link #toMinecraftTexture}.
     */
    public static ResourceLocation toMinecraft(ResourceLocation raw) {
        return new ResourceLocation(sanitizeNamespace(raw.getNamespace()), sanitize(raw.getPath()));
    }

    /**
     * {@link #toMinecraft} keeping the case of the path ({@link #sanitizeCase}): a texture named with other case than
     * another one is another texture, like in 1.7.10. The add-on bridge serves a file named exactly so first and falls
     * back to any case (RTMPackResources), so a pack naming its texture in other case than the file still finds it.
     */
    public static ResourceLocation toMinecraftTexture(ResourceLocation raw) {
        ResourceLocation rl = new ResourceLocation(sanitizeNamespace(raw.getNamespace()), sanitizeCase(raw.getPath()));
        CASE_NAMED.add(rl.toString());
        return rl;
    }

    /**
     * "namespace:path" of every texture name made by {@link #toMinecraftTexture}: names RTM content (model json,
     * scripts) gave with their case. A lower-case name Minecraft asks for itself (block atlas, block / item models:
     * names 1.20 lower-cased, e.g. RTM's own workbench_front_0 that was workBench_front_0 in 1.7.10) carries no case:
     * for those the add-on bridge keeps serving the first pack's file of any case (an add-on overriding a built-in
     * texture with its 1.7.10 name still does).
     */
    private static final Set<String> CASE_NAMED = ConcurrentHashMap.newKeySet();

    /** whether a lower-case texture name was given with its case by RTM content (see {@link #CASE_NAMED}) */
    public static boolean isCaseNamed(String namespace, String path) {
        return CASE_NAMED.contains(namespace + ':' + path);
    }

    /** namespaces follow the same rule minus '/' */
    public static String sanitizeNamespace(String raw) {
        return sanitize(raw).replace("/", "_u002f_");
    }
}
