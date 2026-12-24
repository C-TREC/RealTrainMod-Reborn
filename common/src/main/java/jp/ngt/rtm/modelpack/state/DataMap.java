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
import tw.com.c_trec.rtmr.util.RepeatLog;

public final class DataMap {
    public static final byte SYNC_FLAG = 1;
    public static final byte SAVE_FLAG = 2;
    /**
     * a player's DataMap notice may add a key only while the map has fewer than this many keys and the key is at most
     * {@link #MAX_PLAYER_KEY_LENGTH} characters (keys already there can always be set): the keys are saved with the
     * entity / block and sent to every player.
     */
    public static final int MAX_PLAYER_KEYS = 512;
    public static final int MAX_PLAYER_KEY_LENGTH = 128;

    private static final Pattern VAL_TYPE = Pattern.compile("\\([a-zA-Z]+\\)");
    /**
     * KaizPatchX behavior: the list part of KaizPatchX's {@code ^\([a-zA-Z]+(?:<[a-zA-Z]+>)?\)}.
     * Only "(List)" / "(List&lt;X&gt;)" prefixes use it; every other value keeps the 1.12 {@link #VAL_TYPE} handling.
     */
    private static final Pattern LIST_VAL_TYPE = Pattern.compile("^\\((List(?:<[a-zA-Z]+>)?)\\)");
    /** KaizPatchX's anchored type prefix, see {@link #set(String, String, int)} */
    private static final Pattern K_VAL_TYPE = Pattern.compile("^\\([a-zA-Z]+(?:<[a-zA-Z]+>)?\\)");

    private final Map<String, DataEntry> map = new HashMap<>();
    /**
     * bumped whenever a stored value changes (a write of the value already stored does not count); the vehicle renderer
     * replays a recorded body only while it is the same
     */
    public int version;
    /** formation tool preview: every write is kept here and nothing is sent (a car not in the level) */
    public boolean localOnly;
    /**
     * render thread: set while a vehicle body call is being recorded; a write that changes a value (or sends a changed
     * value to the server) during it sets {@link #changedWhileCapturing}: such a call is not replayed instead of run
     * (the write would be skipped)
     */
    public static boolean capturing, changedWhileCapturing;
    private Object entity;
    private DataFormatter dataFormatter = new DataFormatter(null);

    public void setEntity(Object par1) {
        this.entity = par1;
        this.lastBroadcast = null;
    }

    /** the entity / block entity the data belongs to, null for an item or a screen */
    public Object getEntity() {
        return this.entity;
    }

    public void setFormatter(DataFormatter formatter) {
        this.dataFormatter = formatter;
    }

    /**
     * true for the client's copy of a server entity / block entity. Its synced values come
     * from the server; the client's own synced writes are sent to the server and come back from there (see set).
     */
    public boolean isClientCopy() {
        return this.entity != null && !NGTUtil.isServer();
    }

    public void readFromNBT(CompoundTag nbt) {
        // on the client this is the whole state the server sent (spawn / requestSync
        // PacketNBT, block entity update tag). 1.12 did not keep the synced values of it: set() sent each one back to
        // the server, which sent it to every player again, and only that answer was kept (as a value without the sync
        // flag). The server does not send a value the players were already sent (dataMapSkipUnchangedSync), so that
        // answer may never come and a player who joined later or entered the world again would see the default
        // values. The client therefore keeps the values as they are in the state, exactly as the answer would have
        // left them.
        boolean clientCopy = this.isClientCopy();
        ListTag list = nbt.getList("DataList", 10);
        for (int i = 0; i < list.size(); ++i) {
            CompoundTag entry = list.getCompound(i);
            String type = entry.getString("Type");
            String name = entry.getString("Name");
            int flag = entry.getInt("Flag");
            if (clientCopy) {
                flag &= ~SYNC_FLAG;
            }
            DataEntry de = DataEntry.getEntry(type, "", flag);
            de.readFromNBT(entry);
            this.set(name, de, flag);
        }
    }

    public CompoundTag writeToNBT() {
        // the whole state is written to be sent (a player starts seeing the entity / block)
        // or saved. A player that gets it from now on was not sent the earlier messages: the next write of each value
        // is sent to the players again (values without the save flag are not in the state at all).
        if (this.lastBroadcast != null) {
            this.lastBroadcast.clear();
        }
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
                    value.getTypeName(), // KaizPatchX behavior: "List<X>" for lists, else getType().key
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
                    value.getTypeName(), // KaizPatchX behavior: "List<X>" for lists, else getType().key
                    value.toString(),
                    value.flag);

