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

package jp.ngt.ngtlib.util;

import com.mojang.serialization.Dynamic;
import jp.ngt.ngtlib.NGTCore;
import jp.ngt.ngtlib.renderer.NGTParticle;
import tw.com.c_trec.rtmr.compat.legacy.LegacyBlocks;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.SharedConstants;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Environment(EnvType.CLIENT)
public final class MCWrapperClient {
    /** names already reported as unknown / unsupported (logged once each) */
    private static final Set<String> LOGGED = Collections.synchronizedSet(new HashSet<>());
    /** "{@code <type>_<id or name>[_<meta>]}" (1.7.10 iconcrack_264_0 / blockcrack_1_0 style) */
    private static final Pattern ID_META = Pattern.compile("(.*)_(\\d+)");

    /**
     * 1.12 World#spawnParticle(EnumParticleTypes.getByName(name), ...).
     * port: the 1.12 EnumParticleTypes names are mapped to the 1.20 particle with the same factory (NGTParticle table)
     *  and the same use of the arguments:
     *  <ul>
     *  <li>reddust: the speeds are the colour (red 0 -&gt; 1, 1.12 ParticleRedstone), the particle starts without motion;
     *   mobSpell / mobSpellAmbient / note: the speeds are the colour in 1.20.4 too (passed through)</li>
     *  <li>iconcrack / blockcrack / blockdust / fallingdust take their 1.12 parameters from {@link #spawnParticle(Level,
     *   String, double, double, double, double, double, double, int...)} (item id + meta / block state id =
     *   id | meta &lt;&lt; 12) or from the name ("blockcrack_35_14", "iconcrack_264", "blockdust_stone_1", as 1.7.10);
     *   numeric ids and meta go through the legacy block table / vanilla's item data fixes. Without parameters 1.12
     *   threw (ArrayIndexOutOfBounds in the factory, a crash): here they are logged once and skipped</li>
     *  <li>blockdust keeps exactly the given motion (1.12 ParticleBlockDust); barrier -&gt; block_marker (barrier)</li>
     *  <li>take: no factory in 1.12 (nothing spawned), same here; footstep: removed in 1.13, logged once and skipped</li>
     *  <li>other names: a 1.20 particle id without options ("minecraft:flame") as before; unknown -&gt; logged once, skipped</li>
     *  </ul>
     */
    public static void spawnParticle(Level world, String name, double posX, double posY, double posZ, double speedX, double speedY, double speedZ) {
        spawnParticle(world, name, posX, posY, posZ, speedX, speedY, speedZ, new int[0]);
    }

    /** 1.12 World#spawnParticle(EnumParticleTypes, x, y, z, xSpeed, ySpeed, zSpeed, int... parameters) */
    public static void spawnParticle(Level world, String name, double posX, double posY, double posZ, double speedX, double speedY, double speedZ, int... params) {
        if (world == null || name == null) return;
        Resolved r = resolve(name, speedX, speedY, speedZ, params);
        if (r == null) return;
        if (r.exactMotion) {
            addExact(r.options, posX, posY, posZ, r.sx, r.sy, r.sz);
        } else {
            world.addParticle(r.options, posX, posY, posZ, r.sx, r.sy, r.sz);
        }
    }

