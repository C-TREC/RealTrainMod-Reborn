package tw.com.c_trec.rtmr.item.flag.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * This player's arms and flags in first person while a flag signal is given: the same pose as in the world, seen from
 * the eyes. In place of the usual first-person hands (ItemInHandRenderer#renderHandsWithItems), drawn in its pass: each
 * arm from its shoulder (beside and below the eyes), the flag in the hand as the item-in-hand layer holds it.
 */
@Environment(EnvType.CLIENT)
public final class SignalFlagFirstPerson {
    /**
     * where the shoulders are drawn, seen from the eyes (blocks): further forward and lower than the real ones (5 px to
     * the side, 0.245 below the eyes), as the usual first-person hands are, so that the arms are seen at a sensible size
     */
    private static final float SHOULDER_X = 0.40F, SHOULDER_Y = -0.60F, SHOULDER_Z = -0.75F;

    private SignalFlagFirstPerson() {
    }

    /** true when drawn here (the usual first-person hands are not) */
    public static boolean render(ItemInHandRenderer itemRenderer, AbstractClientPlayer player, PoseStack matrices, MultiBufferSource.BufferSource buffers, int light) {
        float[] pose = SignalFlagPoses.firstPerson(player);
        if (pose == null || player.isInvisible()) return false;
        EntityRenderer<? super AbstractClientPlayer> r = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player);
        if (!(r instanceof PlayerRenderer pr)) return false;
        PlayerModel<AbstractClientPlayer> model = pr.getModel();
        for (HumanoidArm side : HumanoidArm.values()) {
            boolean right = side == HumanoidArm.RIGHT;
            ModelPart arm = right ? model.rightArm : model.leftArm, sleeve = right ? model.rightSleeve : model.leftSleeve;
            int o = right ? 0 : SignalFlagPoses.N;
            SignalFlagPoses.set(arm, pose, o);
            sleeve.copyFrom(arm);
            arm.visible = sleeve.visible = true;
            matrices.pushPose();
            // the shoulder in view space, then the model's space (y down, x mirrored) with the arm's pivot at it
            matrices.translate(right ? SHOULDER_X : -SHOULDER_X, SHOULDER_Y, SHOULDER_Z);
            matrices.scale(-1.0F, -1.0F, 1.0F);
            matrices.translate(-arm.x / 16.0F, -arm.y / 16.0F, -arm.z / 16.0F);
            arm.render(matrices, buffers.getBuffer(RenderType.entitySolid(player.getSkinTextureLocation())), light, OverlayTexture.NO_OVERLAY);
            sleeve.render(matrices, buffers.getBuffer(RenderType.entityTranslucent(player.getSkinTextureLocation())), light, OverlayTexture.NO_OVERLAY);
            InteractionHand hand = player.getMainArm() == side ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
            ItemStack stack = player.getItemInHand(hand);
            if (!stack.isEmpty()) {
                // as ItemInHandLayer#renderArmWithItem, with the flag's own turn
                matrices.pushPose();
                model.translateToHand(side, matrices);
                SignalFlagPoses.applyItemTurn(matrices, SignalFlagPoses.turnOf(firstPersonState(), side), side);
                matrices.mulPose(Axis.XP.rotationDegrees(-90.0F));
                matrices.mulPose(Axis.YP.rotationDegrees(180.0F));
                matrices.translate((right ? 1.0F : -1.0F) / 16.0F, 0.125F, -0.625F);
                itemRenderer.renderItem(player, stack, right ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND : ItemDisplayContext.THIRD_PERSON_LEFT_HAND,
                        !right, matrices, buffers, light);
                matrices.popPose();
            }
            matrices.popPose();
        }
        // drawn now, in the hand pass's projection (as renderHandsWithItems ends)
        buffers.endBatch();
        return true;
    }

    private static SignalFlagPoses.State firstPersonState() {
        return SignalFlagPoses.firstPersonState();
    }
}
