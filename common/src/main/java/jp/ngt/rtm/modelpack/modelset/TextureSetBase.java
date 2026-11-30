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

package jp.ngt.rtm.modelpack.modelset;

import tw.com.c_trec.rtmr.compat.pack.PackPaths;
import jp.ngt.ngtlib.io.ResourceLocationCustom;
import jp.ngt.rtm.modelpack.cfg.TextureConfig;
import net.minecraft.resources.ResourceLocation;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

public abstract class TextureSetBase<T extends TextureConfig> extends ResourceSet<T> {
    @Environment(EnvType.CLIENT)
    public ResourceLocation texture;

    public TextureSetBase() {
        super();
    }

    public TextureSetBase(T par1) {
        super(par1);
    }

    @Override
    public T getConfig() {
        return this.cfg;
    }

    @Environment(EnvType.CLIENT)
    @Override
    public void constructOnClient() {
        super.constructOnClient();

        this.texture = PackPaths.toMinecraft(new ResourceLocationCustom("minecraft", this.getConfig().texture));
        tw.com.c_trec.rtmr.compat.pack.PackTextures.notePreload(this.texture); // port (async pack textures): preload candidate
    }
}