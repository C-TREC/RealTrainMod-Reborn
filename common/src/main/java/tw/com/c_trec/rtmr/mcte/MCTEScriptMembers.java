package tw.com.c_trec.rtmr.mcte;

import jp.ngt.mcte.MCTE;

import tw.com.c_trec.rtmr.compat.script.LegacyMembers;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/**
 * Port: legacy (1.7.10 / 1.12.2 SRG and MCP) members the MCTE pack-script path needs. NGTO Builder (v1.x)
 * render_Liner.js / server_Liner.js read the held miniature with
 * {@code var nbt = currentItem.func_77978_p(); if (nbt && nbt.func_74764_b("BlocksData")) ItemMiniature.getNGTObject(nbt)}.
 * Without these two the script stops with "func_77978_p is not a function" before reaching MCTE.
 * Registered through the shared {@link LegacyMembers} table (same semantics as an entry in LegacyMappings;
 * registering the same name twice just replaces the entry).
 */
public final class MCTEScriptMembers {
    private MCTEScriptMembers() {
    }

    public static void register() {
        // 1.12 ItemStack#getTagCompound: the tag or null (1.20.4 ItemStack#getTag, same null contract)
        LegacyMembers.method(ItemStack.class, (s, a) -> s.getTag(), "func_77978_p", "getTagCompound");
        // 1.12 NBTTagCompound#hasKey(String): any tag type (1.20.4 CompoundTag#contains(String))
        // (MCP hasKey also names the 1.12 hasKey(String, int) overload = SRG func_150297_b)
        LegacyMembers.method(CompoundTag.class, (t, a) -> a.length >= 2 ? t.contains(String.valueOf(a[0]), LegacyMembers.toInt32(a[1]))
                : t.contains(String.valueOf(a[0])), "func_74764_b", "hasKey", "func_150297_b");
    }
}
