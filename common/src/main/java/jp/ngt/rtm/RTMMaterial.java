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

package jp.ngt.rtm;

import tw.com.c_trec.rtmr.ngtlib.block.LegacyMaterial;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/** 1.12 RTMMaterial (Material subclass); see {@link LegacyMaterial}. */
public class RTMMaterial {
    /** RTMMaterial(OBSIDIAN){isOpaque=false}.setRequiresTool() */
    public static final LegacyMaterial RAIL_BASE = new LegacyMaterial("rtm_rail_base", MapColor.COLOR_BLACK, true, PushReaction.NORMAL, false, false, false, true);
    /** RTMMaterial(OBSIDIAN).setRequiresTool() */
    public static final LegacyMaterial fireproof = new LegacyMaterial("rtm_fireproof", MapColor.COLOR_BLACK, true, PushReaction.NORMAL, false, false, true, true);
    /** MaterialLiquid(TNT) */
    public static final LegacyMaterial melted = new LegacyMaterial("rtm_melted", MapColor.FIRE, false, PushReaction.DESTROY, true, true, false, false);
}
