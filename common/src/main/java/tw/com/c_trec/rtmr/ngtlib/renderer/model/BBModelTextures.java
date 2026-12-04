package tw.com.c_trec.rtmr.ngtlib.renderer.model;

import com.mojang.blaze3d.platform.NativeImage;
import jp.ngt.rtm.RTMCore;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Textures embedded in .bbmodel files ({@link BBModel}). Each PNG is kept (compressed) under "rtm:bbmodel/&lt;sha1&gt;";
 * the first bind of that location ({@code PackTextures#bindId}, render thread) decodes it into a DynamicTexture and
 * registers it in the TextureManager. Equal images share one location and one GL texture.
 */
@Environment(EnvType.CLIENT)
public final class BBModelTextures {
    private BBModelTextures() {
    }

    public static final String NAMESPACE = "rtm";
    public static final String PREFIX = "bbmodel/";
    /** a material that neither the file nor the json gives an image: black / magenta like a missing texture */
    public static final String MISSING = NAMESPACE + ":" + PREFIX + "missing";

    /** path ("bbmodel/...") -> PNG bytes; kept so the texture can be made again if the TextureManager drops it */
    private static final Map<String, byte[]> IMAGES = new ConcurrentHashMap<>();
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();

    /** keeps an embedded PNG, returns the location string a model json / ModelPackManager#getResource takes */
    public static String register(byte[] png) {
        String path = PREFIX + sha1(png);
        IMAGES.putIfAbsent(path, png);
        return NAMESPACE + ":" + path;
    }

    /**
     * The texture of an embedded image location, made on its first bind (render thread); null for any other
     * location (the caller loads it as before).
     */
    public static AbstractTexture create(ResourceLocation rl) {
        if (!NAMESPACE.equals(rl.getNamespace()) || !rl.getPath().startsWith(PREFIX)) {
            return null;
        }
        if ((NAMESPACE + ":" + rl.getPath()).equals(MISSING)) {
            NativeImage img = new NativeImage(16, 16, false);
            for (int y = 0; y < 16; ++y) {
                for (int x = 0; x < 16; ++x) img.setPixelRGBA(x, y, (x < 8) == (y < 8) ? 0xFFF800F8 : 0xFF000000);
            }
            return new DynamicTexture(img);
        }
        byte[] png = IMAGES.get(rl.getPath());
        if (png == null) {
            return null;
        }
        try {
            return new DynamicTexture(NativeImage.read(png));
        } catch (IOException | RuntimeException e) {
            warn("embedded texture " + rl + " can't be decoded: " + e);
            return null;
        }
    }

    /**
     * The json {@code textures} entries for a Blockbench model, one per material in material id order (what
     * ModelObject indexes by material id). The image of a material: the json entry of its texture name (also matched
     * without ".png"), else the json "default" entry, else the image embedded in the file. A json entry with an empty
     * path keeps the embedded image and only sets the options ("Light", "AlphaBlend", light textures). A texture no face
     * uses (single-texture formats draw everything with the default one) needs no image and gives no warning.
     */
    public static String[][] resolve(BBModel model, String[][] json, String modelName) {
        Map<String, String[]> byName = new HashMap<>();
        if (json != null) {
            for (String[] sa : json) {
                if (sa != null && sa.length >= 1) byName.put(sa[0], sa);
            }
        }
        String[] def = byName.get("default");
        String[][] out = new String[model.getMaterials().size()][];
        for (Map.Entry<String, jp.ngt.ngtlib.renderer.model.Material> e : model.getMaterials().entrySet()) {
            String name = e.getKey();
            int id = e.getValue().id;
            String[] entry = byName.get(name);
            if (entry == null && name.endsWith(".png")) entry = byName.get(name.substring(0, name.length() - 4));
            if (entry == null) entry = def;
            String path = entry != null && entry.length >= 2 && entry[1] != null && !entry[1].isEmpty() ? entry[1] : null;
            if (path == null) path = model.getEmbeddedTexture(id);
            if (path == null) {
                if (model.isMaterialUsed(id)) warn(modelName + ": texture \"" + name + "\" is not embedded and the json textures do not name it");
                path = MISSING;
            }
            String[] sa = new String[Math.max(3, entry == null ? 0 : entry.length)];
            sa[0] = name;
            sa[1] = path;
            sa[2] = entry != null && entry.length >= 3 ? entry[2] : "";
            for (int k = 3; k < sa.length; ++k) sa[k] = entry[k];
            if (id >= 0 && id < out.length) out[id] = sa;
        }
        for (int i = 0; i < out.length; ++i) {
            if (out[i] == null) out[i] = new String[]{"default", "", ""};
        }
        return out;
    }

    /** one log line per message (pack problems, not worth a crash) */
    public static void warn(String msg) {
        if (WARNED.add(msg)) {
            RTMCore.LOGGER.warn("[bbmodel] {}", msg);
        }
    }

    private static String sha1(byte[] b) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-1").digest(b);
            StringBuilder sb = new StringBuilder(40);
            for (byte x : d) sb.append(Character.forDigit((x >> 4) & 15, 16)).append(Character.forDigit(x & 15, 16));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            return Integer.toHexString(java.util.Arrays.hashCode(b)) + "_" + b.length;
        }
    }
}
