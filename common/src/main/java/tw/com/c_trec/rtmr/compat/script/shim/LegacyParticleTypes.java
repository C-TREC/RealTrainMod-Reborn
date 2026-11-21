package tw.com.c_trec.rtmr.compat.script.shim;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.Level;
import org.joml.Vector3f;

import java.util.Locale;
import java.util.function.Supplier;

/**
 * 1.12 net.minecraft.util.EnumParticleTypes for pack scripts (constants, getByName / func_186831_a) and the particle
 * names of 1.7.10 World#spawnParticle(String, ...). Types that need block / item arguments (iconcrack, blockcrack,
 * blockdust, fallingdust) and ones 1.20 does not have (footstep, barrier, take) spawn nothing.
 */
public enum LegacyParticleTypes {
    EXPLOSION_NORMAL("explode", () -> ParticleTypes.POOF),
    EXPLOSION_LARGE("largeexplode", () -> ParticleTypes.EXPLOSION),
    EXPLOSION_HUGE("hugeexplosion", () -> ParticleTypes.EXPLOSION_EMITTER),
    FIREWORKS_SPARK("fireworksSpark", () -> ParticleTypes.FIREWORK),
    WATER_BUBBLE("bubble", () -> ParticleTypes.BUBBLE),
    WATER_SPLASH("splash", () -> ParticleTypes.SPLASH),
    WATER_WAKE("wake", () -> ParticleTypes.FISHING),
    SUSPENDED("suspended", () -> ParticleTypes.UNDERWATER),
    SUSPENDED_DEPTH("depthsuspend", () -> ParticleTypes.UNDERWATER),
    CRIT("crit", () -> ParticleTypes.CRIT),
    CRIT_MAGIC("magicCrit", () -> ParticleTypes.ENCHANTED_HIT),
    SMOKE_NORMAL("smoke", () -> ParticleTypes.SMOKE),
    SMOKE_LARGE("largesmoke", () -> ParticleTypes.LARGE_SMOKE),
    SPELL("spell", () -> ParticleTypes.EFFECT),
    SPELL_INSTANT("instantSpell", () -> ParticleTypes.INSTANT_EFFECT),
    SPELL_MOB("mobSpell", () -> ParticleTypes.ENTITY_EFFECT),
    SPELL_MOB_AMBIENT("mobSpellAmbient", () -> ParticleTypes.AMBIENT_ENTITY_EFFECT),
    SPELL_WITCH("witchMagic", () -> ParticleTypes.WITCH),
    DRIP_WATER("dripWater", () -> ParticleTypes.DRIPPING_WATER),
    DRIP_LAVA("dripLava", () -> ParticleTypes.DRIPPING_LAVA),
    VILLAGER_ANGRY("angryVillager", () -> ParticleTypes.ANGRY_VILLAGER),
    VILLAGER_HAPPY("happyVillager", () -> ParticleTypes.HAPPY_VILLAGER),
    TOWN_AURA("townaura", () -> ParticleTypes.MYCELIUM),
    NOTE("note", () -> ParticleTypes.NOTE),
    PORTAL("portal", () -> ParticleTypes.PORTAL),
    ENCHANTMENT_TABLE("enchantmenttable", () -> ParticleTypes.ENCHANT),
    FLAME("flame", () -> ParticleTypes.FLAME),
    LAVA("lava", () -> ParticleTypes.LAVA),
    FOOTSTEP("footstep", () -> null),
    CLOUD("cloud", () -> ParticleTypes.CLOUD),
    REDSTONE("reddust", () -> DustParticleOptions.REDSTONE),
    SNOWBALL("snowballpoof", () -> ParticleTypes.ITEM_SNOWBALL),
    SNOW_SHOVEL("snowshovel", () -> ParticleTypes.ITEM_SNOWBALL),
    SLIME("slime", () -> ParticleTypes.ITEM_SLIME),
    HEART("heart", () -> ParticleTypes.HEART),
    BARRIER("barrier", () -> null),
    ITEM_CRACK("iconcrack", () -> null),
    BLOCK_CRACK("blockcrack", () -> null),
    BLOCK_DUST("blockdust", () -> null),
    WATER_DROP("droplet", () -> ParticleTypes.RAIN),
    ITEM_TAKE("take", () -> null),
    MOB_APPEARANCE("mobappearance", () -> ParticleTypes.ELDER_GUARDIAN),
    DRAGON_BREATH("dragonbreath", () -> ParticleTypes.DRAGON_BREATH),
    END_ROD("endRod", () -> ParticleTypes.END_ROD),
    DAMAGE_INDICATOR("damageIndicator", () -> ParticleTypes.DAMAGE_INDICATOR),
    SWEEP_ATTACK("sweepAttack", () -> ParticleTypes.SWEEP_ATTACK),
    FALLING_DUST("fallingdust", () -> null),
    TOTEM("totem", () -> ParticleTypes.TOTEM_OF_UNDYING),
    SPIT("spit", () -> ParticleTypes.SPIT);

    private final String particleName;
    private final Supplier<ParticleOptions> type;

    LegacyParticleTypes(String particleName, Supplier<ParticleOptions> type) {
        this.particleName = particleName;
        this.type = type;
    }

    public String getParticleName() {
        return this.particleName;
    }

    public String func_179346_b() {
        return this.particleName;
    }

    /** 1.12 EnumParticleTypes#getByName (null for an unknown name) */
    public static LegacyParticleTypes getByName(String name) {
        if (name == null) return null;
        for (LegacyParticleTypes t : values()) {
            if (t.particleName.equals(name)) return t;
        }
        // 1.7.10 "iconcrack_<id>_<meta>", "blockcrack_<id>_<meta>", "blockdust_<id>_<meta>", "tilecrack_<id>_<meta>"
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.startsWith("iconcrack_")) return ITEM_CRACK;
        if (lower.startsWith("blockcrack_") || lower.startsWith("tilecrack_")) return BLOCK_CRACK;
        if (lower.startsWith("blockdust_")) return BLOCK_DUST;
        return null;
    }

    public static LegacyParticleTypes func_186831_a(String name) {
        return getByName(name);
    }

    /**
     * World#spawnParticle: spawns on the client (a server level draws nothing, as in 1.12); reddust takes its colour
     * from the speed arguments when they are given (1.12 ParticleRedstone)
     */
    public void spawn(Level level, double x, double y, double z, double vx, double vy, double vz) {
        ParticleOptions p = this.type.get();
        if (p == null || level == null) return;
        if (this == REDSTONE) {
            if (vx != 0.0D || vy != 0.0D || vz != 0.0D) {
                float r = vx == 0.0D ? 1.0F : (float) vx;
                p = new DustParticleOptions(new Vector3f(r, (float) vy, (float) vz), 1.0F);
            }
            vx = vy = vz = 0.0D;
        }
        level.addParticle(p, x, y, z, vx, vy, vz);
    }
}
