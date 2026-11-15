package jp.ngt.rtm.compat.world.convert;

import jp.ngt.rtm.RTMCore;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

/**
 * Client side of the world conversion: placeholder rendering, and the dev screenshot check
 * {@code ./gradlew runClient -PrtmWorldshot -PrtmWorld=<save>} (-Drtm.worldshot=true): opens a converted copy, flies
 * to every line of {@code <save>/rtm_worldtest_targets.txt} (written by -PrtmWorldtest) and saves
 * docs/worldtest_&lt;save&gt;_&lt;n&gt;.png, then quits.
 */
@Environment(EnvType.CLIENT)
public final class LegacyWorldConversionClient {
    private static final int SETTLE = 160;
    private static List<String[]> targets;
    private static double[] cam;

    private static final double[][] CAMERA_OFFSETS = {
            {-7, 5, -7}, {7, 5, 7}, {-7, 5, 7}, {7, 5, -7}, {0, 6, -9}, {0, 6, 9}, {-9, 6, 0}, {9, 6, 0},
            {-6, 10, -6}, {6, 10, 6}, {0, 14, -4}, {0, 20, 0}};

    private static boolean free(ServerLevel level, double x, double y, double z) {
        net.minecraft.core.BlockPos p = net.minecraft.core.BlockPos.containing(x, y, z);
        return level.getBlockState(p).getCollisionShape(level, p).isEmpty();
    }

    /** a camera position with air at the eye and along most of the line of sight to the target */
    private static double[] pickCamera(ServerLevel level, double tx, double ty, double tz) {
        for (double[] o : CAMERA_OFFSETS) {
            double cx = tx + o[0], cy = ty + o[1], cz = tz + o[2];
            if (!free(level, cx, cy, cz) || !free(level, cx, cy + 1, cz)) continue;
            boolean clear = true;
            for (int s = 1; s < 8 && clear; s++) {
                double f = s / 10.0;
                clear = free(level, cx + (tx - cx) * f, cy + (ty - cy) * f, cz + (tz - cz) * f);
            }
            if (clear) return new double[]{cx, cy, cz};
        }
        return new double[]{tx, ty + 20, tz - 1};
    }
    private static int ticks = -1;
    private static boolean failed;

    private LegacyWorldConversionClient() {
    }

    public static void init() {
        EntityRendererRegistry.register(LegacyPlaceholders.ENTITY, NoopRenderer::new);
        BlockRenderLayerMap.INSTANCE.putBlock(LegacyPlaceholders.BLOCK, RenderType.cutout());
        if (Boolean.getBoolean("rtm.worldshot")) {
            ClientTickEvents.END_CLIENT_TICK.register(LegacyWorldConversionClient::tick);
        }
    }

    private static int promptTicks;
    private static boolean spectator;

