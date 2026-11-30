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

import jp.ngt.ngtlib.block.NGTObject;
import jp.ngt.ngtlib.io.FileType;
import jp.ngt.ngtlib.renderer.GLHelper;
import jp.ngt.ngtlib.renderer.GLObject;
import jp.ngt.ngtlib.renderer.NGTObjectRenderer;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.ngtlib.util.NGTUtilClient;
import jp.ngt.ngtlib.world.NGTWorld;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.MinecraftForgeClient;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

@Environment(EnvType.CLIENT)
public final class NGTOModel implements IModelNGT {
    /** port (pack manager): ModelPackManager generation of the load that read this model (-1 = untracked) */
    public int packGeneration = -1;
    public static final String GROUP_NAME = "default";

    private final NGTObject ngto;
    private final float scale;
    private GLObject[] glLists;
    private NGTWorld world;
    private final float[] sizeBox = new float[6];

    private final ArrayList<GroupObject> parts = new ArrayList<GroupObject>();
    private final Map<String, Material> materials = new HashMap<String, Material>();

    public NGTOModel(ResourceLocation par1, float par2) {
        this.ngto = this.loadModel(par1);
        if (this.ngto == null) {
            throw new ModelFormatException("Can't load NGTO");
        }
        this.materials.put(GROUP_NAME, new Material((byte) 0, TextureAtlas.LOCATION_BLOCKS));
        this.scale = par2;
        calcSizeBox(this.ngto, this.scale, this.sizeBox);
    }

    private NGTObject loadModel(ResourceLocation par1) {
        try {
            // port: 1.12 IResourceManager#getResource; pack files go through the fixRTM file loader as the other models
            return NGTObject.load(jp.ngt.ngtlib.io.NGTFileLoader.getInputStream(par1));
        } catch (IOException e) {
            throw new ModelFormatException("IO Exception reading model", e);
        }
    }

    /**
     * サイズBox更新
     */
    public static final void calcSizeBox(NGTObject ngto, float scale, float[] sizeBox) {
        float hX = (float) ngto.xSize * 0.5F;
        float hZ = (float) ngto.zSize * 0.5F;
        sizeBox[0] = -hX * scale;
        sizeBox[1] = 0.0F;
        sizeBox[2] = -hZ * scale;
        sizeBox[3] = hX * scale;
        sizeBox[4] = (float) ngto.ySize * scale;
        sizeBox[5] = hZ * scale;
    }

    @Override
    public float[] getSize() {
        return this.sizeBox;
    }

    @Override
    public void renderAll(boolean smoothing) {
        if (this.world == null) {
            if (NGTUtil.getClientWorld() == null) {
                return;
            }
            this.world = new NGTWorld(NGTUtil.getClientWorld(), this.ngto);
        }

        GL11.glPushMatrix();
        GL11.glScalef(this.scale, this.scale, this.scale);
        float x = (float) this.ngto.xSize * 0.5F;
        float z = (float) this.ngto.zSize * 0.5F;
        GL11.glTranslatef(-x, 0.0F, -z);
        int pass = MinecraftForgeClient.getRenderPass();
        if (pass == -1) {
            pass = 0;
        }
        NGTObjectRenderer.INSTANCE.renderTileEntities(this.world, 0.0F, pass);
        NGTObjectRenderer.INSTANCE.renderEntities(this.world, 0.0F, pass);
        this.renderBlocks(pass);
        GL11.glPopMatrix();
    }

    @Override
    public void renderOnly(boolean smoothing, String... groupNames) {
        if (groupNames.length == 1 && groupNames[0].equals(GROUP_NAME)) {
            this.renderAll(smoothing);
        }
    }

    @Override
    public void renderPart(boolean smoothing, String partName) {
        if (partName.equals(GROUP_NAME)) {
            this.renderAll(smoothing);
        }
    }

    private void renderBlocks(int pass) {
        if (this.glLists == null) {
            this.glLists = new GLObject[2];
        }

        NGTUtilClient.bindTexture(TextureAtlas.LOCATION_BLOCKS);

        boolean smoothing = NGTUtilClient.getMinecraft().options.ambientOcclusion().get();
        if (smoothing) {
            GL11.glShadeModel(GL11.GL_SMOOTH);
        }
        if (!GLHelper.isValid(this.glLists[pass])) {
            this.glLists[pass] = GLHelper.generateGLList(this.glLists[pass]);
            tw.com.c_trec.rtmr.ngtlib.renderer.PackGLTracker.track(this.packGeneration, this.glLists[pass]); // port (pack manager)
            GLHelper.startCompile(this.glLists[pass]);
            NGTObjectRenderer.INSTANCE.renderNGTObject(this.world, this.ngto, true, 0, pass);
            GLHelper.endCompile();
        } else {
            GLHelper.callList(this.glLists[pass]);
        }
        if (smoothing) {
            GL11.glShadeModel(GL11.GL_FLAT);
        }
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GLHelper.enableLighting();
        LegacyGL.setLightmapEnabled(true); // 1.12 EntityRenderer#enableLightmap
    }

    @Override
    public int getDrawMode() {
        return 0;
    }

    @Override
    public ArrayList<GroupObject> getGroupObjects() {
        return this.parts;
    }

    @Override
    public Map<String, Material> getMaterials() {
        return this.materials;
    }

    @Override
    public FileType getType() {
        return FileType.NGTO;
    }
}