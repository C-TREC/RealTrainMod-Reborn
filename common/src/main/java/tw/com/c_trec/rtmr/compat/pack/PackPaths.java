package tw.com.c_trec.rtmr.compat.pack;

import net.minecraft.resources.ResourceLocation;

import java.util.Locale;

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
     * Location for a lookup through Minecraft (TextureManager / SoundManager / resource manager) built from a raw
     * pack name, e.g. a {@link jp.ngt.ngtlib.io.ResourceLocationCustom} from {@code ModelPackManager.getResource}.
     * RTM's own lookups (FIXFileLoader / NGTFileLoader) keep using the raw location.
     */
    public static ResourceLocation toMinecraft(ResourceLocation raw) {
        return new ResourceLocation(sanitizeNamespace(raw.getNamespace()), sanitize(raw.getPath()));
    }

    /** namespaces follow the same rule minus '/' */
    public static String sanitizeNamespace(String raw) {
        return sanitize(raw).replace("/", "_u002f_");
    }
}
