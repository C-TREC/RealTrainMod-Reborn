package tw.com.c_trec.rtmr.api.model;

import jp.ngt.ngtlib.io.ResourceLocationCustom;
import jp.ngt.rtm.render.ModelObject;
import jp.ngt.rtm.render.PartsRenderer;
import jp.ngt.ngtlib.util.MCWrapperClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import tw.com.c_trec.rtmr.compat.pack.PackPaths;
import tw.com.c_trec.rtmr.molang.Molang;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyDrawRecorder;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import tw.com.c_trec.rtmr.ngtlib.renderer.model.BBAnimation;
import tw.com.c_trec.rtmr.ngtlib.renderer.model.BBModel;
import tw.com.c_trec.rtmr.ngtlib.renderer.model.BBModelTextures;
import tw.com.c_trec.rtmr.ngtlib.renderer.model.BBPose;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Blockbench animations in pack scripts (the {@code renderer.pose / playAnimationEffects / setMolang} methods of
 * {@link PartsRenderer}). The script gives the play time in seconds; the pose of a bone is the one Blockbench shows at
 * that time ({@link BBPose}), applied to the modelview before the script draws the part. Each drawn object (the entity
 * of the render call; none: the renderer itself) has its own Molang variables, kept between frames as an entity's are.
 * Errors and unknown names are logged once ({@code [bbmodel]}) and never stop the game.
 */
@Environment(EnvType.CLIENT)
public final class BBAnimator {
    private BBAnimator() {
    }

    /** the Molang scope and effect bookkeeping of one drawn object */
    static final class State extends BBAnimation.KeyScope {
        final Map<String, Object> variables = new HashMap<>();
        final Map<BBAnimation, Double> effectTimes = new IdentityHashMap<>();
        BBModel model;
        Object entity;
        /** the model origin in the world when known (effects) */
        Vec3 origin;

        @Override
        public Object lookup(String name) {
            if (name.equals("this")) return Double.isNaN(this.thisValue) ? null : this.thisValue;
            Object value = this.variables.get(name);
            if (value != null) return value;
            return builtin(this, name);
        }

        @Override
        public void assign(String name, double value) {
            this.variables.put(name, value);
        }

        @Override
        public Object fallback(String name, Object[] args) {
            BBModel m = this.model;
            if (m != null) {
                Map<String, String> lines = placeholders(m);
                String key = name;
                if (args != null && args.length > 0) {
                    StringBuilder sb = new StringBuilder(name).append('(');
                    for (int i = 0; i < args.length; ++i) {
                        if (i > 0) sb.append(',');
                        Object arg = args[i];
                        sb.append(arg instanceof Double d ? trim(d) : "'" + arg + "'");
                    }
                    key = sb.append(')').toString();
                }
                String line = lines.get(name);
                if (line == null) line = lines.get(key);
                if (line != null) {
                    if (line.matches("^(slider|toggle|impulse)\\(.*")) return 0.0;
                    if (line.startsWith("'")) return line;
                    return line;
                }
            }
            if (name.equals("query.model_scale")) return 1.0 / 16.0;
            if (name.startsWith("query.") || name.startsWith("context.")) {
                warn((m != null ? m.fileName : "?") + ": Molang " + name + " has no value in RTM (0 is used); set it with renderer.setMolang");
            }
            return null;
        }
    }

    private static final Map<BBModel, Map<String, String>> PLACEHOLDERS = new WeakHashMap<>();
    private static final Object NO_ENTITY = new Object();

    /** Blockbench's variable placeholder lines ("name = value"), keys with long prefixes, lower case */
    static Map<String, String> placeholders(BBModel model) {
        return PLACEHOLDERS.computeIfAbsent(model, m -> {
            Map<String, String> map = new HashMap<>();
            for (String line : m.getPlaceholders().split("\n")) {
                int eq = line.indexOf('=');
                if (eq <= 0) continue;
                String key = Molang.toVariableName(line.substring(0, eq).replaceAll("[\\s;]", "").toLowerCase(Locale.ROOT));
                String val = line.substring(eq + 1).trim().replaceAll(";$", "");
                if (!key.isEmpty() && !val.isEmpty()) map.putIfAbsent(key, val);
            }
            return map;
        });
    }

