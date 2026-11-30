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

package jp.ngt.ngtlib.block;

import com.google.common.collect.HashBiMap;
import jp.ngt.ngtlib.io.FileType;
import jp.ngt.ngtlib.renderer.model.VoxelUtil;
import jp.ngt.ngtlib.util.NBTUtil;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.ngtlib.world.NGTWorld;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.core.BlockPos;
import net.minecraft.ChatFormatting;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.io.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

/**
 * ブロックの集合<br>
 * RenderBlocksによるブロックの描画等に使用
 */
public class NGTObject {
    private static List<NGTObject> loadedNGTO = new ArrayList<NGTObject>();

    public long objId;
    public HashBiMap<Integer, BlockSet> blockIdMap = HashBiMap.create();
    public List<BlockSet> blockList;
    private ListTag entityList;
    public int xSize, ySize, zSize;
    /**
     * コピー元の位置
     */
    public int origX, origY, origZ;
    @Deprecated
    private int lightValue = -1;

    public static NGTObject createNGTO(List<BlockSet> blocks, int w, int h, int d, int x, int y, int z) {
        return createNGTO(blocks, new ListTag(), w, h, d, x, y, z);
    }

    public static NGTObject createNGTO(List<BlockSet> blocks, ListTag nbt, int w, int h, int d, int x, int y, int z) {
        return createNGTO(NGTUtil.getUniqueId(), blocks, nbt, w, h, d, x, y, z);
    }

    public static NGTObject createNGTO(long id, List<BlockSet> blocks, ListTag nbt, int w, int h, int d, int x, int y, int z) {
        NGTObject ngto = new NGTObject(id, blocks, nbt, w, h, d, x, y, z);
        int index = loadedNGTO.indexOf(ngto);
        if (index >= 0) {
            return loadedNGTO.get(index);
        }
        return ngto;
    }

    private NGTObject(long id, List<BlockSet> blocks, ListTag nbt, int w, int h, int d, int x, int y, int z) {
        this.objId = id;
        this.blockList = blocks;
        this.entityList = nbt;
        this.xSize = w;
        this.ySize = h;
        this.zSize = d;
        this.origX = x;
        this.origY = y;
        this.origZ = z;

        loadedNGTO.add(this);
    }

    public boolean isValidPos(int x, int y, int z) {
        return (x >= 0 && y >= 0 && z >= 0 && x < this.xSize && y < this.ySize && z < this.zSize);
    }

    /**
     * 存在しない場合はBlockAirを返す
     */
    public BlockSet getBlockSet(int x, int y, int z) {
        if (this.isValidPos(x, y, z)) {
            int index = (x * this.ySize * this.zSize) + (y * this.zSize) + z;
            if (index < this.blockList.size()) {
                return this.blockList.get(index);
            }
        }
        return BlockSet.AIR;
    }

