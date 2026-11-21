package tw.com.c_trec.rtmr.appleextended.mixin;

import net.minecraft.client.Camera;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** AppleExtended TrainFrontLightRenderer: the field of view of the current frame (pure perspective projection) */
@Mixin(GameRenderer.class)
public interface GameRendererFovInvoker {
    @Invoker("getFov")
    double rtm$invokeGetFov(Camera camera, float partialTicks, boolean useFovSetting);
}
