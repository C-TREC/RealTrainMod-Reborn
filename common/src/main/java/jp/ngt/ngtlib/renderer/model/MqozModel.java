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

package jp.ngt.ngtlib.renderer.model;

import jp.ngt.ngtlib.io.FileType;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.io.IOException;
import java.io.InputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Environment(EnvType.CLIENT)
public class MqozModel extends MqoModel {
    protected MqozModel(InputStream[] is, String name, int mode, VecAccuracy par3) throws ModelFormatException {
        super(is, name, mode, par3);
    }

    @Override
    protected void init(InputStream[] is) throws ModelFormatException {
        ZipInputStream zis = new ZipInputStream(is[0]);
        try {
            ZipEntry zEntry;
            while ((zEntry = zis.getNextEntry()) != null) {
                String entryName = zEntry.getName();
                if (entryName != null && entryName.endsWith("mqo")) {
                    super.init(new InputStream[]{zis});
                    break;
                }
            }
            zis.close();
        } catch (IOException e) {
            throw new ModelFormatException("Exception on reading MQOZ.", e);
        }
    }

    @Override
    public FileType getType() {
        return FileType.MQOZ;
    }
}
