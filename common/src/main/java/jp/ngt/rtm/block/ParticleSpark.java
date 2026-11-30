/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.rtm.block;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * 1.12 ParticleSpark (RTMParticle.PARTICLE_SPARK): pantograph sparks (EntityTrainBase, snowy biome at night).
 * <p>
 * port: 1.12 drew particles.png cell (0, 0) (particleTextureIndexX/Y 0) = the 1.20 particle sprite
 * {@code minecraft:generic_0} (assets/rtm/particles/spark.json). The quad is built from the 1.12 ActiveRenderInfo
 * rotation values (view entity yaw / pitch, not interpolated; negated in the third-person front view) exactly as
 * {@link #renderParticle} did. The 1.12 particleAngle branch is omitted: ParticleSpark never sets an angle.
 */
@Environment(EnvType.CLIENT)
public class ParticleSpark extends TextureSheetParticle {
    public ParticleSpark(ClientLevel worldIn, double xIn, double yIn, double zIn, double xSpeedIn, double ySpeedIn, double zSpeedIn) {
        super(worldIn, xIn, yIn, zIn, xSpeedIn, ySpeedIn, zSpeedIn);
        this.gravity = 0.5F;
        // 1.12 particleScale *= 2.0F (1.20 quadSize = 0.1 * particleScale)
        this.quadSize *= 2.0F;
        this.setColor(0xCCFFFF);
    }

    protected void setColor(int color) {
        this.rCol = (float) ((color >> 16) & 0xFF) / 255.0F;
        this.gCol = (float) ((color >> 8) & 0xFF) / 255.0F;
        this.bCol = (float) (color & 0xFF) / 255.0F;
    }

    @Override
    public int getLightColor(float par1) {
        float age = ((float) this.age + par1) / (float) this.lifetime;
        age = Mth.clamp(age, 0.0F, 1.0F);
        int brightness = (int) (240.0F * age);
        int bx = brightness;
        int by = brightness;
        return bx | by << 16;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partialTicks) {
        // 1.12 ActiveRenderInfo#updateRenderInfo (view entity rotation, factor -1 in the third-person front view)
        Entity view = camera.getEntity();
        float pitch = view.getXRot();
        float yaw = view.getYRot();
        int i = Minecraft.getInstance().options.getCameraType() == CameraType.THIRD_PERSON_FRONT ? 1 : 0;
        float infoX = Mth.cos(yaw * 0.017453292F) * (float) (1 - i * 2);
        float infoZ = Mth.sin(yaw * 0.017453292F) * (float) (1 - i * 2);
        float infoYZ = -infoZ * Mth.sin(pitch * 0.017453292F) * (float) (1 - i * 2);
        float infoXY = infoX * Mth.sin(pitch * 0.017453292F) * (float) (1 - i * 2);
        float infoXZ = Mth.cos(pitch * 0.017453292F);
        // ParticleManager#renderParticles: renderParticle(buffer, entity, partialTicks, rotX, rotXZ, rotZ, rotYZ, rotXY)
        this.renderParticle(buffer, camera, partialTicks, infoX, infoXZ, infoZ, infoYZ, infoXY);
    }

    public void renderParticle(VertexConsumer buffer, Camera camera, float partialTicks, float rotationX, float rotationZ, float rotationYZ, float rotationXY, float rotationXZ) {
        float minU = this.getU0();
        float maxU = this.getU1();
        float minV = this.getV0();
        float maxV = this.getV1();
        // 1.12 0.1F * particleScale
        float scY = this.quadSize;
        float scXZ = 0.0625F;
        Vec3 cam = camera.getPosition();
        float px = (float) (Mth.lerp((double) partialTicks, this.xo, this.x) - cam.x());
        float py = (float) (Mth.lerp((double) partialTicks, this.yo, this.y) - cam.y());
        float pz = (float) (Mth.lerp((double) partialTicks, this.zo, this.z) - cam.z());
        int brightness = this.getLightColor(partialTicks);
        Vec3[] vecs = new Vec3[]{
                new Vec3(-rotationX * scXZ - rotationXY * scXZ, -rotationZ * scY, -rotationYZ * scXZ - rotationXZ * scXZ),
                new Vec3(-rotationX * scXZ + rotationXY * scXZ, rotationZ * scY, -rotationYZ * scXZ + rotationXZ * scXZ),
                new Vec3(rotationX * scXZ + rotationXY * scXZ, rotationZ * scY, rotationYZ * scXZ + rotationXZ * scXZ),
                new Vec3(rotationX * scXZ - rotationXY * scXZ, -rotationZ * scY, rotationYZ * scXZ - rotationXZ * scXZ)
        };

        buffer.vertex(px + vecs[0].x, py + vecs[0].y, pz + vecs[0].z).uv(maxU, maxV).color(this.rCol, this.gCol, this.bCol, this.alpha).uv2(brightness).endVertex();
        buffer.vertex(px + vecs[1].x, py + vecs[1].y, pz + vecs[1].z).uv(maxU, minV).color(this.rCol, this.gCol, this.bCol, this.alpha).uv2(brightness).endVertex();
        buffer.vertex(px + vecs[2].x, py + vecs[2].y, pz + vecs[2].z).uv(minU, minV).color(this.rCol, this.gCol, this.bCol, this.alpha).uv2(brightness).endVertex();
        buffer.vertex(px + vecs[3].x, py + vecs[3].y, pz + vecs[3].z).uv(minU, maxV).color(this.rCol, this.gCol, this.bCol, this.alpha).uv2(brightness).endVertex();
    }

    /** 1.12 ClientProxy init: NGTParticle.INSTANCE.register(PARTICLE_SPARK, factory) */
    @Environment(EnvType.CLIENT)
    public static class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double xSpeed, double ySpeed, double zSpeed) {
            ParticleSpark particle = new ParticleSpark(level, x, y, z, xSpeed, ySpeed, zSpeed);
            particle.pickSprite(this.sprites);
            return particle;
        }
    }
}