    private static String trim(double d) {
        return d == Math.rint(d) ? Long.toString((long) d) : Double.toString(d);
    }

    // ------------------------------------------------------------------ script entry points

    /** the pose of a bone under one animation at a play time (seconds) */
    public static void pose(PartsRenderer<?, ?> renderer, Object entity, String bone, String animation, double time) {
        pose(renderer, entity, bone, new String[]{animation}, new double[]{time});
    }

    /** the pose of a bone under several animations at once, each with its play time */
    public static void pose(PartsRenderer<?, ?> renderer, Object entity, String bone, String[] animations, double[] times) {
        try {
            BBModel model = model(renderer, "pose");
            if (model == null) return;
            if (!model.hasBones()) {
                warn(model.fileName + ": pose(\"" + bone + "\"): the model's format (" + model.formatName() + ") has no bones to animate");
                return;
            }
            int boneIndex = model.boneIndex(bone);
            if (boneIndex < 0) {
                warn(model.fileName + ": pose: no group \"" + bone + "\"");
                return;
            }
            BBPose.Play[] plays = plays(renderer, model, animations, times);
            if (plays.length == 0) return;
            for (BBPose.Play play : plays) {
                if (play.animation().dynamic) {
                    LegacyDrawRecorder.volatileInput();
                    break;
                }
            }
            State state = state(renderer, entity, model);
            float[] delta = new float[16];
            if (BBPose.boneDelta(model, boneIndex, plays, state, delta)) {
                LegacyGL.multMatrix(new Matrix4f().set(delta));
            }
        } catch (RuntimeException e) {
            warn("pose(\"" + bone + "\") failed: " + e);
        }
    }

    /**
     * plays the sound, particle and timeline keyframes the animation passed since the previous call for this object
     * (the first call: only those at the time given), at the locators (none: the model origin) as drawn now
     */
    public static void effects(PartsRenderer<?, ?> renderer, Object entity, String animation, double time) {
        LegacyDrawRecorder.volatileInput(); // sounds, particles: side effects a record cannot hold
        try {
            BBModel model = model(renderer, "playAnimationEffects");
            if (model == null) return;
            BBPose.Play[] plays = plays(renderer, model, new String[]{animation}, new double[]{time});
            if (plays.length == 0) return;
            BBAnimation anim = plays[0].animation();
            State state = state(renderer, entity, model);
            double now = anim.time(time);
            Double prevBoxed = state.effectTimes.put(anim, now);
            List<BBAnimation.Effect> due = new ArrayList<>();
            for (BBAnimation.Effect[] list : new BBAnimation.Effect[][]{anim.timeline, anim.sounds, anim.particles}) {
                for (BBAnimation.Effect effect : list) {
                    if (crossed(effect.time, prevBoxed, now, anim)) due.add(effect);
                }
            }
            if (due.isEmpty()) return;
            ClientLevel level = Minecraft.getInstance().level;
            state.animTime = now;
            state.lifeTime = time;
            for (BBAnimation.Effect effect : due) {
                if (effect.effect == null) {
                    // timeline: a Molang script
                    Molang.eval(effect.script, state);
                    continue;
                }
                if (level == null) continue;
                playEffect(level, model, anim, plays, state, effect);
            }
        } catch (RuntimeException e) {
            warn("playAnimationEffects(\"" + animation + "\") failed: " + e);
        }
    }

