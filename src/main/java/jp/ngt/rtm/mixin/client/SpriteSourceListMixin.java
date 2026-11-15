package jp.ngt.rtm.mixin.client;

import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSourceList;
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
@Mixin(SpriteSourceList.class)
public abstract class SpriteSourceListMixin {
    @Shadow
    @Final
    private List<SpriteSource> sources;

    @Inject(method = "load", at = @At("RETURN"))
    private static void rtm$addDecorationTextures(ResourceManager resourceManager, ResourceLocation location, CallbackInfoReturnable<SpriteSourceList> cir) {
        List<SpriteSource> list = ((SpriteSourceListMixin) (Object) cir.getReturnValue()).sources;
        List<SpriteSource> added = new ArrayList<>();
        jp.ngt.rtm.block.decoration.DecorationTextures.addSources(location, added);
        list.addAll(added);
    }
}
