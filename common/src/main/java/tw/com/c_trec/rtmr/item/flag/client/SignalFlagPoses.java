package tw.com.c_trec.rtmr.item.flag.client;

import com.mojang.blaze3d.vertex.PoseStack;
import jp.ngt.rtm.RTMCore;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import tw.com.c_trec.rtmr.item.flag.ItemSignalFlag;
import tw.com.c_trec.rtmr.item.flag.PacketSignalFlag;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Arm poses of the flag signals ({@link SignalFlagSignals}) for every humanoid holding signal flags: in the world after
 * the model's own animation (HumanoidModel#setupAnim) and, for this player, in first person
 * ({@link SignalFlagFirstPerson}). A change of signal blends from the pose shown last to the new one over
 * {@link #BLEND_MS}, and back to the usual arms when the signal ends; a play-once animation ends the signal itself (this
 * player tells the server). Each arm also turns the flag in its hand like a child bone ({@link #itemTurn}).
 * <p>
 * The animation's rightArm is the arm with the red flag, its leftArm the one with the green flag; written for red in
 * the right hand, so mirrored when red is in the left. A Bedrock animation's rotation is the Java model's rotation in
 * degrees (Blockbench flips x and y both when it reads Bedrock and when it writes a Java model:
 * js/formats/bedrock/bedrock_animation.js, js/formats/java/modded_entity.ts).
 */
@Environment(EnvType.CLIENT)
public final class SignalFlagPoses {
    static final long BLEND_MS = 350L;
    /**
     * the rightItem / leftItem bone's pivot in its arm's space (Java model units, y down): the template's
     * [-6, 12, 0] / [6, 12, 0] against the arm pivots [-5, 22, 0] / [5, 22, 0]; x is for the right arm (left: -x)
     */
    public static final float ITEM_PIVOT_X = -1.0F, ITEM_PIVOT_Y = 10.0F, ITEM_PIVOT_Z = 0.0F;
    /** per arm: xRot, yRot, zRot (model radians), flag turn x, y, z (degrees) */
    static final int N = 6;
    /** first person: an arm no signal moves, held forward and down (about where the usual first-person flag is) */
    private static final float[] FP_REST_RIGHT = {-0.75F, 0.15F, 0.0F, 0, 0, 0}, FP_REST_LEFT = {-0.75F, -0.15F, 0.0F, 0, 0, 0};

    static final class State {
        /** the signal on the flags, the one being drawn ("" none / played through), the one played through */
        String lastId = "", key = "", finishedId;
        long start;
        final float[] from = new float[2 * N];
        final float[] shown = new float[2 * N];
        boolean hasShown;
        /** the blend of the last frame is complete */
        boolean settled;
    }

    private static final Map<LivingEntity, State> STATES = new WeakHashMap<>();
    private static final State FIRST_PERSON = new State();
    /** the play-once signal this player already asked the server to end */
    private static String endRequested;

    private SignalFlagPoses() {
    }

    /** the signal given with the flags this entity holds ("" none) */
    public static String actionOf(LivingEntity entity) {
        String a = ItemSignalFlag.getAction(entity.getMainHandItem());
        return !a.isEmpty() ? a : ItemSignalFlag.getAction(entity.getOffhandItem());
    }

    /** HumanoidModel#setupAnim, after the model's own animation */
    public static void apply(HumanoidModel<?> model, LivingEntity entity) {
        String id = actionOf(entity);
        State st = STATES.get(entity);
        if (st == null) {
            if (id.isEmpty()) return;
            st = new State();
            STATES.put(entity, st);
        }
        float[] restRight = {model.rightArm.xRot, model.rightArm.yRot, model.rightArm.zRot, 0, 0, 0};
        float[] restLeft = {model.leftArm.xRot, model.leftArm.yRot, model.leftArm.zRot, 0, 0, 0};
        float[] pose = pose(st, entity, id, restRight, restLeft);
        set(model.rightArm, pose, 0);
        set(model.leftArm, pose, N);
        if (id.isEmpty() && st.settled) STATES.remove(entity);
    }

    /** first person: this player's pose, null when no signal is shown (the usual first-person hands) */
    static float[] firstPerson(LivingEntity player) {
        String id = actionOf(player);
        State st = FIRST_PERSON;
        if (id.isEmpty() && st.key.isEmpty() && st.settled) {
            st.lastId = "";
            st.hasShown = false;
            return null;
        }
        float[] pose = pose(st, player, id, FP_REST_RIGHT, FP_REST_LEFT);
        return st.key.isEmpty() && st.settled ? null : pose;
    }

    private static float[] pose(State st, LivingEntity entity, String id, float[] restRight, float[] restLeft) {
        long now = Util.getMillis();
        if (!id.equals(st.lastId)) {
            st.lastId = id;
            st.finishedId = null;
        }
        SignalFlagSignals.Signal sig = SignalFlagSignals.get(id);
        SignalFlagAnimations.Animation anim = sig == null ? null : sig.animation();
        String key = anim == null || id.equals(st.finishedId) ? "" : id;
        float animTime = key.equals(st.key) ? (now - st.start) / 1000.0F : 0.0F;
        if (!key.isEmpty() && anim.finished(animTime)) {
            // a play-once signal has played through: back to the usual arms, and the signal ends
            st.finishedId = id;
            key = "";
            requestEnd(entity, id);
        }
        float[] target = new float[2 * N];
        System.arraycopy(restRight, 0, target, 0, N);
        System.arraycopy(restLeft, 0, target, N, N);
        if (!key.isEmpty()) {
            arm(target, 0, entity, HumanoidArm.RIGHT, anim, animTime);
            arm(target, N, entity, HumanoidArm.LEFT, anim, animTime);
        }
        if (!key.equals(st.key)) {
            // from the pose shown, or from the arms at rest when nothing was shown yet
            if (st.hasShown) {
                System.arraycopy(st.shown, 0, st.from, 0, 2 * N);
            } else {
                System.arraycopy(restRight, 0, st.from, 0, N);
                System.arraycopy(restLeft, 0, st.from, N, N);
            }
            st.key = key;
            st.start = now;
        }
        float t = Mth.clamp((now - st.start) / (float) BLEND_MS, 0.0F, 1.0F);
        float s = t * t * (3.0F - 2.0F * t);
        for (int i = 0; i < 2 * N; ++i) st.shown[i] = Mth.lerp(s, st.from[i], target[i]);
        st.hasShown = true;
        st.settled = t >= 1.0F;
        return st.shown;
    }

    /** this player's play-once signal has played through: the server takes it off the flags (once) */
    private static void requestEnd(LivingEntity entity, String id) {
        Minecraft mc = Minecraft.getInstance();
        if (entity != mc.player || id.equals(endRequested)) return;
        endRequested = id;
        RTMCore.NETWORK_WRAPPER.sendToServer(new PacketSignalFlag("", PacketSignalFlag.KEEP, PacketSignalFlag.KEEP));
    }

    static State firstPersonState() {
        return FIRST_PERSON;
    }

    /** a new signal chosen on the wheel may play out again */
    static void chosen() {
        endRequested = null;
    }

    /** ItemInHandLayer / first person: the turn (x, y, z degrees) of the flag in this arm, null without a signal */
    public static float[] itemTurn(LivingEntity entity, HumanoidArm arm) {
        State st = STATES.get(entity);
        return turnOf(st, arm);
    }

    static float[] turnOf(State st, HumanoidArm arm) {
        if (st == null || !st.hasShown) return null;
        int o = (arm == HumanoidArm.RIGHT ? 0 : N) + 3;
        return new float[]{st.shown[o], st.shown[o + 1], st.shown[o + 2]};
    }

    /** the flag turned like a child bone of the arm, in the arm's space (right after translateToHand) */
    public static void applyItemTurn(PoseStack matrices, float[] turn, HumanoidArm arm) {
        if (turn == null || (turn[0] == 0.0F && turn[1] == 0.0F && turn[2] == 0.0F)) return;
        float px = (arm == HumanoidArm.RIGHT ? ITEM_PIVOT_X : -ITEM_PIVOT_X) / 16.0F;
        float py = ITEM_PIVOT_Y / 16.0F, pz = ITEM_PIVOT_Z / 16.0F;
        matrices.translate(px, py, pz);
        // as ModelPart#translateAndRotate
        matrices.mulPose(new Quaternionf().rotationZYX(turn[2] * Mth.DEG_TO_RAD, turn[1] * Mth.DEG_TO_RAD, turn[0] * Mth.DEG_TO_RAD));
        matrices.translate(-px, -py, -pz);
    }

    static void set(ModelPart part, float[] v, int o) {
        part.xRot = v[o];
        part.yRot = v[o + 1];
        part.zRot = v[o + 2];
    }

    /** the pose of one arm from the signal's animation; left as it is where the animation has nothing for it */
    private static void arm(float[] out, int o, LivingEntity entity, HumanoidArm side, SignalFlagAnimations.Animation anim, float animTime) {
        ItemSignalFlag.Color mine = colorIn(entity, side), other = colorIn(entity, side.getOpposite());
        boolean redSide;
        if (mine != null) redSide = mine == ItemSignalFlag.Color.RED;
        else if (other != null) redSide = other != ItemSignalFlag.Color.RED;
        else return;
        // red on the left: the animation is played mirrored
        boolean mirror = redSide ? side == HumanoidArm.LEFT : side == HumanoidArm.RIGHT;
        String armBone = redSide ? "rightarm" : "leftarm", itemBone = redSide ? "rightitem" : "leftitem";
        float[] r = anim.rotation(armBone, animTime);
        if (r != null) {
            out[o] = r[0] * Mth.DEG_TO_RAD;
            out[o + 1] = (mirror ? -r[1] : r[1]) * Mth.DEG_TO_RAD;
            out[o + 2] = (mirror ? -r[2] : r[2]) * Mth.DEG_TO_RAD;
        }
        float[] it = anim.rotation(itemBone, animTime);
        if (it != null) {
            out[o + 3] = it[0];
            out[o + 4] = mirror ? -it[1] : it[1];
            out[o + 5] = mirror ? -it[2] : it[2];
        }
    }

    private static ItemSignalFlag.Color colorIn(LivingEntity entity, HumanoidArm side) {
        InteractionHand hand = entity.getMainArm() == side ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        ItemStack stack = entity.getItemInHand(hand);
        return stack.getItem() instanceof ItemSignalFlag flag ? flag.color : null;
    }
}
