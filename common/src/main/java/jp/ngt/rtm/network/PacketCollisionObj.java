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

import io.netty.buffer.ByteBuf;
import jp.ngt.ngtlib.math.Vec3;
import jp.ngt.rtm.entity.util.ColFace;
import jp.ngt.rtm.modelpack.ModelPackManager;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.modelset.ModelSetBase;
import jp.ngt.rtm.modelpack.modelset.ResourceSet;
import tw.com.c_trec.rtmr.compat.net.ByteBufUtils;
import tw.com.c_trec.rtmr.compat.net.IMessage;
import tw.com.c_trec.rtmr.compat.net.IMessageHandler;
import tw.com.c_trec.rtmr.compat.net.MessageContext;

/**
 * 当たり判定用面情報をサーバーへ送信<br>
 * ※パーツごと送ると容量オーバー<br>
 *
 */
public class PacketCollisionObj implements IMessage, IMessageHandler<PacketCollisionObj, IMessage> {
    public PacketCollisionObj() {
    }

    private ResourceType type;
    private String modelName;
    private String partsName;
    private ColFace face;
    /**
     * 1:面終了, 2:パーツ終了
     */
    private byte status;

    public PacketCollisionObj(ResourceType type, String model, String parts, ColFace face, byte status) {
        this.type = type;
        this.modelName = model;
        this.partsName = parts;
        this.face = face;
        this.status = status;
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        ByteBufUtils.writeUTF8String(buffer, this.type.name);
        ByteBufUtils.writeUTF8String(buffer, this.modelName);
        ByteBufUtils.writeUTF8String(buffer, this.partsName);
        buffer.writeByte(this.status);

		/*List<ColFace> list = this.parts.faces;
		buffer.writeInt(list.size());
		for(ColFace face : list)
		{
			buffer.writeInt(face.vertices.length);
			for(Vec3 vec : face.vertices)
			{
				buffer.writeFloat((float)vec.getX());
				buffer.writeFloat((float)vec.getY());
				buffer.writeFloat((float)vec.getZ());
			}
			buffer.writeFloat((float)face.normal.getX());
			buffer.writeFloat((float)face.normal.getY());
			buffer.writeFloat((float)face.normal.getZ());
		}*/

        buffer.writeInt(this.face.vertices.length);
        for (Vec3 vec : this.face.vertices) {
            buffer.writeFloat((float) vec.getX());
            buffer.writeFloat((float) vec.getY());
            buffer.writeFloat((float) vec.getZ());
        }
        buffer.writeFloat((float) this.face.normal.getX());
        buffer.writeFloat((float) this.face.normal.getY());
        buffer.writeFloat((float) this.face.normal.getZ());
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        String typeName = ByteBufUtils.readUTF8String(buffer);
        this.type = ModelPackManager.INSTANCE.getType(typeName);
        this.modelName = ByteBufUtils.readUTF8String(buffer);
        this.partsName = ByteBufUtils.readUTF8String(buffer);
        this.status = buffer.readByte();

		/*this.parts = new ColParts(partsName);
		int faceCount = buffer.readInt();
		for(int i = 0; i < faceCount; ++i)
		{
			int vtxCount = buffer.readInt();
			ColFace face = new ColFace();
			face.vertices = new Vec3[vtxCount];
			for(int j = 0; j < vtxCount; ++j)
			{
				float x = buffer.readFloat();
				float y = buffer.readFloat();
				float z = buffer.readFloat();
				face.vertices[j] = new Vec3(x, y, z);
			}
			float x = buffer.readFloat();
			float y = buffer.readFloat();
			float z = buffer.readFloat();
			face.normal = new Vec3(x, y, z);
			face.init();
			this.parts.faces.add(face);
		}*/

        int vtxCount = buffer.readInt();
        // port (security, user decision 2026-11-12): 12 bytes per vertex must follow (plus the normal), so a forged
        // count cannot make the network thread allocate a huge array (or throw NegativeArraySizeException)
        if (vtxCount < 0 || vtxCount > (buffer.readableBytes() - 12) / 12) {
            throw new IllegalArgumentException("PacketCollisionObj: invalid vertex count " + vtxCount);
        }
        this.face = new ColFace();
        this.face.vertices = new Vec3[vtxCount];
        for (int j = 0; j < vtxCount; ++j) {
            float x = buffer.readFloat();
            float y = buffer.readFloat();
            float z = buffer.readFloat();
            this.face.vertices[j] = new Vec3(x, y, z);
        }
        float x = buffer.readFloat();
        float y = buffer.readFloat();
        float z = buffer.readFloat();
        this.face.normal = new Vec3(x, y, z);
        this.face.init();
    }

    @Override
    public IMessage onMessage(PacketCollisionObj message, MessageContext ctx) {
        accept(message, ctx.getServerHandler().player);
        return null;
    }

    private static boolean loggedRejection;

    /**
     * 1.12: every client sends the collision faces of each model set it gets from the server (ModelPackManager#
     * addModelSetName → CollisionObj#syncCollisionObj, one face per packet) and the first complete set is kept
     * (ModelSetBase#syncFinished) — so any client could send made-up faces for any model set first.
     * port (security, user decision 2026-11-12): faces are accepted only for a real (non-dummy)
     * model set and a part listed in its collisionParts (or "-all") — exactly what an honest client sends. The first
     * player's set is kept as in 1.12, but an operator's set replaces a non-operator's (user decision 2026-11-12;
     * ModelSetBase#addColFaceFrom).
     */
    public static boolean accept(PacketCollisionObj message, net.minecraft.world.entity.player.Player sender) {
        ResourceSet set = message.type == null ? null : ModelPackManager.INSTANCE.getResourceSet(message.type, message.modelName);
        boolean op = sender != null && jp.ngt.ngtlib.util.PermissionManager.INSTANCE.isOp(sender);
        boolean ok = sender != null && set instanceof ModelSetBase && !set.isDummy()
                && isCollisionPart(((ModelSetBase<?>) set).getConfig().collisionParts, message.partsName);
        if (!ok) {
            if (!loggedRejection) {
                loggedRejection = true;
                jp.ngt.ngtlib.io.NGTLog.debug("[RTM] Ignored PacketCollisionObj from %s (%s, %s)",
                        sender == null ? null : sender.getName().getString(), message.modelName, message.partsName);
            }
            return false;
        }
        return ((ModelSetBase<?>) set).addColFaceFrom(message.partsName, message.face, message.status, sender.getUUID(), op);
    }

    /** CollisionObj#initFaceList: the parts named in collisionParts, or every part with "-all" first */
    private static boolean isCollisionPart(String[] names, String partsName) {
        if (names == null || names.length == 0 || partsName == null) {
            return false;
        }
        return "-all".equals(names[0]) || java.util.Arrays.asList(names).contains(partsName);
    }
}
