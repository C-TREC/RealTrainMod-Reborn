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

import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.modelset.ModelSetMachine;
import jp.ngt.rtm.sound.SoundPlayer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

@SuppressWarnings("rawtypes")
public class TileEntityCrossingGate extends TileEntityMachineBase implements jp.ngt.rtm.modelpack.DataFormProvider {
    /**
     * 棒の動き
     */
    public int barMoveCount = 0;
    /**
     * ライト点滅
     */
    public int lightCount = -1;
    private int tickCountOnActive;
    private SoundPlayer soundPlayer = SoundPlayer.create();//NoClassナントカ対策

    public TileEntityCrossingGate(BlockPos pos, BlockState state) {
        super(NGTRegHandler.getTileEntityType(TileEntityCrossingGate.class), pos, state);
    }

    @Override
    public void update() {
        super.update();

        if (this.level.getBestNeighborSignal(this.getPos()) > 0) {
            if (this.barMoveCount < 90) {
                ++this.barMoveCount;
            }

            this.tickCountOnActive = (this.tickCountOnActive + 1) % 360;
            if (this.lightCount < 0) {
                this.lightCount = 0;
            } else if (this.tickCountOnActive % 10 == 0) {
                this.lightCount = (this.lightCount + 1) % 2;
            }

            if (this.level.isClientSide) {
                ModelSetMachine set = this.getResourceState().getResourceSet();
                if (!this.soundPlayer.isPlaying() && set.getConfig().sound_Running != null) {
                    this.soundPlayer.playSound(this, set.getConfig().sound_Running, true);
                }
            }
        } else {
            if (this.barMoveCount > 0) {
                --this.barMoveCount;
            }
            this.tickCountOnActive = 0;
            this.lightCount = -1;

            if (this.level.isClientSide) {
                if (this.soundPlayer.isPlaying()) {
                    this.soundPlayer.stopSound();
                }
            }
        }
    }

    @Override
    public void onActivate() {
    }

    @Override
    public void updateResourceState() {
        super.updateResourceState();

        if (this.level != null && this.level.isClientSide) {
            this.soundPlayer.stopSound();
            this.soundPlayer = SoundPlayer.create();
        }
    }

    /**
     * port: 1.12 onChunkUnload + invalidate; 1.20 calls setRemoved for both
     */
    @Override
    public void setRemoved() {
        super.setRemoved();
        this.stopSoundOnClient();
    }

    private void stopSoundOnClient() {
        if (this.level != null && this.level.isClientSide) {
            this.soundPlayer.stopSound();
        }
    }

    @Override
    @Environment(EnvType.CLIENT)
    public AABB getRenderBoundingBox() {
        float[] box = this.getResourceState().getResourceSet().getConfig().renderAABB;
        BlockPos pos = this.getPos();
        AABB aabb = new AABB(
                pos.getX() + box[0], pos.getY() + box[1], pos.getZ() + box[2],
                pos.getX() + box[3], pos.getY() + box[4], pos.getZ() + box[5]);
        return aabb.move(getOffsetX(), getOffsetY(), getOffsetZ());
    }

    @Override
    public ResourceType getSubType() {
        return RTMResource.MACHINE_GATE;
    }

    // KaizPatchX behavior (user decision 2026-11-11): K TileEntityCrossingGate implements DataFormProvider
    @Override
    public jp.ngt.rtm.modelpack.cfg.DataFormConfig getDataFormConfig() {
        return this.getResourceState().getResourceSet().getConfig().customForm;
    }

    @Override
    public String getDataFormPermission() {
        return jp.ngt.rtm.RTMCore.CHANGE_MODEL;
    }
}
