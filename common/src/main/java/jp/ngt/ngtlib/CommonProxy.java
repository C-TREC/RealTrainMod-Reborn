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

package jp.ngt.ngtlib;

import jp.ngt.ngtlib.util.NGTUtil;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.Level;

import java.io.File;

public class CommonProxy {
    public boolean isServer() {
        return true;
    }

    public Level getWorld() {
        return null;
    }

    public Player getPlayer() {
        return null;
    }

    public File getMinecraftDirectory(String folder) {
        // 1.12: MinecraftServer#getFile(folder) = <game dir>/folder; the server object does not exist yet when Fabric
        //  runs mod initializers, so resolve against the game directory directly
        return new File(dev.architectury.platform.Platform.getGameFolder().toFile(), folder);
    }

    public String getUserName() {
        return "";
    }

    public void preInit() {
    }

    public void init() {
    }

    public void postInit() {
    }

    public void removeGuiWarning() {
    }

    public void breakBlock(Level world, int x, int y, int z, int meta) {
        world.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 3); // port: 1.12.2 World#setBlockToAir
    }

    public void zoom(Player player, int count) {
    }

    public int getChunkLoadDistance() {
        return 256;
    }
}