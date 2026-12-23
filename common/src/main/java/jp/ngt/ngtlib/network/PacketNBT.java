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

package jp.ngt.ngtlib.network;

import com.anatawa12.fixRtm.Deprecation;
import io.netty.buffer.ByteBuf;
import jp.ngt.ngtlib.NGTCore;
import jp.ngt.ngtlib.block.BlockUtil;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import jp.ngt.ngtlib.block.TileEntityCustom;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.Level;
import tw.com.c_trec.rtmr.compat.net.ByteBufUtils;

public class PacketNBT extends PacketCustom {
    private static final byte Type_Entity = 0;
    private static final byte Type_TileEntity = 1;
    private static final byte Type_PlayerItem = 2;
    public CompoundTag nbtData;

    public PacketNBT() {
    }

    private PacketNBT(Entity entity, boolean toClient) {
        super(entity);
        CompoundTag nbt = new CompoundTag();
        entity.saveWithoutId(nbt);
        this.initPacket(entity, nbt, toClient);
    }

    private PacketNBT(BlockEntity tileEntity, CompoundTag nbt, boolean toClient) {
        super(tileEntity);
        this.initPacket(tileEntity, nbt, toClient);
    }

    private PacketNBT(BlockEntity tileEntity, boolean toClient) {
        super(tileEntity);
        CompoundTag nbt = new CompoundTag();
        writeTileEntity(tileEntity, nbt);
        this.initPacket(tileEntity, nbt, toClient);
    }

    private PacketNBT(Player player, ItemStack stack) {
        super(player);
        this.nbtData = new CompoundTag();
        this.nbtData.put("TagData", stack.getTag());
        this.nbtData.putBoolean("ToClient", false);
        this.nbtData.putByte("DataType", Type_PlayerItem);
    }

    private void initPacket(Entity entity, CompoundTag nbt, boolean toClient) {
        this.nbtData = nbt;
        this.nbtData.putBoolean("ToClient", toClient);
        this.nbtData.putByte("DataType", Type_Entity);
    }

    private void initPacket(BlockEntity tileEntity, CompoundTag nbt, boolean toClient) {
        this.nbtData = nbt;
        this.nbtData.putBoolean("ToClient", toClient);
        this.nbtData.putByte("DataType", Type_TileEntity);
    }

    @Override
    public void toBytes(ByteBuf buffer) {
        super.toBytes(buffer);
        ByteBufUtils.writeTag(buffer, this.nbtData);
    }

    @Override
    public void fromBytes(ByteBuf buffer) {
        super.fromBytes(buffer);
        this.nbtData = ByteBufUtils.readTag(buffer);
    }

    /** Item tag keys that change what any item does in vanilla (attack / mining / placing); kept from the server's stack. */
    private static final String[] PROTECTED_ITEM_KEYS = {"Enchantments", "StoredEnchantments", "AttributeModifiers",
            "BlockEntityTag", "EntityTag", "Unbreakable", "CanDestroy", "CanPlaceOn", "Damage"};

    /**
     * Server side of a client-to-server PacketNBT. 1.12 applied it to any entity (players included: their inventory),
     * any block entity (chests included) and the held item of any player, from any distance, i.e. a forged packet
     * could create items or move entities anywhere.
     * only what the screens that send it edit:
     * <ul>
     * <li>entity: GuiSalesperson (the menu of an NPC within reach; only its "menu" is applied, the inventory and
     * position stay the server's)</li>
     * <li>block entity: the offset screens (TileEntityPlaceable, crowbar) and GuiMovingMachine, within reach</li>
     * <li>held item: the sender's own selected item, if it is one of the items whose screens send it (model items,
     * paint tool, decoration, MCTE painter / miniature); enchantment / attribute / placement tags stay the server's</li>
     * </ul>
     */
    boolean onServerPacket(ServerPlayer sender) {
        Level world = sender.level();
        byte type = this.nbtData.getByte("DataType");
        if (type == Type_Entity) {
            Entity entity = this.getEntity(world);
            if (!(entity instanceof jp.ngt.rtm.entity.npc.EntityNPC npc) || !tw.com.c_trec.rtmr.network.PacketGuard.inReach(sender, entity)) {
                tw.com.c_trec.rtmr.network.PacketGuard.refuse("entity NBT (not an NPC within reach)", sender, entity);
                return false;
            }
            // the menu (items and prices the NPC trades) is its owner's; every player's screen sends it when closed,
            // unchanged unless the owner edited it (by UUID: isOwnedBy looks the owner up among the players of the
            // level)
            if (!sender.getUUID().equals(npc.getOwnerUUID())) {
                tw.com.c_trec.rtmr.network.PacketGuard.refuse("NPC menu (not the owner)", sender, entity);
                return false;
            }
            npc.setMenu(this.nbtData.getString("menu"));
            return true;
        } else if (type == Type_TileEntity) {
            net.minecraft.core.BlockPos pos = this.getTargetPos();
            BlockEntity tile = tw.com.c_trec.rtmr.network.PacketGuard.canSee(sender, pos) ? world.getBlockEntity(pos) : null;
            boolean ok;
            if (tile instanceof jp.ngt.rtm.block.tileentity.TileEntityMovingMachine machine) {
                ok = tw.com.c_trec.rtmr.network.PacketGuard.inReach(sender, machine);
            } else {
                ok = tile instanceof jp.ngt.ngtlib.block.TileEntityPlaceable && tw.com.c_trec.rtmr.network.PacketGuard.inReach(sender, pos);
            }
            if (!ok) {
                tw.com.c_trec.rtmr.network.PacketGuard.refuse("block entity NBT (not an offset / moving machine block within reach)", sender, pos);
                return false;
            }
            return this.onGetPacket(world);
        } else if (type == Type_PlayerItem) {
            if (this.getTargetEntityId() != sender.getId()) {
                tw.com.c_trec.rtmr.network.PacketGuard.refuse("item NBT for another player", sender, this.getTargetEntityId());
                return false;
            }
            ItemStack stack = sender.getInventory().getSelected();
            net.minecraft.world.item.Item item = stack.getItem();
            if (!stack.isEmpty() && !(item instanceof jp.ngt.rtm.item.ItemWithModel || item instanceof jp.ngt.rtm.item.ItemPaintTool
                    || item instanceof jp.ngt.rtm.item.ItemDecoration || item instanceof jp.ngt.mcte.item.ItemPainter
                    || item instanceof jp.ngt.mcte.item.ItemMiniature)) {
                tw.com.c_trec.rtmr.network.PacketGuard.refuse("item NBT (not an item with a settings screen)", sender, item);
                return false;
            }
            CompoundTag data = this.nbtData.getCompound("TagData");
            CompoundTag old = stack.getTag();
            for (String key : PROTECTED_ITEM_KEYS) {
                data.remove(key);
                if (old != null && old.contains(key)) {
                    data.put(key, old.get(key).copy());
                }
            }
            this.nbtData.put("TagData", data);
            if (stack.isEmpty()) {
                return true; // (1.12: setTagCompound on the empty stack was a no-op)
            }
            stack.setTag(data);
            this.updateCurrentItem(sender);
            return true;
        }
        return false;
    }

