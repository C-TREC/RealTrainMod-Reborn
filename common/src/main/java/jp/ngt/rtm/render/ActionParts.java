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

package jp.ngt.rtm.render;

import tw.com.c_trec.rtmr.ngtlib.renderer.compat.Mouse;

import jp.ngt.ngtlib.renderer.GLHelper;
import jp.ngt.ngtlib.renderer.model.*;
import tw.com.c_trec.rtmr.ngtlib.renderer.model.*;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;

@Environment(EnvType.CLIENT)
public final class ActionParts extends Parts {
    private static final float OUTLINE_THICKNESS = 0.005F;

    public final ActionType behavior;
    private GroupObject[] outlineModels;
    public int id;

    public ActionParts(ActionType par1, String... par2) {
        super(par2);
        this.behavior = par1;
    }

    @Override
    public void init(PartsRenderer renderer) {
        super.init(renderer);
        this.setupOutlineModel(renderer);
    }

    private void setupOutlineModel(PartsRenderer renderer) {
        GroupObject[] objs = this.getObjects(renderer.modelObj.model);
        // port (deviation from 1.12, KaizPatchX b5ee8c0 behavior): an object name the model does not have gets no
        // outline (the part cannot be picked on this model) and is logged. 1.12 AppleExtended threw an NPE here, which
        // failed the whole model pack loading (e.g. 10010型_TIMS試作: one script for four cars, "panel_2-1" only in Tc).
        java.util.List<GroupObject> outlines = new java.util.ArrayList<>(objs.length);
        for (int i = 0; i < objs.length; ++i) {
            if (objs[i] == null) {
                jp.ngt.rtm.RTMCore.LOGGER.error("[ModelPack] ActionParts: object '{}' not found in model {}; no outline / pick for it",
                        this.objNames[i], renderer.modelSet.getConfig().getName());
                continue;
            }
            GroupObject go = objs[i].copy("outline_" + i);
            go.smoothingAngle = 180.0F;
            go.calcVertexNormals(VecAccuracy.MEDIUM);
            for (int j = 0; j < go.faces.size(); ++j) {
                Face face = go.faces.get(j);
                for (int k = 0; k < face.vertices.length; ++k) {
                    Vertex vNormal = face.vertexNormals[k].copy(VecAccuracy.MEDIUM);
                    face.vertices[k] = face.vertices[k].add(vNormal.expand(OUTLINE_THICKNESS));
                }
                face.calculateFaceNormal(VecAccuracy.MEDIUM);
            }
            outlines.add(go);
        }
        this.outlineModels = outlines.toArray(new GroupObject[0]);
    }

    @Override
    public void render(PartsRenderer renderer) {
        // KaizPatchX behavior (user decision 2026-11-11): there is no OUTLINE (253) pass; as in K ActionParts#render
        // the highlight of the aimed action part is drawn right after the part during the LIGHT (2) pass.
        if (renderer.currentPass == RenderPass.PICK.id) {
            GL11.glLoadName(this.id);
            boolean smoothing = renderer.modelSet.getConfig().smoothing;
            IModelNGT model = renderer.modelObj.model;
            model.renderOnly(smoothing, this.objNames);//calllistするとEXCEPTION_ACCESS_VIOLATION?
        } else {
            super.render(renderer);
        }
        boolean hit = this.equals(renderer.hittedParts.get(renderer.hittedEntity));
        if (renderer.currentPass == RenderPass.LIGHT.id && hit) {
            int color = Mouse.isButtonDown(1) ? 0xFF8000 : 0xFFFFFF;
            this.renderOutline(renderer, color);
        }
    }

    private void renderOutline(PartsRenderer par1, int color) {
        GL11.glPushMatrix();
        GL11.glCullFace(GL11.GL_FRONT);
        GLHelper.disableLighting();
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GLHelper.setColor(color, 0xFF);
        for (GroupObject obj : this.outlineModels) {
            obj.render(false);
        }
        GLHelper.setColor(0xFFFFFF, 0xFF);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GLHelper.enableLighting();
        GL11.glCullFace(GL11.GL_BACK);
        GL11.glPopMatrix();

        //輪郭描画(MobEffects.GLOWING)
        //NGTUtilClient.getMinecraft().renderGlobal.entityOutlineShader.render(partialTicks);
    }

    @Override
    public boolean ignoreMatId(PartsRenderer renderer) {
        return renderer.currentPass == RenderPass.PICK.id;//ピッキング時はマテリアルにかかわらずポリゴンを描画
    }
}