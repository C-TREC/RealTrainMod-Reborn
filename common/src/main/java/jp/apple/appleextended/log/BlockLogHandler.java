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

package jp.apple.appleextended.log;

import jp.apple.appleextended.config.AppleConfig;
import tw.com.c_trec.rtmr.platform.event.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Logs player block placing / breaking to AppleLib/log (AppleLogger), server side, when enableBlockChangeLog is on.
 * 1.12: Forge BlockEvent.PlaceEvent / BreakEvent subscribers.
 * <ul>
 * <li>PlaceEvent: Forge captured every block change (BlockSnapshot) made while a player's ItemStack#onItemUse ran on
 *     the server (ForgeHooks#onPlaceItemIntoWorld, not for buckets) and, when the use returned SUCCESS, posted one
 *     PlaceEvent for a single change or one MultiPlaceEvent (a PlaceEvent of the first change) for several; the placed
 *     block is the state at that time. port: the same capture around {@code ItemStack#useOn} (mixin
 *     tw.com.c_trec.rtmr.appleextended.mixin.ItemStackPlaceCaptureMixin / LevelSetBlockCaptureMixin), "SUCCESS" =
 *     {@link InteractionResult#consumesAction()}.</li>
 * <li>BreakEvent: posted before a player breaks a block (not when the game mode forbids it). port: Fabric
 *     PlayerBlockBreakEvents.BEFORE, which never cancels here.</li>
 * </ul>
 */
public class BlockLogHandler {
    /** the level whose block changes are being captured (server thread), null when not capturing */
    private static Level captureLevel;
    private static BlockPos firstChange;

    public static void register() {
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> {
            onBlockBreak(level, player, pos, state);
            return true;
        });
    }

    public static void onBlockPlace(Level level, Player player, BlockPos pos, BlockState placed) {
        if (!AppleConfig.enableBlockChangeLog) return;
        if (!level.isClientSide) {
            AppleLogger.logBlockChange(
                    player,
                    pos,
                    placed,
                    "PLACE"
            );
        }
    }

    public static void onBlockBreak(Level level, Player player, BlockPos pos, BlockState state) {
        if (!AppleConfig.enableBlockChangeLog) return;
        if (!level.isClientSide) {
            AppleLogger.logBlockChange(
                    player,
                    pos,
                    state,
                    "BREAK"
            );
        }
    }

    // ---------------------------------------------------------------- port: Forge block snapshot capture

    /** ItemStack#useOn start (Forge: world.captureBlockSnapshots = true unless the item is a bucket) */
    public static void beginItemUse(ItemStack stack, UseOnContext ctx) {
        // like Forge's single captureBlockSnapshots flag there is no nesting; an exception thrown by an item use
        // cannot leave the capture on for the following uses (each use starts a new one)
        firstChange = null;
        captureLevel = ctx.getPlayer() != null && !(stack.getItem() instanceof BucketItem) ? ctx.getLevel() : null;
    }

    /** a block of {@code level} changed (Level#setBlock returned true) */
    public static void onSetBlock(Level level, BlockPos pos) {
        if (level == captureLevel && firstChange == null) {
            firstChange = pos.immutable();
        }
    }

    public static boolean isCapturing() {
        return captureLevel != null;
    }

    /** ItemStack#useOn end: the PlaceEvent of the first captured change */
    public static void endItemUse(UseOnContext ctx, InteractionResult result) {
        Level level = captureLevel;
        BlockPos pos = firstChange;
        captureLevel = null;
        firstChange = null;
        if (level != null && pos != null && result != null && result.consumesAction()) {
            onBlockPlace(level, ctx.getPlayer(), pos, level.getBlockState(pos));
        }
    }
}