    /** plays a sound or particle keyframe at its locator (none: the model origin) */
    private static void playEffect(ClientLevel level, BBModel model, BBAnimation anim, BBPose.Play[] plays, State state, BBAnimation.Effect effect) {
        boolean sound = contains(anim.sounds, effect);
        double[] pos = effect.locator == null || effect.locator.isEmpty() ? new double[3] : BBPose.locator(model, effect.locator, plays, state);
        if (pos == null) {
            warn(model.fileName + ": " + anim.name + ": no locator \"" + effect.locator + "\" (the model origin is used)");
            pos = new double[3];
        }
        Vec3 worldPos = toWorld(pos);
        if (sound) {
            ResourceLocation soundId = PackPaths.toMinecraft(new ResourceLocationCustom(effect.effect));
            if (Minecraft.getInstance().getSoundManager().getSoundEvent(soundId) == null) {
                warn(model.fileName + ": " + anim.name + ": unknown sound \"" + effect.effect + "\" (a sound event id such as minecraft:block.note_block.bell)");
                return;
            }
            MCWrapperClient.playSound(level, effect.effect, worldPos.x, worldPos.y, worldPos.z, 1.0F, 1.0F, false);
        } else {
            if (effect.script != null) Molang.eval(effect.script, state);
            if (MCWrapperClient.resolve(effect.effect, 0, 0, 0) == null) {
                warn(model.fileName + ": " + anim.name + ": unknown particle \"" + effect.effect + "\" (a particle id such as minecraft:flame)");
                return;
            }
            MCWrapperClient.spawnParticle(level, effect.effect, worldPos.x, worldPos.y, worldPos.z, 0.0, 0.0, 0.0);
        }
    }

    /** sets a Molang variable or query value of the object ("v.speed", "variable.speed", "q.is_open", ...) */
    public static void setMolang(PartsRenderer<?, ?> renderer, Object entity, String name, double value) {
        state(renderer, entity, bbModel(renderer)).variables.put(key(name), value);
    }

    /** a Molang variable or query of the object (as the animations see it); 0 if it has none */
    public static double getMolang(PartsRenderer<?, ?> renderer, Object entity, String name) {
        State state = state(renderer, entity, bbModel(renderer));
        return Molang.eval(key(name), state);
    }

    /** the animation's length in seconds; 0 and one log line if the model has no such animation */
    public static double length(PartsRenderer<?, ?> renderer, String animation) {
        BBModel model = model(renderer, "getAnimationLength");
        if (model == null) return 0.0;
        BBAnimation anim = find(renderer, model, animation);
        if (anim == null) {
            warn(model.fileName + ": no animation \"" + animation + "\" (animations: " + names(renderer, model) + ")");
            return 0.0;
        }
        return anim.length;
    }

    /** whether the model has the animation (no log line) */
    public static boolean has(PartsRenderer<?, ?> renderer, String animation) {
        BBModel model = bbModel(renderer);
        return model != null && find(renderer, model, animation) != null;
    }

    /** the Molang scope of a drawn object (the one pose / effects use) */
    public static BBAnimation.KeyScope scope(PartsRenderer<?, ?> renderer, Object entity) {
        return state(renderer, entity, bbModel(renderer));
    }

    /** the animation of that name the renderer's model can play, or null */
    public static BBAnimation animation(PartsRenderer<?, ?> renderer, String name) {
        BBModel model = bbModel(renderer);
        return model == null ? null : find(renderer, model, name);
    }

    // ------------------------------------------------------------------ internals

    private static String key(String name) {
        return Molang.toVariableName(name.trim().toLowerCase(Locale.ROOT));
    }

    private static boolean contains(BBAnimation.Effect[] effects, BBAnimation.Effect effect) {
        for (BBAnimation.Effect x : effects) if (x == effect) return true;
        return false;
    }

    /** whether an effect at a key time is due: passed since the previous call, or (first call) at the time now */
    static boolean crossed(double keyTime, Double prevBoxed, double now, BBAnimation anim) {
        if (prevBoxed == null) return Math.abs(keyTime - now) < 0.01;
        double prev = prevBoxed;
        if (now > prev) return keyTime > prev && keyTime <= now;
        if (now < prev) {
            // wrapped (loop) or played again from the start
            boolean tail = anim.loop == BBAnimation.Loop.LOOP && keyTime > prev && keyTime <= anim.length;
            return tail || (keyTime >= 0 && keyTime <= now);
        }
        return false;
    }

