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

package jp.ngt.rtm.electric;

import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.RTMResource;
import jp.ngt.rtm.block.tileentity.TileEntityMachineBase;
import jp.ngt.rtm.modelpack.ResourceType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

@SuppressWarnings("rawtypes")
public class TileEntitySpeaker extends TileEntityMachineBase implements IProvideElectricity {
    public TileEntitySpeaker(BlockPos pos, BlockState state) {
        super(NGTRegHandler.getTileEntityType(TileEntitySpeaker.class), pos, state);
    }

    @Override
    public ResourceType getSubType() {
        return RTMResource.MACHINE_SPEAKER;
    }

    @Override
    public int getElectricity() {
        return 0;
    }

    @Override
    public void setElectricity(int x, int y, int z, int level) {
        if (!this.level.isClientSide) {
            if (level > 0 && level <= jp.ngt.rtm.sound.SpeakerSounds.MAX_SOUND_ID) {
                String sound = jp.ngt.rtm.sound.SpeakerSounds.getInstance(!this.level.isClientSide).getSound(level);
                if (sound != null && !sound.equals("null")) {
                    jp.ngt.rtm.RTMCore.proxy.playSound(this, sound, 1.0F, 1.0F);
                }
            }
        }
    }
}
