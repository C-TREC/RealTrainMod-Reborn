package tw.com.c_trec.rtmr.network;

import jp.ngt.ngtlib.io.NGTLog;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * port (security, user decision 2026-11-14): shared checks for client-to-server packets that name a block or an entity.
 * <ul>
 * <li>{@link #canSee}: the target is in a loaded chunk of the sender's world, horizontally within the server view
 * distance (+1 chunk) of the sender. A legitimate client only knows blocks / entities it was sent, i.e. within that
 * range (scripts on rendered trains, key handlers, DataMap sync).</li>
 * <li>{@link #inReach}: the target is in a loaded chunk within {@link #REACH} blocks (vanilla container distance 8 +
 * 2 blocks for moving while the screen is open). For screens opened by right-clicking the block / entity.</li>
 * </ul>
 * Both check the chunk first, so a forged coordinate never loads or generates a chunk.
 */
public final class PacketGuard {
    public static final double REACH = 10.0D;

    private PacketGuard() {
    }

    public static boolean canSee(Player player, BlockPos pos) {
        if (pos == null || !player.level().hasChunkAt(pos)) {
            return false;
        }
        double r = viewRange(player);
        double dx = pos.getX() + 0.5D - player.getX();
        double dz = pos.getZ() + 0.5D - player.getZ();
        return dx * dx + dz * dz <= r * r;
    }

    public static boolean canSee(Player player, Entity entity) {
        if (entity == null || entity.isRemoved() || entity.level() != player.level()) {
            return false;
        }
        double r = viewRange(player);
        double dx = entity.getX() - player.getX();
        double dz = entity.getZ() - player.getZ();
        return dx * dx + dz * dz <= r * r;
    }

    public static boolean inReach(Player player, BlockPos pos) {
        if (pos == null || !player.level().hasChunkAt(pos)) {
            return false;
        }
        return player.distanceToSqr(pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D) <= REACH * REACH;
    }

    public static boolean inReach(Player player, Entity entity) {
        return entity != null && !entity.isRemoved() && entity.level() == player.level()
                && player.distanceToSqr(entity) <= REACH * REACH;
    }

    /**
     * A moving machine's screen edits the core, which is opened from either block of the pair (up to 128 blocks
     * apart): the core or its pair within reach.
     */
    public static boolean inReach(Player player, jp.ngt.rtm.block.tileentity.TileEntityMovingMachine machine) {
        return inReach(player, machine.getBlockPos()) || inReach(player, machine.getPairPos());
    }

    /** The block entity at pos only if canSee / inReach already passed (does not load chunks). */
    public static net.minecraft.world.level.block.entity.BlockEntity tileAt(Level world, BlockPos pos) {
        return pos != null && world.hasChunkAt(pos) ? world.getBlockEntity(pos) : null;
    }

    public static void refuse(String what, Player player, Object detail) {
        NGTLog.debug("[RTM] Ignored %s from %s (%s)", what, player.getGameProfile().getName(), detail);
    }

    private static double viewRange(Player player) {
        MinecraftServer server = player.getServer();
        int view = server != null ? server.getPlayerList().getViewDistance() : 32;
        return (view + 1) * 16.0D;
    }
}
