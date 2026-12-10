package tw.com.c_trec.rtmr.mixin.client;

import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.Map;

/**
 * port (pack manager, resource reload skip): the registered textures, so that a pack reload can drop a missing-texture
 * entry of a texture a pack now serves as TextureManager#reload drops it (release would free the shared missing texture)
 */
@Mixin(TextureManager.class)
public interface TextureManagerAccessor {
    @Accessor("byPath")
    Map<ResourceLocation, AbstractTexture> rtm$getByPath();
}
