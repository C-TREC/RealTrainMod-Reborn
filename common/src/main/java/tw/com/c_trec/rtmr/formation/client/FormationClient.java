package tw.com.c_trec.rtmr.formation.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.architectury.registry.client.keymappings.KeyMappingRegistry;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.entity.train.EntityBogie;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.event.RTMKeyHandlerClient;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.lwjgl.glfw.GLFW;
import tw.com.c_trec.rtmr.formation.ItemFormationTool;
import tw.com.c_trec.rtmr.formation.PacketFormationTool;

/** Formation tool, client side: the screen opener, its keys and the pick block key on a train */
@Environment(EnvType.CLIENT)
public final class FormationClient {
    private FormationClient() {
    }

    /** previous / next car; read only by the formation screen, so they never act in the game itself */
    public static final KeyMapping KEY_PREV = new KeyMapping("key.rtm.formation_prev", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT, RTMKeyHandlerClient.CATG_RTM);
    public static final KeyMapping KEY_NEXT = new KeyMapping("key.rtm.formation_next", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT, RTMKeyHandlerClient.CATG_RTM);

    public static void init() {
        ItemFormationTool.openScreen = FormationScreen::open;
        KeyMappingRegistry.register(KEY_PREV);
        KeyMappingRegistry.register(KEY_NEXT);
    }

    /**
     * the pick block key with a formation tool in a hand, aiming at a train or one of its bogies: that train's
     * formation is read into the tool (server); true = the key was used for that
     */
    public static boolean tryReadTrain(Minecraft mc) {
        if (mc.player == null || mc.screen != null) return false;
        InteractionHand hand = ItemFormationTool.isTool(mc.player.getMainHandItem()) ? InteractionHand.MAIN_HAND
                : ItemFormationTool.isTool(mc.player.getOffhandItem()) ? InteractionHand.OFF_HAND : null;
        if (hand == null) return false;
        HitResult hit = mc.hitResult;
        if (!(hit instanceof EntityHitResult eh)) return false;
        Entity e = eh.getEntity();
        if (e instanceof EntityBogie bogie && bogie.getTrain() != null) e = bogie.getTrain();
        if (!(e instanceof EntityTrainBase)) return false;
        RTMCore.NETWORK_WRAPPER.sendToServer(PacketFormationTool.readTrain(hand, e.getId()));
        return true;
    }
}
