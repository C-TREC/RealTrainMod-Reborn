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

package jp.ngt.ngtlib.util;

import jp.ngt.ngtlib.io.NGTLog;
import jp.ngt.ngtlib.item.ItemUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;

public final class Usage {
    public static final Usage INSTANCE = new Usage();

    private final Map<UsageKey, UsageEntry> usages = new HashMap();

    private Usage() {
    }

    public void requestUsage(Player player) {
        for (Entry<UsageKey, UsageEntry> entry : this.usages.entrySet()) {
            if (entry.getValue().pattern.match(player)) {
                entry.getValue().sendMessage(player);
                return;
            }
        }
        NGTLog.sendChatMessage(player, "usage.none");
    }

    public void addTooltip(Object par1, int par2, List<String> tooltip) {
        UsageEntry entry = this.getEntry(par1, par2);
        if (entry != null) {
            for (String s : entry.messages) {
                tooltip.add(ChatFormatting.YELLOW + NGTUtil.translate(s));
            }
        }
    }

    /** port: {@link #addTooltip(Object, int, List)} for the 1.20 tooltip list (Component lines) */
    public void addTooltipComponents(Object par1, int par2, List<Component> tooltip) {
        UsageEntry entry = this.getEntry(par1, par2);
        if (entry != null) {
            for (String s : entry.messages) {
                tooltip.add(Component.literal(ChatFormatting.YELLOW + NGTUtil.translate(s)));
            }
        }
    }

    private UsageEntry getEntry(Object par1, int par2) {
        // port (item flattening): an entry of a flattened family is keyed by its representative, any kind finds it
        if (par1 instanceof Item item) {
            par1 = tw.com.c_trec.rtmr.item.flattening.ItemFlattening.representative(item);
        }
        UsageKey key = new UsageKey(par1, par2);
        return this.usages.get(key);
    }

    public UsageEntry add(Block block, int meta, String... par2) {
        UsageEntry entry = new UsageEntry(new UsagePattern() {
            @Override
            public boolean match(Player player) {
                Item item = block.asItem(); // 1.12 Item.getItemFromBlock
                ItemStack stack = player.getMainHandItem();
                // port (item flattening): any kind of a flattened block item (meta = its meta)
                if (stack != null && tw.com.c_trec.rtmr.item.flattening.ItemFlattening.sameFamily(stack.getItem(), item) && (meta < 0 || meta == ItemUtil.getMetadata(stack))) {
                    return true;
                }
                return false;
            }
        }, par2);
        this.usages.put(new UsageKey(block, meta), entry);
        return entry;
    }

    public UsageEntry add(Item par1, int meta, String... par2) {
        // port (item flattening): keyed by the family representative; matches any kind of the family (meta = its meta)
        Item item = tw.com.c_trec.rtmr.item.flattening.ItemFlattening.representative(par1);
        UsageEntry entry = new UsageEntry(new UsagePattern() {
            @Override
            public boolean match(Player player) {
                ItemStack stack = player.getMainHandItem();
                if (stack != null && tw.com.c_trec.rtmr.item.flattening.ItemFlattening.sameFamily(stack.getItem(), item) && (meta < 0 || meta == ItemUtil.getMetadata(stack))) {
                    return true;
                }
                return false;
            }
        }, par2);
        this.usages.put(new UsageKey(item, meta), entry);
        return entry;
    }

    public UsageEntry add(Class<? extends Entity> clazz, String... par2) {
        UsageEntry entry = new UsageEntry(new UsagePattern() {
            @Override
            public boolean match(Player player) {
                Entity entity = player.getVehicle(); // 1.12 getRidingEntity
                if (entity != null && isInstance(entity.getClass(), clazz)) {
                    return true;
                }
                return false;
            }
        }, par2);
        this.usages.put(new UsageKey(clazz, 0), entry);
        return entry;
    }

    private static boolean isInstance(Class<?> target, Class<?> clazz) {
        if (target == clazz) {
            return true;
        } else if (target.getSuperclass() != null) {
            return isInstance(target.getSuperclass(), clazz);
        }
        return false;
    }

    public static class UsageEntry {
        public final UsagePattern pattern;
        public final String[] messages;

        public UsageEntry(UsagePattern par1, String... par2) {
            this.pattern = par1;
            this.messages = par2;
        }

        public void sendMessage(Player player) {
            for (String s : this.messages) {
                NGTLog.sendChatMessage(player, s);
            }
        }
    }

    public static interface UsagePattern {
        boolean match(Player player);
    }

    public static class UsageKey {
        public final Object key1;
        public final int key2;

        public UsageKey(Object par1, int par2) {
            this.key1 = par1;
            this.key2 = par2;
        }

        @Override
        public int hashCode() {
            return this.key1.hashCode();
        }

        @Override
        public boolean equals(Object obj) {
            if (obj instanceof UsageKey) {
                UsageKey key = (UsageKey) obj;
                return key.key1 == this.key1 && (this.key2 < 0 || key.key2 < 0 || key.key2 == this.key2);
            }
            return false;
        }
    }
}