    /** the renderer's .bbmodel, or null without a log line */
    private static BBModel bbModel(PartsRenderer<?, ?> renderer) {
        return renderer != null && renderer.modelObj != null && renderer.modelObj.model instanceof BBModel bb ? bb : null;
    }

    private static BBModel model(PartsRenderer<?, ?> renderer, String what) {
        BBModel model = bbModel(renderer);
        if (model != null) return model;
        warn(what + ": " + (renderer == null ? "?" : renderer.getModelName()) + " is not a .bbmodel");
        return null;
    }

    private static BBPose.Play[] plays(PartsRenderer<?, ?> renderer, BBModel model, String[] animations, double[] times) {
        List<BBPose.Play> plays = new ArrayList<>();
        if (animations == null) return new BBPose.Play[0];
        for (int i = 0; i < animations.length; ++i) {
            BBAnimation anim = find(renderer, model, animations[i]);
            if (anim == null) {
                warn(model.fileName + ": no animation \"" + animations[i] + "\" (animations: " + names(renderer, model) + ")");
                continue;
            }
            if (anim.skippedAnimators > 0) {
                warn(model.fileName + ": " + anim.name + ": " + anim.skippedAnimators + " animator(s) of null objects / armature bones are not played");
            }
            plays.add(new BBPose.Play(anim, times != null && i < times.length ? times[i] : 0.0));
        }
        return plays.toArray(new BBPose.Play[0]);
    }

    /** the animation of that name: the model's own, then the json's animation files; exact, then ignoring case */
    static BBAnimation find(PartsRenderer<?, ?> renderer, BBModel model, String name) {
        if (name == null) return null;
        Map<String, BBAnimation> index = index(renderer.modelObj, model);
        BBAnimation anim = index.get(name);
        return anim != null ? anim : index.get("\0" + name.toLowerCase(Locale.ROOT));
    }

    private static Map<String, BBAnimation> index(ModelObject modelObject, BBModel model) {
        if (modelObject.bbAnimationIndex != null) return modelObject.bbAnimationIndex;
        Map<String, BBAnimation> index = new HashMap<>();
        List<BBAnimation> all = new ArrayList<>(model.getAnimations());
        if (modelObject.bbAnimations != null) all.addAll(modelObject.bbAnimations);
        for (BBAnimation anim : all) {
            index.putIfAbsent(anim.name, anim);
            index.putIfAbsent("\0" + anim.name.toLowerCase(Locale.ROOT), anim);
        }
        modelObject.bbAnimationIndex = index;
        return index;
    }

    private static String names(PartsRenderer<?, ?> renderer, BBModel model) {
        List<String> names = new ArrayList<>();
        for (Map.Entry<String, BBAnimation> entry : index(renderer.modelObj, model).entrySet()) {
            if (!entry.getKey().startsWith("\0")) names.add(entry.getKey());
        }
        return names.isEmpty() ? "none" : String.join(", ", names);
    }

    private static State state(PartsRenderer<?, ?> renderer, Object entity, BBModel model) {
        if (renderer.bbAnimStates == null) renderer.bbAnimStates = new WeakHashMap<>();
        Object key = entity != null ? entity : NO_ENTITY;
        State state = (State) renderer.bbAnimStates.computeIfAbsent(key, k -> new State());
        state.model = model;
        state.entity = entity;
        return state;
    }

    /** a point in model coordinates under the current modelview, in the world (the modelview is camera relative) */
    static Vec3 toWorld(double[] point) {
        Vector3f eye = LegacyGL.modelView().transformPosition(new Vector3f((float) point[0], (float) point[1], (float) point[2]));
        Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        Matrix3f view = new Matrix3f().rotateX((float) Math.toRadians(cam.getXRot())).rotateY((float) Math.toRadians(cam.getYRot() + 180.0F));
        Vector3f offset = view.transpose().transform(eye);
        Vec3 camPos = cam.getPosition();
        return new Vec3(camPos.x + offset.x, camPos.y + offset.y, camPos.z + offset.z);
    }

