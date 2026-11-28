package tw.com.c_trec.rtmr.train.standing.client;

import jp.apple.appleextended.config.AppleConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import tw.com.c_trec.rtmr.train.standing.CarPose;
import tw.com.c_trec.rtmr.train.standing.Standing;

/**
 * The view of the own player standing on a car (user decision 2026-11-28; replaces AppleExtended's PlayerCameraTrain
 * yaw following and the standing case of PlayerCameraCant). The look direction is kept relative to the car: the mouse
 * turns it in the car, and the car's yaw, slope and cant (AppleExtended option enableCantCamera; off: yaw only) turn
 * it with the car. Every frame, before the camera is set up (GameRenderer#renderLevel, mixin GameRendererCameraMixin):
 * the player's yaw / pitch become the world direction of that look (so the cross hair, the server and the other players
 * see where the player really looks), and the rest of the car's rotation, the turn of the picture around the look
 * direction, is the view roll ({@link #cameraAngles}).
 */
@Environment(EnvType.CLIENT)
public final class StandingCamera {
    private static boolean active;
    private static Object car;
    /** the look in the car (Minecraft yaw / pitch convention, in the car's model space) */
    private static float localYaw, localPitch;
    /** the world yaw / pitch set last frame (the difference to the player's now is the mouse turn) */
    private static float setYaw, setPitch;
    private static float roll;

    private StandingCamera() {
    }

    static void init() {
    }

    /** GameRenderer#renderLevel, before Camera#setup */
    public static void onFrame(float partialTicks) {
        LocalPlayer p = Minecraft.getInstance().player;
        Standing s = p == null || p.isPassenger() ? null : Standing.get(p);
        if (s == null) {
            active = false;
            roll = 0.0F;
            return;
        }
        CarPose pose = CarPose.of(s.car, partialTicks);
        if (!AppleConfig.enableCantCamera) {
            pose.rotation(pose.yaw, 0.0F, 0.0F, false);
        }
        float wy = p.getYRot(), wp = p.getXRot();
        if (!active || car != s.car) {
            Vec3 l = pose.dirToLocal(dir(wy, wp).x, dir(wy, wp).y, dir(wy, wp).z);
            localYaw = (float) Math.toDegrees(Math.atan2(-l.x, l.z));
            localPitch = (float) -Math.toDegrees(Math.asin(Mth.clamp(l.y, -1.0D, 1.0D)));
            active = true;
            car = s.car;
        } else {
            localYaw += Mth.wrapDegrees(wy - setYaw);
            localPitch = Mth.clamp(localPitch + (wp - setPitch), -90.0F, 90.0F);
        }
        Vec3 fl = dir(localYaw, localPitch), ul = up(localYaw, localPitch);
        Vec3 f = pose.dirToWorld(fl.x, fl.y, fl.z), u = pose.dirToWorld(ul.x, ul.y, ul.z);
        float yaw = wy + Mth.wrapDegrees((float) Math.toDegrees(Math.atan2(-f.x, f.z)) - wy);
        float pitch = (float) -Math.toDegrees(Math.asin(Mth.clamp(f.y, -1.0D, 1.0D)));
        Vec3 u0 = up(yaw, pitch);
        roll = (float) Math.toDegrees(Math.atan2(u0.cross(u).dot(f), u0.dot(u)));
        p.setYRot(yaw);
        p.yRotO = yaw;
        p.setXRot(pitch);
        p.xRotO = pitch;
        setYaw = yaw;
        setPitch = pitch;
    }

    /** {roll, pitch delta} for GameRendererCameraMixin, null for none */
    public static float[] cameraAngles() {
        return active && Math.abs(roll) > 1.0E-3F ? new float[]{roll, 0.0F} : null;
    }

    /** Minecraft's look vector of a yaw / pitch */
    static Vec3 dir(float yaw, float pitch) {
        double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
        return new Vec3(-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p));
    }

    /** the up vector of the picture for a yaw / pitch (no roll) */
    static Vec3 up(float yaw, float pitch) {
        double y = Math.toRadians(yaw), p = Math.toRadians(pitch);
        return new Vec3(-Math.sin(y) * Math.sin(p), Math.cos(p), Math.cos(y) * Math.sin(p));
    }
}
