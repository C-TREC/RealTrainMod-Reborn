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

package jp.ngt.rtm.entity;

import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.rtm.electric.TileEntityDummyEW;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

public abstract class EntityElectricalWiring extends EntityInstalledObject {
    public final TileEntityDummyEW tileEW;

    public EntityElectricalWiring(EntityType<?> type, Level world) {
        super(type, world);
        this.tileEW = new TileEntityDummyEW(this);
        this.tileEW.setLevel(world);
    }

    @Override
    protected void readEntityFromNBT(CompoundTag nbt) {
        super.readEntityFromNBT(nbt);
        this.tileEW.readFromNBT(nbt);
    }

    @Override
    protected void writeEntityToNBT(CompoundTag nbt) {
        super.writeEntityToNBT(nbt);
        this.tileEW.writeToNBT(nbt);
    }

    @Override
    public void onUpdate() {
        super.onUpdate();

        // 1.12: the tile position was still unset (0, 0, 0). port: y <= 0 is a valid height on 1.20, where this
        // re-sets the (same) position every tick, as 1.12 did for an entity at y = 0
        if (this.tileEW.getPos().getY() <= 0) {
            this.setTilePos();
        }

        this.tileEW.update();
    }

    private void setTilePos() {
        int x = NGTMath.floor(this.getX());
        int y = NGTMath.floor(this.getY());
        int z = NGTMath.floor(this.getZ());
        this.tileEW.setPos(new BlockPos(x, y, z));
    }

    @Override
    public boolean processInitialInteract(Player player, InteractionHand hand) {
        if (this.level().isClientSide) {
            return true;
        } else if (this.tileEW.onRightClick(player)) {
            return true;
        }
        return super.processInitialInteract(player, hand);
    }

    public abstract int getElectricity();

    public abstract void setElectricity(int par1);
}
