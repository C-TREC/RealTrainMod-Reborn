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

package jp.ngt.ngtlib.protection;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

public interface Lockable {
    /**
     * int[3] or BlockEntity or Entity
     */
    Object getTarget(Level world, int x, int y, int z);

    boolean lock(Player player, String code);

    boolean unlock(Player player, String code);

    /**
     * 禁止動作
     *
     * @return 1:L, 2:R, 3:L&R
     *
     */
    int getProhibitedAction();
}