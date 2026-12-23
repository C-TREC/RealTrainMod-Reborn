package tw.com.c_trec.rtmr.item.flag;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Easter egg of the signal flags (server): with a red and a green flag in the hands, swap them between the hands 11
 * times, then sneak 4 times, then swing 5 times (left click anywhere, the air too), all within 30 s from the first swap.
 * The pair in the hands then hits with 114514 (red) / 228922 (green); other flags keep 6. Out of order, or too late,
 * starts over.
 */
public final class SignalFlagEgg {
    static final int SWAPS = 11, SNEAKS = 4, SWINGS = 5;
    static final long WINDOW_MS = 30_000L;

    private static final class Progress {
        int stage; // 0 swaps, 1 sneaks, 2 swings
        int count;
        long start;
    }

    private static final Map<UUID, Progress> PROGRESS = new ConcurrentHashMap<>();

    private SignalFlagEgg() {
    }

    private static boolean holdsPair(ServerPlayer player) {
        ItemStack a = player.getMainHandItem(), b = player.getOffhandItem();
        return a.getItem() instanceof ItemSignalFlag fa && b.getItem() instanceof ItemSignalFlag fb && fa.color != fb.color;
    }

    /** the hands were swapped (the swap key) */
    public static void onSwap(ServerPlayer player) {
        long now = System.currentTimeMillis();
        if (!holdsPair(player)) {
            PROGRESS.remove(player.getUUID());
            return;
        }
        Progress p = PROGRESS.get(player.getUUID());
        if (p == null || p.stage != 0 || now - p.start > WINDOW_MS) {
            p = new Progress();
            p.start = now;
            PROGRESS.put(player.getUUID(), p);
        }
        if (++p.count >= SWAPS) {
            p.stage = 1;
            p.count = 0;
        }
    }

    /** the player started sneaking */
    public static void onSneak(ServerPlayer player) {
        Progress p = PROGRESS.get(player.getUUID());
        if (p == null) return;
        if (p.stage != 1 || expired(p)) {
            PROGRESS.remove(player.getUUID());
            return;
        }
        if (++p.count >= SNEAKS) {
            p.stage = 2;
            p.count = 0;
        }
    }

    /** the player swung an arm (a left click, at anything or at the air) */
    public static void onSwing(ServerPlayer player) {
        Progress p = PROGRESS.get(player.getUUID());
        if (p == null) return;
        if (p.stage != 2 || expired(p) || !holdsPair(player)) {
            PROGRESS.remove(player.getUUID());
            return;
        }
        if (++p.count >= SWINGS) {
            PROGRESS.remove(player.getUUID());
            unlock(player);
        }
    }

    private static boolean expired(Progress p) {
        return System.currentTimeMillis() - p.start > WINDOW_MS;
    }

    /** the pair in the hands becomes easter-egg flags */
    static void unlock(ServerPlayer player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (!ItemSignalFlag.isFlag(stack) || ItemSignalFlag.isEgg(stack)) continue;
            ItemStack egg = stack.copy();
            ItemSignalFlag.makeEgg(egg);
            player.setItemInHand(hand, egg);
        }
        player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0F, 1.0F);
    }
}
