/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  * Modifications (c) 2026 C-TREC (RealTrainMod:Reborn): ported to Minecraft 1.20.1 (Fabric / Forge).
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.ngt.rtm.event;

import com.mojang.blaze3d.platform.InputConstants;
import jp.apple.appleextended.config.AppleConfig;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.util.NGTUtilClient;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.entity.train.util.TrainState;
import jp.ngt.rtm.entity.train.util.TrainState.TrainStateType;
import jp.ngt.rtm.entity.vehicle.EntityVehicleBase;
import jp.ngt.rtm.modelpack.cfg.TrainConfig;
import jp.ngt.rtm.modelpack.modelset.ModelSetTrain;
import jp.ngt.rtm.network.PacketRTMKey;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import dev.architectury.event.events.client.ClientTickEvent;
import dev.architectury.registry.client.keymappings.KeyMappingRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.lwjgl.glfw.GLFW;

/**
 * 1.12 RTMKeyHandlerClient with Fabric key bindings (same names, category and default keys as 1.12).
 * port: 1.12 handled {@code keyDown} on Forge InputEvent (every key / mouse input) and {@code onTickStart} on the client
 * tick start (RTMTickHandlerClient); both run at the client tick start here, keyDown consuming the clicks of its keys.
 */
@Environment(EnvType.CLIENT)
public final class RTMKeyHandlerClient {
    private int notchTimer = 0;
    /** port: 1.12 handled the inventory key on its key input event (once per press); keyDown runs every tick here */
    private boolean inventoryWasDown;

    private int countPressingBackTicks = 0;
    private int countPressingForwardTicks = 0;
    private static final int WS_REPEAT_START_TICKS = 10;

    private static final String CATG_RTM = "key.rtm.category";
    public static final RTMKeyHandlerClient INSTANCE = new RTMKeyHandlerClient();
    public static final KeyMapping KEY_HORN = new KeyMapping("key.rtm.horn", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_P, CATG_RTM);
    public static final KeyMapping KEY_CHIME = new KeyMapping("key.rtm.chime", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_I, CATG_RTM);
    public static final KeyMapping KEY_ATS = new KeyMapping("key.rtm.ats", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_COMMA, CATG_RTM);
    public static final KeyMapping KEY_EB = new KeyMapping("key.rtm.eb", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_5, CATG_RTM);
    public static final KeyMapping KEY_CHIME_NEXT = new KeyMapping("key.rtm.chime_next", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT, CATG_RTM);
    public static final KeyMapping KEY_CHIME_PREV = new KeyMapping("key.rtm.chime_prev", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT, CATG_RTM);
    public static final KeyMapping KEY_ROLE_UP = new KeyMapping("key.rtm.role_up", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UP, CATG_RTM);
    public static final KeyMapping KEY_ROLE_DOWN = new KeyMapping("key.rtm.role_down", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_DOWN, CATG_RTM);
    // KaizPatchX behavior (user decision 2026-11-11): K's pantograph and destination prev/next keys, same names and
    // defaults as K (RTMKeyHandlerClient.java:41-44: Keyboard.KEY_NONE = unbound)
    public static final KeyMapping KEY_PANTOGRAPH = new KeyMapping("key.rtm.pantograph", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATG_RTM);
    public static final KeyMapping KEY_DEST_PREV = new KeyMapping("key.rtm.destination_prev", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATG_RTM);
    public static final KeyMapping KEY_DEST_NEXT = new KeyMapping("key.rtm.destination_next", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, CATG_RTM);

    private RTMKeyHandlerClient() {
    }

    public static void init() {
        KeyMappingRegistry.register(KEY_HORN);
        KeyMappingRegistry.register(KEY_CHIME);
        KeyMappingRegistry.register(KEY_ATS);
        KeyMappingRegistry.register(KEY_EB);
        KeyMappingRegistry.register(KEY_CHIME_NEXT);
        KeyMappingRegistry.register(KEY_CHIME_PREV);
        KeyMappingRegistry.register(KEY_ROLE_UP);
        KeyMappingRegistry.register(KEY_ROLE_DOWN);
        KeyMappingRegistry.register(KEY_PANTOGRAPH);
        KeyMappingRegistry.register(KEY_DEST_PREV);
        KeyMappingRegistry.register(KEY_DEST_NEXT);

        // 1.12 RTMTickHandlerClient#onTick(ClientTickEvent START, player != null) -> onTickStart; InputEvent -> keyDown
        ClientTickEvent.CLIENT_PRE.register(mc -> {
            if (mc.player != null && mc.level != null) {
                INSTANCE.keyDown();
                if (!mc.isPaused()) {
                    INSTANCE.onTickStart();
                }
            }
        });
    }

