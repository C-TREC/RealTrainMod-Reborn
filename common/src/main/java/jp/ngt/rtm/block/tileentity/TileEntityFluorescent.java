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

package jp.ngt.rtm.block.tileentity;

import tw.com.c_trec.rtmr.ngtlib.block.ITickableTileEntity;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.modelpack.ResourceType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

@SuppressWarnings("rawtypes")
public class TileEntityFluorescent extends TileEntityOrnament implements ITickableTileEntity, tw.com.c_trec.rtmr.ngtlib.block.LegacyLight.ILightValueTile {
    private int count = 0;
    /** port: the light value of the last relight (1.12 queried the random value on every relight) */
    private int flickerLight = -1;
    public byte dirF;

    public TileEntityFluorescent(BlockPos pos, BlockState state) {
        super(NGTRegHandler.getTileEntityType(TileEntityFluorescent.class), pos, state);
    }

    @Override
    public void readFromNBT(CompoundTag nbt) {
        super.readFromNBT(nbt);
        this.dirF = nbt.getByte("dir");
    }

    @Override
    public CompoundTag writeToNBT(CompoundTag nbt) {
        super.writeToNBT(nbt);
        nbt.putByte("dir", this.dirF);
        return nbt;
    }

    public byte getDir() {
        return this.dirF;
    }

    public void setDir(byte byte0) {
        this.dirF = byte0;
    }

    @Override
    public void update() {
        if (this.getBlockMetadata() == 2) {
            ++this.count;
            if (this.count == 3) {
                //明るさ更新
                this.flickerLight = randomLight(); // 1.12 relight: the light state property is synced after this update
                this.level.getChunkSource().getLightEngine().checkBlock(this.getPos());
                this.count = 0;
            }
        }
    }

    private static int randomLight() {
        switch (jp.ngt.ngtlib.math.NGTMath.RANDOM.nextInt(4)) {
            case 0:
                return 0;
            case 1:
                return 4;
            case 2:
                return 8;
            default:
                return 12;
        }
    }

    /**
     * 1.12 BlockFluorescent#getLightValue (see tw.com.c_trec.rtmr.ngtlib.block.LegacyLight): meta 2 flickers, else 15
     */
    @Override
    public int getLightValue() {
        if (this.getBlockMetadata() == 2) {
            if (this.flickerLight < 0) {
                this.flickerLight = randomLight();
            }
            return this.flickerLight;
        }
        return 15;
    }

    @Override
    public ResourceType getSubType() {
        return RTMResource.ORNAMENT_LAMP;
    }

    @Override
    public void setRotation(Player player, float rotationInterval, boolean synch) {
        int yaw = Mth.floor(NGTMath.normalizeAngle(-player.getYRot() + 180.0D + (rotationInterval / 2.0D)) / (double) rotationInterval);
        if (this.dirF >= 4) {
            yaw += 90 / rotationInterval;
        }

        if (this.dirF == 1 || this.dirF == 7) {
            yaw += 180 / rotationInterval;
        }
        this.setRotation((float) yaw * rotationInterval, synch);
    }
}
