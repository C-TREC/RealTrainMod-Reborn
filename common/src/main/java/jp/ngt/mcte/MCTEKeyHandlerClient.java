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

package jp.ngt.mcte;

import com.mojang.blaze3d.platform.InputConstants;
import jp.ngt.mcte.editor.EntityEditor;
import jp.ngt.mcte.editor.filter.FilterManager;
import jp.ngt.mcte.network.PacketMCTEKey;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.ngtlib.util.NGTUtilClient;
import tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import dev.architectury.event.events.client.ClientTickEvent;
import dev.architectury.registry.client.keymappings.KeyMappingRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.lwjgl.glfw.GLFW;

/**
 * 1.12 MCTEKeyHandlerClient with Fabric key bindings (same names, category and default keys as 1.12).
 * port: 1.12 handled {@code keyDown} on Forge KeyInputEvent (fired while no GUI is open); here it runs at the client
 * tick start while a player exists, consuming the clicks of its keys (KeyMapping#consumeClick = 1.12 isPressed).
 */
@Environment(EnvType.CLIENT)
public class MCTEKeyHandlerClient {
    private static final String CATG_MCTE = "mcte.key";

    public static final KeyMapping keyEditMenu = new KeyMapping("mcte.editor.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, CATG_MCTE);
    public static final KeyMapping keyEditMode = new KeyMapping("mcte.editor.mode", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_M, CATG_MCTE);
    public static final KeyMapping keyDelete = new KeyMapping("mcte.editor.delete", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_DELETE, CATG_MCTE);
    public static final KeyMapping keyUndo = new KeyMapping("mcte.editor.undo", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, CATG_MCTE);
    public static final KeyMapping keyCut = new KeyMapping("mcte.editor.cut", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, CATG_MCTE);
    public static final KeyMapping keyCopy = new KeyMapping("mcte.editor.copy", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, CATG_MCTE);
    public static final KeyMapping keyPaste = new KeyMapping("mcte.editor.paste", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, CATG_MCTE);
    public static final KeyMapping keyFill = new KeyMapping("mcte.editor.fill", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, CATG_MCTE);
    public static final KeyMapping keyClear = new KeyMapping("mcte.editor.clear", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_N, CATG_MCTE);

    private static final MCTEKeyHandlerClient INSTANCE = new MCTEKeyHandlerClient();

    public static void init() {
        KeyMappingRegistry.register(keyEditMenu);
        KeyMappingRegistry.register(keyEditMode);
        KeyMappingRegistry.register(keyDelete);
        KeyMappingRegistry.register(keyUndo);
        KeyMappingRegistry.register(keyCut);
        KeyMappingRegistry.register(keyCopy);
        KeyMappingRegistry.register(keyPaste);
        KeyMappingRegistry.register(keyFill);
        KeyMappingRegistry.register(keyClear);
    }

    /** 1.12 MinecraftForge.EVENT_BUS.register(new MCTEKeyHandlerClient()) */
    public static void register() {
        ClientTickEvent.CLIENT_PRE.register(mc -> {
            if (mc.player != null && mc.level != null && mc.screen == null) {
                INSTANCE.keyDown();
            }
        });
    }

    public void keyDown() {
        Player player = NGTUtil.getClientPlayer();
        if (keyEditMenu.consumeClick()) {
            if (NGTUtil.isEquippedItem(player, MCTE.painter)) {
                LegacyGuiHandler.openGui(player, MCTE.MODID, MCTE.guiIdPainter, player.level(), 0, 0, 0);
            } else {
                this.sendKeyToServer(MCTE.KEY_EditMenu);
            }
        } else if (keyEditMode.consumeClick()) {
            this.sendKeyToServer(MCTE.KEY_EditMode);
        } else if (keyUndo.consumeClick()) {
            this.sendKeyToServer(MCTE.KEY_Undo);
        } else if (keyClear.consumeClick()) {
            this.sendKeyToServer(MCTE.KEY_Clear);
        } else {
            //エディタがない場合はキーを無効に(競合防止)
            EntityEditor editor = this.getClientEditor(player);
            if (editor != null) {
                if (keyDelete.consumeClick()) {
                    if (FilterManager.INSTANCE.execFilter(player, editor, "Delete")) {
                        NGTLog.sendChatMessage(player, "Delete Blocks");
                    }
                } else if (keyCut.consumeClick()) {
                    if (FilterManager.INSTANCE.execFilter(player, editor, "Cut")) {
                        NGTLog.sendChatMessage(player, "Cut Blocks");
                    }
                } else if (keyCopy.consumeClick()) {
                    if (FilterManager.INSTANCE.execFilter(player, editor, "Copy")) {
                        NGTLog.sendChatMessage(player, "Copy Blocks");
                    }
                } else if (keyPaste.consumeClick()) {
                    if (FilterManager.INSTANCE.execFilter(player, editor, "Paste")) {
                        NGTLog.sendChatMessage(player, "Paste Blocks");
                    }
                } else if (keyFill.consumeClick()) {
                    if (FilterManager.INSTANCE.execFilter(player, editor, "Fill")) {
                        NGTLog.sendChatMessage(player, "Fill Blocks");
                    }
                }
            }
        }
    }

    private void sendKeyToServer(byte keyCode) {
        Player player = NGTUtil.getClientPlayer();
        MCTE.NETWORK_WRAPPER.sendToServer(new PacketMCTEKey(player, keyCode));
    }

    /** port: public for the dev test (1.12 private) */
    public EntityEditor getClientEditor(Player player) {
        for (Entity entity : NGTUtilClient.getMinecraft().level.entitiesForRendering()) {
            if (entity instanceof EntityEditor) {
                EntityEditor editor = (EntityEditor) entity;
                if (player.equals(editor.getPlayer())) {
                    return editor;
                }
            }
        }
        return null;
    }

    public static MCTEKeyHandlerClient getInstance() {
        return INSTANCE;
    }
}
