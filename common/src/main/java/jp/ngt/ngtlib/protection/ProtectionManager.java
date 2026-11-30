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

package jp.ngt.ngtlib.protection;

import com.anatawa12.fixRtm.asm.config.MainConfig;
import jp.ngt.ngtlib.NGTCore;
import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.network.PacketProtection;
import jp.ngt.rtm.RTMItem;
import jp.ngt.rtm.rail.TileEntityLargeRailBase;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Iterator;
import java.util.Map;
import java.util.Map.Entry;
import java.util.UUID;

public class ProtectionManager {
    public static final ProtectionManager INSTANCE = new ProtectionManager();

    public static final String DATA_NAME = "ProtectedObjects";
    public static final String KEY_ID = "ID";
    public static final String KEY_UNBREAKABLE = "Unbreakable";
    public static final String KEY_UNEDITABLE = "Uneditable";

    private ProtectionData lockObjs;

    private ProtectionManager() {
    }

    public ProtectionData getLockObj() {
        if (this.lockObjs == null) {
            this.lockObjs = new ProtectionData(DATA_NAME);
        }
        return this.lockObjs;
    }

    public boolean leftClickBlock(Player player, int x, int y, int z) {
        Object target = this.getTarget(player.level(), x, y, z);
        return this.getLockState(player, target, KEY_UNBREAKABLE);
    }

    public boolean rightClickBlock(Player player, int x, int y, int z) {
        Object target = this.getTarget(player.level(), x, y, z);
        return this.rightClickObject(player, target);
    }

    public boolean leftClickEntity(Player player, Entity entity) {
        Object target = this.getTarget(entity);
        return this.getLockState(player, target, KEY_UNBREAKABLE);
    }

    public boolean rightClickEntity(Player player, Entity entity) {
        Object target = this.getTarget(entity);
        return this.rightClickObject(player, target);
    }

    public boolean rightClickObject(Player player, Object target) {
        CompoundTag nbt = this.getKeyNBT(player);
        if (MainConfig.allowPlacingVehiclesOnProtectedRail && target instanceof TileEntityLargeRailBase && tw.com.c_trec.rtmr.item.flattening.ItemFlattening.isFamily(player.getInventory().getSelected(), RTMItem.itemtrain))
            return false;
        if (nbt != null) {
            return this.useKey(player, nbt, target);
        } else {
            return this.getLockState(player, target, KEY_UNEDITABLE);
        }
    }

    private boolean useKey(Player player, CompoundTag keyNBT, Object target) {
        if (player.level().isClientSide) {
            return true;
        }

        String name = this.getObjectName(target);
        String id2 = keyNBT.getString(KEY_ID);
        if (this.getLockObj().hasObject(name)) {
            CompoundTag nbt = this.getLockObj().getObject(name);
            String id1 = nbt.getString(KEY_ID);
            if (id1.equals(id2)) {
                boolean flag = (target instanceof Lockable) ? ((Lockable) target).unlock(player, id2) : true;
                if (flag) {
                    this.unlockObject(player, name);
                    return true;
                }
            } else {
                NGTLog.sendChatMessage(player, "Invalid key.");
            }
        } else {
            int lockType = 0;

            if (target instanceof Lockable) {
                Lockable lockable = (Lockable) target;
                lockType = lockable.lock(player, id2) ? lockable.getProhibitedAction() : 0;
            } else {
                lockType = 3;
            }

            if (lockType > 0) {
                this.lockObject(player, name, id2, lockType);
                return true;
            } else {
                NGTLog.sendChatMessage(player, "Unable to lock this object.");
            }
        }
        return false;
    }

    /**
     * port (security, user decision 2026-11-12): whether the block (or its block entity) at x, y, z is locked against
     * editing (the state a right click is refused with), without a chat message; for packets that edit it remotely.
     */
    public boolean isUneditable(Level world, int x, int y, int z) {
        String name = this.getObjectName(this.getTarget(world, x, y, z));
        return name != null && this.getLockObj().hasObject(name) && this.getLockObj().getObject(name).getBoolean(KEY_UNEDITABLE);
    }

