package tw.com.c_trec.rtmr.ngtlib.renderer.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.molang.Molang;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * One Blockbench animation: the keyframes of its bones and its effect keyframes (sound, particle, timeline), read from
 * a .bbmodel (Blockbench's own values) or from a Bedrock .animation.json (read as Blockbench imports it: position x and
 * rotation x / y inverted, pre / post values, step keyframes found from pre / post pairs).
 * <p>
 * {@link #interpolate} is Blockbench's BoneAnimator#interpolate (timeline_animators.js): the keyframes before and after
 * the time, a keyframe within 1/1200 s exactly, step, then linear / Catmull-Rom (three.js SplineCurve over the
 * keyframes) / Bezier (three.js CubicBezierCurve sampled at 201 points), data point "pre" / "post" as Blockbench picks
 * them. Values are Molang ({@link Molang}), evaluated with {@code this} = the last value of the channel's axis and
 * {@code query.anim_time} = the animation time.
 */
@Environment(EnvType.CLIENT)
public final class BBAnimation {
    public enum Loop { ONCE, LOOP, HOLD }

    public static final int ROTATION = 0, POSITION = 1, SCALE = 2;
    static final int LINEAR = 0, STEP = 1, CATMULLROM = 2, BEZIER = 3, UNKNOWN = 4;
    private static final double EPSILON = 1.0 / 1200.0;

    public final String name;
    public final Loop loop;
    public final boolean override;
    /** seconds: the json length, or the last keyframe when longer (Blockbench Animation#setLength / getMaxLength) */
    public final double length;
    /** Molang, null = 1 */
    public final Molang.Node blendWeight;
    /** the file the animation is in (messages) */
    public final String source;
    final List<Track> tracks = new ArrayList<>();
    final Map<String, Track> byUuid = new HashMap<>();
    final Map<String, Track> byName = new HashMap<>();
    public final Effect[] sounds, particles, timeline;
    /** some keyframe value or the blend weight is not a constant number */
    public final boolean dynamic;
    /** bone animators of kinds RTM does not play (null objects / IK, armature bones) */
    public final int skippedAnimators;

    /** the keyframes of one bone */
    public static final class Track {
        public final String name;
        final String uuid;
        /** per channel (rotation, position, scale): the keyframes as in the file, and sorted by time; null = none */
        final Key[][] keys = new Key[3][];
        final Key[][] sorted = new Key[3][];
        public final boolean rotationGlobal;

        Track(String name, String uuid, boolean rotationGlobal) {
            this.name = name;
            this.uuid = uuid;
            this.rotationGlobal = rotationGlobal;
        }
    }

    /** a keyframe: data points (pre / post) of x, y, z values */
    static final class Key {
        final double time;
        /** (a Bedrock import may turn a keyframe into a step one, see stepKeys) */
        int interpolation;
        Molang.Node[][] points;
        final double[] leftTime, leftValue, rightTime, rightValue;
        /** comparable texts of the points (Bedrock step detection) */
        String[][] texts;

        Key(double time, int interpolation, Molang.Node[][] points, double[] leftTime, double[] leftValue, double[] rightTime,
            double[] rightValue) {
            this.time = time;
            this.interpolation = interpolation;
            this.points = points;
            this.leftTime = leftTime;
            this.leftValue = leftValue;
            this.rightTime = rightTime;
            this.rightValue = rightValue;
        }
    }

    /** an effect keyframe: sound / particle (effect, locator, pre-effect script) or timeline (script) */
    public static final class Effect {
        public final double time;
        public final String effect, locator;
        public final Molang.Node script;

        Effect(double time, String effect, String locator, Molang.Node script) {
            this.time = time;
            this.effect = effect;
            this.locator = locator;
            this.script = script;
        }
    }

    /** the scope keyframe values are evaluated in */
    public abstract static class KeyScope implements Molang.Scope {
        /** query.anim_time */
        public double animTime;
        /** query.life_time: the play time the script gave (Blockbench: the timeline time) */
        public double lifeTime;
        /** "this": the last value of the channel's axis (Animator._last_values), NaN = none */
        public double thisValue = Double.NaN;
        public final double[][] last = new double[3][3];
        public final boolean[][] lastSet = new boolean[3][3];

        public void resetLast() {
            for (boolean[] channel : this.lastSet) Arrays.fill(channel, false);
        }
    }

    private BBAnimation(String name, Loop loop, boolean override, double length, Molang.Node blendWeight, String source,
                        List<Track> tracks, List<Effect> sounds, List<Effect> particles, List<Effect> timeline, int skipped) {
        this.name = name;
        this.loop = loop;
        this.override = override;
        this.blendWeight = blendWeight;
        this.source = source;
        this.skippedAnimators = skipped;
        double maxLength = length;
        boolean dynamic = blendWeight != null && !blendWeight.isConstant();
        for (Track track : tracks) {
            this.tracks.add(track);
            if (track.uuid != null) this.byUuid.putIfAbsent(track.uuid, track);
            this.byName.putIfAbsent(track.name.toLowerCase(Locale.ROOT), track);
            for (int channel = 0; channel < 3; ++channel) {
                Key[] keys = track.keys[channel];
                if (keys == null) continue;
                Key[] sorted = keys.clone();
                Arrays.sort(sorted, Comparator.comparingDouble(k -> k.time));
                track.sorted[channel] = sorted;
                for (int i = 0; i < sorted.length; ++i) {
                    // Blockbench getMaxLength: a last Catmull-Rom keyframe does not lengthen the animation
                    if (!(sorted[i].interpolation == CATMULLROM && i == sorted.length - 1)) maxLength = Math.max(maxLength, sorted[i].time);
                    for (Molang.Node[] point : sorted[i].points) {
                        for (Molang.Node value : point) dynamic |= !value.isConstant();
                    }
                }
            }
        }
        this.sounds = sorted(sounds);
        this.particles = sorted(particles);
        this.timeline = sorted(timeline);
        for (Effect[] effects : new Effect[][]{this.sounds, this.particles, this.timeline}) {
            for (Effect effect : effects) maxLength = Math.max(maxLength, effect.time);
        }
        this.length = maxLength;
        this.dynamic = dynamic;
    }

    private static Effect[] sorted(List<Effect> list) {
        Effect[] effects = list.toArray(new Effect[0]);
        Arrays.sort(effects, Comparator.comparingDouble(e -> e.time));
        return effects;
    }

    /** the track of a Blockbench group (by uuid, then by name ignoring case); null = the animation does not move it */
    public Track track(String uuid, String name) {
        Track track = uuid != null ? this.byUuid.get(uuid) : null;
        if (track == null && name != null) track = this.byName.get(name.toLowerCase(Locale.ROOT));
        return track;
    }

    public List<Track> tracks() {
        return this.tracks;
    }

    /** the animation time for a play time (Blockbench Animation#time) */
    public double time(double playTime) {
        if (this.length == 0.0 || this.loop == Loop.ONCE) return playTime;
        if (this.loop == Loop.LOOP) return ((playTime - 0.001) % this.length) + 0.001;
        return Math.min(playTime, this.length);
    }

    // ------------------------------------------------------------------ interpolation

    /**
     * the channel's values at the animation time into out (x, y, z); false = the channel has no keyframes (Blockbench:
     * the bone keeps what it has)
     */
    public boolean interpolate(Track track, int channel, double time, KeyScope scope, double[] out) {
        Key[] keys = track.keys[channel];
        if (keys == null || keys.length == 0) return false;
        scope.animTime = time;
        Key before = null, after = null;
        double beforeTime = 0, afterTime = 0;
        for (Key key : keys) {
            if (key.time < time) {
                if (before == null || key.time > beforeTime) {
                    before = key;
                    beforeTime = key.time;
                }
            } else {
                if (after == null || key.time < afterTime) {
                    after = key;
                    afterTime = key.time;
                }
            }
        }
        Key result = null;
        if (before != null && Math.abs(time - beforeTime) < EPSILON) {
            result = before;
        } else if (after != null && Math.abs(afterTime - time) < EPSILON) {
            result = after;
        } else if (before != null && before.interpolation == STEP) {
            result = before;
        } else if (before != null && after == null) {
            result = before;
        } else if (after != null && before == null) {
            result = after;
        } else if (before == null) {
            return false;
        } else {
            double alpha = (time - beforeTime) / (afterTime - beforeTime);
            if (before.interpolation == LINEAR && (after.interpolation == LINEAR || after.interpolation == STEP)) {
                for (int axis = 0; axis < 3; ++axis) {
                    out[axis] = this.store(scope, channel, axis, lerp(before, after, channel, axis, alpha, scope));
                }
                return true;
            } else if (before.interpolation == CATMULLROM || after.interpolation == CATMULLROM) {
                Key[] sorted = track.sorted[channel];
                int beforeIndex = indexOf(sorted, before);
                Key beforePrevious = beforeIndex - 1 >= 0 ? sorted[beforeIndex - 1] : null;
                Key afterNext = beforeIndex + 2 < sorted.length ? sorted[beforeIndex + 2] : null;
                if (this.loop == Loop.LOOP && sorted.length >= 3) {
                    if (beforePrevious == null) beforePrevious = sorted[sorted.length - 2];
                    if (afterNext == null) afterNext = sorted[1];
                }
                for (int axis = 0; axis < 3; ++axis) {
                    out[axis] = this.store(scope, channel, axis, catmullrom(beforePrevious, before, after, afterNext, channel, axis, alpha, scope));
                }
                return true;
            } else if (before.interpolation == BEZIER || after.interpolation == BEZIER) {
                for (int axis = 0; axis < 3; ++axis) {
                    out[axis] = this.store(scope, channel, axis, bezier(before, after, channel, axis, alpha, scope));
                }
                return true;
            }
            return false;
        }
        int dataPoint = (result.time > time || Math.abs(result.time - time) < EPSILON) ? 0 : result.points.length - 1;
        for (int axis = 0; axis < 3; ++axis) {
            out[axis] = this.store(scope, channel, axis, calc(result, channel, axis, dataPoint, scope));
        }
        return true;
    }

    private double store(KeyScope scope, int channel, int axis, double value) {
        scope.last[channel][axis] = value;
        scope.lastSet[channel][axis] = true;
        return value;
    }

    private static int indexOf(Key[] keys, Key key) {
        for (int i = 0; i < keys.length; ++i) {
            if (keys[i] == key) return i;
        }
        return -1;
    }

    /** Keyframe#calc: the data point's value (index clamped), with this = the channel axis' last value */
    private static double calc(Key key, int channel, int axis, int dataPoint, KeyScope scope) {
        if (dataPoint != 0) dataPoint = Math.max(0, Math.min(dataPoint, key.points.length - 1));
        scope.thisValue = scope.lastSet[channel][axis] ? scope.last[channel][axis] : Double.NaN;
        return Molang.eval(key.points[dataPoint][axis], scope);
    }

    /** Keyframe#getLerp */
    private static double lerp(Key from, Key to, int channel, int axis, double amount, KeyScope scope) {
        int fromPoint = (from.points.length > 1 && from.time < to.time) ? 1 : 0;
        int toPoint = (to.points.length > 1 && from.time > to.time) ? 1 : 0;
        double fromValue = calc(from, channel, axis, fromPoint, scope);
        return fromValue + (calc(to, channel, axis, toPoint, scope) - fromValue) * amount;
    }

    /** Keyframe#getCatmullromLerp: three.js SplineCurve#getPoint over the up to four keyframes */
    private static double catmullrom(Key beforePrevious, Key before, Key after, Key afterNext, int channel, int axis, double alpha,
                                     KeyScope scope) {
        double[] y = new double[4];
        int n = 0;
        if (beforePrevious != null && before.points.length == 1) y[n++] = calc(beforePrevious, channel, axis, 1, scope);
        y[n++] = calc(before, channel, axis, 1, scope);
        y[n++] = calc(after, channel, axis, 0, scope);
        if (afterNext != null && after.points.length == 1) y[n++] = calc(afterNext, channel, axis, 0, scope);
        double t = (alpha + (beforePrevious != null ? 1 : 0)) / (n - 1);
        double p = (n - 1) * t;
        int ip = (int) Math.floor(p);
        double w = p - ip;
        double p0 = y[idx(ip == 0 ? ip : ip - 1, n)], p1 = y[idx(ip, n)];
        double p2 = y[idx(ip > n - 2 ? n - 1 : ip + 1, n)], p3 = y[idx(ip > n - 3 ? n - 1 : ip + 2, n)];
        double v0 = (p2 - p0) * 0.5, v1 = (p3 - p1) * 0.5, t2 = w * w, t3 = w * t2;
        return (2 * p1 - 2 * p2 + v0 + v1) * t3 + (-3 * p1 + 3 * p2 - 2 * v0 - v1) * t2 + v0 * w + p1;
    }

    private static int idx(int i, int n) {
        return Math.max(0, Math.min(n - 1, i));
    }

    /** Keyframe#getBezierLerp: the curve sampled at 201 points, the two nearest the time interpolated */
    private static double bezier(Key before, Key after, int channel, int axis, double alpha, KeyScope scope) {
        double beforeValue = calc(before, channel, axis, 1, scope), afterValue = calc(after, channel, axis, 0, scope);
        double gap = after.time - before.time;
        double beforeHandleTime = clampD(handle(before, before.rightTime, axis), 0, gap);
        double afterHandleTime = clampD(handle(after, after.leftTime, axis), -gap, 0);
        double x0 = before.time, y0 = beforeValue;
        double x1 = before.time + beforeHandleTime, y1 = beforeValue + handle(before, before.rightValue, axis);
        double x2 = after.time + afterHandleTime, y2 = afterValue + handle(after, after.leftValue, axis);
        double x3 = after.time, y3 = afterValue;
        double time = before.time + (after.time - before.time) * alpha;
        int closest = -1, second = -1;
        double closestDiff = Double.POSITIVE_INFINITY, secondDiff = Double.POSITIVE_INFINITY;
        double[] px = new double[201], py = new double[201];
        for (int d = 0; d <= 200; ++d) {
            double t = d / 200.0, k = 1 - t;
            px[d] = k * k * k * x0 + 3 * k * k * t * x1 + 3 * k * t * t * x2 + t * t * t * x3;
            py[d] = k * k * k * y0 + 3 * k * k * t * y1 + 3 * k * t * t * y2 + t * t * t * y3;
            double diff = Math.abs(px[d] - time);
            if (diff < closestDiff) {
                closestDiff = diff;
                closest = d;
            }
        }
        for (int d = 0; d <= 200; ++d) {
            if (d == closest) continue;
            double diff = Math.abs(px[d] - time);
            if (diff < secondDiff) {
                secondDiff = diff;
                second = d;
            }
        }
        double f = (time - px[closest]) / (px[second] - px[closest]);
        f = Double.isNaN(f) ? 0.0 : clampD(f, 0, 1);
        return py[closest] + (py[second] - py[closest]) * f;
    }

    private static double handle(Key key, double[] values, int axis) {
        if (key.interpolation != BEZIER || values == null) return 0;
        return values[axis];
    }

    private static double clampD(double value, double min, double max) {
        return value > max ? max : value < min ? min : value;
    }

    // ------------------------------------------------------------------ .bbmodel

    /** the animations of a .bbmodel ("animations"), in file order */
    public static List<BBAnimation> fromBBModel(JsonArray animations, String source) {
        List<BBAnimation> out = new ArrayList<>();
        if (animations == null) return out;
        for (JsonElement animElement : animations) {
            if (!animElement.isJsonObject()) continue;
            JsonObject anim = animElement.getAsJsonObject();
            String name = str(anim, "name", "animation");
            Loop loop = switch (str(anim, "loop", "once")) {
                case "loop" -> Loop.LOOP;
                case "hold" -> Loop.HOLD;
                default -> Loop.ONCE;
            };
            List<Track> tracks = new ArrayList<>();
            List<Effect> sounds = new ArrayList<>(), particles = new ArrayList<>(), timeline = new ArrayList<>();
            int skipped = 0;
            JsonObject animators = obj(anim, "animators");
            if (animators != null) {
                for (Map.Entry<String, JsonElement> entry : animators.entrySet()) {
                    if (!entry.getValue().isJsonObject()) continue;
                    JsonObject animator = entry.getValue().getAsJsonObject();
                    String type = str(animator, "type", "bone");
                    JsonArray keyframes = arr(animator, "keyframes");
                    if ("effect".equals(type)) {
                        if (keyframes != null) readEffects(keyframes, sounds, particles, timeline);
                        continue;
                    }
                    if (!"bone".equals(type)) {
                        if (keyframes != null && !keyframes.isEmpty()) ++skipped;
                        continue;
                    }
                    tracks.add(bbTrack(entry.getKey(), animator, keyframes));
                }
            }
            out.add(new BBAnimation(name, loop, bool(anim, "override", false), num(anim, "length", 0.0), molangOrNull(anim, "blend_weight"),
                    source, tracks, sounds, particles, timeline, skipped));
        }
        return out;
    }

    /** a bone animator of a .bbmodel (keyed by the group's uuid) */
    private static Track bbTrack(String uuid, JsonObject animator, JsonArray keyframes) {
        Track track = new Track(str(animator, "name", uuid), uuid, bool(animator, "rotation_global", false));
        if (keyframes != null) {
            List<List<Key>> lists = List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
            for (JsonElement keyElement : keyframes) {
                if (!keyElement.isJsonObject()) continue;
                JsonObject key = keyElement.getAsJsonObject();
                int channel = channel(str(key, "channel", "rotation"));
                if (channel < 0) continue;
                lists.get(channel).add(bbKey(key, channel));
            }
            for (int channel = 0; channel < 3; ++channel) {
                if (!lists.get(channel).isEmpty()) track.keys[channel] = lists.get(channel).toArray(new Key[0]);
            }
        }
        return track;
    }

    private static Key bbKey(JsonObject key, int channel) {
        JsonArray dataPoints = arr(key, "data_points");
        String def = channel == SCALE ? "1" : "0";
        List<Molang.Node[]> points = new ArrayList<>();
        if (dataPoints != null) {
            for (JsonElement pointElement : dataPoints) {
                if (!pointElement.isJsonObject()) continue;
                JsonObject point = pointElement.getAsJsonObject();
                points.add(new Molang.Node[]{value(point.get("x"), def), value(point.get("y"), def), value(point.get("z"), def)});
            }
        }
        if (points.isEmpty()) {
            // direct values on the keyframe (Keyframe#extend without data_points)
            points.add(new Molang.Node[]{value(key.get("x"), def), value(key.get("y"), def), value(key.get("z"), def)});
        }
        return new Key(num(key, "time", 0.0), interpolation(str(key, "interpolation", "linear")), points.toArray(new Molang.Node[0][]),
                vec(key, "bezier_left_time", -0.1), vec(key, "bezier_left_value", 0.0), vec(key, "bezier_right_time", 0.1), vec(key, "bezier_right_value", 0.0));
    }

    private static void readEffects(JsonArray keyframes, List<Effect> sounds, List<Effect> particles, List<Effect> timeline) {
        for (JsonElement keyElement : keyframes) {
            if (!keyElement.isJsonObject()) continue;
            JsonObject key = keyElement.getAsJsonObject();
            String channel = str(key, "channel", "");
            double time = num(key, "time", 0.0);
            JsonArray dataPoints = arr(key, "data_points");
            if (dataPoints == null) continue;
            for (JsonElement pointElement : dataPoints) {
                if (!pointElement.isJsonObject()) continue;
                JsonObject point = pointElement.getAsJsonObject();
                switch (channel) {
                    case "sound" -> {
                        String effect = str(point, "effect", "");
                        if (!effect.isEmpty()) sounds.add(new Effect(time, effect, str(point, "locator", ""), null));
                    }
                    case "particle" -> {
                        String effect = str(point, "effect", "");
                        if (!effect.isEmpty()) particles.add(new Effect(time, effect, str(point, "locator", ""), molangOrNull(point, "script")));
                    }
                    case "timeline" -> {
                        Molang.Node script = molangOrNull(point, "script");
                        if (script != null) timeline.add(new Effect(time, null, null, script));
                    }
                    default -> {
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ Bedrock .animation.json

    /** the animations of a Bedrock animation file ("animations"), as Blockbench imports them */
    public static List<BBAnimation> fromBedrock(JsonObject root, String source) {
        List<BBAnimation> out = new ArrayList<>();
        JsonObject animations = root == null ? null : obj(root, "animations");
        if (animations == null) return out;
        for (Map.Entry<String, JsonElement> animEntry : animations.entrySet()) {
            if (!animEntry.getValue().isJsonObject()) continue;
            JsonObject anim = animEntry.getValue().getAsJsonObject();
            Loop loop = bedrockLoop(anim.get("loop"));
            List<Track> tracks = new ArrayList<>();
            JsonObject bones = obj(anim, "bones");
            if (bones != null) {
                for (Map.Entry<String, JsonElement> boneEntry : bones.entrySet()) {
                    if (!boneEntry.getValue().isJsonObject()) continue;
                    tracks.add(bedrockTrack(boneEntry.getKey(), boneEntry.getValue().getAsJsonObject()));
                }
            }
            List<Effect> sounds = new ArrayList<>(), particles = new ArrayList<>(), timeline = new ArrayList<>();
            bedrockEffects(anim, sounds, particles, timeline);
            out.add(new BBAnimation(animEntry.getKey(), loop, bool(anim, "override_previous_animation", false), num(anim, "animation_length", 0.0),
                    molangOrNull(anim, "blend_weight"), source, tracks, sounds, particles, timeline, 0));
        }
        return out;
    }

    private static Loop bedrockLoop(JsonElement loopElement) {
        Loop loop = Loop.ONCE;
        if (loopElement != null && loopElement.isJsonPrimitive()) {
            JsonPrimitive value = loopElement.getAsJsonPrimitive();
            if (value.isBoolean()) loop = value.getAsBoolean() ? Loop.LOOP : Loop.ONCE;
            else if (value.isString()) loop = value.getAsString().equals("hold_on_last_frame") ? Loop.HOLD : value.getAsString().isEmpty() ? Loop.ONCE : Loop.LOOP;
            else if (value.isNumber()) loop = value.getAsDouble() != 0 ? Loop.LOOP : Loop.ONCE;
        }
        return loop;
    }

    private static Track bedrockTrack(String boneName, JsonObject bone) {
        JsonObject relativeTo = obj(bone, "relative_to");
        Track track = new Track(boneName, null, relativeTo != null && "entity".equals(str(relativeTo, "rotation", "")));
        for (int channel = 0; channel < 3; ++channel) {
            JsonElement channelElement = bone.get(channel == ROTATION ? "rotation" : channel == POSITION ? "position" : "scale");
            if (channelElement == null || channelElement.isJsonNull()) continue;
            List<Key> keys = new ArrayList<>();
            if (channelElement.isJsonPrimitive() || channelElement.isJsonArray()) {
                keys.add(bedrockKey(0.0, LINEAR, channelElement, channel));
            } else if (channelElement.isJsonObject() && channelElement.getAsJsonObject().has("post")) {
                JsonObject single = channelElement.getAsJsonObject();
                keys.add(bedrockKey(0.0, interpolation(str(single, "lerp_mode", "linear")), single, channel));
            } else if (channelElement.isJsonObject()) {
                for (Map.Entry<String, JsonElement> keyEntry : channelElement.getAsJsonObject().entrySet()) {
                    double time = parseFloat(keyEntry.getKey());
                    String lerp = keyEntry.getValue().isJsonObject() ? str(keyEntry.getValue().getAsJsonObject(), "lerp_mode", "linear") : "linear";
                    keys.add(bedrockKey(time, interpolation(lerp), keyEntry.getValue(), channel));
                }
            }
            keys.removeIf(k -> k.points.length == 0);
            if (keys.isEmpty()) continue;
            stepKeys(keys);
            track.keys[channel] = keys.toArray(new Key[0]);
        }
        return track;
    }

    private static void bedrockEffects(JsonObject anim, List<Effect> sounds, List<Effect> particles, List<Effect> timeline) {
        JsonObject soundEffects = obj(anim, "sound_effects");
        if (soundEffects != null) {
            for (Map.Entry<String, JsonElement> entry : soundEffects.entrySet()) {
                for (JsonObject point : objects(entry.getValue())) {
                    String effect = str(point, "effect", "");
                    if (!effect.isEmpty()) sounds.add(new Effect(parseFloat(entry.getKey()), effect, str(point, "locator", ""), null));
                }
            }
        }
        JsonObject particleEffects = obj(anim, "particle_effects");
        if (particleEffects != null) {
            for (Map.Entry<String, JsonElement> entry : particleEffects.entrySet()) {
                for (JsonObject point : objects(entry.getValue())) {
                    String effect = str(point, "effect", "");
                    if (!effect.isEmpty()) {
                        particles.add(new Effect(parseFloat(entry.getKey()), effect, str(point, "locator", ""), molangOrNull(point, "pre_effect_script")));
                    }
                }
            }
        }
        JsonObject timelineScripts = obj(anim, "timeline");
        if (timelineScripts != null) {
            for (Map.Entry<String, JsonElement> entry : timelineScripts.entrySet()) {
                String script = null;
                if (entry.getValue().isJsonArray()) {
                    StringBuilder sb = new StringBuilder();
                    for (JsonElement line : entry.getValue().getAsJsonArray()) {
                        if (sb.length() > 0) sb.append('\n');
                        sb.append(line.isJsonPrimitive() ? line.getAsString() : "");
                    }
                    script = sb.toString();
                } else if (entry.getValue().isJsonPrimitive()) {
                    script = entry.getValue().getAsString();
                }
                if (script != null && !script.isEmpty()) {
                    timeline.add(new Effect(parseFloat(entry.getKey()), null, null, Molang.parse(script)));
                }
            }
        }
    }

    /** getKeyframeDataPoints: an array (x inverted for position, x and y for rotation), a uniform value, or pre / post */
    private static Key bedrockKey(double time, int interp, JsonElement source, int channel) {
        List<Molang.Node[]> points = new ArrayList<>();
        List<String[]> texts = new ArrayList<>();
        if (source.isJsonObject()) {
            JsonObject prePost = source.getAsJsonObject();
            JsonElement pre = prePost.get("pre"), post = prePost.get("post");
            if (jsTruthy(pre)) {
                bedrockPoint(pre, channel, points, texts);
            }
            if (jsTruthy(post) && !(pre != null && pre.isJsonArray() && post.isJsonArray() && texts(post).equals(texts(pre)))) {
                bedrockPoint(post, channel, points, texts);
            }
        } else {
            bedrockPoint(source, channel, points, texts);
        }
        Key key = new Key(time, interp, points.toArray(new Molang.Node[0][]), null, null, null, null);
        key.texts = texts.toArray(new String[0][]);
        return key;
    }

    private static void bedrockPoint(JsonElement src, int channel, List<Molang.Node[]> points, List<String[]> texts) {
        if (src.isJsonArray()) {
            JsonArray array = src.getAsJsonArray();
            Molang.Node[] point = new Molang.Node[3];
            String[] text = new String[3];
            for (int i = 0; i < 3; ++i) {
                JsonElement element = i < array.size() ? array.get(i) : null;
                Molang.Node value = value(element, "0");
                boolean invert = (channel == POSITION && i == 0) || (channel == ROTATION && i < 2);
                point[i] = invert ? Molang.negate(value) : value;
                text[i] = text(element);
            }
            points.add(point);
            texts.add(text);
        } else if (src.isJsonPrimitive()) {
            Molang.Node value = value(src, "0");
            points.add(new Molang.Node[]{value, value, value});
            String text = text(src);
            texts.add(new String[]{text, text, text});
        }
    }

    /** Blockbench's step detection after a Bedrock import: a pre equal to the previous post makes that one step */
    private static void stepKeys(List<Key> keys) {
        List<Key> sorted = new ArrayList<>(keys);
        sorted.sort(Comparator.comparingDouble(k -> k.time));
        boolean lastWasStep = false;
        for (int i = 0; i < sorted.size(); ++i) {
            Key kf = sorted.get(i);
            Key next = i + 1 < sorted.size() ? sorted.get(i + 1) : null;
            if (next != null && next.points.length == 2 && Arrays.equals(lastTexts(kf), next.texts[0])) {
                next.points = new Molang.Node[][]{next.points[1]};
                next.texts = new String[][]{next.texts[1]};
                kf.interpolation = STEP;
                lastWasStep = true;
            } else if (next == null && lastWasStep) {
                kf.interpolation = STEP;
            }
        }
    }

    private static String[] lastTexts(Key k) {
        return k.texts == null || k.texts.length == 0 ? null : k.texts[k.texts.length - 1];
    }

    private static List<String> texts(JsonElement e) {
        List<String> l = new ArrayList<>();
        if (e != null && e.isJsonArray()) for (JsonElement x : e.getAsJsonArray()) l.add(text(x));
        return l;
    }

    /** a value's text for comparisons (numbers in one form) */
    private static String text(JsonElement e) {
        if (e == null || e.isJsonNull()) return "";
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber()) return Double.toString(e.getAsDouble());
        if (e.isJsonPrimitive()) {
            String s = e.getAsString();
            try {
                return Double.toString(Double.parseDouble(s));
            } catch (NumberFormatException ex) {
                return s;
            }
        }
        return e.toString();
    }

    private static boolean jsTruthy(JsonElement e) {
        if (e == null || e.isJsonNull()) return false;
        if (e.isJsonPrimitive()) {
            JsonPrimitive p = e.getAsJsonPrimitive();
            if (p.isNumber()) return p.getAsDouble() != 0.0;
            if (p.isBoolean()) return p.getAsBoolean();
            return !p.getAsString().isEmpty();
        }
        return true;
    }

    private static List<JsonObject> objects(JsonElement e) {
        List<JsonObject> l = new ArrayList<>();
        if (e.isJsonObject()) l.add(e.getAsJsonObject());
        else if (e.isJsonArray()) for (JsonElement x : e.getAsJsonArray()) if (x.isJsonObject()) l.add(x.getAsJsonObject());
        return l;
    }

    // ------------------------------------------------------------------ helpers

    private static int channel(String s) {
        return switch (s) {
            case "rotation" -> ROTATION;
            case "position" -> POSITION;
            case "scale" -> SCALE;
            default -> -1;
        };
    }

    private static int interpolation(String s) {
        return switch (s) {
            case "linear" -> LINEAR;
            case "step" -> STEP;
            case "catmullrom" -> CATMULLROM;
            case "bezier" -> BEZIER;
            default -> UNKNOWN;
        };
    }

    private static Molang.Node value(JsonElement e, String def) {
        if (e == null || e.isJsonNull()) return Molang.parse(def);
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber()) {
            double d = e.getAsDouble();
            return Molang.parse(d == Math.rint(d) && Math.abs(d) < 1e15 ? Long.toString((long) d) : Double.toString(d));
        }
        if (e.isJsonPrimitive()) {
            String s = e.getAsString();
            return Molang.parse(s.isEmpty() ? def : s);
        }
        return Molang.parse(def);
    }

    private static Molang.Node molangOrNull(JsonObject o, String key) {
        JsonElement e = o.get(key);
        if (e == null || e.isJsonNull()) return null;
        String s = e.isJsonPrimitive() ? e.getAsString() : null;
        if (s == null || s.replaceAll("[\\s;.]+", "").isEmpty()) return null;
        return Molang.parse(s);
    }

    private static double parseFloat(String s) {
        // JS parseFloat: the leading number of the text
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^\\s*[-+]?(\\d+\\.?\\d*|\\.\\d+)([eE][-+]?\\d+)?").matcher(s);
        return m.find() ? Double.parseDouble(m.group().trim()) : 0.0;
    }

    private static JsonObject obj(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonObject() ? e.getAsJsonObject() : null;
    }

    private static JsonArray arr(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonArray() ? e.getAsJsonArray() : null;
    }

    private static String str(JsonObject o, String key, String def) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : def;
    }

    private static boolean bool(JsonObject o, String key, boolean def) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsBoolean() : def;
    }

    private static double num(JsonObject o, String key, double def) {
        JsonElement e = o.get(key);
        if (e == null || !e.isJsonPrimitive()) return def;
        try {
            return e.getAsDouble();
        } catch (NumberFormatException ex) {
            return def;
        }
    }

    private static double[] vec(JsonObject o, String key, double def) {
        JsonArray a = arr(o, key);
        double[] v = {def, def, def};
        if (a == null) return v;
        for (int i = 0; i < 3 && i < a.size(); ++i) {
            JsonElement e = a.get(i);
            v[i] = e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsDouble() : def;
        }
        return v;
    }
}
