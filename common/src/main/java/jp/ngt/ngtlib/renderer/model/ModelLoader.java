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

import com.anatawa12.fixRtm.ngtlib.renderer.model.ModelLoaderKt;
import jp.ngt.ngtlib.io.FileType;
import jp.ngt.ngtlib.io.NGTFileLoader;
import jp.ngt.ngtlib.io.ResourceLocationCustom;
import net.minecraft.resources.ResourceLocation;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;

import java.io.*;

@Environment(EnvType.CLIENT)
public final class ModelLoader {
    public static PolygonModel loadModel(String path, VecAccuracy par1, Object... args) {
        return loadModel(new ResourceLocationCustom("minecraft", path), par1, args);
    }

    public static PolygonModel loadModel(ResourceLocation resource, VecAccuracy par1, Object... args) {
        return ModelLoaderKt.loadModel(resource, par1, args);
    }

    public static PolygonModel loadModel__NGTLIB(ResourceLocation resource, VecAccuracy par1, Object... args) {
        String fileName = resource.toString();

        try {
            InputStream is = NGTFileLoader.getInputStream(resource);

            if (FileType.OBJ.match(resource.getPath())) {
                String mtlFileName = resource.getPath().replaceAll(".obj", ".mtl");
                // port: 1.12.2 ResourceLocation(String, String) never threw on pack paths (upper case etc.)
                ResourceLocation mtlFile = new ResourceLocationCustom(resource.getNamespace(), mtlFileName);
                InputStream is2 = null;
                try {
                    is2 = NGTFileLoader.getInputStream(mtlFile);
                } catch (IOException e) {
                    ;
                }
                return loadModel(new InputStream[]{is, is2}, fileName, par1, args);
            } else {
                return loadModel(new InputStream[]{is}, fileName, par1, args);
            }
        } catch (IOException e) {
            throw new ModelFormatException("Failed to load model : " + fileName, e);
        }
    }

    public static PolygonModel loadModel(File file, VecAccuracy par1, Object... args) {
        try {
            InputStream is = new BufferedInputStream(new FileInputStream(file));

            if (FileType.OBJ.match(file.getName())) {
                String mtlFileName = file.getName().replaceAll(".obj", ".mtl");
                File mtlFile = new File(file.getParentFile(), mtlFileName);
                InputStream is2 = null;
                try {
                    is2 = new BufferedInputStream(new FileInputStream(mtlFile));
                } catch (IOException e) {
                    ;
                }
                return loadModel(new InputStream[]{is, is2}, file.getName(), par1, args);
            } else {
                return loadModel(new InputStream[]{is}, file.getName(), par1, args);
            }
        } catch (IOException e) {
            throw new ModelFormatException("Failed to load model : " + file.getName(), e);
        }
    }

    public static PolygonModel loadModel(InputStream[] is, String name, VecAccuracy par1, Object... args) {
        if (FileType.OBJ.match(name)) {
            return new ObjModel(is, name, par1);
        } else if (FileType.MQO.match(name)) {
            if (args.length > 0) {
                return new MqoModel(is, name, (int) args[0], par1);
            } else {
                return new MqoModel(is, name, GL11.GL_TRIANGLES, par1);
            }
        } else if (FileType.MQOZ.match(name)) {
            return new MqozModel(is, name, GL11.GL_TRIANGLES, par1);
        } else if (FileType.NPM.match(name)) {
            EncryptedModel em = EncryptedModel.getInstance(is[0], (byte[]) args[1]);
            return em.getModel(name, par1, args);
        } else if (FileType.BBMODEL.match(name)) {
            // port (bbmodel support): args[2] = the json bbmodelRotation (ModelPackManager#loadModel0), null = default
            return new tw.com.c_trec.rtmr.ngtlib.renderer.model.BBModel(is, name, par1, args.length > 2 && args[2] instanceof float[] r ? r : null);
        }
        return null;
    }
}