    private static void tick(Minecraft mc) {
        // a not yet converted copy shows the backup question first: screenshot it, then "load without backup"
        if (mc.screen instanceof net.minecraft.client.gui.screens.BackupConfirmScreen screen) {
            if (++promptTicks == 30) {
                screenshot(mc, "worldtest_backup_prompt.png");
            } else if (promptTicks == 50) {
                for (net.minecraft.client.gui.components.events.GuiEventListener l : screen.children()) {
                    if (l instanceof net.minecraft.client.gui.components.Button b && b.getMessage().getContents()
                            instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                            && tc.getKey().equals("selectWorld.backupJoinSkipButton")) {
                        RTMCore.LOGGER.info("[worldshot] backup question answered: load without backup");
                        b.onPress();
                    }
                }
            }
            return;
        }
        if (failed || mc.player == null || mc.level == null) return;
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) return;
        if (!spectator) {
            // at once: an old world's spawn may be over removed (other mods') blocks or void, and the player would
            // fall out of the world while the model packs are still being constructed
            spectator = true;
            server.execute(() -> server.getPlayerList().getPlayers().forEach(p -> p.setGameMode(GameType.SPECTATOR)));
        }
        if (mc.player.isDeadOrDying() && mc.screen instanceof net.minecraft.client.gui.screens.DeathScreen) {
            mc.player.respawn();
            mc.setScreen(null);
            spectator = false;
            return;
        }
        if (!jp.ngt.rtm.modelpack.ModelPackManager.INSTANCE.modelConstructed) return;
        try {
            ++ticks;
            if (targets == null) {
                targets = new ArrayList<>();
                Path file = server.getWorldPath(LevelResource.ROOT).resolve("rtm_worldtest_targets.txt");
                if (Files.isRegularFile(file)) {
                    for (String line : Files.readAllLines(file)) {
                        String[] p = line.trim().split(" ");
                        if (p.length >= 5) targets.add(p);
                    }
                }
                RTMCore.LOGGER.info("[worldshot] {} targets", targets.size());
                // -Drtm.worldshot.f3=true: keep the HUD and show the F3 screen (proves the version / mod loader in the shots)
                if (Boolean.getBoolean("rtm.worldshot.f3")) {
                    mc.options.hideGui = false;
                    if (!mc.getDebugOverlay().showDebugScreen()) mc.getDebugOverlay().toggleOverlay();
                } else {
                    mc.options.hideGui = true;
                }
            }
            int i = ticks / SETTLE, t = ticks % SETTLE;
            if (i >= targets.size()) {
                if (t == 20) mc.stop();
                return;
            }
            String[] target = targets.get(i);
            double tx = Double.parseDouble(target[2]) + 0.5, ty = Double.parseDouble(target[3]) + 0.5, tz = Double.parseDouble(target[4]) + 0.5;
            if (t == 0 || cam == null) {
                // first free viewpoint around the target (dense stations / viaducts swallowed a fixed offset)
                final double fx = tx, fy = ty, fz = tz;
                cam = server.submit(() -> pickCamera(server.overworld(), fx, fy, fz)).join();
            }
            double cx = cam[0], cy = cam[1], cz = cam[2];
            float yaw = (float) Math.toDegrees(Math.atan2(-(tx - cx), tz - cz));
            float pitch = (float) Math.toDegrees(Math.atan2(cy - ty, Math.hypot(tx - cx, tz - cz)));
            if (t == 0) {
                server.execute(() -> {
                    ServerPlayer p = server.getPlayerList().getPlayers().get(0);
                    ServerLevel level = server.overworld();
                    p.setGameMode(GameType.SPECTATOR);
                    p.teleportTo(level, cx, cy, cz, yaw, pitch);
                    level.setDayTime(6000L);
                    level.setWeatherParameters(6000, 0, false, false);
                });
            }
            mc.player.setDeltaMovement(0.0D, 0.0D, 0.0D);
            mc.player.moveTo(cx, cy, cz, yaw, pitch);
            if (t == SETTLE - 10) {
                String world = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString();
                String name = "worldtest_" + world + "_" + i + ".png";
                RTMCore.LOGGER.info("[worldshot] {}: {} at {} {} {} {}", name, target[1], target[2], target[3], target[4],
                        target.length > 5 ? target[5] : "");
                screenshot(mc, name);
            }
        } catch (Throwable e) {
            failed = true;
            RTMCore.LOGGER.error("[worldshot] failed", e);
        }
    }

    private static void screenshot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "rtm_" + name, mc.getMainRenderTarget(), msg -> {
            try {
                File src = new File(mc.gameDirectory, "screenshots/rtm_" + name);
                File dst = new File(mc.gameDirectory.getAbsoluteFile().getParentFile(), "docs/" + name);
                Files.copy(src.toPath(), dst.toPath(), StandardCopyOption.REPLACE_EXISTING);
            } catch (Exception e) {
                RTMCore.LOGGER.error("[worldshot] screenshot copy failed", e);
            }
        });
    }
}
