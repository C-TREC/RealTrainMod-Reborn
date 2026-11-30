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

package jp.ngt.mcte.network;

import io.netty.buffer.ByteBuf;
import jp.ngt.mcte.editor.filter.FilterManager;
import jp.ngt.ngtlib.event.TickProcessQueue;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import tw.com.c_trec.rtmr.compat.net.ByteBufUtils;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;
import net.fabricmc.api.EnvType;

public class PacketFilter implements IMessage, IMessageHandler<PacketFilter, IMessage> {
    private String playerName;
    private String filterName;
    private String cfgData;
    private String script;

    public PacketFilter() {
    }

    public PacketFilter(Player player, String name, String data, String script) {
        this.playerName = jp.ngt.mcte.editor.EditorManager.getName(player);
        this.filterName = name;
        this.cfgData = data;
        this.script = script;
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        ByteBufUtils.writeUTF8String(buffer, this.playerName);
        ByteBufUtils.writeUTF8String(buffer, this.filterName);
        ByteBufUtils.writeUTF8String(buffer, this.cfgData);
        ByteBufUtils.writeUTF8String(buffer, this.script);
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        this.playerName = ByteBufUtils.readUTF8String(buffer);
        this.filterName = ByteBufUtils.readUTF8String(buffer);
        this.cfgData = ByteBufUtils.readUTF8String(buffer);
        this.script = ByteBufUtils.readUTF8String(buffer);
    }

    @Override
    public IMessage onMessage(PacketFilter message, MessageContext ctx) {
        Player player = ctx.getServerHandler().player;
        TickProcessQueue.getInstance(EnvType.SERVER).add((world) -> {
            accept(message, player);
            return true;
        });
        return null;
    }

    /**
     * 1.12 looked the player up by the name in the packet and built the filter before looking for an editor: an
     * unknown filter name compiles and runs the script in the packet (EditFilterCustom), so any client could run
     * JavaScript on the server.
     * port (security, user decision 2026-11-14): only for the sender itself, which must be allowed to use the editor
     * (MCTE useEditor, as ItemEditor) and have an editor. Public for the server self-test.
     */
    public static boolean accept(PacketFilter message, Player player) {
        if (player == null || !jp.ngt.mcte.editor.EditorManager.getName(player).equals(message.playerName)
                || jp.ngt.mcte.editor.EditorManager.INSTANCE.getEditor(player) == null
                || !jp.ngt.ngtlib.util.PermissionManager.INSTANCE.hasPermissionInternal(player, jp.ngt.mcte.MCTE.USE_EDITOR)) {
            if (player != null) {
                tw.com.c_trec.rtmr.network.PacketGuard.refuse("MCTE filter (no editor / permission, or another player)", player, message.filterName);
            }
            return false;
        }
        FilterManager.INSTANCE.execFilter(player, message.filterName, message.cfgData, message.script);
        return true;
    }
}