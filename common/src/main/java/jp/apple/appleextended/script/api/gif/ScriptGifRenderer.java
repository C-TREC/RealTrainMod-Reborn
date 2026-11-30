/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2026 Applepie and other contributors.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is part of AppleExtended, licensed under the GNU Lesser General Public License version 3
 *  * (with the Original RTM Author Exception).
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.apple.appleextended.script.api.gif;

import tw.com.c_trec.rtmr.compat.pack.PackPaths;
import jp.ngt.rtm.modelpack.ModelPackManager;
import jp.ngt.rtm.render.ModelObject;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import jp.ngt.rtm.libs.nashorn.api.scripting.ScriptObjectMirror;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Script API (render scripts): {@code ScriptGifRenderer.setGif([[x,y,z],[x,y,z],[x,y,z],[x,y,z]], "path/file.gif")}
 * draws an animated GIF on a quad.
 * <p>
 * port: not client-only as a class (as in 1.12.2), because {@link ModelPackManager#clearCache} calls
 * {@link #clearCache} on both sides; the client classes are only reached from {@link #setGif} and from a non-empty
 * cache.
 */
public class ScriptGifRenderer {
    // port: HashMap in 1.12.2; clearCache runs on the model load threads while render threads draw
    private static final Map<String, GifAnimation> GIF_CACHE = new ConcurrentHashMap<>();
    private static final ThreadLocal<ModelObject> currentModelObject = new ThreadLocal<>();

    public static void setCurrentModelObject(ModelObject modelObject) {
        currentModelObject.set(modelObject);
    }

    public static void clearCurrentModelObject() {
        currentModelObject.remove();
    }

    /**
     * setGif([[x,y,z],[x,y,z],[x,y,z],[x,y,z]], "path/file.gif")
     */
    public static void setGif(Object verticesObj, String path) {
        if (verticesObj == null || path == null) return;
        try {
            float[][] vertices = new float[4][3];
            if (verticesObj instanceof java.util.List<?> outerList) {
                // port: a JS array under the sai runtime (fixRTM cache-with-sai) is a java.util.List, not a mirror
                for (int i = 0; i < 4; i++) {
                    if (!(outerList.get(i) instanceof java.util.List<?> inner)) return;
                    for (int j = 0; j < 3; j++) vertices[i][j] = ((Number) inner.get(j)).floatValue();
                }
            } else {
                ScriptObjectMirror outer = (ScriptObjectMirror) verticesObj;
                if (!outer.isArray()) return;

                for (int i = 0; i < 4; i++) {
                    ScriptObjectMirror inner = (ScriptObjectMirror) outer.getSlot(i);
                    if (inner == null || !inner.isArray()) return;

                    for (int j = 0; j < 3; j++) {
                        Object val = inner.getSlot(j);
                        vertices[i][j] = ((Number) val).floatValue();
                    }
                }
            }

            GifAnimation anim = GIF_CACHE.get(path);
            if (anim == null) {
                ResourceLocation loc = ModelPackManager.INSTANCE.getResource(path);
                // port: 1.12 Minecraft.getResourceManager().getResource(loc).getInputStream(); pack paths are
                // sanitized for the 1.20.4 resource manager (RTMPackResources), and the stream is closed here
                try (InputStream stream = Minecraft.getInstance()
                        .getResourceManager().getResourceOrThrow(PackPaths.toMinecraft(loc)).open()) {
                    anim = new GifAnimation(stream);
                }
                GIF_CACHE.put(path, anim);
            }

            anim.render(vertices);

        } catch (Exception e) {
        }
    }

    public static void clearCache() {
        if (GIF_CACHE.isEmpty()) {
            return;
        }
        List<GifAnimation> old = new ArrayList<>(GIF_CACHE.values());
        GIF_CACHE.clear();
        // port: 1.12 only dropped the map entries (the textures leaked); free them on the render thread
        com.mojang.blaze3d.systems.RenderSystem.recordRenderCall(() -> old.forEach(GifAnimation::release));
    }

    /** port (self-test): the cached animation of a path, null when not loaded */
    public static GifAnimation getCached(String path) {
        return GIF_CACHE.get(path);
    }

    /** port (self-test) */
    public static int cacheSize() {
        return GIF_CACHE.size();
    }

    /** port (self-test): the model object whose render script is running on this thread */
    public static ModelObject getCurrentModelObject() {
        return currentModelObject.get();
    }
}
