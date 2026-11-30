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

import tw.com.c_trec.rtmr.ngtlib.block.ILegacyMetaBlock;

import tw.com.c_trec.rtmr.compat.legacy.LegacyBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Locale;

/**
 * 1.12 block + metadata (+ tile entity NBT), the element of {@link NGTObject}.
 * <p>
 * port: NBT keeps the 1.12 form ({@code Block} = 1.12 registry name, {@code Meta} = 1.12 metadata). Reading resolves
 * it like 1.12 {@code Block.getBlockFromName} (lower case, numeric id fallback), the pre-flattening vanilla names /
 * metadata through {@link LegacyBlocks} (the vanilla world upgrade table), so {@link #toBlockState()} gives the exact
 * 1.20 state (stairs facing, wool colour ...). {@link #block} is the resolved 1.20 block.
 */
public class BlockSet implements Comparable<BlockSet> {
    public static final BlockSet AIR = new BlockSet(Blocks.AIR, 0);

    public final int x;
    public final int y;
    public final int z;
    public final Block block;
    public final byte metadata;
    public final CompoundTag nbt;

    private final int blockId;//hashCode()の負荷低減
    /** port: the exact 1.20 state when it is known (read from NBT / captured from a world), else null */
    private final BlockState state;
    /** port: the 1.12 registry name written to NBT, null = derived from {@link #block} */
    private final String legacyName;

    /**
     * @param par1 Block
     * @param par2 MetaData
     *
     */
    public BlockSet(Block par1, int par2) {
        this(0, -1, 0, par1, par2);
    }

    public BlockSet(Block par1, int par2, CompoundTag par3) {
        this(0, -1, 0, par1, par2, par3);
    }

    /**
     * @param par1 x
     * @param par2 y
     * @param par3 z
     * @param par4 Block
     * @param par5 MetaData
     *
     */
    public BlockSet(int par1, int par2, int par3, Block par4, int par5) {
        this(par1, par2, par3, par4, par5, null);
    }

    public BlockSet(int par1, int par2, int par3, Block par4, int par5, CompoundTag par6) {
        this(par1, par2, par3, par4, par5, par6, null, null);
    }

    // port: a 1.12 block given by a pack script (Blocks.xxx, World / IBlockState / BlockUtil.getBlock give a LegacyBlock
    // for vanilla blocks): the state of that block and metadata, as 1.12 block.getStateFromMeta(meta) (NGTO Builder 2:
    // new BlockSet(Blocks.stone, 0) for the flat / mountain tools, new BlockSet(getBlock(...), getMetadata(...)))

    public BlockSet(LegacyBlocks.LegacyBlock par1, int par2) {
        this(0, -1, 0, par1, par2, null);
    }

    public BlockSet(LegacyBlocks.LegacyBlock par1, int par2, CompoundTag par3) {
        this(0, -1, 0, par1, par2, par3);
    }

    public BlockSet(int par1, int par2, int par3, LegacyBlocks.LegacyBlock par4, int par5) {
        this(par1, par2, par3, par4, par5, null);
    }

    public BlockSet(int par1, int par2, int par3, LegacyBlocks.LegacyBlock par4, int par5, CompoundTag par6) {
        this(par1, par2, par3, par4.getState(par5).getBlock(), par5, par6, par4.getState(par5), "minecraft:" + par4.name);
    }

    private BlockSet(int par1, int par2, int par3, Block par4, int par5, CompoundTag par6, BlockState state, String legacyName) {
        this.x = par1;
        this.y = par2;
        this.z = par3;
        this.block = par4;
        this.metadata = (byte) par5;
        this.nbt = par6;
        this.state = state;
        this.legacyName = legacyName;

        this.blockId = par4 == null ? 0 : BuiltInRegistries.BLOCK.getId(par4);
    }

    /** port: a BlockSet of an exact 1.20 state (NBT gets its 1.12 name / metadata) */
    public static BlockSet ofState(int x, int y, int z, BlockState state, CompoundTag nbt) {
        Block block = state.getBlock();
        ResourceLocation key = BuiltInRegistries.BLOCK.getKey(block);
        LegacyBlocks.LegacyBlock legacy = "minecraft".equals(key.getNamespace()) ? LegacyBlocks.blockOf(state) : null;
        if (legacy != null) {
            return new BlockSet(x, y, z, block, LegacyBlocks.metaOf(state), nbt, state, "minecraft:" + legacy.name);
        }
        return new BlockSet(x, y, z, block, BlockUtil.getMetadata(state), nbt, state, key.toString());
    }

    public boolean hasNBT() {
        return this.nbt != null;
    }

    /**
     * @return NBTをセットした新しいBlockSet
     */
    public BlockSet setNBT(CompoundTag nbt) {
        return new BlockSet(0, -1, 0, this.block, this.metadata, nbt, this.state, this.legacyName);
    }

    /**
     * 座標保存しない
     */
    public static BlockSet readFromNBT(CompoundTag nbt) {
        String name = nbt.getString("Block");
        int meta = 0;
        if (nbt.contains("Meta", 3)) {
            meta = nbt.getInt("Meta");//データ互換性
        } else {
            meta = nbt.getByte("Meta");
        }

        Resolved r = resolve(name, meta);
        if (r == null) {
            return AIR;
        }

        if (nbt.contains("TagData")) {
            CompoundTag tagCompound = nbt.getCompound("TagData");
            return new BlockSet(0, -1, 0, r.state.getBlock(), meta, tagCompound, r.state, r.name);
        } else {
            return new BlockSet(0, -1, 0, r.state.getBlock(), meta, null, r.state, r.name);
        }
    }

    private record Resolved(BlockState state, String name) {
    }

