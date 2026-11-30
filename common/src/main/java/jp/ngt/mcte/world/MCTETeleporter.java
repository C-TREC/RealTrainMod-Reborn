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

package jp.ngt.mcte.world;

import jp.ngt.ngtlib.math.NGTMath;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.phys.Vec3;

/**
 * {@code /mcte tp}: overworld &lt;-&gt; MEGA_CITY. 1.12: {@code PlayerList#transferPlayerToDimension(player, dim,
 * new MCTETeleporter(world))} — x / z kept (movement factor 1, clamped to the world border - 16, truncated to int),
 * then {@code placeInPortal} clears a 5 x 3 x 5 space with a 5 x 5 obsidian floor one block below the player's
 * feet block and puts the player on it at the block corner (integer coordinates), pitch 0, no motion.
 * port: the platform is built first, then the player is moved with ServerPlayer#teleportTo (1.20's dimension change).
 */
public final class MCTETeleporter {
    private MCTETeleporter() {
    }

    public static void teleport(ServerPlayer player) {
        // 1.12 player.timeUntilPortal = 5
        player.setPortalCooldown(5);
        ServerLevel from = player.serverLevel();
        boolean inMegaCity = from.dimension() == WorldProviderMegaCity.LEVEL;
        ServerLevel to = player.getServer().getLevel(inMegaCity ? Level.OVERWORLD : WorldProviderMegaCity.LEVEL);
        if (to == null) {
            return;
        }

        WorldBorder border = to.getWorldBorder();
        double d0 = Mth.clamp(player.getX(), border.getMinX() + 16.0D, border.getMaxX() - 16.0D);
        double d1 = Mth.clamp(player.getZ(), border.getMinZ() + 16.0D, border.getMaxZ() - 16.0D);
        d0 = (double) Mth.clamp((int) d0, -29999872, 29999872);
        d1 = (double) Mth.clamp((int) d1, -29999872, 29999872);

        // placeInPortal
        int i = NGTMath.floor(d0);
        int j = NGTMath.floor(player.getY()) - 1;
        int k = NGTMath.floor(d1);
        int l = 1;
        int i1 = 0;

        for (int j1 = -2; j1 <= 2; ++j1) {
            for (int k1 = -2; k1 <= 2; ++k1) {
                for (int l1 = -1; l1 < 3; ++l1) {
                    int i2 = i + k1 * l + j1 * i1;
                    int j2 = j + l1;
                    int k2 = k + k1 * i1 - j1 * l;
                    boolean flag = l1 < 0;
                    to.setBlockAndUpdate(new BlockPos(i2, j2, k2), flag ? Blocks.OBSIDIAN.defaultBlockState() : Blocks.AIR.defaultBlockState());
                }
            }
        }

        player.teleportTo(to, (double) i, (double) j, (double) k, player.getYRot(), 0.0F);
        player.setDeltaMovement(Vec3.ZERO);
    }
}
