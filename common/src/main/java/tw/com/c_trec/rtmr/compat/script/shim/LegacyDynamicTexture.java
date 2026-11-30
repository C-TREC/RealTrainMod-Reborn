package tw.com.c_trec.rtmr.compat.script.shim;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.renderer.texture.DynamicTexture;

import java.awt.image.BufferedImage;

/**
 * 1.12 {@code net.minecraft.client.renderer.texture.DynamicTexture} for pack scripts: the 1.12 constructors
 * {@code (BufferedImage)} (the image's ARGB pixels, uploaded at once with GL_NEAREST / GL_REPEAT like 1.12
 * TextureUtil#uploadTexture) and {@code (width, height)} (transparent black), next to the 1.20 ones. A 1.20
 * DynamicTexture, so TextureManager#register / getDynamicTextureLocation take it. Same class name as 1.20 (Mojang
 * names): the alias answers it in dev as in production.
 */
@Environment(EnvType.CLIENT)
public class LegacyDynamicTexture extends DynamicTexture {
    public LegacyDynamicTexture(BufferedImage image) {
        super(LegacyTextureUtil.toNativeImage(image));
    }

    public LegacyDynamicTexture(int width, int height) {
        super(width, height, true);
    }

    public LegacyDynamicTexture(NativeImage image) {
        super(image);
    }

    public LegacyDynamicTexture(int width, int height, boolean useCalloc) {
        super(width, height, useCalloc);
    }
}