    /**
     * 座標が範囲外、もしくはblockとmetadataが同一ならfalse
     */
    public boolean setBlockSet(int x, int y, int z, Block block, int meta) {
        if (this.isValidPos(x, y, z)) {
            int index = (x * this.ySize * this.zSize) + (y * this.zSize) + z;
            if (index < this.blockList.size()) {
                BlockSet set = this.getBlockSet(x, y, z);
                if (block != set.block || meta != set.metadata) {
                    this.blockList.set(index, new BlockSet(x, y, z, block, meta));
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * port: 1.12 NGTWorld#setBlockState wrote {@code setBlockSet(x, y, z, block, getMetaFromState(state))}; this keeps
     * the exact 1.20 state (same 1.12 block / metadata in NBT). False when out of range or unchanged.
     */
    public boolean setBlockState(int x, int y, int z, net.minecraft.world.level.block.state.BlockState state) {
        if (this.isValidPos(x, y, z)) {
            int index = (x * this.ySize * this.zSize) + (y * this.zSize) + z;
            if (index < this.blockList.size()) {
                BlockSet set = this.getBlockSet(x, y, z);
                if (set.toBlockState() != state) {
                    this.blockList.set(index, BlockSet.ofState(x, y, z, state, null));
                    return true;
                }
            }
        }
        return false;
    }

    public CompoundTag writeToNBT() {
        //NGTLog.startTimer();

        Map<BlockSet, Integer> idMap = new HashMap<BlockSet, Integer>();
        idMap.put(BlockSet.AIR, 0);
        int idCount = 1;

        //BlockSetをIdに変換
        //NGTLog.startTimer();
        CompoundTag nbts = new CompoundTag();
        int[] blockIds = new int[this.blockList.size()];
        for (int i = 0; i < this.blockList.size(); ++i) {
            BlockSet set = this.blockList.get(i).asKey();
            Integer val = idMap.get(set);
            if (val == null) {
                val = idCount;
                idMap.put(set, val);
                ++idCount;
            }
            blockIds[i] = (int) val;

            if (set.hasNBT()) {
                nbts.put(String.valueOf(i), set.nbt);
            }
        }
        //NGTLog.stopTimer("write nbt (BlockSet->ID)");

        //変換済みデータ書き込み、一瞬
        //NGTLog.startTimer();
        CompoundTag data = new CompoundTag();
        if (idCount > 255) {
            data.putIntArray("IData", blockIds);
        } else {
            byte[] bytes = new byte[blockIds.length];
            for (int i = 0; i < bytes.length; ++i) {
                bytes[i] = (byte) (blockIds[i] - 128);
            }
            data.putByteArray("BData", bytes);
        }
        data.put("NBTs", nbts);
        //NGTLog.stopTimer("write nbt (ID->NBT)");

        //Idリスト書き込み、数ms
        //NGTLog.startTimer();
        ListTag tagList2 = new ListTag();
        for (Entry<BlockSet, Integer> set : idMap.entrySet()) {
            CompoundTag tag = new CompoundTag();
            tag.put("Set", set.getKey().writeToNBT());
            tag.putInt("Id", set.getValue());
            tagList2.add(tag);
        }
        data.put("IdList", tagList2);
        //NGTLog.stopTimer("write nbt (IdList)");

        //座標・Entity等、一瞬で終わる
        //NGTLog.startTimer();
        data.putInt("SizeX", this.xSize);
        data.putInt("SizeY", this.ySize);
        data.putInt("SizeZ", this.zSize);
        data.putInt("OrigX", this.origX);
        data.putInt("OrigY", this.origY);
        data.putInt("OrigZ", this.origZ);
        data.putLong("ObjId", this.objId);
        data.put("Entities", this.entityList);
        //NGTLog.stopTimer("write nbt (OtherData)");

        //NGTLog.stopTimer("write nbt");
        return compress(data);
    }

    public static NGTObject readFromNBT(CompoundTag data) {
        if (data.contains("ByteData")) {
            data = decompress(data);
        }

        Map<Integer, BlockSet> idMap = new HashMap<Integer, BlockSet>();
        idMap.put(0, BlockSet.AIR);

        //Idリストを読み出す
        ListTag tagList2 = data.getList("IdList", 10);
        for (int i = 0; i < tagList2.size(); ++i) {
            CompoundTag tag = tagList2.getCompound(i);
            BlockSet set = BlockSet.readFromNBT(tag.getCompound("Set"));
            int id = tag.getInt("Id");
            idMap.put(id, set);
        }

        //IdからBlockSetを読み出す
        int[] ids;
        List<BlockSet> list = new ArrayList<BlockSet>();
        if (data.contains("IData") || data.contains("Blocks")) {
            ids = data.contains("IData") ? data.getIntArray("IData") : data.getIntArray("Blocks");//互換性
        } else {
            byte[] bytes = data.getByteArray("BData");
            ids = new int[bytes.length];
            for (int i = 0; i < bytes.length; ++i) {
                ids[i] = (int) bytes[i] + 128;
            }
        }

        if (ids != null) {
            CompoundTag nbts = data.getCompound("NBTs");
            for (int i = 0; i < ids.length; ++i) {
                int id = ids[i];
                BlockSet set = idMap.containsKey(id) ? idMap.get(id) : BlockSet.AIR;
                if (nbts.contains(String.valueOf(i))) {
                    CompoundTag tagData = nbts.getCompound(String.valueOf(i));
                    list.add(set.setNBT(tagData));
                } else {
                    list.add(set);
                }
            }
        }

        int x = data.getInt("SizeX");
        int y = data.getInt("SizeY");
        int z = data.getInt("SizeZ");
        int ox = data.getInt("OrigX");
        int oy = data.getInt("OrigY");
        int oz = data.getInt("OrigZ");
        long objId = data.getLong("ObjId");

        ListTag tagList = data.getList("Entities", 10);
        if (tagList == null) {
            tagList = new ListTag();
        }

        return createNGTO(objId, list, tagList, x, y, z, ox, oy, oz);
    }

    /**
     * gzipで圧縮
     */
    private static CompoundTag compress(CompoundTag data) {
        byte[] compressedData = NBTUtil.compress(data);
        if (compressedData != null) {
            CompoundTag nbt = new CompoundTag();
            nbt.putByteArray("ByteData", compressedData);
            return nbt;
        }
        return data;
    }

    /**
     * gzip圧縮データの読み込み
     */
    private static CompoundTag decompress(CompoundTag data) {
        byte[] compressedData = data.getByteArray("ByteData");
        CompoundTag decData = NBTUtil.decompress(compressedData);
        return decData != null ? decData : data;
    }

    public void exportToFile(File file) {
        if (FileType.OBJ.match(file)) {
            VoxelUtil.exportToPolygon(this, file);
            return;
        }

        CompoundTag data = this.writeToNBT();

        try {
            NbtIo.write(data, file);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public static NGTObject importFromFile(File file, float scale) {
        if (FileType.OBJ.match(file) || FileType.MQO.match(file)) {
            return VoxelUtil.importFromPolygon(file, scale);
        }

        CompoundTag data;
        try {
            data = NbtIo.read(file);
        } catch (IOException e) {
            e.printStackTrace();
            return null;
        }
        return readFromNBT(data);
    }

    public static NGTObject load(InputStream stream) {
        DataInputStream dis = new DataInputStream(new BufferedInputStream(stream));
        CompoundTag data;
        try {
            data = NbtIo.read(dis, net.minecraft.nbt.NbtAccounter.UNLIMITED);
        } catch (IOException e) {
            e.printStackTrace();
            return null;
        }
        return readFromNBT(data);
    }

    /**
     * 1.12 {@code template.takeBlocksFromWorld(new NGTWorld(par1, this), (0,0,0), (xSize-1, ySize-1, zSize-1), true, Blocks.AIR)}.
     * port: the 1.20 StructureTemplate only captures from a real Level, so the same capture is written as structure
     * NBT and loaded: size (xSize-1, ySize-1, zSize-1) — 1.12 passed the last index as the size, so the last layer
     * of each axis is not captured (kept) — air skipped, block entities = the NGTO NBT loaded into the block entity and
     * written back (1.12 readFromNBT / writeToNBT; vanilla NBT upgraded as {@link NGTWorld#getBlockEntity}), without
     * x/y/z. NGTO entities are not captured (NGTWorld has none; 1.12 placement ignored entities anyway).
     */
    public StructureTemplate toTemplate(Level par1) {
        int sx = this.xSize - 1, sy = this.ySize - 1, sz = this.zSize - 1;
        CompoundTag tag = new CompoundTag();
        ListTag size = new ListTag();
        ListTag palette = new ListTag();
        ListTag blocks = new ListTag();
        if (sx >= 1 && sy >= 1 && sz >= 1) {
            Map<net.minecraft.world.level.block.state.BlockState, Integer> ids = new HashMap<>();
            size.add(net.minecraft.nbt.IntTag.valueOf(sx));
            size.add(net.minecraft.nbt.IntTag.valueOf(sy));
            size.add(net.minecraft.nbt.IntTag.valueOf(sz));
            for (int z = 0; z < sz; ++z) {
                for (int y = 0; y < sy; ++y) {
                    for (int x = 0; x < sx; ++x) {
                        BlockSet set = this.getBlockSet(x, y, z);
                        net.minecraft.world.level.block.state.BlockState state = set.toBlockState();
                        if (state.getBlock() == Blocks.AIR) {
                            continue;
                        }
                        Integer id = ids.get(state);
                        if (id == null) {
                            id = ids.size();
                            ids.put(state, id);
                            palette.add(net.minecraft.nbt.NbtUtils.writeBlockState(state));
                        }
                        CompoundTag b = new CompoundTag();
                        ListTag pos = new ListTag();
                        pos.add(net.minecraft.nbt.IntTag.valueOf(x));
                        pos.add(net.minecraft.nbt.IntTag.valueOf(y));
                        pos.add(net.minecraft.nbt.IntTag.valueOf(z));
                        b.put("pos", pos);
                        b.putInt("state", id);
                        CompoundTag te = templateBlockEntityNBT(set, state, new BlockPos(x, y, z));
                        if (te != null) {
                            b.put("nbt", te);
                        }
                        blocks.add(b);
                    }
                }
            }
        } else {
            for (int i = 0; i < 3; i++) size.add(net.minecraft.nbt.IntTag.valueOf(0));
        }
        tag.put("size", size);
        tag.put("palette", palette);
        tag.put("blocks", blocks);
        tag.put("entities", new ListTag());
        StructureTemplate template = new StructureTemplate();
        template.load(net.minecraft.core.registries.BuiltInRegistries.BLOCK.asLookup(), tag);
        return template;
    }

    private static CompoundTag templateBlockEntityNBT(BlockSet set, net.minecraft.world.level.block.state.BlockState state, BlockPos pos) {
        if (!state.hasBlockEntity() || !(state.getBlock() instanceof net.minecraft.world.level.block.EntityBlock eb)) {
            return null;
        }
        try {
            net.minecraft.world.level.block.entity.BlockEntity tile = eb.newBlockEntity(pos, state);
            if (tile == null) {
                return null;
            }
            if (set.nbt != null) {
                CompoundTag nbt = set.nbt.copy();
                tile.load(tile instanceof TileEntityCustom ? nbt : NGTWorld.fixTileEntityNBT(nbt));
            }
            CompoundTag out = tile.saveWithId();
            out.remove("x");
            out.remove("y");
            out.remove("z");
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * アイテムに情報を表示
     */
    @Environment(EnvType.CLIENT)
    public static void addInformation(List list, CompoundTag data, float scale) {
        if (data.contains("ByteData")) {
            data = decompress(data);
        }
        //list.add(EnumChatFormatting.GRAY + StatCollector.translateToLocal("usage.editor."));
        int x = data.getInt("SizeX");
        int y = data.getInt("SizeY");
        int z = data.getInt("SizeZ");
        list.add(ChatFormatting.GRAY + "Size : " + x + " x " + y + " x " + z);
        list.add(ChatFormatting.GRAY + "Scale : " + scale);
    }

    @Deprecated
    public int getLightValue() {
        if (this.lightValue < 0) {
            int brightness = 0;
            for (BlockSet set : this.blockList) {
                int i = set.toBlockState().getLightEmission();
                if (i > 0) {
                    brightness += i;
                } else {
                    --brightness;
                }
            }

            this.lightValue = brightness > 15 ? 15 : (brightness < 0 ? 0 : brightness);

			/*int totalLight = 0;
			int count = 0;
			for(BlockSet set : this.blockList)
			{
				totalLight += set.block.getLightValue();
				++count;
			}
			this.lightValue = totalLight / count;*/
        }
        return this.lightValue;
    }

    public ListTag getEntityList() {
        return this.entityList;
    }

    @Override
    public int hashCode() {
        return ((this.xSize << 20) & 1024) | ((this.ySize << 10) & 1024) | ((this.zSize) & 1024);
    }

    @Override
    public boolean equals(Object obj) {
        if (obj instanceof NGTObject) {
            NGTObject ngto = (NGTObject) obj;
            if (ngto.xSize == this.xSize && ngto.ySize == this.ySize && ngto.zSize == this.zSize) {
                for (int i = 0; i < this.blockList.size(); ++i) {
                    BlockSet set0 = this.blockList.get(i);
                    BlockSet set1 = ngto.blockList.get(i);
                    if (!set0.equals(set1)) {
                        return false;
                    }
                }

                if (this.entityList != null) {
                    return this.entityList.equals(ngto.entityList);
                } else if (ngto.entityList != null) {
                    return false;
                }
                return true;//Entityなし
            }
        }
        return false;
    }
}