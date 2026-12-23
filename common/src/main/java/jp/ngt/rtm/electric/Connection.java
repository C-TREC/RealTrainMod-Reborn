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

package jp.ngt.rtm.electric;

import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.modelpack.modelset.ModelSetWire;
import jp.ngt.rtm.modelpack.state.ResourceState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

public class Connection {
    private final ResourceState<ModelSetWire> state = new ResourceState<>(RTMResource.WIRE, null);
    public boolean isRoot;
    public ConnectionType type;
    public int x;
    public int y;
    public int z;

    private Object connectedObject;

    public Connection() {
    }

    public Connection(boolean b, int x2, int y2, int z2, ConnectionType type2, ResourceState par6) {
        this();
        this.isRoot = b;
        this.x = x2;
        this.y = y2;
        this.z = z2;
        this.type = type2;
        if (par6 != null) {
            this.state.readFromNBT(par6.writeToNBT());
        }
    }

    public static List<Connection> readListFromNBT(CompoundTag nbt) {
        List<Connection> list = new ArrayList<Connection>();
        ListTag tagList = nbt.getList("connections", 10);
        for (int i = 0; i < tagList.size(); ++i) {
            CompoundTag nbt0 = tagList.getCompound(i);
            Connection connection = new Connection();
            connection.readFromNBT(nbt0);
            list.add(connection);
        }
        return list;
    }

    public void readFromNBT(CompoundTag nbt) {
        this.state.readFromNBT(nbt.getCompound("State"));
        this.isRoot = nbt.getBoolean("IsRoot");
        if (!nbt.contains("IsRoot"))//v34互換
        {
            this.isRoot = true;
        }
        this.x = nbt.getInt("x");
        this.y = nbt.getInt("y");
        this.z = nbt.getInt("z");

        int typeId = nbt.getInt("type");
        if (this.state.version <= 0) {
            String name = nbt.getString("ModelName");
            if (name.isEmpty()) {
                //v34互換
                switch (typeId) {
                    case 1:
                        name = "BasicWireBlack";
                        break;
                    case 2:
                        name = "SimpleCatenary";
                        typeId = 1;
                        break;
                    case 50:
                        name = "BasicWireBlack";
                        break;
                    case 51:
                        name = "SimpleCatenary";
                        typeId = 50;
                        break;
                }
            }
            this.state.setResourceName(name);
        }
        this.type = ConnectionType.getType(typeId);
    }

    public void writeToNBT(CompoundTag nbt) {
        nbt.put("State", this.state.writeToNBT());
        nbt.putBoolean("IsRoot", this.isRoot);
        nbt.putInt("x", this.x);
        nbt.putInt("y", this.y);
        nbt.putInt("z", this.z);
        nbt.putInt("type", this.type.id);
    }

    public static void writeListToNBT(CompoundTag nbt, List<Connection> list) {
        ListTag tagList = new ListTag();
        for (Connection connection : list) {
            CompoundTag nbt0 = new CompoundTag();
            connection.writeToNBT(nbt0);
            tagList.add(nbt0);
        }
        nbt.put("connections", tagList);
    }

    public ResourceState<ModelSetWire> getResourceState() {
        return this.state;
    }

    public TileEntityElectricalWiring getElectricalWiring(Level world) {
        if (this.type == ConnectionType.WIRE || this.type == ConnectionType.TO_ENTITY) {
            if (this.connectedObject != null && this.connectedObject instanceof TileEntityElectricalWiring) {
                if (world.isClientSide || !isUnloaded((TileEntityElectricalWiring) this.connectedObject)) {
                    return (TileEntityElectricalWiring) this.connectedObject;
                }
                // the cached other end was unloaded (see isUnloaded): look it up again, without loading its chunk
                this.connectedObject = null;
            }
            // not looked up (nor its chunk loaded) while its chunk is not loaded: reading it would make the server
            // thread wait for that chunk. A signal sent meanwhile is delivered once it has loaded (pendingSignal)
            if (!world.isClientSide && !this.isTargetLoaded(world)) {
                return null;
            }
            {
                if (this.type == ConnectionType.TO_ENTITY) {
                    this.connectedObject = TileEntityElectricalWiring.getWireEntity(world, x, y, z);
                    return (TileEntityElectricalWiring) this.connectedObject;
                } else {
                    BlockEntity te = BlockUtil.getTileEntity(world, this.x, this.y, this.z);
                    if (te instanceof TileEntityElectricalWiring) {
                        this.connectedObject = (TileEntityElectricalWiring) te;
                        return (TileEntityElectricalWiring) this.connectedObject;
                    }
                }
            }
        }

        return null;
    }

    public IProvideElectricity getIProvideElectricity(Level world) {
        if (this.type == ConnectionType.DIRECT) {
            BlockEntity te = BlockUtil.getTileEntity(world, this.x, this.y, this.z);
            if (te instanceof IProvideElectricity) {
                return (IProvideElectricity) te;
            }
        }
        return null;
    }

    public Player getPlayer(Level world) {
        if (type == ConnectionType.TO_PLAYER) {
            if (this.isAvailable(world)) {
                return (Player) this.connectedObject;
            }
        }
        return null;
    }

