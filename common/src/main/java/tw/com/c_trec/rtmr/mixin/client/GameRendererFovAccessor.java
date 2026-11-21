package tw.com.c_trec.rtmr.mixin.client;

import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 1.12 NGTLib ClientProxy#zoom: EntityRenderer.fovModifierHand (1.20 GameRenderer#fov) */
@Mixin(GameRenderer.class)
public interface GameRendererFovAccessor {
    @Accessor("fov")
    void rtm$setFov(float fov);
}
