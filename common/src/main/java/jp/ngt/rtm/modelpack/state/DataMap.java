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

package jp.ngt.rtm.modelpack.state;

import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.math.Vec3;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.rtm.RTMConfig;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.modelpack.IResourceSelector;
import jp.ngt.rtm.network.PacketNotice;
import net.minecraft.world.entity.Entity;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;
import java.util.Map.Entry;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class DataMap {
    public static final byte SYNC_FLAG = 1;
    public static final byte SAVE_FLAG = 2;

    private static final Pattern VAL_TYPE = Pattern.compile("\\([a-zA-Z]+\\)");
    /**
     * KaizPatchX behavior (user decision 2026-11-11): the list part of K's {@code ^\([a-zA-Z]+(?:<[a-zA-Z]+>)?\)}.
     * Only "(List)" / "(List&lt;X&gt;)" prefixes use it; every other value keeps the 1.12 {@link #VAL_TYPE} handling.
     */
    private static final Pattern LIST_VAL_TYPE = Pattern.compile("^\\((List(?:<[a-zA-Z]+>)?)\\)");
    /** K's anchored type prefix, see {@link #set(String, String, int)} */
    private static final Pattern K_VAL_TYPE = Pattern.compile("^\\([a-zA-Z]+(?:<[a-zA-Z]+>)?\\)");

    private final Map<String, DataEntry> map = new HashMap<>();
    /**
     * port (perf, vehicle render replay): bumped whenever a stored value changes (a write of the value already stored
     * does not count); the vehicle renderer replays a recorded body only while it is the same
     */
    public int version;
    /**
     * port (perf, vehicle render replay, render thread): set while a vehicle body call is being recorded; a write that
     * changes a value (or sends a changed value to the server) during it sets {@link #changedWhileCapturing}: such a
     * call is not replayed instead of run (the write would be skipped)
     */
    public static boolean capturing, changedWhileCapturing;
    private Object entity;
    private DataFormatter dataFormatter = new DataFormatter(null);

    public void setEntity(Object par1) {
        this.entity = par1;
        this.lastBroadcast = null;
    }

    public void setFormatter(DataFormatter formatter) {
        this.dataFormatter = formatter;
    }

    public void readFromNBT(CompoundTag nbt) {
        ListTag list = nbt.getList("DataList", 10);
        for (int i = 0; i < list.size(); ++i) {
            CompoundTag entry = list.getCompound(i);
            String type = entry.getString("Type");
            String name = entry.getString("Name");
            int flag = entry.getInt("Flag");
            DataEntry de = DataEntry.getEntry(type, "", flag);
            de.readFromNBT(entry);
            this.set(name, de, flag);
        }
    }

    public CompoundTag writeToNBT() {
        CompoundTag nbt = new CompoundTag();

        ListTag list = new ListTag();
        for (Entry<String, DataEntry> entry : this.map.entrySet()) {
            if ((entry.getValue().flag & SAVE_FLAG) != 0) {
                CompoundTag nbt2 = new CompoundTag();
                nbt2.putString("Name", entry.getKey());
                nbt2.putInt("Flag", entry.getValue().flag);
                entry.getValue().writeToNBT(nbt2);
                list.add(nbt2);
            }
        }
        nbt.put("DataList", list);
        return nbt;
    }

    private void sendPacket(String key, DataEntry value, boolean toClient) {
        PacketNotice packet = null;

        if (this.entity instanceof Entity) {
            Entity entity = (Entity) this.entity;
            String msg = String.format("DM,%s,%d,%s,%s,%s,%d",
                    "E",
                    entity.getId(),
                    key,
                    value.getTypeName(), // KaizPatchX behavior (user decision 2026-11-11): "List<X>" for lists, else getType().key
                    value.toString(),
                    value.flag);

            packet = toClient ? new PacketNotice(PacketNotice.Side_CLIENT, msg, entity) : new PacketNotice(PacketNotice.Side_SERVER, msg, entity);
        } else if (this.entity instanceof BlockEntity) {
            BlockEntity te = (BlockEntity) this.entity;
            String pos = String.format("%d %d %d", te.getBlockPos().getX(), te.getBlockPos().getY(), te.getBlockPos().getZ());
            String msg = String.format("DM,%s,%s,%s,%s,%s,%d",
                    "T",
                    pos,
                    key,
                    value.getTypeName(), // KaizPatchX behavior (user decision 2026-11-11): "List<X>" for lists, else getType().key
                    value.toString(),
                    value.flag);

            packet = toClient ? new PacketNotice(PacketNotice.Side_CLIENT, msg, te) : new PacketNotice(PacketNotice.Side_SERVER, msg, te);
        }

        if (packet != null) {
            if (toClient) {
                // port (perf, user decision 2026-12-11): a server script that writes the same synced value every tick
                // (TIDS displays, ATP train scripts) sent it to every player every tick. The exact message the players
                // were last sent for this key is not sent again: they already have it, and a player who starts seeing
                // the entity / block later gets the whole DataMap with it (spawn NBT / block entity update tag).
                if (RTMConfig.dataMapSkipUnchangedSync) {
                    if (this.lastBroadcast == null) this.lastBroadcast = new HashMap<>();
                    if (packet.notice.equals(this.lastBroadcast.put(key, packet.notice))) {
                        broadcastsSkipped++;
                        return;
                    }
                } else {
                    this.lastBroadcast = null;
                }
                broadcastsSent++;
                RTMCore.NETWORK_WRAPPER.sendToAll(packet);
            } else {
                RTMCore.NETWORK_WRAPPER.sendToServer(packet);
            }
                }
}

    public static void receivePacket(String msg, PacketNotice packet, Level world, boolean onClient) {
        receivePacket(msg, packet, world, onClient, null);
    }

    /**
     * port (security, user decision 2026-11-14): on the server, sender is the player who sent the notice; the target
     * must be an entity / block it can see (PacketGuard#canSee: a client only syncs DataMaps of what it was sent).
     * The block position is checked before the lookup, so a forged one never loads a chunk.
     */
    public static void receivePacket(String msg, PacketNotice packet, Level world, boolean onClient, net.minecraft.world.entity.player.Player sender) {
        String[] sa = msg.split(",");
        String target = sa[1];
        String targetId = sa[2];
        String key = sa[3];
        String type = sa[4];
        String data;
        int flag;
        if (DataEntryList.isListTypeName(type)) {
            // KaizPatchX behavior (user decision 2026-11-11): a list value is a JSON array, which contains commas.
            // It is everything between the type and the trailing flag. Other types keep the 1.12 parsing below.
            String[] parts = msg.split(",", -1);
            data = String.join(",", java.util.Arrays.copyOfRange(parts, 5, parts.length - 1));
            flag = Integer.valueOf(parts[parts.length - 1]);
        } else {
            data = sa[5];
            flag = Integer.valueOf(sa[6]);
        }
        int fSync = flag & SYNC_FLAG;
        int fSave = flag & SAVE_FLAG;
        if (onClient) {
            fSync = 0;
        }
        flag = fSync | fSave;

        DataEntry de = DataEntry.getEntry(type, data, flag);

        if (target.equals("E")) {
            int id = Integer.valueOf(targetId);
            Entity entity = world.getEntity(id);
            if (sender != null && !tw.com.c_trec.rtmr.network.PacketGuard.canSee(sender, entity)) {
                tw.com.c_trec.rtmr.network.PacketGuard.refuse("DataMap edit (entity not visible)", sender, msg);
            } else if (entity instanceof IResourceSelector) {
                ((IResourceSelector) entity).getResourceState().getDataMap().set(key, de, flag);
            }
        } else if (target.equals("T")) {
            String[] sa2 = targetId.split(" ");
            BlockPos pos = new BlockPos(Integer.valueOf(sa2[0]), Integer.valueOf(sa2[1]), Integer.valueOf(sa2[2]));
            if (sender != null && !tw.com.c_trec.rtmr.network.PacketGuard.canSee(sender, pos)) {
                tw.com.c_trec.rtmr.network.PacketGuard.refuse("DataMap edit (block not visible)", sender, msg);
                return;
            }
            BlockEntity entity = world.getBlockEntity(pos);
            if (entity instanceof IResourceSelector) {
                ((IResourceSelector) entity).getResourceState().getDataMap().set(key, de, flag);
            }
        }
        }

    public boolean contains(String key) {
        return this.map.containsKey(key);
    }

    private <T extends DataEntry> T get(String key) {
        return (T) this.map.get(key);
    }

    private void set(String key, DataEntry value, int flag) {
        if (!this.dataFormatter.check(key, value)) {
            NGTLog.debug("Invalid data : %s=%s", key, value.toString());
            return;
        }

        boolean flag2 = ((flag & SYNC_FLAG) != 0);
        boolean flag1 = NGTUtil.isServer();
        DataEntry old = this.map.get(key);
        boolean changed = old == null || old.getClass() != value.getClass() || !java.util.Objects.equals(old.get(), value.get());
        if (changed && capturing && !flag1) changedWhileCapturing = true;
        if (flag1 || !flag2 || (this.entity == null)) {
            this.map.put(key, value);
            if (changed) this.version++;
        }

        if (flag2) {
            // port (perf, B2): a client write (render scripts write their state every frame) of the value the client
            // already has and last sent itself is not sent again: the server already has it. Any other write is sent
            // as before (a value of another client / the server that came in since, a send still in flight)
            if (!flag1 && this.entity != null && !changed) {
                Object sent = this.lastSent == null ? null : this.lastSent.get(key);
                if (sent != null && java.util.Objects.equals(sent, value.get())) return;
            }
            this.sendPacket(key, value, flag1);
            if (!flag1 && this.entity != null && value.get() != null) {
                if (this.lastSent == null) this.lastSent = new HashMap<>();
                this.lastSent.put(key, value.get());
            }
        }
    }

    /** client: the value this DataMap last sent to the server per key (B2, see set) */
    private Map<String, Object> lastSent;

    /** server: the message this DataMap last sent to the players per key (see sendPacket) */
    private Map<String, String> lastBroadcast;
    /** server thread: synced writes sent to the players / left out as unchanged (diagnostics, dev tests) */
    public static long broadcastsSent, broadcastsSkipped;

    /**
     * KaizPatchX behavior (user decision 2026-11-11): K DataMap#setEntry(key, value, flag) (used by PacketDataForm and
     * the LIST defaults of DataFormatter); same path as the typed setters.
     */
    public void setEntry(String key, DataEntry value, int flag) {
        this.set(key, value, flag);
    }

    public boolean set(String key, String value, int flag) {
        Matcher listMatcher = LIST_VAL_TYPE.matcher(value);
        DataEntry current = this.get(key);
        Matcher matcher = VAL_TYPE.matcher(value);
        DataEntry entry = null;
        if (listMatcher.find()) {
            // KaizPatchX behavior (user decision 2026-11-11): K DataMap#set, "(List<X>)[...]" / "(List)[...]"
            entry = DataEntry.getEntry(listMatcher.group(1), value.substring(listMatcher.end()), flag);
        } else if (current instanceof DataEntryList && !K_VAL_TYPE.matcher(value).find()) {
            // KaizPatchX behavior (user decision 2026-11-11): K DataMap#set, untyped value for an existing list entry
            entry = DataEntryList.fromString(value, ((DataEntryList) current).getElementType(), flag);
        } else if (matcher.find()) {
            String type = matcher.group().replace("(", "").replace(")", "");
            String val2 = matcher.replaceAll("");
            entry = DataEntry.getEntry(type, val2, flag);
        } else {
            entry = this.get(key);
            entry = DataEntry.getEntry(entry.getType().key, value, flag);
        }

        if (entry != null) {
            this.set(key, entry, flag);
            return true;
        } else {
            NGTLog.debug("[DataMap] Invalid Data (Key:%s, Value:%s)", key, value);
            return false;
        }
    }

    public Map<String, DataEntry> getEntries() {
        return this.map;
    }

    public String getArg() {
        StringBuilder stringbuilder = new StringBuilder("");
        int i = 0;
        for (Entry<String, DataEntry> entry : this.map.entrySet()) {
            ++i;
            stringbuilder.append(entry.getKey());
            stringbuilder.append("=(");
            // KaizPatchX behavior (user decision 2026-11-11): K getArg uses typeName ("List<X>" for lists)
            stringbuilder.append(entry.getValue().getTypeName());
            stringbuilder.append(")");
            stringbuilder.append((entry.getValue()).toString());

            if (i < this.map.size()) {
                stringbuilder.append(",");
            }
        }
        return stringbuilder.toString();
    }

    public void setArg(String par1, boolean overwrite) {
        String[][] array = convertArg(par1);
        for (String[] sa : array) {
            if (!this.map.containsKey(sa[0]) || overwrite) {
                this.set(sa[0], String.format("(%s)%s", sa[1], sa[2]), DataMap.SYNC_FLAG | DataMap.SAVE_FLAG);
            }
        }
    }

    public static String[][] convertArg(String par1) {
        String[] sa = splitArguments(par1);
        String[][] array = new String[sa.length][];
        for (int i = 0; i < array.length; ++i) {
            String s = sa[i];
            int idxEq = s.indexOf('=');
            int idxBr = s.indexOf(')');
            if (idxEq >= 0 && idxBr >= 0) {
                String key = s.substring(0, idxEq);
                String type = s.substring(idxEq + 2, idxBr);
                String value = s.substring(idxBr + 1);
                array[i] = new String[]{key, type, value};
            } else {
                NGTLog.debug("Invalid data : %s", s);
                return new String[0][0];
            }
        }
        return array;
    }

    /**
     * KaizPatchX behavior (user decision 2026-11-11): K DataMap.splitArguments - splits on commas outside of
     * [] / {} and "..." so list values (JSON arrays) stay in one argument. Like the 1.12 {@code split(",")}, trailing
     * empty parts are dropped, so strings without brackets or quotes split exactly as before.
     */
    private static String[] splitArguments(String value) {
        java.util.List<String> parts = new java.util.ArrayList<>();
        int start = 0;
        int depth = 0;
        boolean quoted = false;
        boolean escaped = false;
        for (int index = 0; index < value.length(); ++index) {
            char c = value.charAt(index);
            if (quoted) {
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    quoted = false;
                }
            } else {
                switch (c) {
                    case '"':
                        quoted = true;
                        break;
                    case '[':
                    case '{':
                        depth++;
                        break;
                    case ']':
                    case '}':
                        depth = Math.max(0, depth - 1);
                        break;
                    case ',':
                        if (depth == 0) {
                            parts.add(value.substring(start, index));
                            start = index + 1;
                        }
                        break;
                    default:
                        break;
                }
            }
        }
        parts.add(value.substring(start));
        int size = parts.size();
        while (size > 1 && parts.get(size - 1).isEmpty()) {
            --size;
        }
        return parts.subList(0, size).toArray(new String[0]);
    }

    public int getInt(String key) {
        try {
            DataEntryInt de = this.get(key);
            return (de != null) ? de.get() : 0;
        } catch (Exception e) {
            NGTLog.debug("%s is not Integer", key);
            return 0;
        }
    }

    public void setInt(String key, int value, int flag) {
        this.set(key, new DataEntryInt(value, flag), flag);
    }

    public double getDouble(String key) {
        try {
            DataEntryDouble de = this.get(key);
            double value = (de != null) ? de.get() : 0.0D;
            return value;
        } catch (Exception e) {
            NGTLog.debug("%s is not Double", key);
            return 0.0D;
        }
    }

    public void setDouble(String key, double value, int flag) {
        this.set(key, new DataEntryDouble(value, flag), flag);
    }

    public boolean getBoolean(String key) {
        try {
            DataEntryBoolean de = this.get(key);
            return (de != null) ? de.get() : false;
        } catch (Exception e) {
            NGTLog.debug("%s is not Boolean", key);
            return false;
        }
    }

    public void setBoolean(String key, boolean value, int flag) {
        this.set(key, new DataEntryBoolean(value, flag), flag);
    }

    public String getString(String key) {
        try {
            DataEntryString de = this.get(key);
            return (de != null) ? de.get() : "";
        } catch (Exception e) {
            NGTLog.debug("%s is not String", key);
            return "";
        }
    }

    public void setString(String key, String value, int flag) {
        this.set(key, new DataEntryString(value, flag), flag);
    }

    public Vec3 getVec(String key) {
        try {
            DataEntryVec de = this.get(key);
            return (de != null) ? de.get() : Vec3.ZERO;
        } catch (Exception e) {
            NGTLog.debug("%s is not Vec", key);
            return Vec3.ZERO;
        }
    }

    public void setVec(String key, Vec3 value, int flag) {
        this.set(key, new DataEntryVec(value, flag), flag);
    }

    public int getHex(String key) {
        try {
            DataEntryHex de = this.get(key);
            return (de != null) ? de.get() : 0;
        } catch (Exception e) {
            NGTLog.debug("%s is not Hex", key);
            return 0;
        }
    }

    public void setHex(String key, int value, int flag) {
        this.set(key, new DataEntryHex(value, flag), flag);
    }
}