    public void onTickStart() {
        Minecraft mc = NGTUtilClient.getMinecraft();
        Player player = mc.player;

        boolean keyBindBackPressed = mc.options.keyDown.consumeClick();
        boolean keyBindForwardPressed = mc.options.keyUp.consumeClick();

        // KaizPatchX behavior (user decision 2026-11-11): K's onTickStart is one if / else-if chain (jump, sneak, then the
        // train notch keys), so holding jump (the jump + A/D door keys in keyDown) leaves the notch alone
        boolean jumpDown = mc.options.keyJump.isDown();
        if (jumpDown) {
            if (player.isPassenger() && player.getVehicle() instanceof jp.ngt.rtm.entity.vehicle.EntityVehicle) {
                this.sendKeyToServer(RTMCore.KEY_JUMP, "");
            }
        } else if (mc.options.keyShift.isDown()) {
            if (player.isPassenger() && player.getVehicle() instanceof jp.ngt.rtm.entity.vehicle.EntityPlane) {
                if (!player.getVehicle().onGround()) {
                    this.sendKeyToServer(RTMCore.KEY_SNEAK, "");
                }
            }
        }
        if (!jumpDown && player != null && player.isPassenger() && player.getVehicle() instanceof EntityTrainBase) {
            EntityTrainBase train = (EntityTrainBase) player.getVehicle();
            boolean isLeftDown = mc.options.keyLeft.isDown();
            boolean isRightDown = mc.options.keyRight.isDown();

            if (isLeftDown || isRightDown) {
                if (this.notchTimer == 0) {
                    if (isLeftDown) train.syncNotch(-1);
                    else train.syncNotch(1);

                    this.notchTimer = 1;
                } else {
                    this.notchTimer++;

                    if (this.notchTimer > AppleConfig.notchRepeatInterval) {
                        if (isLeftDown) train.syncNotch(-1);
                        else train.syncNotch(1);

                        this.notchTimer = 1;
                    }
                }
            } else {
                this.notchTimer = 0;
            }

            if (mc.options.keyDown.isDown()) {
                countPressingBackTicks++;
            } else {
                countPressingBackTicks = 0;
            }

            if (mc.options.keyUp.isDown()) {
                countPressingForwardTicks++;
            } else {
                countPressingForwardTicks = 0;
            }

            if (keyBindBackPressed || countPressingBackTicks > WS_REPEAT_START_TICKS) {
                train.syncNotch(1);
            } else if (keyBindForwardPressed || countPressingForwardTicks > WS_REPEAT_START_TICKS) {
                train.syncNotch(-1);
            }
        }
    }

    public void onTickEnd() {
    }

    /**
     * 1.12 onInputUpdateEvent (Forge InputUpdateEvent, see mixin.client.KeyboardInputMixin): no sneak input (no
     * dismount) while riding an EntityPlane that disables it
     */
    public void onInputUpdateEvent(net.minecraft.client.player.Input input) {
        Player player = NGTUtilClient.getMinecraft().player;
        if (player == null) {
            return;
        }
        Entity ridingEntity = player.getVehicle();
        if (ridingEntity instanceof jp.ngt.rtm.entity.vehicle.EntityPlane && ((jp.ngt.rtm.entity.vehicle.EntityPlane) ridingEntity).disableUnmount()) {
            input.shiftKeyDown = false;
        }
    }

    public void keyDown() {
        Minecraft mc = NGTUtilClient.getMinecraft();
        Player player = mc.player;
        Entity riding = player.getVehicle();
        boolean inventoryDown = mc.options.keyInventory.isDown();
        try {
            this.keyDown0(mc, player, riding);
        } finally {
            this.inventoryWasDown = inventoryDown;
        }
    }

