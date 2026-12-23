package tw.com.c_trec.rtmr.item.flag.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import jp.ngt.rtm.RTMCore;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Reader of the flag signal animations: Bedrock animation json as Blockbench exports it. Which animation a signal
 * plays is set by its action ({@link SignalFlagSignals}).
 * <ul>
 * <li>{@code "loop"}: {@code true} repeats it; {@code "hold_on_last_frame"} holds its last frame until another signal
 * is chosen; {@code false} / absent plays it once and the signal ends (back to standby, chosen again from the wheel).</li>
 * <li>bones (rotation only, degrees): {@code rightArm} = the arm with the red flag, {@code leftArm} = the arm with the
 * green flag (mirrored when the flags are in the other hands); {@code rightItem} / {@code leftItem} turn the flag in
 * that hand. A bone the animation leaves out keeps its usual pose.</li>
 * <li>keyframes: a constant {@code [x, y, z]}, or times to {@code [x, y, z]} / {@code {"post": ..., "pre": ...,
 * "lerp_mode": "catmullrom"}}; numbers only (no Molang).</li>
 * </ul>
 */
@Environment(EnvType.CLIENT)
public final class SignalFlagAnimations {
    /** one bone's rotation keys */
    static final class Channel {
        final float[] times;
        final float[][] values;
        final boolean[] smooth;

        Channel(float[] times, float[][] values, boolean[] smooth) {
            this.times = times;
            this.values = values;
            this.smooth = smooth;
        }

        float[] at(float t) {
            int n = this.times.length;
            if (n == 1 || t <= this.times[0]) return this.values[0];
            if (t >= this.times[n - 1]) return this.values[n - 1];
            int i = 0;
            while (i < n - 2 && t >= this.times[i + 1]) ++i;
            float f = (t - this.times[i]) / Math.max(1.0E-6F, this.times[i + 1] - this.times[i]);
            float[] a = this.values[i], b = this.values[i + 1], out = new float[3];
            if (this.smooth[i] || this.smooth[i + 1]) {
                float[] p0 = this.values[Math.max(0, i - 1)], p3 = this.values[Math.min(n - 1, i + 2)];
                for (int k = 0; k < 3; ++k) out[k] = catmullRom(f, p0[k], a[k], b[k], p3[k]);
            } else {
                for (int k = 0; k < 3; ++k) out[k] = Mth.lerp(f, a[k], b[k]);
            }
            return out;
        }

        private static float catmullRom(float t, float p0, float p1, float p2, float p3) {
            return 0.5F * (2.0F * p1 + (p2 - p0) * t + (2.0F * p0 - 5.0F * p1 + 4.0F * p2 - p3) * t * t
                    + (3.0F * p1 - p0 - 3.0F * p2 + p3) * t * t * t);
        }
    }

    /** what an animation does at its end */
    public enum End {
        LOOP, HOLD, ONCE
    }

    static final class Animation {
        final End end;
        final float length;
        /** lower-case bone name -> rotation */
        final Map<String, Channel> rotation;

        Animation(End end, float length, Map<String, Channel> rotation) {
            this.end = end;
            this.length = length;
            this.rotation = rotation;
        }

        /** a play-once animation that has played through */
        boolean finished(float time) {
            return this.end == End.ONCE && time >= this.length;
        }

        /** rotation (degrees) of a bone at {@code time} seconds since the signal began, null when it has none */
        float[] rotation(String bone, float time) {
            Channel c = this.rotation.get(bone);
            if (c == null) return null;
            float t = this.end == End.LOOP && this.length > 0.0F ? time % this.length : Math.min(time, this.length);
            return c.at(t);
        }
    }

    private SignalFlagAnimations() {
    }

    /** every animation of a file by name; nothing (reported) when it cannot be read */
    static Map<String, Animation> read(ResourceManager manager, ResourceLocation file) {
        Map<String, Animation> map = new HashMap<>();
        Optional<Resource> res = manager.getResource(file);
        if (res.isEmpty()) {
            RTMCore.LOGGER.warn("[RTM] signal flag animations: {} not found", file);
            return map;
        }
        try (Reader reader = res.get().openAsReader()) {
            JsonObject anims = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonObject("animations");
            if (anims != null) {
                for (Map.Entry<String, JsonElement> e : anims.entrySet()) {
                    if (e.getValue().isJsonObject()) map.put(e.getKey(), parseAnimation(e.getValue().getAsJsonObject()));
                }
            }
        } catch (IOException | RuntimeException e) {
            // Gson reports malformed content with several unchecked types; a broken file loses its animations, not the reload
            RTMCore.LOGGER.error("[RTM] signal flag animations: {} could not be read", file, e);
        }
        return map;
    }

