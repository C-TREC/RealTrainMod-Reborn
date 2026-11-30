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

package jp.ngt.mcte.editor;

import jp.ngt.mcte.MCTE;
import jp.ngt.mcte.block.MiniatureBlockState;
import jp.ngt.mcte.item.ItemEditor;
import jp.ngt.mcte.item.ItemMiniature;
import jp.ngt.mcte.item.ItemMiniature.MiniatureMode;
import jp.ngt.mcte.network.PacketEditorBlockData;
import jp.ngt.mcte.network.PacketRenderBlocks;
import jp.ngt.ngtlib.block.BlockSet;
import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.ngtlib.block.NGTObject;
import jp.ngt.ngtlib.entity.EntityCustom;
import jp.ngt.ngtlib.item.ItemUtil;
import jp.ngt.ngtlib.renderer.GLHelper;
import jp.ngt.ngtlib.renderer.GLObject;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.ngtlib.world.NGTWorld;
import tw.com.c_trec.rtmr.compat.legacy.LegacyBlocks;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The selection of one player's editor (server: owned by an {@link Editor}). Also the 2-slot inventory of the
 * editor GUI (1.12 IInventory -> 1.20 Container; the 1.12 method names are kept and delegate).
 */
public class EntityEditor extends EntityCustom implements Container {
    private static final byte XZ_MASK_BIT = 9;
    private static final int XZ_OFFSET = 1 << (XZ_MASK_BIT - 1);