    /** distance from the camera to the model origin as drawn now, in blocks */
    private static double cameraDistance() {
        Vector3f translation = LegacyGL.modelView().getTranslation(new Vector3f());
        return translation.length();
    }

    /** RTM's values of the Blockbench / Bedrock queries Blockbench previews (and a few for the world) */
    static Object builtin(State state, String name) {
        switch (name) {
            case "query.anim_time": return state.animTime;
            case "query.life_time", "query.state_time", "time": return state.lifeTime;
            case "query.time_stamp": return Math.floor(state.lifeTime * 20.0);
            case "query.delta_time": {
                double d = Minecraft.getInstance().getDeltaFrameTime() / 20.0;
                return Math.max(0.0, Math.min(0.1, d));
            }
            case "query.all_animations_finished", "query.any_animation_finished", "query.is_first_person", "context.is_first_person":
                return 0.0;
            case "query.distance_from_camera": return cameraDistance();
            case "query.lod_index": return (Molang.Function) args -> {
                double d = cameraDistance();
                double[] v = new double[args.length];
                for (int i = 0; i < args.length; ++i) v[i] = args[i] instanceof Double x ? x : 0.0;
                Arrays.sort(v);
                int index = v.length;
                for (int i = v.length - 1; i >= 0; --i) if (d < v[i]) index = i;
                return index;
            };
            case "query.camera_distance_range_lerp": return (Molang.Function) args -> {
                double a = args.length > 0 && args[0] instanceof Double x ? x : 0, b = args.length > 1 && args[1] instanceof Double y ? y : 0;
                double t = (cameraDistance() - a) / (b - a);
                return Double.isNaN(t) ? 0.0 : Math.max(0, Math.min(1, t));
            };
            case "query.camera_rotation": return (Molang.Function) args -> {
                Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
                int axis = args.length > 0 && args[0] instanceof Double x ? (int) (double) x : 0;
                return axis == 0 ? cam.getXRot() : cam.getYRot();
            };
            case "query.rotation_to_camera": return (Molang.Function) args -> {
                Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
                Vec3 o = toWorld(new double[3]), c = cam.getPosition();
                double dx = c.x - o.x, dy = c.y - o.y, dz = c.z - o.z;
                int axis = args.length > 0 && args[0] instanceof Double x ? (int) (double) x : 0;
                return axis == 0 ? -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))) : Math.toDegrees(Math.atan2(-dx, dz));
            };
            case "query.get_default_bone_pivot": return (Molang.Function) args -> {
                if (state.model == null || args.length < 2) return 0.0;
                return BBPose.defaultPivot(state.model, String.valueOf(args[0]), args[1] instanceof Double x ? (int) (double) x : -1);
            };
            case "query.time_of_day": {
                ClientLevel level = Minecraft.getInstance().level;
                LegacyDrawRecorder.volatileInput();
                return level == null ? 0.0 : (((level.getDayTime() % 24000L) / 24000.0) + 0.25) % 1.0;
            }
            case "query.moon_phase": {
                ClientLevel level = Minecraft.getInstance().level;
                return level == null ? 0.0 : (double) level.getMoonPhase();
            }
            case "query.ground_speed": {
                if (state.entity instanceof Entity e) {
                    double dx = e.getX() - e.xo, dz = e.getZ() - e.zo;
                    return Math.sqrt(dx * dx + dz * dz) * 20.0;
                }
                return 0.0;
            }
            case "query.vertical_speed": {
                return state.entity instanceof Entity e ? (e.getY() - e.yo) * 20.0 : 0.0;
            }
            default: return null;
        }
    }

    private static void warn(String msg) {
        BBModelTextures.warn(msg);
    }
}
