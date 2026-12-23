package tw.com.c_trec.rtmr.ngtlib.renderer.model;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.molang.Molang;

/**
 * Poses of a {@link BBModel}'s bones under animations, as Blockbench shows them: each bone's frame is its parent's
 * frame times translate(origin - parent origin + position) * rotate(rest rotation + rotation, Euler ZYX) * scale, the
 * animation values added (rotation, position) or multiplied in (scale) animation after animation, each times the
 * animation's blend weight (Blockbench BoneAnimator#displayFrame); an override animation first puts the channel back to
 * rest. A bone's geometry is stored at rest (BBModel bakes the rest transforms into the vertices), so what a part needs
 * is the change: frame(animated) * frame(rest)^-1, in model coordinates.
 */
@Environment(EnvType.CLIENT)
public final class BBPose {
    private BBPose() {
    }

    /** one animation playing: the animation and its play time in seconds */
    public record Play(BBAnimation animation, double time) {
    }

    /**
     * the change of the bone's pose from rest under the animations, in model coordinates, as a column-major 4x4 into out;
     * false (out untouched) when the bone is not a bone of the model
     */
    public static boolean boneDelta(BBModel model, int bone, Play[] plays, BBAnimation.KeyScope scope, float[] out) {
        if (bone < 0 || bone >= model.bones.size()) return false;
        BBModel.Affine frame = frame(model, bone, plays, scope);
        BBModel.Affine delta = frame.mul(model.bones.get(bone).rest.inverse());
        BBModel.Affine conversion = model.conversion;
        conversion.mul(delta).mul(conversion.inverse()).toColumnMajor(out);
        return true;
    }

    /** a locator's position in model coordinates under the animations; null if the model has no such locator */
    public static double[] locator(BBModel model, String name, Play[] plays, BBAnimation.KeyScope scope) {
        BBModel.Locator loc = null;
        for (BBModel.Locator candidate : model.locators) {
            if (candidate.name.equals(name)) {
                loc = candidate;
                break;
            }
        }
        if (loc == null) {
            for (BBModel.Locator candidate : model.locators) {
                if (candidate.name.equalsIgnoreCase(name)) {
                    loc = candidate;
                    break;
                }
            }
        }
        if (loc == null) return null;
        double[] pos = loc.position;
        if (loc.bone >= 0) {
            // (a locator sits in its group's frame like the group's children: position - group origin, turned with the group)
            double[] origin = model.bones.get(loc.bone).origin;
            pos = frame(model, loc.bone, plays, scope).apply(pos[0] - origin[0], pos[1] - origin[1], pos[2] - origin[2]);
        }
        return model.conversion.apply(pos[0], pos[1], pos[2]);
    }

    /** Molang query.get_default_bone_pivot(bone, axis): the group's origin, x negated (Blockbench), 0 if none */
    public static double defaultPivot(BBModel model, String bone, int axis) {
        if (axis < 0 || axis > 2) return 0.0;
        for (BBModel.Bone candidate : model.bones) {
            if (candidate.name.equalsIgnoreCase(bone)) {
                return axis == 0 ? -candidate.origin[0] : candidate.origin[axis];
            }
        }
        return 0.0;
    }

    /** a "once" animation past its end is not applied at all (Blockbench Animator.stackAnimations) */
    public static boolean finished(BBAnimation anim, double time) {
        return anim.loop == BBAnimation.Loop.ONCE && time > anim.length && anim.length != 0.0;
    }

    /** the bone's animated frame in Blockbench pixels */
    private static BBModel.Affine frame(BBModel model, int bone, Play[] plays, BBAnimation.KeyScope scope) {
        int depth = 0;
        for (int index = bone; index >= 0; index = model.bones.get(index).parent) ++depth;
        int[] chain = new int[depth];
        for (int index = bone, i = depth - 1; index >= 0; index = model.bones.get(index).parent, --i) chain[i] = index;

        double[] weights = new double[plays.length];
        for (int i = 0; i < plays.length; ++i) {
            BBAnimation anim = plays[i].animation();
            if (anim.blendWeight == null || finished(anim, plays[i].time())) {
                weights[i] = 1.0;
            } else {
                scope.animTime = anim.time(plays[i].time());
                scope.lifeTime = plays[i].time();
                double weight = Molang.eval(anim.blendWeight, scope);
                weights[i] = Double.isNaN(weight) || weight < 0 ? 0.0 : weight;
            }
        }

        BBModel.Affine world = new BBModel.Affine();
        double[] value = new double[3];
        for (int index : chain) {
            BBModel.Bone node = model.bones.get(index);
            double[] parentOrigin = node.parent >= 0 ? model.bones.get(node.parent).origin : new double[3];
            double[] restPos = {node.origin[0] - parentOrigin[0], node.origin[1] - parentOrigin[1], node.origin[2] - parentOrigin[2]};
            double[] pos = restPos.clone();
            double[] rot = node.rotation.clone();
            double[] scale = {1, 1, 1};
            boolean global = false;
            scope.resetLast(); // (Blockbench: per bone, before its animations)
            for (int i = 0; i < plays.length; ++i) {
                BBAnimation anim = plays[i].animation();
                if (finished(anim, plays[i].time())) continue;
                BBAnimation.Track track = anim.track(node.uuid, node.name);
                if (track == null) continue;
                double mult = weights[i];
                double time = anim.time(plays[i].time());
                scope.lifeTime = plays[i].time();
                if (anim.interpolate(track, BBAnimation.ROTATION, time, scope, value)) {
                    if (anim.override) rot = node.rotation.clone();
                    for (int x = 0; x < 3; ++x) rot[x] += value[x] * mult;
                }
                if (anim.interpolate(track, BBAnimation.POSITION, time, scope, value)) {
                    if (anim.override) pos = restPos.clone();
                    for (int x = 0; x < 3; ++x) pos[x] += value[x] * mult;
                }
                if (anim.interpolate(track, BBAnimation.SCALE, time, scope, value)) {
                    if (anim.override) scale = new double[]{1, 1, 1};
                    for (int x = 0; x < 3; ++x) {
                        double f = 1 + (value[x] - 1) * mult;
                        scale[x] *= (f == 0 || Double.isNaN(f)) ? 0.00001 : f;
                    }
                }
                global |= track.rotationGlobal;
            }
            BBModel.Affine local = new BBModel.Affine();
            local.translate(pos[0], pos[1], pos[2]);
            if (global) {
                // rotation relative to the entity (Bedrock relative_to rotation "entity"): the parent's rotation taken out
                double[] parentRotation = world.rotationPart();
                local.mulMatrix3(new double[]{parentRotation[0], parentRotation[3], parentRotation[6], parentRotation[1], parentRotation[4],
                        parentRotation[7], parentRotation[2], parentRotation[5], parentRotation[8]});
            }
            local.rotate(rot[0], rot[1], rot[2]);
            local.scale(scale[0], scale[1], scale[2]);
            world = world.mul(local);
        }
        return world;
    }
}
