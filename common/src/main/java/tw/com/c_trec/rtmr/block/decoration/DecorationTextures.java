package tw.com.c_trec.rtmr.block.decoration;

import jp.ngt.rtm.block.decoration.DecorationStore;

import tw.com.c_trec.rtmr.mixin.client.TextureAtlasAccessor;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.sources.SingleFile;
import net.minecraft.resources.ResourceLocation;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * port: the block atlas side of {@link DecorationStore} (1.12 TextureMap#registerSprite / mapUploadedSprites).
 */
@Environment(EnvType.CLIENT)
public final class DecorationTextures {
    private static final ResourceLocation BLOCKS_ATLAS_INFO = new ResourceLocation("blocks");

    private DecorationTextures() {
    }

    /**
     * Adds the decoration textures to the source list of the block atlas. The sprite gets the name
     * {@link jp.ngt.ngtlib.util.NGTUtilClient#getIcon} looks up for the 1.12 icon name ("blocks/x" -> "block/x").
     */
    public static void addSources(ResourceLocation atlasInfo, List<SpriteSource> sources) {
        if (!BLOCKS_ATLAS_INFO.equals(atlasInfo)) {
            return;
        }
        for (ResourceLocation rl : DecorationStore.INSTANCE.onTextureStitch()) {
            String path = rl.getPath().startsWith("blocks/") ? "block/" + rl.getPath().substring(7) : rl.getPath();
            sources.add(new SingleFile(rl, Optional.of(new ResourceLocation(rl.getNamespace(), path))));
        }
    }

    public static Set<ResourceLocation> getBlockAtlasSprites() {
        TextureAtlas atlas = Minecraft.getInstance().getModelManager().getAtlas(TextureAtlas.LOCATION_BLOCKS);
        return new HashSet<>(((TextureAtlasAccessor) atlas).rtm$getTexturesByName().keySet());
    }
}