    protected boolean onGetPacket(Level world) {
        if (world == null) {
            return false;
        }

        byte type = this.nbtData.getByte("DataType");
        if (type == Type_Entity) {
            Entity entity = this.getEntity(world);
            if (entity == null) {
            } else {
                entity.load(this.nbtData);
                return true;
            }
        } else if (type == Type_TileEntity) {
            BlockEntity tileEntity = this.getTileEntity(world);
            if (tileEntity == null) {
            } else {
                tileEntity.load(this.nbtData);
                if (!world.isClientSide) {
                    tileEntity.setChanged();
                    BlockUtil.markBlockForUpdate(tileEntity.getLevel(), tileEntity.getBlockPos());
                }
                return true;
            }
        } else if (type == Type_PlayerItem) {
            Entity entity = this.getEntity(world);
            if (entity instanceof Player) {
                ItemStack stack = ((Player) entity).getInventory().getSelected();
                if (stack.isEmpty()) {
                    return true; // 1.12.2 got ItemStack.EMPTY (non-null) and setTagCompound on it was a no-op
                } else {
                    int index = ((Player) entity).getInventory().selected;
                    CompoundTag data = this.nbtData.getCompound("TagData");
                    stack.setTag(data);
                    if (entity instanceof ServerPlayer) {
                        this.updateCurrentItem((ServerPlayer) entity);
                    }
                    return true;
                }
            }
        }
        return false;
    }

    private void updateCurrentItem(ServerPlayer player) {
        int slot = player.inventoryMenu.findSlot(player.getInventory(), player.getInventory().selected).orElse(-1);
        if (slot >= 0) {
            player.connection.send(new ClientboundContainerSetSlotPacket(player.inventoryMenu.containerId, player.inventoryMenu.incrementStateId(), slot, player.getInventory().getSelected()));
        }
    }

    /** 1.12 TileEntity#writeToNBT; RTM tile entities keep their 1.12 writer */
    private static void writeTileEntity(BlockEntity tileEntity, CompoundTag nbt) {
        if (tileEntity instanceof TileEntityCustom) {
            ((TileEntityCustom) tileEntity).writeToNBT(nbt);
        } else {
            nbt.merge(tileEntity.saveWithFullMetadata());
        }
    }

    public static void sendToServer(Entity entity) {
        NGTCore.NETWORK_WRAPPER.sendToServer(new PacketNBT(entity, false));
    }

    public static void sendToServer(Player player, ItemStack item) {
        NGTCore.NETWORK_WRAPPER.sendToServer(new PacketNBT(player, item));
    }

    public static void sendToServer(BlockEntity entity) {
        NGTCore.NETWORK_WRAPPER.sendToServer(new PacketNBT(entity, false));
    }

    public static void sendToServer(BlockEntity entity, CompoundTag nbt) {
        NGTCore.NETWORK_WRAPPER.sendToServer(new PacketNBT(entity, nbt, false));
    }

    public static void sendToClient(final Entity entity) {
        NGTCore.NETWORK_WRAPPER.sendToAll(new PacketNBT(entity, true));
    }

    public static void sendToClient(Entity entity, ServerPlayer player) {
        NGTCore.NETWORK_WRAPPER.sendTo(new PacketNBT(entity, true), player);
    }

    @Deprecated
    public static void sendToClient(final BlockEntity entity) {
        Deprecation.found("PacketNBT#sendToClient");
        NGTCore.NETWORK_WRAPPER.sendToAll(new PacketNBT(entity, true));
    }
}