    /** the 1.20 particle and arguments of a 1.12 spawnParticle call; null = nothing is spawned (dev test entry too) */
    public static Resolved resolve(String name, double sx, double sy, double sz, int... params) {
        if (params == null) params = new int[0];
        // 1.7.10 names with the ids appended: iconcrack_<id>_<meta>, blockcrack_<id>_<meta>, blockdust_<id>_<meta>
        String base = name;
        String arg = null;
        for (String p : new String[]{"iconcrack", "blockcrack", "blockdust", "fallingdust"}) {
            if (name.startsWith(p + "_") && name.length() > p.length() + 1) {
                base = p;
                arg = name.substring(p.length() + 1);
                break;
            }
        }

        switch (base) {
            case "reddust": {
                // 1.12 ParticleRedstone.Factory: new ParticleRedstone(x, y, z, (float) xSpeed, (float) ySpeed, (float) zSpeed)
                float red = (float) sx;
                if (red == 0.0F) red = 1.0F;
                return new Resolved(new DustParticleOptions(new Vector3f(red, (float) sy, (float) sz), 1.0F), 0, 0, 0, false);
            }
            case "iconcrack": {
                ItemStack stack = arg != null ? itemFromName(arg) : params.length > 0 ? item(Integer.toString(params[0]), params.length > 1 ? params[1] : 0) : null;
                if (stack == null || stack.isEmpty()) return unknown(name, "item id");
                return new Resolved(new ItemParticleOption(ParticleTypes.ITEM, stack), sx, sy, sz, false);
            }
            case "blockcrack":
            case "blockdust":
            case "fallingdust": {
                BlockState state = arg != null ? blockFromName(arg) : params.length > 0 ? LegacyBlocks.toState(params[0] & 4095, params[0] >> 12 & 15) : null;
                if (state == null) return unknown(name, "block state id");
                if (!"blockcrack".equals(base) && state.getRenderShape() == RenderShape.INVISIBLE) {
                    return null; // 1.12 ParticleBlockDust / ParticleFallingDust factories: no particle for invisible blocks
                }
                ParticleType<BlockParticleOption> type = "fallingdust".equals(base) ? ParticleTypes.FALLING_DUST : ParticleTypes.BLOCK;
                return new Resolved(new BlockParticleOption(type, state), sx, sy, sz, "blockdust".equals(base));
            }
            case "barrier":
                return new Resolved(new BlockParticleOption(ParticleTypes.BLOCK_MARKER, Blocks.BARRIER.defaultBlockState()), sx, sy, sz, false);
            case "take":
                return null; // 1.12: EnumParticleTypes.ITEM_TAKE has no factory, spawnParticle draws nothing
            default:
                break;
        }

        ParticleOptions o = NGTParticle.getParticleOrNull(name);
        if (o != null) return new Resolved(o, sx, sy, sz, false);
        if ("footstep".equals(name)) return unknown(name, "removed in 1.13");
        ResourceLocation rl = ResourceLocation.tryParse(name);
        ParticleType<?> type = rl == null ? null : BuiltInRegistries.PARTICLE_TYPE.get(rl);
        if (type instanceof ParticleOptions) return new Resolved((ParticleOptions) type, sx, sy, sz, false);
        return unknown(name, "unknown particle");
    }

    private static Resolved unknown(String name, String why) {
        if (LOGGED.add(name)) {
            jp.ngt.rtm.RTMCore.LOGGER.warn("[MCWrapperClient] particle \"{}\" not spawned ({}); logged once", name, why);
        }
        return null;
    }

