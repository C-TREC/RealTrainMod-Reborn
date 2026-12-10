package tw.com.c_trec.rtmr.compat.world.convert;

import jp.ngt.rtm.RTMCore;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * MiniatureStorageExtended (1.7.10 server add-on for MCTE): miniatures over ~28 KB kept their block data in
 * {@code <world>/miniaturestorageextended/<hash[0..2]>/<hash>.ngto} (an uncompressed NBT compound with one
 * {@code ByteData} byte array, the bytes MCTE keeps in {@code BlocksData.ByteData}); the item / tile entity only
 * held {@code MSERef:{Hash (sha-256 of those bytes, lowercase hex), Length, SizeX, SizeY, SizeZ}} in place of
 * {@code BlocksData}. The port has no such store, so the converter puts the data back inline: {@code BlocksData:
 * {ByteData}}, the same as a miniature MiniatureStorageExtended never moved out. A missing or damaged file keeps the
 * reference (the miniature shows nothing; the data can still be put back by hand) and is logged once per hash.
 */
final class LegacyMiniatureStore {
    private LegacyMiniatureStore() {
    }

    static final String DIRECTORY = "miniaturestorageextended";
    static final String REF = "MSERef";
    static final String BLOCKS_DATA = "BlocksData";
    static final String BYTE_DATA = "ByteData";

    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    /**
     * Puts the stored block data back into {@code owner} (a miniature item tag or tile entity) when it holds a
     * MiniatureStorageExtended reference instead of {@code BlocksData}. Returns true if the data was put back.
     */
    static boolean inline(CompoundTag owner, LegacyWorld w) {
        if (owner == null || owner.contains(BLOCKS_DATA) || !owner.contains(REF, Tag.TAG_COMPOUND)) return false;
        String hash = owner.getCompound(REF).getString("Hash");
        if (!validHash(hash)) {
            report(w, hash, "invalid reference");
            return false;
        }
        byte[] data = read(w.root, hash);
        if (data == null) {
            report(w, hash, "file missing or damaged");
            return false;
        }
        CompoundTag blocks = new CompoundTag();
        blocks.putByteArray(BYTE_DATA, data);
        owner.put(BLOCKS_DATA, blocks);
        owner.remove(REF);
        w.stats.inc("MiniatureStorageExtended miniature put back inline");
        return true;
    }

    /** the stored bytes of {@code hash} under {@code root}, or null if the file is missing or does not match the hash */
    static byte[] read(Path root, String hash) {
        if (root == null || !validHash(hash)) return null;
        Path file = root.resolve(DIRECTORY).resolve(hash.substring(0, 2)).resolve(hash + ".ngto");
        if (!Files.isRegularFile(file)) return null;
        try {
            CompoundTag tag = NbtIo.read(file.toFile());
            if (tag == null || !tag.contains(BYTE_DATA, Tag.TAG_BYTE_ARRAY)) return null;
            byte[] data = tag.getByteArray(BYTE_DATA);
            return hash.equals(sha256(data)) ? data : null;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    static boolean validHash(String hash) {
        if (hash == null || hash.length() != 64) return false;
        for (int i = 0; i < 64; i++) {
            char c = hash.charAt(i);
            if ((c < '0' || c > '9') && (c < 'a' || c > 'f')) return false;
        }
        return true;
    }

    static String sha256(byte[] data) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(data);
            StringBuilder b = new StringBuilder(64);
            for (byte x : d) b.append(Character.forDigit(x >> 4 & 15, 16)).append(Character.forDigit(x & 15, 16));
            return b.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void report(LegacyWorld w, String hash, String why) {
        w.stats.inc("MiniatureStorageExtended miniature kept as reference (" + why + ")");
        if (REPORTED.add(hash)) {
            RTMCore.LOGGER.warn("[RTM world conversion] MiniatureStorageExtended miniature {}: {}; the reference is kept, the data stays in {}",
                    hash, why, w.root == null ? DIRECTORY : w.root.resolve(DIRECTORY));
        }
    }
}
