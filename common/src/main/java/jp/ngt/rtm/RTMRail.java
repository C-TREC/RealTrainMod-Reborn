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

import jp.apple.appleextended.rail.TileEntityLargeRailSectionCore;
import jp.ngt.ngtlib.util.NGTRegHandler;
import jp.ngt.rtm.rail.*;
import tw.com.c_trec.rtmr.rail.*;
import net.minecraft.world.level.block.Block;

/** 1.12 RTMRail: rail block / tile entity registration (rail logic: phase 2). */
public final class RTMRail {
    public static Block largeRailBase;
    public static Block largeRailCore;
    public static Block largeRailSwitchBase;
    public static Block largeRailSwitchCore;
    public static Block TURNTABLE_CORE;

    public static void init() {
        largeRailBase = NGTRegHandler.register(new BlockLargeRailBase(), "large_rail_base", "rtm:LRBase", null, RTMCore.MODID);
        largeRailCore = NGTRegHandler.register(new BlockLargeRailCore(), "large_rail_core", "rtm:LRCore", null, RTMCore.MODID);
        largeRailSwitchBase = NGTRegHandler.register(new BlockLargeRailSwitchBase(), "large_rail_switch_base", "rtm:LRSBase", null, RTMCore.MODID);
        largeRailSwitchCore = NGTRegHandler.register(new BlockLargeRailSwitchCore(), "large_rail_switch_core", "rtm:LRSCore", null, RTMCore.MODID);
        TURNTABLE_CORE = NGTRegHandler.register(new BlockTurntableCore(), "turntable_core", "rtm:turntable_core", null, RTMCore.MODID);

        RTMBlock.te(TileEntityLargeRailBase.class, TileEntityLargeRailBase::new, "TERailBase", largeRailBase);
        RTMBlock.te(TileEntityLargeRailNormalCore.class, TileEntityLargeRailNormalCore::new, "TERailCore", largeRailCore);
        RTMBlock.te(TileEntityLargeRailSectionCore.class, TileEntityLargeRailSectionCore::new, "TERailSectionCore", largeRailCore);
        RTMBlock.te(TileEntityLargeRailSwitchBase.class, TileEntityLargeRailSwitchBase::new, "TERailSwitchBase", largeRailSwitchBase);
        RTMBlock.te(TileEntityLargeRailSwitchCore.class, TileEntityLargeRailSwitchCore::new, "TERailSwitchCore", largeRailSwitchCore);
        RTMBlock.te(TileEntityTurnTableCore.class, TileEntityTurnTableCore::new, "TETurntableCore", TURNTABLE_CORE);
        RTMBlock.te(TileEntityMarker.class, TileEntityMarker::new, "TEMarker", RTMBlock.marker, RTMBlock.markerSwitch);
    }
}