            packet = toClient ? new PacketNotice(PacketNotice.Side_CLIENT, msg, te) : new PacketNotice(PacketNotice.Side_SERVER, msg, te);
        }

        if (packet != null) {
            if (toClient) {
                // a server script that writes the same synced value every tick (TIDS displays, ATP train scripts) sent
                // it to every player every tick. The exact message the players were last sent for this key is not sent
                // again: they already have it, and a player who starts seeing the entity / block later gets the whole
                // DataMap with it (spawn NBT / block entity update tag).
                // a change a player sent is always answered, as in 1.12 (see applyPlayerChange)
                if (RTMConfig.dataMapSkipUnchangedSync && playerChange == 0) {
                    if (this.lastBroadcast == null) this.lastBroadcast = new HashMap<>();
                    if (packet.notice.equals(this.lastBroadcast.put(key, packet.notice))) {
                        return;
                    }
                } else {
                    this.lastBroadcast = null;
                }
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
     * on the server, sender is the player who sent the notice; the target must be an entity / block it can see
     * (PacketGuard#canSee: a client only syncs DataMaps of what it was sent).
     * The block position is checked before the lookup, so a forged one never loads a chunk.
     */
    public static void receivePacket(String msg, PacketNotice packet, Level world, boolean onClient, net.minecraft.world.entity.player.Player sender) {
        if (sender != null) {
            applyPlayerChange(() -> receivePacket0(msg, world, onClient, sender));
        } else {
            receivePacket0(msg, world, onClient, null);
        }
    }

    /**
     * server thread, above 0 while a change a player sent is applied ({@link #applyPlayerChange}); its synced writes
     * are sent to the players even when unchanged
     */
    private static int playerChange;

    /**
     * applies a change a player sent (a DataMap notice, PacketSetTrainState). Its synced
     * writes are sent to the players even when the server already had the value (dataMapSkipUnchangedSync leaves
     * those out only for the server's own writes), as in 1.12: the player's client shows the value from the server's
     * answer, so a player whose client showed something else (a key pressed again, a button pressed on an old view)
     * gets it.
     */
    public static void applyPlayerChange(Runnable change) {
        ++playerChange;
        try {
            change.run();
        } finally {
            --playerChange;
        }
    }

    private static void receivePacket0(String msg, Level world, boolean onClient, net.minecraft.world.entity.player.Player sender) {
        String[] sa = msg.split(",");
        String target = sa[1];
        String targetId = sa[2];
        String key = sa[3];
        String type = sa[4];
        String data;
        int flag;
        if (DataEntryList.isListTypeName(type)) {
            // KaizPatchX behavior: a list value is a JSON array, which contains commas.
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
                setFrom(((IResourceSelector) entity).getResourceState().getDataMap(), key, de, flag, sender, msg);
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
                setFrom(((IResourceSelector) entity).getResourceState().getDataMap(), key, de, flag, sender, msg);
            }
        }
        }

    /** a value from a notice; a player's may not add keys past {@link #MAX_PLAYER_KEYS} / {@link #MAX_PLAYER_KEY_LENGTH} */
    private static void setFrom(DataMap map, String key, DataEntry value, int flag, net.minecraft.world.entity.player.Player sender, String msg) {
        if (sender != null && !map.map.containsKey(key) && (map.map.size() >= MAX_PLAYER_KEYS || key.length() > MAX_PLAYER_KEY_LENGTH)) {
            tw.com.c_trec.rtmr.network.PacketGuard.refuse("DataMap edit (no room for a new key)", sender, msg);
            return;
        }
        map.set(key, value, flag);
    }

    public boolean contains(String key) {
        return this.map.containsKey(key);
    }

    private <T extends DataEntry> T get(String key) {
        return (T) this.map.get(key);
    }

    private void set(String key, DataEntry value, int flag) {
        if (!this.dataFormatter.check(key, value)) {
            RepeatLog.info("[DataMap] Invalid data : " + key + "=" + value);
            return;
        }

        if (this.localOnly) {
            DataEntry prev = this.map.put(key, value);
            if (prev == null || prev.getClass() != value.getClass() || !java.util.Objects.equals(prev.get(), value.get())) this.version++;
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
            // a value from the server (or set here without sync): the client's last send of the key was answered
            if (!flag1 && this.lastSentAt != null) this.lastSentAt.remove(key);
        }

        if (flag2) {
            // a client write (render scripts write their state every frame) of the value the client
            // already has and last sent itself is not sent again: the server already has it. Any other write is sent
            // as before (a value of another client / the server that came in since, a send still in flight)
            if (!flag1 && this.entity != null) {
                Object sent = this.lastSent == null ? null : this.lastSent.get(key);
                if (sent != null && java.util.Objects.equals(sent, value.get())) {
                    if (!changed) return;
                    // the same value again while the server has not answered the last send (it is
                    // in flight, or the server refused it: an entity it does not see near the player). 1.12 sent it
                    // every frame until the answer came, hundreds of packets a second that the server refused one by one;
                    // it is sent again once a second. Any value from the server for the key ends this (set above).
                    Long at = this.lastSentAt == null ? null : this.lastSentAt.get(key);
                    if (at != null && System.currentTimeMillis() - at < RESEND_MS) return;
                }
            }
            this.sendPacket(key, value, flag1);
            if (!flag1 && this.entity != null && value.get() != null) {
                if (this.lastSent == null) this.lastSent = new HashMap<>();
                if (this.lastSentAt == null) this.lastSentAt = new HashMap<>();
                this.lastSent.put(key, value.get());
                this.lastSentAt.put(key, System.currentTimeMillis());
            }
        }
    }

    /** client: the value this DataMap last sent to the server per key (B2, see set) */
    private Map<String, Object> lastSent;
    /** client: when that value was sent (see set) */
    private Map<String, Long> lastSentAt;
    private static final long RESEND_MS = 1000L;

    /** server: the message this DataMap last sent to the players per key (see sendPacket) */
    private Map<String, String> lastBroadcast;

    /**
     * KaizPatchX DataMap#setEntry(key, value, flag) (used by PacketDataForm and the LIST defaults of DataFormatter);
     * same path as the typed setters.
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
            // KaizPatchX DataMap#set, "(List<X>)[...]" / "(List)[...]"
            entry = DataEntry.getEntry(listMatcher.group(1), value.substring(listMatcher.end()), flag);
        } else if (current instanceof DataEntryList && !K_VAL_TYPE.matcher(value).find()) {
            // KaizPatchX DataMap#set, untyped value for an existing list entry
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
            RepeatLog.info("[DataMap] Invalid Data (Key:" + key + ", Value:" + value + ")");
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
            // KaizPatchX getArg uses typeName ("List<X>" for lists)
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
                RepeatLog.info("[DataMap] Invalid data : " + s);
                return new String[0][0];
            }
        }
        return array;
    }

    /**
     * KaizPatchX DataMap.splitArguments - splits on commas outside of [] / {} and "..." so list values (JSON arrays)
     * stay in one argument. Like the 1.12 {@code split(",")}, trailing empty parts are dropped, so strings without
     * brackets or quotes split exactly as before.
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
        DataEntry de = this.map.get(key);
        if (de == null) return 0;
        if (de instanceof DataEntryInt e) {
            Integer v = e.get();
            if (v != null) return v;
        }
        RepeatLog.info("[DataMap] " + key + " is not Integer");
        return 0;
    }

    public void setInt(String key, int value, int flag) {
        this.set(key, new DataEntryInt(value, flag), flag);
    }

    public double getDouble(String key) {
        DataEntry de = this.map.get(key);
        if (de == null) return 0.0D;
        if (de instanceof DataEntryDouble e) {
            Double v = e.get();
            if (v != null) return v;
        }
        RepeatLog.info("[DataMap] " + key + " is not Double");
        return 0.0D;
    }

    public void setDouble(String key, double value, int flag) {
        this.set(key, new DataEntryDouble(value, flag), flag);
    }

    public boolean getBoolean(String key) {
        DataEntry de = this.map.get(key);
        if (de == null) return false;
        if (de instanceof DataEntryBoolean e) {
            Boolean v = e.get();
            if (v != null) return v;
        }
        RepeatLog.info("[DataMap] " + key + " is not Boolean");
        return false;
    }

    public void setBoolean(String key, boolean value, int flag) {
        this.set(key, new DataEntryBoolean(value, flag), flag);
    }

    public String getString(String key) {
        DataEntry de = this.map.get(key);
        if (de == null) return "";
        if (de instanceof DataEntryString e) return e.get();
        RepeatLog.info("[DataMap] " + key + " is not String");
        return "";
    }

    public void setString(String key, String value, int flag) {
        this.set(key, new DataEntryString(value, flag), flag);
    }

    public Vec3 getVec(String key) {
        DataEntry de = this.map.get(key);
        if (de == null) return Vec3.ZERO;
        if (de instanceof DataEntryVec e) return e.get();
        RepeatLog.info("[DataMap] " + key + " is not Vec");
        return Vec3.ZERO;
    }

    public void setVec(String key, Vec3 value, int flag) {
        this.set(key, new DataEntryVec(value, flag), flag);
    }

    public int getHex(String key) {
        DataEntry de = this.map.get(key);
        if (de == null) return 0;
        if (de instanceof DataEntryHex e) {
            Integer v = e.get();
            if (v != null) return v;
        }
        RepeatLog.info("[DataMap] " + key + " is not Hex");
        return 0;
    }

    public void setHex(String key, int value, int flag) {
        this.set(key, new DataEntryHex(value, flag), flag);
    }
}