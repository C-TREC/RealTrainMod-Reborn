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

/**
 * port: 1.12 also implemented IInventory with no slots (size 0, nothing stored); the ticket vendor GUI uses its own
 * InventoryVendor, so the empty inventory is not reproduced.
 */
@SuppressWarnings("rawtypes")
public class TileEntityTicketVendor extends TileEntityMachineBase {
    public TileEntityTicketVendor(BlockPos pos, BlockState state) {
        super(NGTRegHandler.getTileEntityType(TileEntityTicketVendor.class), pos, state);
    }

    @Override
    public ResourceType getSubType() {
        return RTMResource.MACHINE_VENDOR;
    }
}
