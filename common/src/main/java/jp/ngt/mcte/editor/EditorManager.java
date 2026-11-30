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

package jp.ngt.mcte.editor;

import jp.ngt.mcte.MCTE;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.util.PermissionManager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;

public class EditorManager {
    public static final EditorManager INSTANCE = new EditorManager();

    /**
     * [PlayerName, Editor]
     */
    private Map<String, Editor> editorMap = new HashMap<String, Editor>();

    private EditorManager() {
    }

    /** 1.12 EntityPlayer#getName (the profile name) */
    public static String getName(Player player) {
        return player.getGameProfile().getName();
    }

    /** 1.12 World#getPlayerEntityByName */
    public static Player getPlayerEntityByName(Level world, String name) {
        for (Player player : world.players()) {
            if (name.equals(getName(player))) {
                return player;
            }
        }
        return null;
    }

    public void add(String playerName, Editor editor) {
        this.editorMap.put(playerName, editor);
    }

    public void remove(EntityEditor entity) {
        String key = "";
        for (Entry<String, Editor> entry : this.editorMap.entrySet()) {
            if (entry.getValue().getEntity().equals(entity)) {
                key = entry.getKey();
                break;
            }
        }

        if (!key.isEmpty()) {
            this.editorMap.remove(key);
        }
    }

    public void removeAll() {
        NGTLog.sendChatMessageToAll("Clear %s Editors", this.editorMap.size());
        for (Entry<String, Editor> entry : this.editorMap.entrySet()) {
            entry.getValue().getEntity().setDead();
        }
        this.editorMap.clear();
    }

    public boolean canPlayerUseEditor(Player par1) {
        //return playerMP.canCommandSenderUseCommand(MCTE.editorPermissionLevel, "");
        return PermissionManager.INSTANCE.hasPermission(par1, MCTE.USE_EDITOR);
    }

    public Editor getEditor(Player par1) {
        return this.getEditor(getName(par1));
    }

    public Editor getEditor(String par1) {
        for (Entry<String, Editor> entry : this.editorMap.entrySet()) {
            if (entry.getKey().equals(par1)) {
                return entry.getValue();
            }
        }
        return null;
    }
}