    /** "35_14", "35", "stained_glass_14", "minecraft:stone" */
    private static BlockState blockFromName(String arg) {
        String id = arg;
        int meta = 0;
        Matcher m = ID_META.matcher(arg);
        if (m.matches() && !m.group(1).isEmpty()) {
            id = m.group(1);
            meta = Integer.parseInt(m.group(2));
        }
        if (id.chars().allMatch(Character::isDigit)) {
            int n = Integer.parseInt(id);
            if (n <= 0 || n >= 4096) return null;
            BlockState s = LegacyBlocks.toState(n, meta);
            return s.isAir() ? null : s;
        }
        LegacyBlocks.LegacyBlock lb = LegacyBlocks.byName(id);
        if (lb != null) return lb.getState(meta);
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl != null && BuiltInRegistries.BLOCK.containsKey(rl)) return BuiltInRegistries.BLOCK.get(rl).defaultBlockState();
        return null;
    }

    private static ItemStack itemFromName(String arg) {
        Matcher m = ID_META.matcher(arg);
        if (m.matches() && !m.group(1).isEmpty()) return item(m.group(1), Integer.parseInt(m.group(2)));
        return item(arg, 0);
    }

    /** 1.12 new ItemStack(Item.getItemById(id) / Item.getByNameOrId(name), 1, meta) through vanilla's item stack fixes */
    private static ItemStack item(String id, int meta) {
        CompoundTag in = new CompoundTag();
        int version;
        if (id.chars().allMatch(Character::isDigit)) {
            in.putShort("id", (short) Integer.parseInt(id)); // numeric ids: ItemIdFix (1.8)
            version = 99;
        } else {
            in.putString("id", id.indexOf(':') < 0 ? "minecraft:" + id : id);
            version = 1343; // 1.12.2
        }
        in.putByte("Count", (byte) 1);
        in.putShort("Damage", (short) meta);
        try {
            Tag fixed = DataFixers.getDataFixer().update(References.ITEM_STACK, new Dynamic<>(NbtOps.INSTANCE, (Tag) in),
                    version, SharedConstants.getCurrentVersion().getDataVersion().getVersion()).getValue();
            if (!(fixed instanceof CompoundTag f)) return null;
            ResourceLocation rl = ResourceLocation.tryParse(f.getString("id"));
            if (rl == null || !BuiltInRegistries.ITEM.containsKey(rl)) return null;
            Item item = BuiltInRegistries.ITEM.get(rl);
            if (item == Items.AIR) return null;
            ItemStack stack = new ItemStack(item);
            if (f.contains("tag", Tag.TAG_COMPOUND)) stack.setTag(f.getCompound("tag"));
            return stack;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /**
     * 1.12 RenderGlobal#spawnParticle0 range / particle-setting checks, then the particle with exactly the given motion
     * (1.12 ParticleBlockDust sets motionX/Y/Z after the random start motion of the base class)
     */
    private static void addExact(ParticleOptions options, double x, double y, double z, double sx, double sy, double sz) {
        Minecraft mc = Minecraft.getInstance();
        Camera camera = mc.gameRenderer.getMainCamera();
        if (mc.particleEngine == null || !camera.isInitialized()) return;
        int level = mc.options.particles().get().getId();
        if (level == ParticleStatus.DECREASED.getId() && ThreadLocalRandom.current().nextInt(3) == 0) {
            level = ParticleStatus.MINIMAL.getId();
        }
        if (camera.getPosition().distanceToSqr(x, y, z) > 1024.0D || level > ParticleStatus.DECREASED.getId()) return;
        Particle p = mc.particleEngine.createParticle(options, x, y, z, sx, sy, sz);
        if (p != null) p.setParticleSpeed(sx, sy, sz);
    }

    /** a resolved 1.12 particle call */
    public static final class Resolved {
        public final ParticleOptions options;
        public final double sx, sy, sz;
        public final boolean exactMotion;

        Resolved(ParticleOptions options, double sx, double sy, double sz, boolean exactMotion) {
            this.options = options;
            this.sx = sx;
            this.sy = sy;
            this.sz = sz;
            this.exactMotion = exactMotion;
        }

        @Override
        public String toString() {
            return this.options.writeToString(); // "<type id> <arguments>"
        }
    }

    /** 1.12 World#playSound(x, y, z, SoundEvent.REGISTRY.getObject(name), MASTER, volume, pitch, distanceDelay) */
    public static void playSound(Level world, String name, double posX, double posY, double posZ, float volume, float pitch, boolean distanceDelay) {
        SoundEvent soundevent = SoundEvent.createVariableRangeEvent(tw.com.c_trec.rtmr.compat.pack.PackPaths.toMinecraft(new jp.ngt.ngtlib.io.ResourceLocationCustom(name)));
        world.playLocalSound(posX, posY, posZ, soundevent, SoundSource.MASTER, volume, pitch, distanceDelay);
    }

    public static Player getPlayer() {
        return NGTCore.proxy.getPlayer();
    }

    public static void execCommand(String command) {
        // 1.12: player.sendChatMessage("/" + command)
        NGTUtilClient.getMinecraft().player.connection.sendCommand(command);
    }
}
