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

package jp.ngt.ngtlib.renderer;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;

/**
 * 1.12 NGTParticle. {@link #getParticle} maps the 1.12 EnumParticleTypes names (as written in model pack configs,
 * e.g. TrainConfig smoke) to the 1.20 particle with the same look; unknown names give SMOKE_NORMAL ("smoke") as in
 * 1.12. Particles that need an item / block argument in 1.12 (iconcrack, blockcrack, blockdust, fallingdust) and the
 * removed ones (footstep, barrier, take) fall back to that default too.
 * port: 1.12 custom particles registered by int id ({@link #register}: RTMParticle.PARTICLE_SPARK) are 1.20 particle
 * types; {@link #spawnParticle} maps the id (RTMParticle.PARTICLE_SPARK -&gt; rtm:spark).
 */
public final class NGTParticle {
    public static final NGTParticle INSTANCE = new NGTParticle();

    private final Map<String, ParticleOptions> nameMap = new HashMap<>();

    private NGTParticle() {
    }

    public static ParticleOptions getParticle(String name) {
        if (INSTANCE.nameMap.isEmpty()) {
            INSTANCE.init();
        }

        if (INSTANCE.nameMap.containsKey(name)) {
            return INSTANCE.nameMap.get(name);
        }

        return ParticleTypes.SMOKE;
    }

    /**
     * the particle of a 1.12 name, null if the name is not a 1.12 particle
     */
    public static ParticleOptions getParticleOrNull(String name) {
        if (INSTANCE.nameMap.isEmpty()) {
            INSTANCE.init();
        }
        return INSTANCE.nameMap.get(name);
    }

    private synchronized void init() {
        if (!this.nameMap.isEmpty()) {
            return;
        }
        Map<String, ParticleOptions> m = new HashMap<>();
        m.put("explode", ParticleTypes.POOF);
        m.put("largeexplode", ParticleTypes.EXPLOSION);
        m.put("hugeexplosion", ParticleTypes.EXPLOSION_EMITTER);
        m.put("fireworksSpark", ParticleTypes.FIREWORK);
        m.put("bubble", ParticleTypes.BUBBLE);
        m.put("splash", ParticleTypes.SPLASH);
        m.put("wake", ParticleTypes.FISHING);
        m.put("suspended", ParticleTypes.UNDERWATER);
        m.put("depthsuspend", ParticleTypes.MYCELIUM);
        m.put("crit", ParticleTypes.CRIT);
        m.put("magicCrit", ParticleTypes.ENCHANTED_HIT);
        m.put("smoke", ParticleTypes.SMOKE);
        m.put("largesmoke", ParticleTypes.LARGE_SMOKE);
        m.put("spell", ParticleTypes.EFFECT);
        m.put("instantSpell", ParticleTypes.INSTANT_EFFECT);
        m.put("mobSpell", ParticleTypes.ENTITY_EFFECT);
        m.put("mobSpellAmbient", ParticleTypes.AMBIENT_ENTITY_EFFECT);
        m.put("witchMagic", ParticleTypes.WITCH);
        m.put("dripWater", ParticleTypes.DRIPPING_WATER);
        m.put("dripLava", ParticleTypes.DRIPPING_LAVA);
        m.put("angryVillager", ParticleTypes.ANGRY_VILLAGER);
        m.put("happyVillager", ParticleTypes.HAPPY_VILLAGER);
        m.put("townaura", ParticleTypes.MYCELIUM);
        m.put("note", ParticleTypes.NOTE);
        m.put("portal", ParticleTypes.PORTAL);
        m.put("enchantmenttable", ParticleTypes.ENCHANT);
        m.put("flame", ParticleTypes.FLAME);
        m.put("lava", ParticleTypes.LAVA);
        m.put("cloud", ParticleTypes.CLOUD);
        m.put("reddust", DustParticleOptions.REDSTONE);
        m.put("snowballpoof", ParticleTypes.ITEM_SNOWBALL);
        m.put("snowshovel", ParticleTypes.ITEM_SNOWBALL);
        m.put("slime", ParticleTypes.ITEM_SLIME);
        m.put("heart", ParticleTypes.HEART);
        m.put("droplet", ParticleTypes.RAIN);
        m.put("mobappearance", ParticleTypes.ELDER_GUARDIAN);
        m.put("dragonbreath", ParticleTypes.DRAGON_BREATH);
        m.put("endRod", ParticleTypes.END_ROD);
        m.put("damageIndicator", ParticleTypes.DAMAGE_INDICATOR);
        m.put("sweepAttack", ParticleTypes.SWEEP_ATTACK);
        m.put("totem", ParticleTypes.TOTEM_OF_UNDYING);
        m.put("spit", ParticleTypes.SPIT);
        this.nameMap.putAll(m);
    }

    public void spawnParticle(Level world, int particleID, boolean ignoreRange, double xCood, double yCoord, double zCoord, double xSpeed, double ySpeed, double zSpeed, int... parameters) {
        // 1.12 World#spawnParticle(int id, ...): only client worlds (RenderGlobal listener) spawn; 1.20 Level#addParticle
        // does nothing on server levels, and the client applies the same 32-block range / particle setting checks
        if (particleID == jp.ngt.rtm.RTMParticle.PARTICLE_SPARK) {
            world.addParticle(jp.ngt.rtm.RTMParticle.SPARK, ignoreRange, xCood, yCoord, zCoord, xSpeed, ySpeed, zSpeed);
        }
    }
}
