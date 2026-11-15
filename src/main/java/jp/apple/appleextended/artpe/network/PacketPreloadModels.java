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
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.compat.net.ByteBufUtils;
import jp.ngt.rtm.compat.net.IMessage;
import jp.ngt.rtm.compat.net.IMessageHandler;
import jp.ngt.rtm.compat.net.MessageContext;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.state.ResourceState;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;

/**
 * Server -> client: build the model sets of these trains on the client. Registered on clients only (1.12 the same);
 * nothing in AppleExtended sends it.
 */
@SuppressWarnings({"rawtypes"})
public class PacketPreloadModels implements IMessage {
    private List<String> models;

    public PacketPreloadModels() {
    }

    public PacketPreloadModels(List<String> models) {
        this.models = models;
    }

    @Override
    public void fromBytes(ByteBuf buf) {
        int size = buf.readInt();
        this.models = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            this.models.add(ByteBufUtils.readUTF8String(buf));
        }
    }

    @Override
    public void toBytes(ByteBuf buf) {
        buf.writeInt(this.models != null ? this.models.size() : 0);
        if (this.models != null) {
            for (String s : this.models) {
                ByteBufUtils.writeUTF8String(buf, s != null ? s : "");
            }
        }
    }

    /** registered on clients only (ARTPECore#preInit), so the client classes it uses are never loaded on servers */
    public static class Handler implements IMessageHandler<PacketPreloadModels, IMessage> {
        private static ResourceType getTrainResourceType(String modelName) {
            if (modelName == null || modelName.isEmpty()) {
                return RTMResource.TRAIN_EC;
            }
            String lowerModelName = modelName.toLowerCase();
            if (lowerModelName.contains("ec_") || lowerModelName.matches(".*\\bec\\b.*")) {
                return RTMResource.TRAIN_EC;
            } else if (lowerModelName.contains("dc_") || lowerModelName.matches(".*\\bdc\\b.*")) {
                return RTMResource.TRAIN_DC;
            } else if (lowerModelName.contains("cc_") || lowerModelName.matches(".*\\bcc\\b.*")) {
                return RTMResource.TRAIN_CC;
            } else if (lowerModelName.contains("tc_") || lowerModelName.matches(".*\\btc\\b.*")) {
                return RTMResource.TRAIN_TC;
            } else if (lowerModelName.contains("test") || lowerModelName.matches(".*\\btest\\b.*")) {
                return RTMResource.TRAIN_TEST;
            }
            return RTMResource.TRAIN_EC;
        }

        @Override
        public IMessage onMessage(PacketPreloadModels message, MessageContext ctx) {
            Minecraft.getInstance().execute(() -> {
                if (message.models == null)
                    return;

                for (String name : message.models) {
                    if (name == null || name.isEmpty() || name.equals("未選択"))
                        continue;

                    ResourceType trainResourceType = getTrainResourceType(name);

                    try {
                        ResourceState rs = new ResourceState(
                                trainResourceType, null);
                        rs.setResourceName(name);
                        rs.getResourceSet();
                        System.out.println("[ARTPE] Client: Preloaded model: " + name);
                    } catch (Throwable e) {
                        System.out.println("[ARTPE] Client: Preload failed for model: " + name + ": " + e.getMessage());
                    }
                }
            });
            return null;
        }
    }
}