    private void keyDown0(Minecraft mc, Player player, Entity riding) {

        if (mc.options.keyJump.isDown()) {
        } else if (mc.options.keyShift.isDown()) {
        } else if (KEY_HORN.consumeClick()) {
            if (player.isPassenger()) {
                if (riding instanceof EntityTrainBase) {
                    this.playSound(player, RTMCore.KEY_Horn);
                } else if (riding instanceof jp.ngt.rtm.entity.train.parts.EntityArtillery) {
                    this.sendKeyToServer(RTMCore.KEY_Fire, "");
                }
            }
        } else if (KEY_CHIME.consumeClick()) {
            this.playSound(player, RTMCore.KEY_Chime);
        } else if (mc.options.keyInventory.isDown()) {
            // KaizPatchX behavior (user decision 2026-11-11): the control panel key only works in a train (K: riding
            // instanceof EntityTrainBase; AppleExtended: any EntityVehicleBase)
            if (player.isPassenger() && riding instanceof EntityTrainBase) {
                mc.options.keyInventory.consumeClick();
                if (!this.inventoryWasDown) {
                    this.sendKeyToServer(RTMCore.KEY_ControlPanel, "");
                }
            }
        } else if (KEY_ATS.consumeClick()) {
            this.sendKeyToServer(RTMCore.KEY_ATS, "");
        }

        if (player.isPassenger() && (riding instanceof EntityTrainBase)) {
            EntityTrainBase train = (EntityTrainBase) riding;
            if (KEY_EB.consumeClick()) {
                // port (user decision 2026-12-10): the car's own EB notch (1.12: -8, B8 on a car with 8 service brakes)
                train.syncVehicleState(TrainStateType.Notch, (byte) train.getResourceState().getResourceSet().getConfig().getEmergencyNotch());
                this.playSound(player, RTMCore.KEY_Horn);
                NGTLog.showChatMessage(Component.literal("Push EB"));
            } else if (KEY_CHIME_NEXT.consumeClick()) {
                TrainStateType type = TrainStateType.Announcement;
                ModelSetTrain modelset = train.getResourceState().getResourceSet();
                String[][] sa0 = modelset != null ? ((TrainConfig) modelset.getConfig()).sound_Announcement : null;
                int maxIndex = (sa0 != null && sa0.length > 0) ? sa0.length - 1 : type.max;
                int i0 = train.getVehicleState(type) + 1;
                if (i0 > maxIndex) i0 = 0;
                train.syncVehicleState(type, (byte) i0);
                String chimeName = getChimeName(train, i0);
                NGTLog.showChatMessage(Component.literal("Next Chime: " + chimeName));
            } else if (KEY_CHIME_PREV.consumeClick()) {
                TrainStateType type = TrainStateType.Announcement;
                ModelSetTrain modelset = train.getResourceState().getResourceSet();
                String[][] sa0 = modelset != null ? ((TrainConfig) modelset.getConfig()).sound_Announcement : null;
                int maxIndex = (sa0 != null && sa0.length > 0) ? sa0.length - 1 : type.max;
                int i0 = train.getVehicleState(type) - 1;
                if (i0 < 0) i0 = maxIndex;
                train.syncVehicleState(type, (byte) i0);
                String chimeName = getChimeName(train, i0);
                NGTLog.showChatMessage(Component.literal("Prev Chime: " + chimeName));
            } else if (KEY_ROLE_UP.consumeClick()) {
                TrainStateType type = TrainStateType.Role;
                int current = train.getVehicleState(type);
                int next = current - 1;
                if (next >= type.getMin(train)) {
                    this.playReversalSound(player, train);
                    train.syncVehicleState(type, (byte) next);
                    train.syncVehicleState(TrainStateType.Notch, (byte) train.getResourceState().getResourceSet().getConfig().getEmergencyNotch()); // port: the car's EB (1.12: -8)
                    NGTLog.showChatMessage(Component.literal("Reverser: " + TrainState.getState(type, (byte) next).stateName));
                }
            } else if (KEY_ROLE_DOWN.consumeClick()) {
                TrainStateType type = TrainStateType.Role;
                int current = train.getVehicleState(type);
                int next = current + 1;
                if (next <= type.getMax(train)) {
                    this.playReversalSound(player, train);
                    train.syncVehicleState(type, (byte) next);
                    train.syncVehicleState(TrainStateType.Notch, (byte) train.getResourceState().getResourceSet().getConfig().getEmergencyNotch()); // port: the car's EB (1.12: -8)
                    NGTLog.showChatMessage(Component.literal("Reverser: " + TrainState.getState(type, (byte) next).stateName));
                }
            } else if (KEY_PANTOGRAPH.consumeClick()) {
                // KaizPatchX behavior (user decision 2026-11-11): K RTMKeyHandlerClient.java:216-221
                TrainStateType type = TrainStateType.State_Pantograph;
                int state = train.getTrainStateData(type.id);
                state ^= 0x1;
                train.syncTrainStateData(type.id, (byte) state);
                NGTLog.showChatMessage(Component.literal("Pantograph " + (state == 0 ? "Down" : "Up")));
            } else if (KEY_DEST_PREV.consumeClick()) {
                // KaizPatchX behavior (user decision 2026-11-11): K RTMKeyHandlerClient.java:222-233
                TrainStateType type = TrainStateType.State_Destination;
                ModelSetTrain modelset = train.getResourceState().getResourceSet();
                String[] rollsignNames = modelset != null ? modelset.getConfig().rollsignNames : null;
                if (rollsignNames == null || rollsignNames.length == 0) {
                    return;
                }
                int state = train.getTrainStateData(type.id) - 1;
                if (state < 0) {
                    state = rollsignNames.length - 1;
                }
                train.syncTrainStateData(type.id, (byte) state);
                NGTLog.showChatMessage(Component.literal("Destination : " + rollsignNames[state]));
            } else if (KEY_DEST_NEXT.consumeClick()) {
                // KaizPatchX behavior (user decision 2026-11-11): K RTMKeyHandlerClient.java:234-245
                TrainStateType type = TrainStateType.State_Destination;
                ModelSetTrain modelset = train.getResourceState().getResourceSet();
                String[] rollsignNames = modelset != null ? modelset.getConfig().rollsignNames : null;
                if (rollsignNames == null || rollsignNames.length == 0) {
                    return;
                }
                int state = train.getTrainStateData(type.id) + 1;
                if (state >= rollsignNames.length) {
                    state = 0;
                }
                train.syncTrainStateData(type.id, (byte) state);
                NGTLog.showChatMessage(Component.literal("Destination : " + rollsignNames[state]));
            } else if (mc.options.keyJump.isDown()) {
                // KaizPatchX behavior (user decision 2026-11-11): jump + D / A toggles the right / left doors as seen from
                // the cab (K RTMKeyHandlerClient.java:246-278); opening is refused while the train moves
                byte data = train.getTrainStateData(TrainStateType.State_Door.id);
                boolean trainDir = train.getTrainDirection() == 0;
                boolean cabDir = train.getCabDirection() == 0;
                String side;
                int right = data & 1;
                int left = (data >> 1);
                if (mc.options.keyRight.consumeClick() && mc.options.keyRight.isDown()) {
                    if (cabDir) {
                        left ^= 1;
                    } else {
                        right ^= 1;
                    }
                    side = "Right";
                } else if (mc.options.keyLeft.consumeClick() && mc.options.keyLeft.isDown()) {
                    if (cabDir) {
                        right ^= 1;
                    } else {
                        left ^= 1;
                    }
                    side = "Left";
                } else {
                    return;
                }
                byte newData = (byte) (trainDir ? (left << 1 | right) : (right << 1 | left));
                boolean open = newData > data;
                if (open && train.getSpeed() != 0) {
                    return;
                }
                player.displayClientMessage(Component.literal(side + " door: " + (open ? "open" : "close")), false);

                train.syncTrainStateData(TrainStateType.State_Door.id, newData);
            }
        }
    }

