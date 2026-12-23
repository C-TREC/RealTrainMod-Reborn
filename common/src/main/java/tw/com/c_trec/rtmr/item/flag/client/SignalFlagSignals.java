package tw.com.c_trec.rtmr.item.flag.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import jp.ngt.rtm.RTMCore;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.entity.LivingEntity;
import tw.com.c_trec.rtmr.item.flag.ItemSignalFlag;
import tw.com.c_trec.rtmr.item.flag.PacketSignalFlag;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The hand signals of the flag wheel, one json per signal in any resource pack or add-on:
 * {@code assets/<namespace>/signal_flag_actions/<name>.json}, id {@code <namespace>:<name>}, read on every resource
 * reload (F3+T included).
 * <pre>
 * {
 *   "name": "rtm.signal_flag.action.stop",        translation key (or plain text) on the wheel
 *   "order": 30,                                    wheel order (smaller first)
 *   "needs": ["red"],                               flags that must be held: "red", "green"
 *   "red": "unfurled", "green": "furled",           what choosing it does to each flag: "unfurled", "furled", "keep"
 *   "animation": {"file": "rtm:animations/signal_flags.animation.json", "name": "animation.signal_flag.stop"},
 *   "icon": "abc:textures/gui/stop.png"            optional picture under the name: a .png or an item id
 * }
 * </pre>
 * The animation's {@code loop} decides the end (see {@link SignalFlagAnimations}). The server does not know the signals:
 * it keeps the id on the flags, every player draws it from their own packs (a player without the pack sees the usual
 * arms).
 */
@Environment(EnvType.CLIENT)
public final class SignalFlagSignals {
    public static final String FOLDER = "signal_flag_actions";

    public record Signal(String id, Component name, int order, boolean needsRed, boolean needsGreen, byte red, byte green,
                         SignalFlagAnimations.Animation animation, SignalFlagWheelIcon icon) {
        public boolean possibleWith(LivingEntity entity) {
            return (!this.needsRed || !ItemSignalFlag.flagOf(entity, ItemSignalFlag.Color.RED).isEmpty())
                    && (!this.needsGreen || !ItemSignalFlag.flagOf(entity, ItemSignalFlag.Color.GREEN).isEmpty());
        }
    }

    private static volatile Map<String, Signal> signals = Map.of();
    private static volatile List<Signal> ordered = List.of();

    private SignalFlagSignals() {
    }

    public static Signal get(String id) {
        return id == null || id.isEmpty() ? null : signals.get(id);
    }

    /** every signal, in wheel order */
    public static List<Signal> all() {
        return ordered;
    }

    public static void reload(ResourceManager manager) {
        Map<String, Signal> map = new HashMap<>();
        Map<ResourceLocation, Map<String, SignalFlagAnimations.Animation>> files = new HashMap<>();
        Map<ResourceLocation, Resource> found = manager.listResources(FOLDER, p -> p.getPath().endsWith(".json"));
        for (Map.Entry<ResourceLocation, Resource> e : found.entrySet()) {
            ResourceLocation loc = e.getKey();
            String path = loc.getPath().substring(FOLDER.length() + 1, loc.getPath().length() - ".json".length());
            String id = loc.getNamespace() + ":" + path;
            try (Reader reader = e.getValue().openAsReader()) {
                JsonObject o = JsonParser.parseReader(reader).getAsJsonObject();
                Signal s = parse(id, o, manager, files);
                if (s != null) map.put(id, s);
            } catch (IOException | RuntimeException ex) {
                // resource pack data: wrong JSON types throw ClassCastException / IllegalStateException
                RTMCore.LOGGER.error("[RTM] signal flag action {} could not be read", loc, ex);
            }
        }
        List<Signal> list = new ArrayList<>(map.values());
        list.sort(Comparator.comparingInt(Signal::order).thenComparing(Signal::id));
        signals = map;
        ordered = Collections.unmodifiableList(list);
        RTMCore.LOGGER.info("[RTM] signal flag actions: {}", map.keySet());
    }

    private static Signal parse(String id, JsonObject o, ResourceManager manager, Map<ResourceLocation, Map<String, SignalFlagAnimations.Animation>> files) {
        String name = o.has("name") ? o.get("name").getAsString() : id;
        int order = o.has("order") ? o.get("order").getAsInt() : 1000;
        boolean needsRed = false, needsGreen = false;
        if (o.has("needs") && o.get("needs").isJsonArray()) {
            for (JsonElement n : (JsonArray) o.get("needs")) {
                String c = n.getAsString();
                if ("red".equals(c)) needsRed = true;
                else if ("green".equals(c)) needsGreen = true;
            }
        }
        SignalFlagAnimations.Animation anim = null;
        if (o.has("animation") && o.get("animation").isJsonObject()) {
            JsonObject a = o.getAsJsonObject("animation");
            ResourceLocation file = ResourceLocation.tryParse(a.get("file").getAsString());
            String animName = a.get("name").getAsString();
            if (file != null) {
                anim = files.computeIfAbsent(file, f -> SignalFlagAnimations.read(manager, f)).get(animName);
            }
            if (anim == null) RTMCore.LOGGER.warn("[RTM] signal flag action {}: no animation {} in {}", id, animName, file);
        }
        SignalFlagWheelIcon icon = o.has("icon") ? SignalFlagWheelIcon.parse(id, o.get("icon").getAsString(), manager) : null;
        return new Signal(id, Component.translatable(name), order, needsRed, needsGreen, state(o, "red"), state(o, "green"), anim, icon);
    }

    private static byte state(JsonObject o, String key) {
        String v = o.has(key) ? o.get(key).getAsString() : "keep";
        return "unfurled".equals(v) ? PacketSignalFlag.UNFURL : "furled".equals(v) ? PacketSignalFlag.FURL : PacketSignalFlag.KEEP;
    }
}