    /**
     * 接続が有効かどうか
     */
    public boolean isAvailable(Level world) {
        if (this.type == ConnectionType.DIRECT) {
            return true;
        }

        if (this.type == ConnectionType.TO_PLAYER) {
            if (this.connectedObject instanceof Player) {
                return TileEntityElectricalWiring.getWireType((Player) this.connectedObject) != null;
            } else {
                Entity entity = world.getEntity(this.x);
                if (entity instanceof Player) {
                    this.connectedObject = entity;
                    return true;
                }
            }
            return false;
        }

        if (!world.isClientSide && (this.type == ConnectionType.WIRE || this.type == ConnectionType.TO_ENTITY)) {
            // 1.12 World#getTileEntity loaded the chunk of the other end, and unloading a chunk neither invalidated
            // its tile entities nor killed its entities, so a wire was only cut when the other end was really gone (block
            // broken, entity killed). 1.20 removes the block entities / entities of an unloaded chunk (setRemoved,
            // RemovalReason UNLOADED_*) and loads entities after their chunk: an unloaded or not yet loaded other end cut
            // the wire, and the cut was saved. An unloaded end is looked up again once its chunk (its entities) is
            // loaded; until then the connection stays.
            if (this.connectedObject instanceof TileEntityElectricalWiring && isUnloaded((TileEntityElectricalWiring) this.connectedObject)) {
                this.connectedObject = null;
            }
            if (this.connectedObject == null && !this.isTargetLoaded(world)) {
                return true;
            }
        }

        if (this.connectedObject == null) {
            this.getElectricalWiring(world);
        }

        if (this.connectedObject instanceof TileEntityDummyEW) {
            TileEntityDummyEW tile = (TileEntityDummyEW) this.connectedObject;
            if (tile.entityEW == null || tile.entityEW.isRemoved()) {
                return false;
            }
        } else if (this.connectedObject instanceof TileEntityElectricalWiring) {
            return !((TileEntityElectricalWiring) this.connectedObject).isRemoved();
        }

        return this.connectedObject != null;
    }

    /**
     * whether the cached other end went away with its chunk: a removed block entity (a broken one is looked up
     * again too, and then not found), an entity removed with an UNLOADED_* reason (a killed one is not: it cuts the wire)
     */
    private static boolean isUnloaded(TileEntityElectricalWiring tile) {
        if (tile instanceof TileEntityDummyEW) {
            Entity entity = ((TileEntityDummyEW) tile).entityEW;
            Entity.RemovalReason reason = entity == null ? null : entity.getRemovalReason();
            return reason == Entity.RemovalReason.UNLOADED_TO_CHUNK || reason == Entity.RemovalReason.UNLOADED_WITH_PLAYER;
        }
        return tile.isRemoved();
    }

    /**
     * whether the other end can be looked up without loading anything (server): its chunk is loaded (TO_ENTITY:
     * the entities of its chunk are loaded)
     */
    /**
     * a signal sent to the other end while its chunk was not loaded ({@link #getElectricalWiring} found nothing),
     * delivered by the sending wire once that chunk has loaded; NO_SIGNAL when none. 1.12 loaded the chunk and
     * delivered it at once.
     */
    public int pendingSignal = NO_SIGNAL;
    public static final int NO_SIGNAL = Integer.MIN_VALUE;

    boolean isTargetLoaded(Level world) {
        BlockPos pos = new BlockPos(this.x, this.y, this.z);
        if (this.type == ConnectionType.TO_ENTITY) {
            return !(world instanceof ServerLevel) || ((ServerLevel) world).areEntitiesLoaded(ChunkPos.asLong(pos));
        }
        if (world instanceof ServerLevel) {
            // hasChunkAt only says the chunk has a ticket for a full chunk; one still loading (a train coming into
            // a new area) made the getBlockEntity below wait on the main thread until it had loaded (seconds on a busy
            // server). Such an end counts as not loaded yet: the connection stays and is looked up once its chunk is in.
            return ((ServerLevel) world).getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) != null;
        }
        return world.hasChunkAt(pos);
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        } else if (obj instanceof Connection) {
            Connection con = (Connection) obj;
            return this.type == con.type && this.x == con.x && this.y == con.y && this.z == con.z;
        }
        return false;
    }

    @Override
    public int hashCode() {
        return ((this.x & 0xFF) << 16) | ((this.y & 0xFF) << 8) | ((this.z & 0xFF));
    }

    /**
     * 0:接続なし,
     * 1:普通の電線,
     * 3:直接接続,
     * 4:直接接続(ATCなど),
     * 50:Player{eID, -1, 0} (電線),
     */
    public enum ConnectionType {
        NONE(0, false),
        WIRE(1, true),
        DIRECT(3, false),
        TO_ENTITY(4, true),
        TO_PLAYER(50, true);

        public final byte id;
        public final boolean isVisible;

        private ConnectionType(int par1, boolean par2) {
            this.id = (byte) par1;
            this.isVisible = par2;
        }

        public static ConnectionType getType(int par1) {
            for (ConnectionType type : ConnectionType.values()) {
                if (type.id == par1) {
                    return type;
                }
            }
            return NONE;
        }
    }
}