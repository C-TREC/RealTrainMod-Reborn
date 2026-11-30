/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.ngtlib.renderer.model;

import tw.com.c_trec.rtmr.compat.pack.PackPaths;
import jp.ngt.rtm.modelpack.ModelPackManager;
import net.minecraft.resources.ResourceLocation;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/**
 * Material + ライト用テクスチャ
 */
@Environment(EnvType.CLIENT)
public class TextureSet {
    public final Material material;
    public final ResourceLocation[] subTextures;
    public final boolean doAlphaBlend;
    public final boolean doLighting;

    public TextureSet(Material mat, int subTexturesSize, boolean alpha, boolean light, String... args) {
        this.material = mat;
        this.doAlphaBlend = alpha;
        this.doLighting = light;

        if (subTexturesSize > 0) {
            this.subTextures = new ResourceLocation[subTexturesSize];
            String textureName = mat.texture.getPath();
            int index = textureName.indexOf(".png");
            for (int i = 0; i < subTexturesSize; ++i) {
                String name;
                if (args.length > 0) {
                    name = args[i];
                } else {
                    name = new StringBuilder(textureName).insert(index, "_light" + i).toString();
                }
                this.subTextures[i] = PackPaths.toMinecraft(ModelPackManager.INSTANCE.getResource(name));
            }
        } else {
            this.subTextures = null;
        }
        // port (async pack textures): candidates of the texture preload (rtm.cfg Model / preloadTextures)
        tw.com.c_trec.rtmr.compat.pack.PackTextures.notePreload(mat.texture);
        if (this.subTextures != null) {
            for (ResourceLocation rl : this.subTextures) tw.com.c_trec.rtmr.compat.pack.PackTextures.notePreload(rl);
        }
    }
}