    private static Animation parseAnimation(JsonObject animation) {
        End end = End.ONCE;
        if (animation.has("loop") && animation.get("loop").isJsonPrimitive()) {
            JsonPrimitive loop = animation.get("loop").getAsJsonPrimitive();
            if (loop.isBoolean() && loop.getAsBoolean()) end = End.LOOP;
            else if (loop.isString() && "hold_on_last_frame".equals(loop.getAsString())) end = End.HOLD;
        }
        float length = animation.has("animation_length") ? animation.get("animation_length").getAsFloat() : 0.0F;
        Map<String, Channel> rotation = new HashMap<>();
        JsonObject bones = animation.getAsJsonObject("bones");
        if (bones != null) {
            for (Map.Entry<String, JsonElement> bone : bones.entrySet()) {
                if (!bone.getValue().isJsonObject() || !bone.getValue().getAsJsonObject().has("rotation")) continue;
                Channel channel = parseChannel(bone.getValue().getAsJsonObject().get("rotation"));
                if (channel == null) continue;
                rotation.put(bone.getKey().toLowerCase(Locale.ROOT), channel);
                length = Math.max(length, channel.times[channel.times.length - 1]);
            }
        }
        return new Animation(end, length, rotation);
    }

    private static Channel parseChannel(JsonElement element) {
        if (element.isJsonArray()) {
            return new Channel(new float[]{0.0F}, new float[][]{vec(element)}, new boolean[]{false});
        }
        if (!element.isJsonObject()) return null;
        TreeMap<Float, JsonElement> keys = new TreeMap<>();
        for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
            try {
                keys.put(Float.parseFloat(entry.getKey()), entry.getValue());
            } catch (NumberFormatException e) {
                RTMCore.LOGGER.warn("[RTM] signal flag animations: keyframe time \"{}\" is not a number, the key is skipped", entry.getKey(), e);
            }
        }
        if (keys.isEmpty()) return null;
        List<Float> keyTimes = new ArrayList<>(keys.keySet());
        float[] times = new float[keyTimes.size()];
        float[][] values = new float[keyTimes.size()][];
        boolean[] smooth = new boolean[keyTimes.size()];
        for (int i = 0; i < times.length; ++i) {
            times[i] = keyTimes.get(i);
            JsonElement key = keys.get(keyTimes.get(i));
            if (key.isJsonObject()) {
                JsonObject keyObject = key.getAsJsonObject();
                JsonElement value = keyObject.has("post") ? keyObject.get("post") : keyObject.has("pre") ? keyObject.get("pre") : keyObject.get("vector");
                values[i] = value == null ? new float[3] : vec(value);
                smooth[i] = keyObject.has("lerp_mode") && "catmullrom".equals(keyObject.get("lerp_mode").getAsString());
            } else {
                values[i] = vec(key);
            }
        }
        return new Channel(times, values, smooth);
    }

    private static float[] vec(JsonElement element) {
        float[] out = new float[3];
        if (element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            for (int i = 0; i < 3 && i < array.size(); ++i) out[i] = num(array.get(i));
        } else if (element.isJsonPrimitive()) {
            float f = num(element);
            out[0] = out[1] = out[2] = f;
        }
        return out;
    }

    private static boolean molangReported;

    private static float num(JsonElement element) {
        // Gson and parseFloat report a value that is not a number with several unchecked types
        try {
            return element.getAsFloat();
        } catch (RuntimeException notNumber) {
            try {
                return Float.parseFloat(element.getAsString().trim());
            } catch (RuntimeException notNumberText) {
                if (!molangReported) {
                    molangReported = true;
                    RTMCore.LOGGER.warn("[RTM] signal flag animations: only numbers are read, not Molang ({}): taken as 0", element);
                }
                return 0.0F;
            }
        }
    }
}