    private void sendKeyToServer(byte keyCode, String sound) {
        Player player = NGTUtilClient.getMinecraft().player;
        RTMCore.NETWORK_WRAPPER.sendToServer(new PacketRTMKey(player, keyCode, sound));
    }

    /**
     * KaizPatchX behavior (user decision 2026-11-11): the reverser plays sound_Reversal (K RTMKeyHandlerClient.java:177,
     * 186). Additive: K falls back to "rtm:train.lever" when the key is absent, AppleExtended plays nothing, so only
     * trains that set sound_Reversal make a sound (1.12 packs keep their silent reverser).
     */
    private void playReversalSound(Player player, EntityTrainBase train) {
        ModelSetTrain modelset = train.getResourceState().getResourceSet();
        String customReversalSound = modelset != null ? modelset.getConfig().sound_Reversal : null;
        if (customReversalSound != null) {
            RTMCore.proxy.playSound(player, customReversalSound, 1.0F, 1.0F);
        }
    }

    private void playSound(Player player, byte key) {
        if (player.isPassenger() && player.getVehicle() instanceof EntityTrainBase) {
            EntityTrainBase train = (EntityTrainBase) player.getVehicle();
            ModelSetTrain modelset = train.getResourceState().getResourceSet();
            if (modelset != null) {
                String sound = "";
                if (key == RTMCore.KEY_Horn) {
                    sound = modelset.getConfig().sound_Horn;
                    jp.ngt.rtm.entity.npc.macro.MacroRecorder.INSTANCE.recHorn(player.level());
                } else if (key == RTMCore.KEY_Chime) {
                    int index = train.getVehicleState(TrainStateType.Announcement);
                    String[][] sa0 = ((TrainConfig) modelset.getConfig()).sound_Announcement;
                    if (sa0 != null && index < sa0.length) {
                        sound = sa0[index][1];
                        jp.ngt.rtm.entity.npc.macro.MacroRecorder.INSTANCE.recChime(player.level(), sa0[index][1]);
                    }
                }

                if (sound != null && !sound.isEmpty()) {
                    this.sendKeyToServer(key, sound);
                }
            }
        }
    }

    private String getChimeName(EntityTrainBase train, int index) {
        ModelSetTrain modelset = train.getResourceState().getResourceSet();
        if (modelset != null) {
            String[][] sa0 = ((TrainConfig) modelset.getConfig()).sound_Announcement;
            if (sa0 != null && index < sa0.length && sa0[index][0] != null) {
                return sa0[index][0];
            }
        }
        return String.valueOf(index);
    }
}
