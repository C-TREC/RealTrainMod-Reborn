/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.apple.appleextended.artpe.network;

import io.netty.buffer.ByteBuf;
import jp.apple.appleextended.artpe.ARTPECore;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.compat.net.ByteBufUtils;
import jp.ngt.rtm.compat.net.IMessage;
import jp.ngt.rtm.compat.net.IMessageHandler;
import jp.ngt.rtm.compat.net.MessageContext;
import jp.ngt.rtm.modelpack.ModelPackManager;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.modelset.ModelSetTrain;
import jp.ngt.rtm.modelpack.state.ResourceState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Client -> server: the formation maker's car list; the server gives the player a formation item (artpe:artpe_train) */
@SuppressWarnings({"rawtypes", "unchecked"})
public class PacketFinishEditing implements IMessage {
    private List<String> trainModels;
    private List<Integer> trainDirs;
    private String trainName;

    public PacketFinishEditing() {
    }

    public PacketFinishEditing(List<String> models, List<Integer> dirs, String name) {
        this.trainModels = models;
        this.trainDirs = dirs;
        this.trainName = name;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        int size = buf.readInt();
        this.trainModels = new ArrayList<>();
        this.trainDirs = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            this.trainModels.add(ByteBufUtils.readUTF8String(buf));
            this.trainDirs.add(buf.readInt());
        }
        this.trainName = ByteBufUtils.readUTF8String(buf);
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(this.trainModels.size());
        for (int i = 0; i < this.trainModels.size(); i++) {
            ByteBufUtils.writeUTF8String(buf, this.trainModels.get(i));
            buf.writeInt(this.trainDirs.get(i));
        }
        ByteBufUtils.writeUTF8String(buf, this.trainName != null ? this.trainName : "車両");
    }

    public static class Handler implements IMessageHandler<PacketFinishEditing, IMessage> {
        @Override
        public IMessage onMessage(PacketFinishEditing message, MessageContext ctx) {
            ServerPlayer player = ctx.getServerHandler().player;
            if (player == null) return null;

            // 1.12 getServerWorld().addScheduledTask
            player.server.execute(() -> {
                if (!canFinish(player)) {
                    return;
                }
                try {
                    ItemStack resultStack = new ItemStack(ARTPECore.itemArtpeTrain, 1);
                    CompoundTag rootTag = new CompoundTag();
                    ListTag formationListNBT = new ListTag();
                    List<String> validModels = new ArrayList<>();
                    List<Integer> validDirs = new ArrayList<>();
                    for (int i = 0; i < message.trainModels.size(); i++) {
                        String modelId = message.trainModels.get(i);
                        if (modelId == null || modelId.isEmpty() || "未選択".equals(modelId)) continue;
                        validModels.add(modelId);
                        validDirs.add(message.trainDirs.get(i));
                    }

                    if (validModels.isEmpty()) return;
                    float[] distances = new float[validModels.size()];
                    for (int i = 0; i < validModels.size(); i++) {
                        distances[i] = getTrainDistance(validModels.get(i));
                    }
                    double currentZ = 0.0;

                    for (int i = 0; i < validModels.size(); i++) {
                        if (i > 0) {
                            currentZ += distances[i - 1] + distances[i];
                        }

                        CompoundTag trainTag = new CompoundTag();
                        trainTag.putString("model", validModels.get(i));
                        trainTag.putInt("index", i);
                        trainTag.putInt("dir", validDirs.get(i));
                        trainTag.putFloat("pos_z", (float) -currentZ);
                        trainTag.putFloat("pos_x", 0.0f);
                        trainTag.putFloat("pos_y", 0.0f);
                        trainTag.putFloat("yaw", 0.0f);
                        trainTag.putFloat("pitch", 0.0f);
                        formationListNBT.add(trainTag);
                    }

                    rootTag.put("formations", formationListNBT);
                    ResourceState state = new ResourceState(RTMResource.TRAIN_EC, null);
                    state.setResourceName(validModels.get(0));
                    rootTag.put("State", state.writeToNBT());

                    resultStack.setTag(rootTag);

                    if (message.trainName != null && !message.trainName.isEmpty()) {
                        // 1.12 setStackDisplayName: a plain name (1.20 stores it as a text component)
                        resultStack.setHoverName(Component.literal(message.trainName));
                    }

                    if (!player.getInventory().add(resultStack)) {
                        player.drop(resultStack, false);
                    }
                    player.inventoryMenu.broadcastChanges();

                } catch (Throwable ex) {
                    ex.printStackTrace();
                }
            });
            return null;
        }

        /**
         * 1.12 gave the formation item to any client that sent the packet.
         * port (security, user decision 2026-11-14): only while the sender has a formation editor (train placer) open
         * and its block is within reach (ContainerTrainPlacer itself is always valid, as in 1.12). Public for the
         * server self-test.
         */
        public static boolean canFinish(ServerPlayer player) {
            if (player.containerMenu instanceof jp.apple.appleextended.artpe.gui.ContainerTrainPlacer c && c.tile != null
                    && !c.tile.isRemoved() && jp.ngt.rtm.network.PacketGuard.inReach(player, c.tile.getBlockPos())
                    && player.level().getBlockEntity(c.tile.getBlockPos()) == c.tile) {
                return true;
            }
            jp.ngt.rtm.network.PacketGuard.refuse("ARTPE formation item (no train placer open)", player, player.containerMenu);
            return false;
        }

        private float getTrainDistance(String modelName) {
            ResourceType[] types = {
                    RTMResource.TRAIN_EC, RTMResource.TRAIN_DC,
                    RTMResource.TRAIN_CC, RTMResource.TRAIN_TC,
                    RTMResource.TRAIN_TEST
            };
            for (ResourceType type : types) {
                ModelSetTrain set =
                        (ModelSetTrain) ModelPackManager.INSTANCE.getResourceSet(type, modelName);
                if (set != null && !set.isDummy()) {
                    return set.getConfig().trainDistance;
                }
            }
            return 10.125f;
        }
    }
}
