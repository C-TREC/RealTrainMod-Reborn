package tw.com.c_trec.rtmr.train.spray;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import jp.ngt.rtm.RTMCore;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * The pictures of powder and flakes in {@link #LEVELS} steps of opacity, a row for each picture. Shader packs may take the
 * opacity of a corner for how much a corner between blocks is in the dark, so that thin snow gets as dark as smoke; they
 * do not do so with the opacity of a texture.
 */
@Environment(EnvType.CLIENT)
final class SnowSheet extends AbstractTexture {
    private static final ResourceLocation LOCATION = new ResourceLocation(RTMCore.MODID, "dynamic/snow_sheet");
    private static final int LEVELS = 16;

    /** of a picture on the sheet, as parts of the sheet: {@code width} of one step */
    private record Row(float v0, float v1, float width) {
    }

    private List<Row> rows = List.of();

    private SnowSheet() {
    }

    /** null when its pictures cannot be read: the game reports that and tries again when it loads the resources */
    static SnowSheet get() {
        TextureManager textures = Minecraft.getInstance().getTextureManager();
        if (textures.getTexture(LOCATION, null) == null) textures.register(LOCATION, new SnowSheet());
        return textures.getTexture(LOCATION) instanceof SnowSheet sheet ? sheet : null;
    }

    @Override
    public void load(ResourceManager resources) throws IOException {
        List<NativeImage> pictures = new ArrayList<>();
        try {
            for (String name : SnowCloud.PICTURES) {
                try (InputStream in = resources.open(new ResourceLocation(RTMCore.MODID, "textures/particle/" + name + ".png"))) {
                    pictures.add(NativeImage.read(in));
                }
            }
            NativeImage sheet = this.fill(pictures);
            TextureUtil.prepareImage(this.getId(), sheet.getWidth(), sheet.getHeight());
            sheet.upload(0, 0, 0, true);
        } finally {
            pictures.forEach(NativeImage::close);
        }
    }

    private NativeImage fill(List<NativeImage> pictures) {
        int width = LEVELS * pictures.stream().mapToInt(NativeImage::getWidth).max().orElseThrow();
        int height = pictures.stream().mapToInt(NativeImage::getHeight).sum();
        NativeImage sheet = new NativeImage(width, height, true);
        List<Row> rows = new ArrayList<>();
        int top = 0;
        for (NativeImage picture : pictures) {
            int w = picture.getWidth(), h = picture.getHeight();
            for (int level = 0; level < LEVELS; ++level) {
                for (int y = 0; y < h; ++y) {
                    for (int x = 0; x < w; ++x) {
                        int abgr = picture.getPixelRGBA(x, y), opacity = Math.round((abgr >>> 24) * (level + 1) / (float) LEVELS);
                        sheet.setPixelRGBA(level * w + x, top + y, abgr & 0xFFFFFF | opacity << 24);
                    }
                }
            }
            rows.add(new Row(top / (float) height, (top + h) / (float) height, w / (float) width));
            top += h;
        }
        this.rows = rows;
        return sheet;
    }

    SnowQuad.Picture picture(int index, float alpha) {
        Row row = this.rows.get(index);
        int level = Math.max(0, Math.min(LEVELS - 1, Math.round(alpha * LEVELS) - 1));
        return new SnowQuad.Picture(level * row.width, row.v0, (level + 1) * row.width, row.v1);
    }
}
