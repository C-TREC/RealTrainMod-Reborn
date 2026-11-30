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

package jp.ngt.rtm.network;

import tw.com.c_trec.rtmr.network.PacketGuard;

import com.anatawa12.fixRtm.ThreadUtil;
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.RTMItem;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;
import jp.ngt.rtm.modelpack.IResourceSelector;
import jp.ngt.rtm.modelpack.init.ModelPackUploadThread;
import jp.ngt.rtm.modelpack.state.DataMap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public class PacketNoticeHandlerServer implements IMessageHandler<PacketNotice, IMessage> {
    @Override
    public IMessage onMessage(PacketNotice message, MessageContext ctx) {
        Player player = ctx.getServerHandler().player;
        if (message.notice != null && message.notice.startsWith("vendor") && player.getServer() != null) {
            // port (security, user decision 2026-11-14): the vendor check looks at the open container, so run in order
            // with the vanilla packets (a container close sent right after the button is processed after this)
            player.getServer().execute(() -> doMessage(message, player));
        } else {
            ThreadUtil.runOnServerThread(() -> doMessage(message, player));
        }
        return null;
    }

    /**
     * port (security, user decision 2026-11-14): every notice that names a block / entity checks that the sender can
     * see it ({@link PacketGuard}); "vendor" and "StartCrafting" need the matching container open. Public for the
     * server self-test (-PrtmSectest).
     */
    public void doMessage(PacketNotice message, Player player) {
        Level world = player.level();
        String msg = message.notice;

        if ((message.type & 1) == PacketNotice.Side_SERVER) {
            if (msg.equals("isConnected")) {
                RTMCore.NETWORK_WRAPPER.sendToAll(new PacketNotice(PacketNotice.Side_CLIENT, "setConnected"));
            } else if (msg.equals("requestSync")) {
                Entity entity = message.getEntity(world);
                if (entity instanceof IResourceSelector) {
                    ((IResourceSelector) entity).updateResourceState();
                }
            } else if (msg.equals(tw.com.c_trec.rtmr.compat.pack.RtmPackManager.REQUEST_MODEL_SETS)) {
                // port (pack manager): a joined client reloaded its packs; rate-limited per player
                net.minecraft.server.MinecraftServer server = player.getServer();
                if (server != null && player instanceof net.minecraft.server.level.ServerPlayer sp
                        && tw.com.c_trec.rtmr.compat.pack.RtmPackManager.sendsModelLists(server)
                        && !server.isSingleplayerOwner(sp.getGameProfile())
                        && tw.com.c_trec.rtmr.compat.pack.RtmPackManager.acceptListRequest(sp.getUUID(), System.currentTimeMillis())) {
                    jp.ngt.rtm.modelpack.ModelPackManager.INSTANCE.sendModelSetsToClient(sp);
                }
            } else if (msg.startsWith("getModelPack")) {
                // port (security, user decision 2026-11-12): per-player rate limit (ModelPackUploadThread#acceptRequest)
                if (ModelPackUploadThread.acceptRequest(player.getUUID(), System.currentTimeMillis())) {
                    RTMCore.NETWORK_WRAPPER.sendToAll(new PacketNotice(PacketNotice.Side_CLIENT, "setConnected"));
                    ModelPackUploadThread.startThread(player.getUUID());
                }
            } else if (msg.startsWith("StartCrafting")) {
                // port (security, user decision 2026-11-14): only the work bench whose container the sender has open
                // (1.12 cast player.openContainer unchecked: a forged packet threw / crafted at any loaded bench)
                if (!(player.containerMenu instanceof jp.ngt.rtm.gui.ContainerRTMWorkBench container) || !container.stillValid(player)) {
                    PacketGuard.refuse("StartCrafting (no work bench open)", player, message.getTargetPos());
                    return;
                }
                net.minecraft.world.level.block.entity.BlockEntity tile = PacketGuard.tileAt(world, message.getTargetPos());
                if (tile instanceof jp.ngt.rtm.block.tileentity.TileEntityTrainWorkBench && tile == container.getWorkBench()) {
                    ((jp.ngt.rtm.block.tileentity.TileEntityTrainWorkBench) tile).startCrafting(player, false);
                } else {
                    PacketGuard.refuse("StartCrafting (not the open work bench)", player, message.getTargetPos());
                }
            } else if (msg.startsWith("setTrainTab")) {
                String[] sa = msg.split(",");
                int tabIndex = Integer.valueOf(sa[1]);
                Entity entity = message.getEntity(world);
                // port (security, user decision 2026-11-14): the sender's own panel (the GUI sends its own player)
                if (entity == player) {
                    net.minecraft.world.inventory.AbstractContainerMenu container = ((Player) entity).containerMenu;
                    if (container instanceof jp.ngt.rtm.gui.ContainerTrainControlPanel) {
                        ((jp.ngt.rtm.gui.ContainerTrainControlPanel) container).setCurrentTab(tabIndex);
                    }
                }
            } else if (msg.startsWith("workbench")) {
                String[] sa = msg.split(",");
                String name = sa[1];
                float h = Float.valueOf(sa[2]);

                if (player.containerMenu instanceof jp.ngt.rtm.gui.ContainerRTMWorkBench) {
                    ((jp.ngt.rtm.gui.ContainerRTMWorkBench) player.containerMenu).setRailProp(name, h);
                }
            } else if (msg.startsWith("TMacro")) {
                Entity entity = message.getEntity(world);
                // port (security, user decision 2026-11-14): GuiMotorman is opened by right-clicking the motorman
                if (entity instanceof jp.ngt.rtm.entity.npc.EntityMotorman && !PacketGuard.inReach(player, entity)) {
                    PacketGuard.refuse("TMacro (motorman out of reach)", player, entity);
                } else if (entity instanceof jp.ngt.rtm.entity.npc.EntityMotorman) {
                    String s2 = msg.replace("TMacro" + jp.ngt.rtm.entity.npc.macro.TrainCommand.SEPARATOR, "");
                    String[] sa = s2.split(jp.ngt.rtm.entity.npc.macro.TrainCommand.SEPARATOR);
                    ((jp.ngt.rtm.entity.npc.EntityMotorman) entity).setMacro(sa);
                }
            } else if (msg.startsWith("decoration")) {
                // (the model name is checked in DecorationStore#registerModel(String, Level): it is a file name)
                String json = msg.replace("decoration:", "");
                jp.ngt.rtm.block.decoration.DecorationStore.INSTANCE.registerModel(json, world);
            } else if (msg.startsWith("DM")) {
                // port (security, user decision 2026-11-14): only an entity / block the sender can see (DataMap#canReceive)
                DataMap.receivePacket(msg, message, world, false, player);
            } else if (msg.startsWith("vendor")) {
                // port (security, user decision 2026-11-14): AppleExtended's vendor buttons drop a ticket for free; only
                // while the sender has a ticket vendor open (block still there, within 8 blocks: ContainerTicketVendor)
                if (!(player.containerMenu instanceof jp.ngt.rtm.gui.vendor.ContainerTicketVendor) || !player.containerMenu.stillValid(player)) {
                    PacketGuard.refuse("vendor ticket (no ticket vendor open)", player, msg);
                    return;
                }
                String[] parts = msg.split(":");
                String type = parts.length > 1 ? parts[1] : "";
                ItemStack stack;
                if (type.equals("ticketbook")) {
                    stack = ItemUtil.create(RTMItem.ticketBook, 1, 11);
                } else {
                    stack = ItemUtil.create(RTMItem.ticket, 1, 1);
                }
                player.drop(stack, false);
            } else if (msg.startsWith("notch")) {
                Entity entity = message.getEntity(world);
                // port (security, user decision 2026-11-14): only a train the sender can see
                if (entity instanceof jp.ngt.rtm.entity.train.EntityTrainBase && !PacketGuard.canSee(player, entity)) {
                    PacketGuard.refuse("notch (train not visible)", player, entity);
                } else if (entity instanceof jp.ngt.rtm.entity.train.EntityTrainBase) {
                    int notchInc = Integer.valueOf(msg.split(":")[1]);
                    ((jp.ngt.rtm.entity.train.EntityTrainBase) entity).addNotch(player, notchInc);
                }
            } else if (msg.startsWith("speaker")) {
                // port (security, user decision 2026-11-14): "speaker,<1..64>,<sound>" only (an out-of-range id threw)
                String[] sa = msg.split(",");
                int id = sa.length == 3 ? parseInt(sa[1]) : 0;
                if (id < 1 || id > jp.ngt.rtm.sound.SpeakerSounds.MAX_SOUND_ID) {
                    PacketGuard.refuse("speaker (bad id)", player, msg);
                    return;
                }
                jp.ngt.rtm.sound.SpeakerSounds.getInstance(true).onGetPacket(msg, true);
            }
        }
    }

    private static int parseInt(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
