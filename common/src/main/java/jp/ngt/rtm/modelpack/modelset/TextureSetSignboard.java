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

import jp.ngt.ngtlib.io.ResourceLocationCustom;
import tw.com.c_trec.rtmr.compat.pack.PackPaths;
import jp.ngt.rtm.modelpack.cfg.SignboardConfig;
import net.minecraft.resources.ResourceLocation;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

public class TextureSetSignboard extends TextureSetBase<SignboardConfig> {
    public TextureSetSignboard() {
        super();
    }

    public TextureSetSignboard(SignboardConfig par1) {
        super(par1);
    }

    @Environment(EnvType.CLIENT)
    @Override
    public void constructOnClient() {
        super.constructOnClient();

        SignboardConfig cfg = this.getConfig();
        if (cfg.texture.contains("textures")) {
            this.texture = PackPaths.toMinecraftTexture(new ResourceLocationCustom(cfg.texture)); // 1.12: new ResourceLocation(String)
        } else {
            //1.7.10.31互換性
            this.texture = PackPaths.toMinecraftTexture(new ResourceLocationCustom("textures/signboard/" + cfg.texture + ".png")); // 1.12: new ResourceLocation(String)
        }
    }

    @Override
    public SignboardConfig getDummyConfig() {
        SignboardConfig dummy = new SignboardConfig();
        dummy.texture = "textures/signboard/default.png";
        dummy.width = 1.0F;
        dummy.height = 1.0F;
        return dummy;
    }
}