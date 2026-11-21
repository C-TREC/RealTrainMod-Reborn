package tw.com.c_trec.rtmr.mixin.client;

import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteResourceLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;

/**
 * 1.12 TextureStitchEvent.Pre -> DecorationStore#onTextureStitch: the decoration block textures ("deco*.png") are
 * added to the block atlas.
 */
@Mixin(SpriteResourceLoader.class) // 1.20.1 name of the 1.20.2+ SpriteSourceList
public abstract class SpriteSourceListMixin {
    @Shadow
    @Final
    private List<SpriteSource> sources;

    @Inject(method = "load", at = @At("RETURN"))
    private static void rtm$addDecorationTextures(ResourceManager resourceManager, ResourceLocation location, CallbackInfoReturnable<SpriteResourceLoader> cir) {
        List<SpriteSource> list = ((SpriteSourceListMixin) (Object) cir.getReturnValue()).sources;
        List<SpriteSource> added = new ArrayList<>();
        tw.com.c_trec.rtmr.block.decoration.DecorationTextures.addSources(location, added);
        list.addAll(added);
    }
}
