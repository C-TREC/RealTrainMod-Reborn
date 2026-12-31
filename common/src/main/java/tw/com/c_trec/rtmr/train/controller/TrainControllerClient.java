package tw.com.c_trec.rtmr.train.controller;

import dev.architectury.event.events.client.ClientLifecycleEvent;
import dev.architectury.event.events.client.ClientTickEvent;
import jp.apple.appleextended.train.render.TrainFrontLightRenderer;
import jp.ngt.rtm.RTMConfig;
import jp.ngt.rtm.entity.npc.macro.MacroRecorder;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.event.RTMKeyHandlerClient;
import jp.ngt.rtm.gui.GuiVehicleControlPanel;
import jp.ngt.rtm.modelpack.cfg.TrainConfig;
import jp.ngt.rtm.modelpack.modelset.ModelSetTrain;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.Nullable;
import tw.com.c_trec.rtmr.mixin.client.KeyMappingAccessor;

import java.util.EnumSet;
import java.util.Set;

/**
 * Driving with a train controller: the lever sets the notch of the train the player rides, the buttons work as the keys
 * of the same functions ({@link ControllerBindings}). The lever takes over once it is moved after getting on, so a train
 * never starts by itself, and gives one command per movement, so the keys and the control panel still work in between.
 */
@Environment(EnvType.CLIENT)
public final class TrainControllerClient {
    static ControllerSource source = new GlfwControllerSource();

    @Nullable
    private static ControllerState state;
    private static Set<ControllerButton> pressedNow = Set.of();
    /** the train being ridden and where the lever stood when it last got a command (or when the player got on) */
    @Nullable
    private static EntityTrainBase train;
    private static LeverPosition lever = LeverPosition.N;
    /** the notch commanded last, until the train is seen to have it */
    @Nullable
    private static Integer awaitedNotch;

    private TrainControllerClient() {
    }

    public static void init() {
        // the first look at the joysticks takes a moment: while the game starts, not while driving
        ClientLifecycleEvent.CLIENT_STARTED.register(mc -> state = source.read());
        ClientTickEvent.CLIENT_PRE.register(TrainControllerClient::tick);
    }

    /** the reading of this tick, null without a controller */
    @Nullable
    static ControllerState state() {
        return state;
    }

    /** the buttons that went down in this tick */
    static Set<ControllerButton> pressedNow() {
        return pressedNow;
    }

    private static void tick(Minecraft mc) {
        ControllerState last = state;
        state = source.read();
        pressedNow = newlyPressed(last, state);
        if (state == null || mc.player == null || !(mc.player.getVehicle() instanceof EntityTrainBase riding)) {
            train = null;
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        if (riding != train) {
            train = riding;
            lever = state.lever();
            awaitedNotch = null;
        }
        if (awaitedNotch != null && riding.getNotch() == awaitedNotch) {
            awaitedNotch = null;
        }
        if (state.lever() != lever) {
            moveLever(riding, state.lever());
        }
        for (ControllerButton button : pressedNow) {
            ControllerAction action = RTMConfig.trainControllerButtons.actionOf(button);
            if (action != null) {
                press(mc, riding, action);
            }
        }
    }

    private static Set<ControllerButton> newlyPressed(@Nullable ControllerState last, @Nullable ControllerState now) {
        if (last == null || now == null || now.pressed().isEmpty()) {
            return Set.of();
        }
        Set<ControllerButton> pressed = EnumSet.copyOf(now.pressed());
        pressed.removeAll(last.pressed());
        return pressed;
    }

    private static void moveLever(EntityTrainBase riding, LeverPosition position) {
        ModelSetTrain modelSet = riding.getResourceState().getResourceSet();
        if (modelSet == null) {
            return; // the model is not there yet: again in the next tick
        }
        TrainConfig config = modelSet.getConfig();
        int notch = position.notchFor(config.getPowerNotchCount(), config.getEmergencyNotch());
        int before = awaitedNotch != null ? awaitedNotch : riding.getNotch();
        lever = position;
        awaitedNotch = notch;
        riding.syncLeverNotch(notch);
        if (notch != before) {
            MacroRecorder.INSTANCE.recNotch(riding.level(), notch - before); // a macro holds steps
        }
    }

    private static void press(Minecraft mc, EntityTrainBase riding, ControllerAction action) {
        if (mc.screen != null) {
            if (action == ControllerAction.PANEL && mc.screen instanceof GuiVehicleControlPanel) {
                mc.player.closeContainer();
            }
            return;
        }
        switch (action) {
            case PANEL -> RTMKeyHandlerClient.INSTANCE.openControlPanel();
            case DOOR_LEFT -> RTMKeyHandlerClient.INSTANCE.toggleDoor(mc.player, riding, false);
            case DOOR_RIGHT -> RTMKeyHandlerClient.INSTANCE.toggleDoor(mc.player, riding, true);
            case HORN -> click(RTMKeyHandlerClient.KEY_HORN);
            case ATS -> click(RTMKeyHandlerClient.KEY_ATS);
            case CHIME -> click(RTMKeyHandlerClient.KEY_CHIME);
            case CHIME_PREV -> click(RTMKeyHandlerClient.KEY_CHIME_PREV);
            case CHIME_NEXT -> click(RTMKeyHandlerClient.KEY_CHIME_NEXT);
            case ROLE_UP -> click(RTMKeyHandlerClient.KEY_ROLE_UP);
            case ROLE_DOWN -> click(RTMKeyHandlerClient.KEY_ROLE_DOWN);
            case PANTOGRAPH -> click(RTMKeyHandlerClient.KEY_PANTOGRAPH);
            case LIGHT -> click(TrainFrontLightRenderer.LIGHT_KEY);
            case BEAM -> click(TrainFrontLightRenderer.BEAM_KEY);
        }
    }

    /** counts as one press of the key, whichever key the player has it on, or none */
    private static void click(KeyMapping key) {
        KeyMappingAccessor clicks = (KeyMappingAccessor) key;
        clicks.rtm$setClickCount(clicks.rtm$getClickCount() + 1);
    }
}
