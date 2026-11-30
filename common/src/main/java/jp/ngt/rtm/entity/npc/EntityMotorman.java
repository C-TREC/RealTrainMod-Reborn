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

package jp.ngt.rtm.entity.npc;

import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.io.NGTText;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.RTMEntity;
import tw.com.c_trec.rtmr.compat.gui.LegacyGuiHandler;
import jp.ngt.rtm.entity.ai.EntityAIDriveWithMacro;
import jp.ngt.rtm.entity.ai.EntityAIDrivingWithDiagram;
import jp.ngt.rtm.entity.ai.EntityAIDrivingWithSignal;
import jp.ngt.rtm.entity.npc.macro.TrainCommand;
import jp.ngt.rtm.network.PacketNotice;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.WritableBookItem;
import net.minecraft.world.level.Level;

import java.io.File;
import java.io.IOException;
import java.util.List;

public class EntityMotorman extends EntityNPC {
    private static final EntityDataAccessor<ItemStack> HELD_ITEM = SynchedEntityData.defineId(EntityMotorman.class, EntityDataSerializers.ITEM_STACK);

    private EntityAIDriveWithMacro aiMacro;

    public EntityMotorman(EntityType<? extends EntityMotorman> type, Level world) {
        super(type, world);
        this.myRole = Role.MOTORMAN;
        this.aiMacro = new EntityAIDriveWithMacro(this);
        this.goalSelector.removeAllGoals(goal -> true);
        this.goalSelector.addGoal(1, new FloatGoal(this));
        this.goalSelector.addGoal(2, this.aiMacro);
        this.goalSelector.addGoal(3, new EntityAIDrivingWithDiagram(this));
        this.goalSelector.addGoal(4, new EntityAIDrivingWithSignal(this));
        this.goalSelector.addGoal(5, new RandomStrollGoal(this, SPEED));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
    }

    public EntityMotorman(Level world) {
        this(RTMEntity.MOTORMAN, world);
    }

    public EntityMotorman(Level world, Player player) {
        this(world);
        this.setOwnerUUID(player.getUUID());
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(HELD_ITEM, new ItemStack(Items.APPLE));
    }

    @Override
    public void aiStep() {
        this.myRole = Role.MOTORMAN;
        this.roleChanged = false;
        super.aiStep();
    }

    @Override
    public void addAdditionalSaveData(CompoundTag nbt) {
        super.addAdditionalSaveData(nbt);
        if (this.getDiagram() != null) {
            CompoundTag diagramNBT = new CompoundTag();
            ItemStack itemstack = this.getDiagram();
            itemstack.save(diagramNBT);
            ListTag nbttaglist = new ListTag();
            nbttaglist.add(diagramNBT);
            nbt.put("DiagramRTM", nbttaglist);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag nbt) {
        super.readAdditionalSaveData(nbt);
        if (nbt.contains("DiagramRTM")) {
            ListTag nbttaglist = nbt.getList("DiagramRTM", Tag.TAG_COMPOUND);
            CompoundTag diagramNBT = nbttaglist.getCompound(0);
            ItemStack itemstack = ItemStack.of(diagramNBT);
            this.setDiagram(itemstack);
        }
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (!this.level().isClientSide && this.hasDiagram()) {
            this.spawnAtLocation(this.getDiagram(), 1.0F);
        }
    }

    /**
     * 1.12 processInteract (returned false: the held item is used afterwards as usual)
     */
    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (player.level().isClientSide) {
            LegacyGuiHandler.openGui(player, RTMCore.MODID, RTMCore.guiIdMotorman, player.level(), this.getId(), 0, 0);
        }

        ItemStack itemstack = player.getInventory().getSelected();
        if (itemstack.getItem() instanceof WritableBookItem) {
            if (!this.level().isClientSide) {
                this.setDiagram(itemstack.copy());
            }
            itemstack.shrink(1);
        }
        return InteractionResult.PASS;
    }

    @Environment(EnvType.CLIENT)
    public void setMacro(File file) throws IOException {
        List<String> list = NGTText.readText(file, "");
        StringBuilder sb = new StringBuilder("TMacro");
        for (String s : list) {
            sb.append(TrainCommand.SEPARATOR);
            sb.append(s);
        }
        RTMCore.NETWORK_WRAPPER.sendToServer(new PacketNotice(PacketNotice.Side_SERVER, sb.toString(), this));
        NGTLog.sendChatMessage(NGTUtil.getClientPlayer(), "Set macro : " + file.getName());
    }

    public void setMacro(String[] args) {
        this.aiMacro.setMacro(args);
    }

    public boolean hasDiagram() {
        ItemStack itemstack = this.getDiagram();
        return itemstack != null && itemstack.getItem() instanceof WritableBookItem;
    }

    public ItemStack getDiagram() {
        return this.entityData.get(HELD_ITEM);
    }

    public void setDiagram(ItemStack par1) {
        this.entityData.set(HELD_ITEM, par1);
    }

    @Override
    public boolean isMotorman() {
        return true;
    }
}
