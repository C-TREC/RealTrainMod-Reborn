package tw.com.c_trec.rtmr.mixin.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import tw.com.c_trec.rtmr.train.weather.ShelteredQuads;

/**
 * Particle Rain (4.0.x) draws rain, snow and fog as particles instead of the game's weather; they end at the roofs of cars
 * too. Only drawing is changed: a particle taken away where a train passes would leave a hole in slowly falling snow.
 * Without the mod the target is missing and nothing is applied.
 */
@Pseudo
@Mixin(targets = "pigcart.particlerain.particle.CustomParticle", remap = false)
public abstract class ParticleRainQuadMixin {
    @ModifyVariable(method = {"renderVelocityQuad", "renderVerticalQuad", "renderCameraCopyQuad", "renderHorizontalQuad"}, at = @At("HEAD"), argsOnly = true, require = 0)
    private VertexConsumer rtm$outsideOfCars(VertexConsumer buffer, VertexConsumer argument, Camera camera, float partialTick) {
        return ShelteredQuads.particle(buffer, camera.getPosition(), partialTick);
    }
}
