package jp.ngt.rtm.block.tileentity;

import tw.com.c_trec.rtmr.block.tileentity.MirrorWorldRenderer;

import jp.ngt.ngtlib.block.EnumFace;
import jp.ngt.ngtlib.renderer.GLHelper;
import jp.ngt.ngtlib.renderer.NGTTessellator;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.TileEntitySpecialRenderer;
import jp.ngt.ngtlib.block.BlockUtil;
import jp.ngt.rtm.block.BlockMirror.MirrorType;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL12;

/**
 * port (user decision 2026-11-13: mirror reflections drawn): KaizPatchX 1.7.10 RenderMirror (AppleExtended 1.12 bound
 * no renderer to TileEntityMirror). Draws each visible mirror face with the mirror's texture; {@link #update} renders the
 * mirror textures once per frame at the start of a client tick (1.7.10 RTMTickHandlerClient#onClientTick START, not
 * paused, world loaded), {@link #onRenderTickEnd} at the end of the frame (1.7.10 RenderTickEvent END).
 */
@Environment(EnvType.CLIENT)
public class RenderMirror extends TileEntitySpecialRenderer<TileEntityMirror> {
    public static final RenderMirror INSTANCE = new RenderMirror();

    /**
     * その描画ループ内でテクスチャ生成が完了してるかどうか
     */
    public boolean finishRender;

    private RenderMirror() {
    }

    @Override
    public void render(TileEntityMirror par1, double par2, double par3, double par4, float par5, int destroyStage, float alpha0) {
        if (par1.mirrors == null || MirrorWorldRenderer.rendering) {
            return;
        }

        GL11.glPushMatrix();
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glTranslatef((float) par2 + 0.5F, (float) par3 + 0.5F, (float) par4 + 0.5F);
        GL11.glDepthMask(true);
        GLHelper.disableLighting();

        int alpha = par1.getAlpha();
        boolean doAlphaBlend = par1.mirrorType == MirrorType.Hexa_Cube && alpha < 255 && alpha > 0;
        if (doAlphaBlend) {
            GL11.glDepthMask(false);
            GL11.glDisable(GL11.GL_ALPHA_TEST);
            GL11.glEnable(GL11.GL_BLEND);
            GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

            //テクスチャを透かす (1.7.10 glTexEnvf GL_MODULATE: the only mode of the port)
            GL11.glColor4f(1.0F, 1.0F, 1.0F, (float) alpha / 255.0F);
        }

        for (int i = 0; i < par1.mirrors.length; ++i) {
            MirrorComponent mirror = par1.mirrors[i];
            if (mirror.mirrorObject != null && !mirror.skipRender() && !mirror.mirrorObject.skipRender() && mirror.mirrorObject.getTextureId() >= 0) {
                int faceId = i;

                if (par1.mirrorType == MirrorType.Mono_Panel) {
                    EnumFace face = mirror.mirrorObject.face;
                    faceId = BlockUtil.getMetadata(par1.getBlockState());
                    GL11.glTranslatef(-0.9375F * face.normal[0], -0.9375F * face.normal[1], -0.9375F * face.normal[2]);
                }

                GL11.glBindTexture(GL11.GL_TEXTURE_2D, mirror.mirrorObject.getTextureId());
                this.drawFace(MirrorFace.get(faceId), mirror.uMin, mirror.uMax, mirror.vMin, mirror.vMax);
            }
            mirror.calledFromRenderer = true;
        }

        if (doAlphaBlend) {
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

            GL11.glDisable(GL11.GL_BLEND);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glDepthMask(true);
        }

        GLHelper.enableLighting();
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glPopMatrix();
    }

    private void drawFace(MirrorFace par1, float uMin, float uMax, float vMin, float vMax) {
        NGTTessellator tessellator = NGTTessellator.instance;
        // 1.7.10 set the colour before startDrawingQuads, which dropped it: no vertex colour (glColor applies)
        tessellator.startDrawingQuads();
        tessellator.addVertexWithUV(par1.vertices[0].x, par1.vertices[0].y, par1.vertices[0].z, uMin, vMin);
        tessellator.addVertexWithUV(par1.vertices[1].x, par1.vertices[1].y, par1.vertices[1].z, uMin, vMax);
        tessellator.addVertexWithUV(par1.vertices[2].x, par1.vertices[2].y, par1.vertices[2].z, uMax, vMax);
        tessellator.addVertexWithUV(par1.vertices[3].x, par1.vertices[3].y, par1.vertices[3].z, uMax, vMin);
        tessellator.draw();
    }

    public void onRenderTickEnd() {
        this.finishRender = false;
    }

    /** 1.7.10 update() (onClientTick): mirror textures for this frame */
    public void update() {
        if (this.finishRender) {
            return;
        }

        MirrorObject.onTick(Minecraft.getInstance().getFrameTime());

        this.finishRender = true;
    }
}
