package tw.com.c_trec.rtmr.ngtlib.renderer.compat.model;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

/** 1.12 {@code net.minecraft.client.model.TextureOffset} */
@Environment(EnvType.CLIENT)
public class TextureOffset {
    public final int textureOffsetX;
    public final int textureOffsetY;

    public TextureOffset(int textureOffsetXIn, int textureOffsetYIn) {
        this.textureOffsetX = textureOffsetXIn;
        this.textureOffsetY = textureOffsetYIn;
    }
}
