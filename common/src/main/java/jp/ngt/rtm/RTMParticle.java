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

package jp.ngt.rtm;

import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

public final class RTMParticle {
    public static final int PARTICLE_SPARK = 100;

    /**
     * port: 1.12 registered the client factory under the int id PARTICLE_SPARK (ParticleManager#registerParticle);
     * 1.20 particles are registry types: {@code rtm:spark} (client factory: ParticleSpark.Provider).
     */
    public static final SimpleParticleType SPARK = new SimpleParticleType(false) {
    }; // Fabric FabricParticleTypes.simple(): alwaysShow false

    public static void init() {
        tw.com.c_trec.rtmr.platform.RtmRegistry.register(net.minecraft.core.registries.Registries.PARTICLE_TYPE, new ResourceLocation(RTMCore.MODID, "spark"), SPARK);
    }
}
