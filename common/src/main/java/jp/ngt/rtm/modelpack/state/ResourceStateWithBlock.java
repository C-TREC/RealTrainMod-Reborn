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

import tw.com.c_trec.rtmr.compat.legacy.LegacyBlocks;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.modelset.ModelSetBase;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * the NBT keeps the 1.12 format ("BlockName" = 1.12 registry name, "BlockMetadata" = 1.12 meta), also for
 * states created on 1.20, so a converted 1.12 world and a 1.20 world store the same thing. Vanilla 1.12 names
 * (stone:1, carpet:14, snow, ...) are resolved through the flattening table ({@link LegacyBlocks}); {@link #block}
 * is the resolved 1.20 block (for vanilla blocks the flattened one, e.g. red_carpet).
 */
public class ResourceStateWithBlock<T extends ModelSetBase> extends ResourceState<T> {
    public Block block = Blocks.AIR;//ぬるぽ防止
    public byte meta;
    public String unlocalizedName;
    private BlockState state;
    /** the 1.12 block name written to NBT */
    private String blockName = "minecraft:air";

    public ResourceStateWithBlock(ResourceType type, Object entity) {
        super(type, entity);
    }

    /** 1.12 setBlock(block, meta). A vanilla 1.20 block is stored as its 1.12 name and meta. */
    public void setBlock(Block par2, int par3) {
        ResourceLocation key = BuiltInRegistries.BLOCK.getKey(par2);
        LegacyBlocks.LegacyBlock legacy = "minecraft".equals(key.getNamespace()) ? LegacyBlocks.blockOf(par2.defaultBlockState()) : null;
        if (legacy != null) {
            BlockState s = (par3 == 0) ? par2.defaultBlockState() : null;
            this.setLegacyBlock("minecraft:" + legacy.name, s != null ? LegacyBlocks.metaOf(s) : par3);
        } else {
            this.block = par2;
            this.meta = (byte) par3;
            this.blockName = key.toString();
            this.state = null;
            this.initBlockName();
        }
    }

    /**
     * 1.12 {@code setBlock(Block.getBlockFromName(name), meta)} for a 1.12 block name (pack configs, NBT).
     * Unknown names give air, as Block.getBlockFromName returned null there.
     */
    public void setLegacyBlock(String name, int par3) {
        this.meta = (byte) par3;
        LegacyBlocks.LegacyBlock legacy = LegacyBlocks.byName(name);
        if (legacy != null) {
            this.state = legacy.getState(par3);
            this.block = this.state.getBlock();
            this.blockName = "minecraft:" + legacy.name;
        } else {
            ResourceLocation rl = ResourceLocation.tryParse(name);
            Block b = rl == null ? null : BuiltInRegistries.BLOCK.getOptional(rl).orElse(null);
            this.block = b == null ? Blocks.AIR : b;
            // after the block, from which the next caller of getBlockState makes it
            this.state = null;
            this.blockName = BuiltInRegistries.BLOCK.getKey(this.block).toString();
        }
        this.initBlockName();
    }

    private void initBlockName() {
        Item item = this.block.asItem();
        //空気ブロックとかでnull
        // 1.12: (item == null) ? block.getUnlocalizedName() : new ItemStack(block, 1, meta).getUnlocalizedName(); + ".name"
        String s = (item == net.minecraft.world.item.Items.AIR) ? this.block.getDescriptionId() : jp.ngt.ngtlib.item.ItemUtil.create(this.block, 1, this.meta).getDescriptionId();
        s = s.endsWith(".name") ? s.substring(0, s.length() - 5) : s;
        this.unlocalizedName = s + ".name";
    }

    @Override
    public void readFromNBT(CompoundTag nbt) {
        super.readFromNBT(nbt);
        this.setLegacyBlock(nbt.getString("BlockName"), nbt.getByte("BlockMetadata"));
    }

    @Override
    public CompoundTag writeToNBT() {
        CompoundTag nbt = super.writeToNBT();
        nbt.putString("BlockName", this.blockName);
        nbt.putByte("BlockMetadata", this.meta);
        return nbt;
    }

    public BlockState getBlockState() {
        // read once: chunk compile threads ask as well (BlockSignal) while the client thread takes new data
        BlockState s = this.state;
        if (s == null) {
            this.state = s = jp.ngt.ngtlib.block.BlockUtil.getStateFromMeta(this.block, this.meta);
        }
        return s;
    }
}