    private boolean getLockState(Player player, Object target, String state) {
        String name = this.getObjectName(target);
        if (this.getLockObj().hasObject(name)) {
            CompoundTag nbt = this.getLockObj().getObject(name);
            if (nbt.getBoolean(state)) {
                NGTLog.sendChatMessage(player, "This object is locked. -> %s", name);
                return true;
            }
        }
        return false;
    }

    private Object getTarget(Level world, int x, int y, int z) {
        Block block = BlockUtil.getBlock(world, x, y, z);
        BlockEntity tileEntity = BlockUtil.getTileEntity(world, x, y, z);
        Object target = (tileEntity != null) ? tileEntity : block;
        if (target instanceof Lockable) {
            target = ((Lockable) target).getTarget(world, x, y, z);
        }

        if (target instanceof Block) {
            target = new int[]{x, y, z};
        }

        return target;
    }

    private Object getTarget(Entity entity) {
        Object target = entity;
        if (entity instanceof Lockable) {
            target = ((Lockable) entity).getTarget(entity.level(), 0, -1, 0);
        }
        return target;
    }

    private String getObjectName(Object object) {
        if (object instanceof int[]) {
            int[] pos = (int[]) object;
            return String.format("Block:%d,%d,%d", pos[0], pos[1], pos[2]);
        } else if (object instanceof BlockEntity) {
            BlockEntity tileEntity = (BlockEntity) object;
            // 1.12 "TileEntity:" + BlockPos#toString (Vec3i, MoreObjects.toStringHelper); spelled out so the saved
            // names do not depend on the 1.20 toString
            BlockPos pos = tileEntity.getBlockPos();
            return String.format("TileEntity:BlockPos{x=%d, y=%d, z=%d}", pos.getX(), pos.getY(), pos.getZ());
        } else if (object instanceof Entity) {
            Entity entity = (Entity) object;
            UUID uuid = entity.getUUID();
            return String.format("Entity:%s", uuid.toString());
        }

        return null;
    }

    private CompoundTag getKeyNBT(Player player) {
        ItemStack stack = player.getInventory().getSelected();
        if (stack != null && stack.getItem() == NGTCore.protection_key) {
            if (stack.hasTag()) {
                return stack.getTag();
            }
        }
        return null;
    }

    private void lockObject(Player player, String name, String id, int lockType) {
        CompoundTag nbt = new CompoundTag();
        nbt.putString(KEY_ID, id);
        nbt.putBoolean(KEY_UNBREAKABLE, (lockType & 1) != 0);
        nbt.putBoolean(KEY_UNEDITABLE, (lockType & 2) != 0);
        this.getLockObj().setObject(name, nbt);
        NGTCore.NETWORK_WRAPPER.sendToAll(new PacketProtection(name, nbt));
        NGTLog.sendChatMessage(player, "Object locked. -> %s", name);
    }

    private void unlockObject(Player player, String name) {
        this.getLockObj().removeObject(name);
        NGTCore.NETWORK_WRAPPER.sendToAll(new PacketProtection(name, new CompoundTag()));
        NGTLog.sendChatMessage(player, "Object unlocked. -> %s", name);
    }

    public void loadData(Level world) {
        // 1.12: WorldServer of DimensionType.OVERWORLD; World#loadData, else new + World#setData
        if (world instanceof ServerLevel && world.dimension() == Level.OVERWORLD) {
            this.lockObjs = tw.com.c_trec.rtmr.ngtlib.world.SavedDataFactory.computeIfAbsent(((ServerLevel) world).getDataStorage(), ProtectionData.factory(DATA_NAME), DATA_NAME);
        }
    }

    public void sendDataToClient() {
        Map<String, CompoundTag> map = this.getLockObj().getDatas();

        Iterator iterator = map.entrySet().iterator();
        while (iterator.hasNext()) {
            Entry<String, CompoundTag> entry = (Entry<String, CompoundTag>) iterator.next();
            NGTCore.NETWORK_WRAPPER.sendToAll(new PacketProtection(entry.getKey(), entry.getValue()));
        }
    }

    public void receivePacket(String name, CompoundTag data) {
        if (data.contains(KEY_ID)) {
            this.getLockObj().setObject(name, data);
        } else {
            this.getLockObj().removeObject(name);
        }
    }
}
