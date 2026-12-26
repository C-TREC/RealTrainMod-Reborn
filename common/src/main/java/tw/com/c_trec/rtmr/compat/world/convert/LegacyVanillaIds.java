package tw.com.c_trec.rtmr.compat.world.convert;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.datafix.fixes.EntityBlockStateFix;
import net.minecraft.util.datafix.fixes.ItemIdFix;

/**
 * Vanilla's own numbers of pre-1.13 vanilla blocks. A world's Forge id table may give a vanilla block another number:
 * Forge keeps the numbers a world already has, so in a world whose mods took the free numbers below 256 the vanilla
 * blocks of a later Minecraft version (observer, shulker boxes, concrete ...) get numbers above 255. Vanilla's fixers
 * read every number with vanilla's own table (above 255: air), so the numbers they see must be translated first: those
 * of blocks in chunks ({@link LegacyWorld#mappedTarget}) and those in tile entities and entities ({@link #translate}).
 */
final class LegacyVanillaIds {
    private LegacyVanillaIds() {
    }

    /** vanilla's number of a block by its 1.7.10 / 1.12 registry name, 0 when vanilla has no such block (or for air) */
    static int block(String name) {
        return EntityBlockStateFix.getBlockId(name);
    }

    /**
     * Block and record numbers in vanilla tile entities and entities, wherever they are nested (riders, mounts,
     * spawners): the number of a vanilla block with another number in this world becomes vanilla's own. 1.12 writes
     * names except in the block a piston moves; chunks last saved by 1.7.10 have numbers everywhere. Item stacks go by
     * name ({@link LegacyNbt#preFixStack}), scheduled ticks keep only their position in vanilla's upgrade.
     */
    static void translate(Tag t, LegacyWorld w) {
        if (t instanceof CompoundTag c) {
            for (String key : new String[]{"blockId", "TileID", "DisplayTile", "carried", "inTile"}) {
                if (c.contains(key, Tag.TAG_ANY_NUMERIC)) translateBlock(c, key, key, w);
            }
            // a falling block of before 1.7: the low byte of the number only, vanilla reads it when TileID is missing
            if (c.contains("Tile", Tag.TAG_BYTE) && !c.contains("TileID")) translateBlock(c, "Tile", "TileID", w);
            if (c.contains("Record", Tag.TAG_ANY_NUMERIC)) translateRecord(c, w);
            for (String key : c.getAllKeys()) {
                // data of items and mods: the same keys mean something else there
                if (!key.equals("tag") && !key.equals("ForgeData") && !key.equals("ForgeCaps")) translate(c.get(key), w);
            }
        } else if (t instanceof ListTag l && (l.getElementType() == Tag.TAG_COMPOUND || l.getElementType() == Tag.TAG_LIST)) {
            for (Tag v : l) translate(v, w);
        }
    }

    private static void translateBlock(CompoundTag c, String from, String to, LegacyWorld w) {
        // the byte fields hold the low 8 bits of the number
        int id = c.getTagType(from) == Tag.TAG_BYTE ? c.getByte(from) & 255 : c.getInt(from);
        int own = block(w.blockName(id));
        if (own != 0 && own != id) {
            c.putInt(to, own);
            w.stats.inc("vanilla block number in " + to);
        }
    }

    /** a 1.7.10 jukebox: vanilla builds the record from its number and ignores the stack saved beside it */
    private static void translateRecord(CompoundTag jukebox, LegacyWorld w) {
        int id = jukebox.getInt("Record");
        String name = w.itemName(id);
        if (name == null || !name.startsWith("minecraft:") || name.equals(ItemIdFix.getItem(id))) return;
        jukebox.remove("Record");
        if (!jukebox.contains("RecordItem", Tag.TAG_COMPOUND)) {
            CompoundTag stack = new CompoundTag();
            stack.putString("id", name);
            stack.putByte("Count", (byte) 1);
            stack.putShort("Damage", (short) 0);
            jukebox.put("RecordItem", stack);
        }
        w.stats.inc("vanilla item number in Record");
    }
}
