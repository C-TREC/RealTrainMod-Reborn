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

import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.CompoundTag;

import java.io.*;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

public final class NBTUtil {
    public static byte[] compress(CompoundTag data) {
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            DataOutputStream dos = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(baos)));
            NbtIo.write(data, dos);
            dos.close();//closeしてからtoByteArray()する、じゃないと値が変
            return baos.toByteArray();
        } catch (IOException e) {
            e.printStackTrace();
        }
        return null;
    }

    public static CompoundTag decompress(byte[] data) {
        try {
            DataInputStream dis = new DataInputStream(
                    new BufferedInputStream(
                            new GZIPInputStream(
                                    new ByteArrayInputStream(data))));
            CompoundTag decompData = NbtIo.read(dis, NbtAccounter.UNLIMITED);
            dis.close();
            return decompData;
        } catch (IOException e) {
            e.printStackTrace();
        }
        return null;
    }
}