package tw.com.c_trec.rtmr.compat.script;

import jp.ngt.ngtlib.io.ScriptUtil;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import java.util.ArrayList;
import java.util.List;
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

    /** client half of LegacyMappingsExtra#srgGaps (SHM_05C02 rain shield, light ray tracing, CCTV) */
    private static void srgGaps() {
        field(Options.class, o -> o.graphicsMode().get() != GraphicsStatus.FAST, null, "field_74347_j", "fancyGraphics");
        // 1.12 fovSetting (float degrees; CR400AF-2001 JS)
        field(Options.class, o -> (float) o.fov().get().intValue(), null, "field_74334_X", "fovSetting");
        field(ClientLevel.class, w -> {
            List<Entity> l = new ArrayList<>();
            w.entitiesForRendering().forEach(l::add);
            return l;
        }, null, "field_72996_f", "loadedEntityList");
        // 1.12 getCombinedLight(pos, minBlockLight): sky << 20 | max(block, minBlockLight) << 4, the packing 1.20 kept
        method(Level.class, (w, a) -> {
            int packed = LevelRenderer.getLightColor(w, (BlockPos) a[0]);
            int block = Math.max(LightTexture.block(packed), a.length > 1 ? LegacyMembers.toInt32(a[1]) : 0);
            return LightTexture.sky(packed) << 20 | block << 4;
        }, "func_175626_b", "getCombinedLight");
        // 1.12 markBlockRangeForRenderUpdate(x1, y1, z1, x2, y2, z2): rebuild those sections (scripts that changed light)
        method(Level.class, (w, a) -> {
            if (w.isClientSide) {
                Minecraft.getInstance().levelRenderer.setBlocksDirty(LegacyMembers.toInt32(a[0]), LegacyMembers.toInt32(a[1]), LegacyMembers.toInt32(a[2]),
                        LegacyMembers.toInt32(a[3]), LegacyMembers.toInt32(a[4]), LegacyMembers.toInt32(a[5]));
            }
            return null;
        }, "func_147458_c", "markBlockRangeForRenderUpdate");
    }

    static void register() {
        LegacyClassAliases.register("net.minecraft.client.Minecraft", () -> Minecraft.class);
        staticMethod(Minecraft.class, a -> Minecraft.getInstance(), "func_71410_x", "getMinecraft");
        srgGaps();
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
                } catch (Throwable e) {
                    // a pack script's task, which never crashes the game
                    if (e instanceof VirtualMachineError vme && !(e instanceof StackOverflowError)) throw vme;
                    ScriptUtil.reportError("scheduled task", "addScheduledTask", e);
                }
            });
            return null;
        }, "func_152344_a", "func_152343_a", "addScheduledTask");
        method(Minecraft.class, (mc, a) -> mc.getResourceManager(), "func_110442_L");
        // 1.12 getRenderViewEntity: the entity the view is rendered from (SHM_05C02 cab interaction / LOD distance; a
        // missing name threw inside the render script, so the rest of that call's draws were skipped: flicker)
        method(Minecraft.class, (mc, a) -> mc.getCameraEntity(), "func_175606_aa", "getRenderViewEntity");
        method(net.minecraft.world.entity.Entity.class, (e, a) -> e.getEyeHeight(), "func_70047_e");
        // 1.12 ingameGUI (GuiIngame) / setRecordPlaying(text, isPlaying): the action bar text, rainbow while playing
        field(Minecraft.class, mc -> mc.gui, null, "field_71456_v", "ingameGUI");
        method(net.minecraft.client.gui.Gui.class, (g, a) -> {
            g.setOverlayMessage(net.minecraft.network.chat.Component.literal(String.valueOf(a[0])), a.length > 1 && Boolean.TRUE.equals(a[1]));
            return null;
        }, "func_110326_a", "setRecordPlaying");
        LegacyClassAliases.register("net.minecraft.client.renderer.texture.TextureMap", () -> TextureAtlas.class);
        staticField(TextureAtlas.class, () -> TextureAtlas.LOCATION_BLOCKS, "field_110575_b", "LOCATION_BLOCKS_TEXTURE", "locationBlocksTexture");
    }
}
