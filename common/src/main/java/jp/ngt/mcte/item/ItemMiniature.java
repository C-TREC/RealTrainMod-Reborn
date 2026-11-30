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

package jp.ngt.mcte.item;

import jp.apple.appleextended.log.AppleLogger;
import jp.ngt.mcte.MCTE;
import jp.ngt.mcte.block.MiniatureBlockState;
import jp.ngt.mcte.block.TileEntityMiniature;
import jp.ngt.mcte.editor.EditorManager;
import jp.ngt.ngtlib.block.BlockSet;
import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.ngtlib.block.NGTObject;
import jp.ngt.ngtlib.item.ItemArgHolderBase.ItemArgHolder;
import jp.ngt.ngtlib.item.ItemCustom;
import jp.ngt.ngtlib.item.ItemUtil;
import tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

/**
 * Script API (NGTO Builder / SuperRailBuilder3 / hi03 toolkit packs): {@code MCTE.itemMiniature},
 * {@code ItemMiniature.getNGTObject(nbt)} (the "BlocksData" tag), {@code GuiItemMiniature}.
 */
public class ItemMiniature extends ItemCustom {
    private static float[] offset = new float[3];

    public ItemMiniature() {
        // 1.12 setMaxStackSize(1)
        super(new Item.Properties().stacksTo(1));
    }

    /**
     * 1.12 isValidArmor (Forge SlotArmor#isItemValid): HEAD or CHEST. port: asked by InventoryArmorSlotMixin (the
     * armor slots of the player inventory); shift-click does not equip it, as in 1.12.
     */
    public boolean isValidArmor(ItemStack stack, net.minecraft.world.entity.EquipmentSlot armorType, Entity entity) {
        return armorType == net.minecraft.world.entity.EquipmentSlot.HEAD || armorType == net.minecraft.world.entity.EquipmentSlot.CHEST;
    }

    @Override
    protected InteractionResultHolder<ItemStack> onItemRightClick(ItemArgHolder holder) {
        if (holder.getWorld().isClientSide) {
            LegacyGuiHandler.openGui(holder.getPlayer(), MCTE.MODID, MCTE.guiIdItemMiniature, holder.getWorld(), 0, 0, 0);
        }
        return holder.success();
    }

    @Override
    protected InteractionResultHolder<ItemStack> onItemUse(ItemArgHolder holder, float hitX, float hitY, float hitZ) {
        ItemStack itemStack = holder.getItemStack();
        Level world = holder.getWorld();
        Player player = holder.getPlayer();
        BlockPos pos = holder.getBlockPos();

        if (itemStack.hasTag()) {
            if (!world.isClientSide) {
                BlockPos newPos = ItemUtil.getPlacePos(pos, holder.getFacing());

                if (!player.mayUseItemAt(newPos, holder.getFacing(), itemStack)) {
                    return holder.success();
                }

                BlockState replaced = world.getBlockState(newPos);
                // 1.12 Block#isReplaceable(world, pos)
                if (!replaced.canBeReplaced()) {
                    return holder.success();
                }

                CompoundTag nbt = itemStack.getTag();

                NGTObject object = getNGTObject(nbt);
                if (object != null) {
                    float scale = getScale(nbt);
                    float[] fa = getOffset(nbt);
                    MiniatureMode mode = getMode(nbt);
                    MiniatureBlockState state = getMiniatureBlockState(nbt, itemStack);

                    if (mode == MiniatureMode.original) {
                        this.setOriginalBlocks(player, world, newPos, object);
                    } else {
                        BlockUtil.setBlock(world, newPos, MCTE.miniature, 0, 3);
                        TileEntityMiniature tile = (TileEntityMiniature) world.getBlockEntity(newPos);
                        tile.setRotation(player, MCTE.rotationInterval, false);
                        tile.attachSide = (byte) holder.getFacing().get3DDataValue();
                        tile.setMBState(state);
                        tile.setBlockState(object, scale, fa[0], fa[1], fa[2], mode);

                    }

                    // 1.12 world.playSound(x, y, z, BLOCK_STONE_PLACE, BLOCKS, 1, 1, true): the client-only overload,
                    //  a no-op on the server (kept: no sound)
                    world.playLocalSound((double) newPos.getX() + 0.5D, (double) newPos.getY() + 0.5D, (double) newPos.getZ() + 0.5D, SoundEvents.STONE_PLACE,
                            SoundSource.BLOCKS, 1.0F, 1.0F, true);
                    itemStack.shrink(1);
                }
            }
        } else {
            if (world.isClientSide) {
                LegacyGuiHandler.openGui(player, MCTE.MODID, MCTE.guiIdItemMiniature, player.level(), 0, 0, 0);
            }
        }

        return holder.success();
    }

    private void setOriginalBlocks(Player player, Level world, BlockPos pos, NGTObject ngto) {
        for (int i = 0; i < ngto.xSize; ++i) {
            for (int j = 0; j < ngto.ySize; ++j) {
                for (int k = 0; k < ngto.zSize; ++k) {
                    BlockSet set = ngto.getBlockSet(i, j, k);
                    BlockPos targetPos = pos.offset(i, j, k);
                    //ここからああ
                    AppleLogger.logBlockChange(
                            player,
                            targetPos,
                            set.toBlockState(),
                            "MCTE_DEPLOY"
                    );
                    //終わりいい
                    // port: the exact state of the set (1.12 BlockUtil.setBlock(world, pos, set.block, set.metadata, 3))
                    world.setBlock(pos.offset(i, j, k), set.toBlockState(), 3);
                }
            }
        }
    }

