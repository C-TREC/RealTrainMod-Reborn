package tw.com.c_trec.rtmr.api.model;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import jp.ngt.ngtlib.io.NGTFileLoader;
import jp.ngt.ngtlib.io.ResourceLocationCustom;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.ngtlib.renderer.model.BBAnimation;
import tw.com.c_trec.rtmr.ngtlib.renderer.model.BBModelTextures;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * The Bedrock animation files a model json lists in {@code bbAnimations} (paths like modelFile's, under
 * assets/minecraft/models/). A file that cannot be read is logged once and left out.
 */
@Environment(EnvType.CLIENT)
public final class BBAnimationFiles {
    private BBAnimationFiles() {
    }

    public static List<BBAnimation> load(String[] files) {
        List<BBAnimation> all = new ArrayList<>();
        for (String file : files) {
            if (file == null || file.isEmpty()) continue;
            try (InputStream is = NGTFileLoader.getInputStream(new ResourceLocationCustom("minecraft", "models/" + file));
                 Reader reader = new InputStreamReader(is, StandardCharsets.UTF_8)) {
                JsonElement root = JsonParser.parseReader(reader);
                List<BBAnimation> list = root.isJsonObject() ? BBAnimation.fromBedrock(root.getAsJsonObject(), file) : List.of();
                if (list.isEmpty()) {
                    BBModelTextures.warn("bbAnimations: " + file + " has no animations (a Bedrock .animation.json has \"animations\")");
                }
                all.addAll(list);
            } catch (IOException | RuntimeException e) {
                // pack data: wrong JSON types throw ClassCastException / IllegalStateException
                BBModelTextures.warn("bbAnimations: can't read " + file + ": " + e);
            }
        }
        return all;
    }
}