    /**
     * port: 1.12 {@code Block.getBlockFromName(name)} + {@code getStateFromMeta(meta)}. The name is lower-cased and
     * split at the first colon as 1.12 ResourceLocation did ("RTM:rtm:slot" is no block, as in 1.12); vanilla names
     * and numeric ids go through the flattening table. Null when 1.12 found no block (then BlockSet.AIR).
     */
    private static Resolved resolve(String name, int meta) {
        String lower = name.toLowerCase(Locale.ROOT);
        int i = lower.indexOf(':');
        String ns = i >= 0 ? lower.substring(0, i) : "minecraft";
        String path = i >= 0 ? lower.substring(i + 1) : lower;
        if ("minecraft".equals(ns)) {
            LegacyBlocks.LegacyBlock legacy = LegacyBlocks.byName(path);
            if (legacy != null) {
                return new Resolved(legacy.getState(meta), "minecraft:" + legacy.name);
            }
        }
        ResourceLocation rl = ResourceLocation.tryBuild(ns, path);
        if (rl != null && BuiltInRegistries.BLOCK.containsKey(rl)) {
            Block block = BuiltInRegistries.BLOCK.get(rl);
            return new Resolved(BlockUtil.getStateFromMeta(block, meta), rl.toString());
        }
        try {
            LegacyBlocks.LegacyBlock legacy = LegacyBlocks.byId(Integer.parseInt(name));
            if (legacy != null) {
                return new Resolved(legacy.getState(meta), "minecraft:" + legacy.name);
            }
        } catch (NumberFormatException e) {
            ;
        }
        return null;
    }

    /**
     * 座標保存しない
     */
    public CompoundTag writeToNBT() {
        CompoundTag nbt = new CompoundTag();
        String name = this.legacyName != null ? this.legacyName : legacyNameOf(this.block);
        if (name == null) {
            return nbt;
        }

        nbt.putString("Block", name);
        nbt.putByte("Meta", (byte) this.metadata);
        if (this.nbt != null) {
            nbt.put("TagData", this.nbt);
        }
        return nbt;
    }

    /** port: 1.12 registry name of a 1.20 block (the pre-flattening name for vanilla blocks) */
    private static String legacyNameOf(Block block) {
        ResourceLocation key = BuiltInRegistries.BLOCK.getKey(block);
        if ("minecraft".equals(key.getNamespace())) {
            LegacyBlocks.LegacyBlock legacy = LegacyBlocks.blockOf(block.defaultBlockState());
            if (legacy != null) {
                return "minecraft:" + legacy.name;
            }
        }
        return key.toString();
    }

    public static BlockSet toBlockSet(BlockPos pos) {
        return new BlockSet(pos.getX(), pos.getY(), pos.getZ(), (Block) null, 0);
    }

    public BlockPos toBlockPos() {
        return new BlockPos(this.x, this.y, this.z);
    }

    /**
     * 1.12 {@code block.getStateFromMeta(metadata)}. port: exact when the set was read from NBT; for a 1.20 vanilla
     * block given with a 1.12 metadata, the flattened state of that metadata when it is the same block (stairs
     * facing, log axis ...), else the default state.
     */
    public BlockState toBlockState() {
        if (this.state != null) {
            return this.state;
        }
        // the vanilla case (flattened state of the 1.12 metadata when it is the same block) is in BlockUtil
        return BlockUtil.getStateFromMeta(this.block, this.metadata);
    }

    public static BlockSet getBlockSet(Level world, int x, int y, int z, boolean savePos) {
        BlockState state = world.getBlockState(new BlockPos(x, y, z));
        CompoundTag nbt = null;
        if (state.hasBlockEntity()) {
            BlockEntity tile = BlockUtil.getTileEntity(world, x, y, z);
            if (tile != null) {
                nbt = new CompoundTag();
                if (tile instanceof TileEntityCustom) {
                    nbt = ((TileEntityCustom) tile).writeToNBT(nbt);
                } else {
                    nbt = tile.saveWithFullMetadata();
                    // port: marks 1.20 NBT so NGTWorld#fixTileEntityNBT does not upgrade it as 1.12 data
                    nbt.putInt("DataVersion", net.minecraft.SharedConstants.getCurrentVersion().getDataVersion().getVersion());
                }
            }
        }

        // port: keeps the exact 1.20 state (1.12 block + getMetaFromState lost nothing there)
        if (savePos) {
            return ofState(x, y, z, state, nbt);
        } else {
            return ofState(0, -1, 0, state, nbt);
        }
    }

    /**
     * Mapのキーとして使用可能な形に変換(Y<0)
     */
    public BlockSet asKey() {
        BlockSet set = new BlockSet(0, -1, 0, this.block, this.metadata, this.nbt, this.state, this.legacyName);
        return set;
    }

    @Override
    public boolean equals(Object par1) {
        if (par1 instanceof BlockSet) {
            BlockSet bs = (BlockSet) par1;
            boolean flagMeta = this.block == bs.block && bs.metadata == this.metadata;
            boolean falgNBT = (this.nbt != null && bs.nbt != null) ? (this.nbt.equals(bs.nbt)) : true;
            if (this.y < 0 && bs.y < 0) {
                return flagMeta && falgNBT;
            }
            return bs.x == this.x && bs.y == this.y && bs.z == this.z && flagMeta && falgNBT;
        }
        return false;
    }

    @Override
    public int hashCode() {
        return this.blockId;
    }

    /**
     * Y>=0の場合、正常な結果を返さないので注意
     */
    @Override
    public int compareTo(BlockSet obj) {
        //Comparable実装するとMapが早くなるそう
        //本当はY<0とそうでないときで分けるべき
        return this.blockId - obj.blockId;
    }
}