    public static NGTObject getNGTObject(CompoundTag nbt) {
        if (nbt.contains("BlocksData")) {
            CompoundTag data = nbt.getCompound("BlocksData");
            return NGTObject.readFromNBT(data);
        }
        return null;
    }

    public static void setNGTObject(NGTObject obj, CompoundTag nbt) {
        CompoundTag data = obj.writeToNBT();
        nbt.put("BlocksData", data);
    }

    public static float getScale(CompoundTag nbt) {
        if (nbt.contains("Scale")) {
            return nbt.getFloat("Scale");
        } else if (nbt.contains("MinimizeRate"))//互換性
        {
            int i = nbt.getInt("MinimizeRate");
            if (i <= 0) {
                i = 1;
            }
            return 1.0F / (float) i;
        }
        return 1.0F;
    }

    public static void setScale(float scale, CompoundTag nbt) {
        nbt.putFloat("Scale", scale);
    }

    public static float[] getOffset(CompoundTag nbt) {
        offset[0] = nbt.getFloat("OffsetX");
        offset[1] = nbt.getFloat("OffsetY");
        offset[2] = nbt.getFloat("OffsetZ");
        return offset;
    }

    public static void setOffset(CompoundTag nbt, float x, float y, float z) {
        nbt.putFloat("OffsetX", x);
        nbt.putFloat("OffsetY", y);
        nbt.putFloat("OffsetZ", z);
    }

    public static MiniatureMode getMode(CompoundTag nbt) {
        int i = nbt.getByte("Mode");
        return MiniatureMode.values()[i];
    }

    public static void setMode(CompoundTag nbt, MiniatureMode mode) {
        nbt.putByte("Mode", (byte) mode.id);
    }

    public static MiniatureBlockState getMiniatureBlockState(CompoundTag nbt, ItemStack stack) {
        MiniatureBlockState state;
        if (nbt.contains("MBState")) {
            state = MiniatureBlockState.readFromNBT(nbt.getCompound("MBState"), stack);
        } else {
            state = MiniatureBlockState.create(stack);
            state.lightValue = nbt.getByte("LightValue");
        }
        return state;
    }

    public static void setMiniatureBlockState(CompoundTag nbt, MiniatureBlockState state) {
        nbt.put("MBState", state.writeToNBT());
    }

    @Override
    protected void addInformation(ItemArgHolder holder, List<String> list, TooltipFlag flag) {
        if (holder.getItemStack().hasTag()) {
            CompoundTag nbt = holder.getItemStack().getTag();
            CompoundTag data = nbt.getCompound("BlocksData");
            float scale = getScale(nbt);
            NGTObject.addInformation(list, data, scale);
        }
    }

    /**
     * @param par1
     * @param par2 スケール
     */
    public static ItemStack createMiniatureItem(NGTObject par1, float par2, float x, float y, float z, MiniatureMode mode, MiniatureBlockState state) {
        ItemStack stack = new ItemStack(MCTE.itemMiniature, 1);
        CompoundTag nbt = new CompoundTag();
        nbt.put("BlocksData", par1.writeToNBT());
        setScale(par2, nbt);
        setOffset(nbt, x, y, z);
        setMode(nbt, mode);
        setMiniatureBlockState(nbt, state);
        stack.setTag(nbt);
        return stack;
    }

    /**
     * 武器として使用 (1.12 onLeftClickEntity: called before the attack, returning false lets the attack go on).
     * port: 1.20 hurtEnemy runs after a successful attack (Item has no pre-attack hook); the extra damage is dealt there.
     */
    @Override
    public boolean hurtEnemy(ItemStack stack, net.minecraft.world.entity.LivingEntity entity, net.minecraft.world.entity.LivingEntity attacker) {
        if (attacker instanceof Player) {
            this.onLeftClickEntity(stack, (Player) attacker, entity);
        }
        return false;
    }

    public boolean onLeftClickEntity(ItemStack stack, Player player, Entity entity) {
        if (stack.hasTag()) {
            CompoundTag nbt = stack.getTag();
            NGTObject ngto = this.getNGTObject(nbt);
            if (ngto == null) {
                // port: 1.12 NullPointerException (no BlocksData) -> no extra damage
                MCTE.LOGGER.warn("[MCTE] miniature item without BlocksData used as a weapon (1.12 crash), ignored");
                return false;
            }
            float scale = getScale(nbt);
            float power = (ngto.blockList.size() / 16) * scale;
            entity.hurt(entity.damageSources().playerAttack(player), power);
            //NGTLog.debug("at:%f", power);
        }
        return false;
    }

    private static int nextId;

    public enum MiniatureMode {
        miniature(),
        sculpture(),
        original();

        public final int id;

        private MiniatureMode() {
            this.id = nextId++;
        }
    }
}
