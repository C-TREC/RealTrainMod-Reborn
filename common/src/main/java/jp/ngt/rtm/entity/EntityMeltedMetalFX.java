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

package jp.ngt.rtm.entity;

import jp.ngt.rtm.RTMCore;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;

/**
 * 1.12 EntityMeltedMetalFX (Particle, FX layer 2).
 * <p>
 * 1.12 ClientProxy#spawnModParticle created it and called {@code setParticleTexture(getIcon("rtm:blocks/meltedMetal"))}
 * before adding it. 1.12 {@code Particle#setParticleTexture} throws {@code RuntimeException("Invalid call to
 * Particle.setTex, use coordinate methods")} for any layer other than 1, so the particle was never added and the
 * exception escaped the converter's tile entity tick (client crash). port (1.12 crash -&gt; log): {@link #spawn} does
 * the same calls, logs that exception once and drops the particle. (1.7.10 / KaizPatchX accepted the icon on layer 2.)
 */
@Environment(EnvType.CLIENT)
public class EntityMeltedMetalFX extends TextureSheetParticle {
    private static boolean loggedTextureError;

    public EntityMeltedMetalFX(ClientLevel world, double x, double y, double z, double mX, double mY, double mZ) {
        super(world, x, y, z, mX, mY, mZ);
        this.xd = mX + (Math.random() * 0.01D) - 0.005D;
        this.yd = 0.0D;
        this.zd = mZ + (Math.random() * 0.01D) - 0.005D;
        this.lifetime = (int) (15.0D / (Math.random() * 0.8D + 0.2D));
        // 1.12 particleScale = 0.8 (1.20 quadSize = 0.1 * particleScale)
        this.quadSize = 0.1F * 0.8F;
        //this.noClip = false;//1.8以前
    }

    /** 1.12 ClientProxy#spawnModParticle */
    public static void spawn(Level world, double x, double y, double z, double mX, double mY, double mZ) {
        if (!(world instanceof ClientLevel)) {
            return;
        }
        EntityMeltedMetalFX entityFX = new EntityMeltedMetalFX((ClientLevel) world, x, y, z, mX, mY, mZ);
        try {
            entityFX.setParticleTexture(Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                    .apply(new ResourceLocation("rtm", "blocks/meltedmetal")));
            Minecraft.getInstance().particleEngine.add(entityFX);
        } catch (RuntimeException e) {
            if (!loggedTextureError) {
                loggedTextureError = true;
                RTMCore.LOGGER.error("EntityMeltedMetalFX: 1.12 crashed here (converter pouring steel), logged once instead", e);
            }
        }
    }

    /** 1.12 Particle#setParticleTexture: only FX layer 1 accepts a sprite */
    public void setParticleTexture(TextureAtlasSprite texture) {
        int i = this.getFXLayer();
        if (i == 1) {
            this.setSprite(texture);
        } else {
            throw new RuntimeException("Invalid call to Particle.setTex, use coordinate methods");
        }
    }

    @Override
    public int getLightColor(float p_70070_1_) {
        int i = (int) (255.0F * (1.0F - ((float) this.age / (float) this.lifetime)));
        return (i << 16) + (i << 8) + i;
    }

    @Override
    public void tick() {
        this.xo = this.x;
        this.yo = this.y;
        this.zo = this.z;

        if (this.age++ >= this.lifetime) {
            this.remove();
        }

        this.yd -= 0.05D;

        if (this.onGround) {
            this.yd *= -(10.0D + Math.random() * 4.0D * (1.0F - ((float) this.age / (float) this.lifetime)));
            this.xd += (Math.random() * 0.08D) - 0.04D;
            this.zd += (Math.random() * 0.08D) - 0.04D;
        }

        this.move(this.xd, this.yd, this.zd);
    }

    public int getFXLayer() {
        return 2;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.TERRAIN_SHEET;
    }
}
