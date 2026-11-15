/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.apple.appleextended.artpe.gui;

import jp.apple.appleextended.artpe.tileentity.TileEntityTrainPlacer;
import jp.ngt.rtm.compat.gui.LegacyContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;

public class ContainerTrainPlacer extends LegacyContainer {
    public final TileEntityTrainPlacer tile;

    public ContainerTrainPlacer(Inventory playerInv, TileEntityTrainPlacer tile) {
        this.tile = tile;
    }

    @Override
    public boolean canInteractWith(Player playerIn) {
        return true;
    }
}