    //BlockPos
    //X,Z_BITS=28bit(<-30000000=0x01C9C380)
    //Y_BITS=64-28*2=8(->0xFF=255)
    public static final EntityDataAccessor<String> PLAYER = SynchedEntityData.defineId(EntityEditor.class, EntityDataSerializers.STRING);
    public static final EntityDataAccessor<BlockPos> START_POS = SynchedEntityData.defineId(EntityEditor.class, EntityDataSerializers.BLOCK_POS);
    public static final EntityDataAccessor<BlockPos> END_POS = SynchedEntityData.defineId(EntityEditor.class, EntityDataSerializers.BLOCK_POS);
    public static final EntityDataAccessor<BlockPos> PASTE_BOX = SynchedEntityData.defineId(EntityEditor.class, EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<BlockPos> CLONE_BOX = SynchedEntityData.defineId(EntityEditor.class, EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Byte> MODE = SynchedEntityData.defineId(EntityEditor.class, EntityDataSerializers.BYTE);

    private Player player;
    private ItemStack[] slots = ItemUtil.getEmptyArray(2);
    public int fillMode = 0;

    private List<EditEntry> entries = Collections.synchronizedList(new ArrayList());

    @Environment(EnvType.CLIENT)
    public NGTObject blocksForRenderer;
    @Environment(EnvType.CLIENT)
    public NGTWorld dummyWorld;
    @Environment(EnvType.CLIENT)
    public GLObject displayList;
    @Environment(EnvType.CLIENT)
    private boolean needsUpdate;

    public EntityEditor(EntityType<? extends EntityEditor> type, Level world) {
        super(type, world);
        this.noCulling = true; // 1.12 ignoreFrustumCheck
    }

    public EntityEditor(Level world) {
        this(MCTE.EDITOR, world);
    }

    protected EntityEditor(Level world, Player player, int x, int y, int z) {
        this(world);

        this.setPlayer(player);
        this.setPos(START_POS, x, y, z);
    }

    @Override
    protected void defineSynchedData()//max:31
    {
        this.entityData.define(PLAYER, "");
        // 1.20 world bottom instead of 1.12 y<=0 (user decision 2026-11-11)
        this.entityData.define(START_POS, this.getUnsetPos());
        this.entityData.define(END_POS, this.getUnsetPos());
        this.entityData.define(PASTE_BOX, BlockPos.ZERO);
        this.entityData.define(CLONE_BOX, new BlockPos(XZ_OFFSET, 0, XZ_OFFSET));
        this.entityData.define(MODE, Byte.valueOf((byte) 0));
    }

    @Override
    public void syncData() {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag nbt) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag nbt) {
    }

    @Override
    public void onUpdate() {
        super.onUpdate();

        if (this.getPlayer() != null) {
            this.setPos(this.getPlayer().getX(), this.getPlayer().getY(), this.getPlayer().getZ());
        }

        if (!this.level().isClientSide) {
            if (this.getPlayer() == null || this.getPlayer().isRemoved()) {
                this.setDead();
            }

            if (!this.entries.isEmpty()) {
                for (EditEntry entry : this.entries) {
                    entry.edit();
                }
                this.entries.clear();
            }
        }
    }

    @Override
    public void setDead() {
        super.setDead();

        if (this.level().isClientSide) {
            Client.deleteGLList(this);
        } else {
            EditorManager.INSTANCE.remove(this);
        }
    }

    //パケット受信時にeditor.editBlocks()するとConcurrentModificationException発生する場合があるので
    //プールしてonUpdate()で処理
    public void post(EditEntry entry) {
        this.entries.add(entry);
    }

    /** 1.12 setPositionAndRotationDirect: ignored (the position follows the player on each side) */
    @Override
    public void lerpTo(double par1, double par3, double par5, float par7, float par8, int par9, boolean teleport) {
    }

    /**
     * @param selectSide Blockそのものではなく、その側面(=空気ブロック)を選択するか
     */
    public BlockHitResult getTarget(boolean selectSide) {
        Player player = this.getPlayer();
        if (player != null) {
            byte mode = this.getEditMode();
            boolean flag = (mode == Editor.EditMode_0 || mode == Editor.EditMode_VisibleBox_0);
            return ItemEditor.getTarget(player, flag, selectSide);
        }
        return null;
    }

    public Player getPlayer() {
        if (this.player == null) {
            String name = this.entityData.get(PLAYER);
            this.player = EditorManager.getPlayerEntityByName(this.level(), name);
        }
        return this.player;
    }

    public void setPlayer(Player par1) {
        this.player = par1;
        this.entityData.set(PLAYER, EditorManager.getName(par1));
    }

    public int[] getPos(EntityDataAccessor<BlockPos> type) {
        return BlockUtil.toArray(this.entityData.get(type));
    }

    public void setPos(EntityDataAccessor<BlockPos> type, int x, int y, int z) {
        if (type == START_POS) {
            //終点を初期化
            this.entityData.set(END_POS, this.getUnsetPos());
        }
        this.entityData.set(type, new BlockPos(x, y, z));
    }

    /**
     * port: 1.12 marked an unset start / end with BlockPos.ORIGIN and accepted y &gt; 0 (the 1.12 world was 0..255).
     * 1.20 worlds go below 0: unset = (0, world bottom - 1, 0), set = y at or above the world bottom (as the RTM
     * port treats 1.12 "y &lt;= 0" checks).
     */
    // 1.20 world bottom instead of 1.12 y<=0 (user decision 2026-11-11)
    public int getUnsetY() {
        return this.level().getMinBuildHeight() - 1;
    }

    public BlockPos getUnsetPos() {
        return new BlockPos(0, this.getUnsetY(), 0);
    }

    public boolean isSelectEnd() {
        int[] start = this.getPos(START_POS);
        int[] end = this.getPos(END_POS);
        // 1.20 world bottom instead of 1.12 y<=0 (user decision 2026-11-11):
        // 1.12 "y > 0" (world 0..255, unset = 0,0,0) -> y at or above the world bottom (unset = below it)
        return start[1] > this.getUnsetY() && end[1] > this.getUnsetY();//両方のYが1以上
    }

    /**
     * @return {x, y, z, repeat} 相対座標
     */
    public int[] getCloneBox() {
        int[] ia = this.getPos(CLONE_BOX);
        int mask = (1 << XZ_MASK_BIT) - 1;
        int x = (ia[0] & mask) - XZ_OFFSET;
        int z = (ia[2] & mask) - XZ_OFFSET;
        int r = (ia[0] >> XZ_MASK_BIT) + ((ia[2] >> XZ_MASK_BIT) << 4);
        return new int[]{x, ia[1], z, r};
    }

    public void setCloneBox(int x, int y, int z, int r) {
        //BlockPos内で座標がマスクされるので、Yに大きい値は設定できない
        r = Mth.clamp(r, 0, 255);
        //x:9bit + r:下4bit
        x = Mth.clamp(x, -256, 255) + XZ_OFFSET + ((r & 0xF) << XZ_MASK_BIT);
        //z:9bit + r:上4bit
        z = Mth.clamp(z, -256, 255) + XZ_OFFSET + ((r >> 4) << XZ_MASK_BIT);
        this.setPos(CLONE_BOX, x, y, z);
    }

    public boolean hasCloneBox() {
        int[] ia = this.getCloneBox();
        return ia[3] > 0;//repが1以上
    }

    public byte getEditMode() {
        return this.entityData.get(MODE);
    }

    public void setEditMode(byte par1) {
        this.entityData.set(MODE, Byte.valueOf(par1));
    }

    /**
     * @param index 0 or 1
     */
    public Block getSlotBlock(int index) {
        ItemStack stack = this.slots[index];
        if (stack == null) {
            return Blocks.AIR;
        } else {
            return Block.byItem(stack.getItem());
        }
    }

    /**
     * @param index 0 or 1
     */
    public int getSlotBlockMetadata(int index) {
        ItemStack stack = this.slots[index];
        return (stack == null) ? 0 : getLegacyItemMetadata(stack, Block.byItem(stack.getItem()));
    }

    /**
     * port: 1.12 {@code stack.getItemDamage()} of a block item = the metadata the editor places with
     * {@code Block.getBlockFromItem(item)}. 1.20 vanilla block items carry no metadata (red wool is its own item):
     * the lowest 1.12 metadata of the legacy block whose state is this 1.20 block (red_wool -&gt; wool:14,
     * oak_stairs -&gt; 0, oak_log -&gt; 0), through {@link LegacyBlocks}. Other blocks: the item damage as in 1.12.
     */
    public static int getLegacyItemMetadata(ItemStack stack, Block block) {
        if (block != null && block != Blocks.AIR && "minecraft".equals(BuiltInRegistries.BLOCK.getKey(block).getNamespace())) {
            LegacyBlocks.LegacyBlock legacy = LegacyBlocks.blockOf(block.defaultBlockState());
            if (legacy != null) {
                for (int meta = 0; meta < 16; ++meta) {
                    if (legacy.getState(meta).getBlock() == block) {
                        return meta;
                    }
                }
            }
        }
        return ItemUtil.getMetadata(stack);
    }

    /**
     * port: 1.12 {@code block.getMetaFromState(state)} of a world block, which MCTE compares with the slot metadata:
     * the pre-flattening metadata for vanilla states ({@link LegacyBlocks}), else {@link BlockUtil#getMetadata}.
     */
    public static int getLegacyMetadata(net.minecraft.world.level.block.state.BlockState state) {
        return BlockSet.ofState(0, -1, 0, state, null).metadata;
    }

    public void dropMiniature(NGTObject par1, float par2) {
        ItemStack stack = ItemMiniature.createMiniatureItem(par1, par2, 0.0F, 0.0F, 0.0F, MiniatureMode.miniature, MiniatureBlockState.create((ItemStack) null));
        this.spawnAtLocation(stack, 1.0F);
    }

    /**
     * Clientのブロックリストの更新
     */
    public void updateBlockList(NGTObject ngto) {
        MCTE.NETWORK_WRAPPER.sendToAll(new PacketRenderBlocks(this, ngto));
    }

    // 1.12 doBlockCollisions (empty): 1.20 Entity#checkInsideBlocks
    @Override
    protected void checkInsideBlocks() {
    }

    @Environment(EnvType.CLIENT)
    public void setUpdate(boolean par1) {
        this.needsUpdate = par1;
        if (par1) {
            this.dummyWorld = new NGTWorld(NGTUtil.getClientWorld(), this.blocksForRenderer);
        }
    }

    @Environment(EnvType.CLIENT)
    public boolean shouldUpdate() {
        return this.needsUpdate;
    }

    /** 1.12 Entity#shouldRenderInPass */
    public boolean shouldRenderInPass(int pass) {
        return pass == 1;
    }

    //Container (1.12 IInventory)********************************************************************/

    public int getSizeInventory() {
        return this.slots.length;
    }

    public ItemStack getStackInSlot(int par1) {
        return this.slots[par1];
    }

    public ItemStack decrStackSize(int par1, int par2) {
        if (!this.slots[par1].isEmpty()) {
            ItemStack itemstack;
            if (this.slots[par1].getCount() <= par2) {
                itemstack = this.slots[par1];
                this.slots[par1] = ItemStack.EMPTY;
                return itemstack;
            } else {
                itemstack = this.slots[par1].split(par2);
                if (this.slots[par1].getCount() == 0) {
                    this.slots[par1] = ItemStack.EMPTY;
                }
                return itemstack;
            }
        }
        // port: 1.12 returned null (NPE in the caller); EMPTY
        return ItemStack.EMPTY;
    }

    public ItemStack removeStackFromSlot(int par1) {
        if (!this.slots[par1].isEmpty()) {
            ItemStack itemstack = this.slots[par1];
            this.slots[par1] = ItemStack.EMPTY;
            return itemstack;
        } else {
            return ItemStack.EMPTY;
        }
    }

    public void setInventorySlotContents(int par1, ItemStack par2) {
        this.slots[par1] = par2;
        if (!par2.isEmpty() && par2.getCount() > this.getInventoryStackLimit()) {
            par2.setCount(this.getInventoryStackLimit());
        }
    }

    public String getInventoryName() {
        return "Inventory_Editor";
    }

    public int getInventoryStackLimit() {
        return 1;
    }

    public void markDirty() {
    }

    public void openInventory(Player player) {
    }

    public void closeInventory(Player player) {
    }

    public boolean isItemValidForSlot(int id, ItemStack stack) {
        return true;
    }

    public void clear() {
        // TODO 自動生成されたメソッド・スタブ
    }

    @Override
    public boolean isEmpty() {
        for (ItemStack stack : this.slots) {
            if (!stack.isEmpty() && stack.getCount() > 0) {
                return false;
            }
        }
        return true;
    }

    public boolean isUsableByPlayer(Player player) {
        return true;
    }

    @Override
    public int getContainerSize() {
        return this.getSizeInventory();
    }

    @Override
    public ItemStack getItem(int slot) {
        return this.getStackInSlot(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int count) {
        return this.decrStackSize(slot, count);
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return this.removeStackFromSlot(slot);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        this.setInventorySlotContents(slot, stack);
    }

    @Override
    public int getMaxStackSize() {
        return this.getInventoryStackLimit();
    }

    @Override
    public void setChanged() {
        this.markDirty();
    }

    @Override
    public boolean stillValid(Player player) {
        return this.isUsableByPlayer(player);
    }

    @Override
    public void startOpen(Player player) {
        this.openInventory(player);
    }

    @Override
    public void stopOpen(Player player) {
        this.closeInventory(player);
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return this.isItemValidForSlot(slot, stack);
    }

    @Override
    public void clearContent() {
        this.clear();
    }

    //IO************************************************************************/

    @Environment(EnvType.CLIENT)
    public void importBlocks(File file, float scale) {
        NGTObject obj = NGTObject.importFromFile(file, scale);
        if (obj != null) {
            MCTE.NETWORK_WRAPPER.sendToServer(new PacketEditorBlockData(this, obj.writeToNBT()));
        }
    }

    /**
     * Server Only
     */
    public void importBlocksFromNBT(CompoundTag nbt) {
        NGTObject ngto = NGTObject.readFromNBT(nbt);
        Editor editor = EditorManager.INSTANCE.getEditor(this.getPlayer());
        if (ngto != null && editor != null) {
            editor.loadData(ngto);
            this.setPos(PASTE_BOX, ngto.xSize, ngto.ySize, ngto.zSize);
            this.updateBlockList(ngto);
        }
    }

    @Environment(EnvType.CLIENT)
    private static final class Client {
        static void deleteGLList(EntityEditor editor) {
            GLHelper.deleteGLList(editor.displayList);
        }
    }
}
