package tw.com.c_trec.rtmr.compat.script;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.language.LanguageManager;

import static tw.com.c_trec.rtmr.compat.script.LegacyMembers.field;
import static tw.com.c_trec.rtmr.compat.script.LegacyMembers.method;
import static tw.com.c_trec.rtmr.compat.script.LegacyMembers.staticField;
import static tw.com.c_trec.rtmr.compat.script.LegacyMembers.staticMethod;

/** Client-only legacy members, second tranche (see {@link LegacyMappingsExtra}). */
@Environment(EnvType.CLIENT)
final class LegacyMappingsClientExtra {
    private LegacyMappingsClientExtra() {
    }

    /** 1.12 net.minecraft.client.resources.Language: scripts read its code ("ja_jp", lower case since 1.11) */
    public static final class LegacyLanguage {
        private final String code;

        LegacyLanguage(String code) {
            this.code = code;
        }

        public String getLanguageCode() {
            return this.code;
        }

        public String func_135034_a() {
            return this.code;
        }

        @Override
        public String toString() {
            return this.code;
        }
    }

    static void register() {
        LegacyClassAliases.register("net.minecraft.client.Minecraft", () -> Minecraft.class);
        staticMethod(Minecraft.class, a -> Minecraft.getInstance(), "func_71410_x", "getMinecraft");
        field(Minecraft.class, mc -> mc.player, null, "field_71439_g", "thePlayer");
        field(Minecraft.class, mc -> mc.level, null, "field_71441_e", "theWorld", "world");
        method(Minecraft.class, (mc, a) -> mc.getLanguageManager(), "func_135016_M");
        method(LanguageManager.class, (lm, a) -> new LegacyLanguage(lm.getSelected()), "func_135041_c", "getCurrentLanguage");
        method(Minecraft.class, (mc, a) -> mc.getTextureManager(), "func_110434_K");
        // 1.12 addScheduledTask(Runnable / Callable): run on the client thread (the returned future is not provided)
        method(Minecraft.class, (mc, a) -> {
            Object task = a[0];
            mc.execute(() -> {
                try {
                    if (task instanceof Runnable r) r.run();
                    else if (task instanceof java.util.concurrent.Callable<?> c) c.call();
                    else if (task instanceof jp.ngt.rtm.libs.nashorn.api.scripting.JSObject f) f.call(null);
                } catch (Exception e) {
                    jp.ngt.rtm.RTMCore.LOGGER.error("scheduled script task", e);
                }
            });
            return null;
        }, "func_152344_a", "func_152343_a", "addScheduledTask");
        method(Minecraft.class, (mc, a) -> mc.getResourceManager(), "func_110442_L");
        LegacyClassAliases.register("net.minecraft.client.renderer.texture.TextureMap", () -> TextureAtlas.class);
        staticField(TextureAtlas.class, () -> TextureAtlas.LOCATION_BLOCKS, "field_110575_b", "LOCATION_BLOCKS_TEXTURE", "locationBlocksTexture");
    }
}
