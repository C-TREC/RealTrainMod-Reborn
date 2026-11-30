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

import jp.ngt.rtm.RTMConfig;
import jp.ngt.rtm.modelpack.ResourceType;
import jp.ngt.rtm.modelpack.modelset.ModelSetRail;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.nbt.CompoundTag;

public class ResourceStateRail extends ResourceStateWithBlock<ModelSetRail> {
    public static final float INIT_HEIGHT = 0.0625F;

    public float blockHeight = INIT_HEIGHT;
    /** whether rails laid with this state are split into one part per chunk (K / AppleExtended "AutoSplit") */
    public boolean autoSplit = RTMConfig.defaultAutoSplit();
    /**
     * port addition (user decision 2026-11-28): whether {@link #autoSplit} was chosen (the "AutoSplit" NBT key is
     * present). Without a choice the value follows Rail/disableAutoSplitByDefault (the server's on a client), read when
     * the state is read; only a choice is written, so the item keeps following the setting until its player picks one.
     * Items written before this port version always have the key (they were always written).
     */
    public boolean autoSplitChosen;

    public ResourceStateRail(ResourceType type, Object entity) {
        super(type, entity);
    }

    public void setHeight(float par1) {
        this.blockHeight = (par1 <= 0.0F) ? 0.0625F : par1;
    }

    /** port addition: a chosen value (rail model screen check box, API) */
    public void setAutoSplit(boolean value) {
        this.autoSplit = value;
        this.autoSplitChosen = true;
    }

    /** port addition: back to the setting's default (no choice) */
    public void resetAutoSplit() {
        this.autoSplit = RTMConfig.defaultAutoSplit();
        this.autoSplitChosen = false;
    }

    @Override
    public void readFromNBT(CompoundTag nbt) {
        super.readFromNBT(nbt);
        this.setHeight(nbt.getFloat("BlockHeight"));
        if (nbt.contains("AutoSplit")) {
            this.setAutoSplit(nbt.getBoolean("AutoSplit"));
        } else {
            this.resetAutoSplit();
        }
    }

    @Override
    public CompoundTag writeToNBT() {
        CompoundTag nbt = super.writeToNBT();
        nbt.putFloat("BlockHeight", this.blockHeight);
        if (this.autoSplitChosen) {
            nbt.putBoolean("AutoSplit", this.autoSplit);
        }
        return nbt;
    }

    @Override
    public void setResourceToDefault() {
        super.setResourceToDefault();
        this.setBlock(Blocks.GRAVEL, 0);
        this.setHeight(0.0625F);
        this.resetAutoSplit();
    }
}
