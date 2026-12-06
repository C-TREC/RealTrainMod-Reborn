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

package jp.ngt.rtm.entity;

import jp.ngt.ngtlib.renderer.GLHelper;
import jp.ngt.ngtlib.renderer.NGTRenderer;
import jp.ngt.ngtlib.renderer.NGTTessellator;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyEntityRenderer;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.MinecraftForgeClient;
import jp.ngt.ngtlib.renderer.model.ModelLoader;
import jp.ngt.ngtlib.renderer.model.PolygonModel;
import jp.ngt.ngtlib.renderer.model.VecAccuracy;
import jp.ngt.ngtlib.util.NGTUtilClient;
import jp.ngt.rtm.item.ItemAmmunition.BulletType;
import jp.ngt.rtm.item.ItemGun;
import jp.ngt.rtm.item.ItemGun.GunType;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL12;

/**
 * 1.12 RenderBullet through {@link LegacyEntityRenderer} (passes 0 and 1, as EntityBullet#shouldRenderInPass).
 * The muzzle flash / razer beam (1.12 RenderPlayerEvent.Post and RenderHandEvent, RTMEventHandlerClient) is drawn by
 * {@link #onPlayerRender} from {@code jp.ngt.rtm.mixin.client.GunRenderMixin}.
 */
@Environment(EnvType.CLIENT)
public class RenderBullet extends LegacyEntityRenderer<EntityBullet> {
    private final PolygonModel cannon = ModelLoader.loadModel(new ResourceLocation("rtm", "models/cannonball.obj"), VecAccuracy.MEDIUM);
    private final PolygonModel rocket = ModelLoader.loadModel(new ResourceLocation("rtm", "models/200mm_rocket.mqo"), VecAccuracy.MEDIUM);
    private static PolygonModel razerPart0;
    private static PolygonModel razerPart1;
    private static final ResourceLocation TEX_CANNON = new ResourceLocation("rtm", "textures/cannonball.png");
    private static final ResourceLocation TEX_ROCKET = new ResourceLocation("rtm", "textures/200mm_rocket.png");
    private static final ResourceLocation TEX_FLASH = new ResourceLocation("rtm", "textures/effect/muzzle_flash.png");

    public RenderBullet(EntityRendererProvider.Context renderManager) {
        super(renderManager);
        razerPart0 = ModelLoader.loadModel(new ResourceLocation("rtm", "models/razer_part0.mqo"), VecAccuracy.MEDIUM);
        razerPart1 = ModelLoader.loadModel(new ResourceLocation("rtm", "models/razer_part1.mqo"), VecAccuracy.MEDIUM);
    }

    @Override
    protected boolean shouldRenderInPass(EntityBullet entity, int pass) {
        return entity.shouldRenderInPass(pass);
    }

    private final void renderBullet(EntityBullet entity, double par2, double par4, double par6, float par8, float par9) {
        GL11.glPushMatrix();
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        GL11.glTranslatef((float) par2, (float) par4, (float) par6);

        GL11.glRotatef(entity.yRotO + (entity.getYRot() - entity.yRotO) * par9 - 90.0F, 0.0F, 1.0F, 0.0F);
        GL11.glRotatef(entity.xRotO + (entity.getXRot() - entity.xRotO) * par9, 0.0F, 0.0F, 1.0F);

        BulletType type = entity.getBulletType();

        int pass = MinecraftForgeClient.getRenderPass();
        if (pass == 0) {
            GL11.glRotatef(-90.0F, 0.0F, 0.0F, 1.0F);

            boolean brightBullet = ((type == BulletType.rifle_5_56mm || type == BulletType.rifle_7_62mm || type == BulletType.rifle_12_7mm)
                    && entity.getCanBreakBlock());

            if (brightBullet) {
                GL11.glDisable(GL11.GL_TEXTURE_2D);
                if (type == BulletType.rifle_12_7mm) {
                    GL11.glScalef(0.1F, 1.5F, 0.1F);
                } else {
                    GL11.glScalef(0.05F, 0.75F, 0.05F);
                }

                GLHelper.disableLighting();
                GLHelper.setLightmapMaxBrightness();
                GL11.glColor4f(1.0F, 1.0F, 0.25F, 1.0F);
            } else if (type == BulletType.handgun_9mm || type == BulletType.rifle_5_56mm || type == BulletType.rifle_7_62mm) {
                NGTUtilClient.bindTexture(TEX_CANNON);
                GL11.glScalef(0.05F, 0.05F, 0.05F);
            } else if (type == BulletType.rifle_12_7mm) {
                NGTUtilClient.bindTexture(TEX_CANNON);
                GL11.glScalef(0.1F, 0.1F, 0.1F);
            } else if (type == BulletType.cannon_40cm || type == BulletType.cannon_Atomic) {
                NGTUtilClient.bindTexture(TEX_CANNON);
            } else if (type == BulletType.rocket) {
                NGTUtilClient.bindTexture(TEX_ROCKET);
            }

            if (type == BulletType.rocket) {
                this.rocket.renderAll(false);
            } else {
                this.cannon.renderAll(false);
            }

            if (brightBullet) {
                GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                GLHelper.enableLighting();
                GL11.glEnable(GL11.GL_TEXTURE_2D);
            }
        } else if (pass == 1) {
            if (type == BulletType.rocket) {
                GL11.glEnable(GL11.GL_BLEND);
                GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

                GL11.glRotatef(270.0F, 0.0F, 1.0F, 0.0F);
                NGTRenderer.renderFire(0.5F, 3.0F, 0xFFAA00, 25);

                GL11.glDisable(GL11.GL_BLEND);
            }
        }

        GL11.glDisable(GL12.GL_RESCALE_NORMAL);
        GL11.glPopMatrix();
    }

    /**
     * 1.12 RTMEventHandlerClient: RenderPlayerEvent.Post (firstPersonView false) and RenderHandEvent (true).
     * port: {@code viewOrigin} is the 1.12 GL modelview of those events: the camera rotation with the origin at the
     * interpolated feet of the view entity (1.12 RenderManager.renderPosX/Y/Z). Note that 1.12 drew the third person
     * flash at that origin for every player (x, y, z = 0), so another player's flash appears at the viewer (kept).
     */
    public static void onPlayerRender(Player player, boolean firstPersonView, Matrix4f viewOrigin) {
        int useCount = player.getUseItemRemainingTicks(); // 1.12 getItemInUseCount
        ItemStack stack = player.getInventory().getSelected(); // 1.12 inventory.getCurrentItem()
        if (!shouldRenderMuzzleFlash(stack, useCount)) {
            return;
        }
        LegacyGL.begin(viewOrigin);
        try {
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            onShooterRender(player, 0.0D, 0.0D, 0.0D, stack, useCount, firstPersonView);
        } finally {
            LegacyGL.end();
            LegacyGL.restoreVanillaState();
        }
    }

    /**
     * 1.12 onNPCRender(EntityNPC npc, x, y, z): npc.getItemUseCount() / npc.getHeldItem() are passed by the caller
     * (the NPC renderer, NPC track) inside a LegacyGL section.
     */
    public static void onNPCRender(LivingEntity npc, double x, double y, double z, ItemStack heldItem, int itemUseCount) {
        onShooterRender(npc, x, y, z, heldItem, itemUseCount, false);
    }

    /** port: the 1.12 view origin (see {@link #onPlayerRender}) from a pose that has the camera rotation and origin */
    public static Matrix4f viewOrigin(Matrix4f cameraPose, float partialTicks) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        Entity view = mc.getCameraEntity() != null ? mc.getCameraEntity() : mc.player;
        double fx = Mth.lerp(partialTicks, view.xOld, view.getX());
        double fy = Mth.lerp(partialTicks, view.yOld, view.getY());
        double fz = Mth.lerp(partialTicks, view.zOld, view.getZ());
        return new Matrix4f(cameraPose).translate((float) (fx - cam.x), (float) (fy - cam.y), (float) (fz - cam.z));
    }

    private static void onShooterRender(LivingEntity entity, double x, double y, double z, ItemStack stack, int useCount, boolean firstPersonView) {
        if (shouldRenderMuzzleFlash(stack, useCount)) {
            GunType gunType = ((ItemGun) stack.getItem()).gunType;
            if (gunType == GunType.razer_gun) {
                float size = ((float) useCount / (float) gunType.useDuration);//useCountは使用ごとに減っていく
                renderRazer(entity, x, y, z, size);
            } else {
                renderMuzzleFlash(entity, x, y, z, firstPersonView);
            }
        }
    }

    private static boolean shouldRenderMuzzleFlash(ItemStack stack, int useCount) {
        if (stack != null && stack.getItem() instanceof ItemGun) {
            GunType gunType = ((ItemGun) stack.getItem()).gunType;
            if (gunType == GunType.razer_gun) {
                if (useCount > 0) {
                    return true;
                }
            } else {
                if (useCount % ItemGun.INTERVAL > 0) {
                    if (gunType.rapidFire || useCount == gunType.useDuration - 1) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    //RenderFish参考に位置調整必要
    private static void renderMuzzleFlash(LivingEntity entity, double x, double y, double z, boolean firstPersonView) {
        GL11.glPushMatrix();
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        GL11.glTranslatef((float) x, (float) y, (float) z);
        setupPosAndRotation(entity);

        GL11.glDisable(GL11.GL_CULL_FACE);
        GLHelper.disableLighting();
        GLHelper.setLightmapMaxBrightness();
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glDepthMask(false);

        NGTUtilClient.bindTexture(TEX_FLASH);
        float flashR = 0.75F;
        NGTTessellator tessellator = NGTTessellator.instance;
        tessellator.startDrawingQuads();
        tessellator.addVertexWithUV(-flashR, flashR, 0.0F, 1.0F, 0.0F);
        tessellator.addVertexWithUV(-flashR, -flashR, 0.0F, 1.0F, 1.0F);
        tessellator.addVertexWithUV(flashR, -flashR, 0.0F, 0.0F, 1.0F);
        tessellator.addVertexWithUV(flashR, flashR, 0.0F, 0.0F, 0.0F);
        tessellator.draw();

        GL11.glDepthMask(true);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GLHelper.enableLighting();

        GL11.glPopMatrix();
    }

    private static void renderRazer(LivingEntity entity, double x, double y, double z, float size) {
        GL11.glPushMatrix();
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);
        GL11.glTranslatef((float) x, (float) y, (float) z);
        setupPosAndRotation(entity);

        GLHelper.disableLighting();
        GLHelper.setLightmapMaxBrightness();
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        GL11.glDepthMask(false);
        GL11.glDisable(GL11.GL_TEXTURE_2D);

        NGTTessellator tessellator = NGTTessellator.instance;
        int i0 = 25;
        for (int i = 0; i < i0; ++i) {
            float f0 = (float) (i + 1) / (float) i0;//径0.1~1.0
            float f1 = 1.0F - (1.0F - f0) * 0.1F;
            GL11.glScalef(f1 * size, f1 * size, 1.0F);
            //GL11.glColor4f(f0, f0, 1.0F, 1.0F - f0);//B固定,R&G変化
            tessellator.startDrawing(GL11.GL_TRIANGLES);
            tessellator.setColorRGBA_F(f0, f0, 1.0F, 0.125F);

            tessellator.addTranslation(0.0F, 0.0F, 127.5F);
            for (int j = 0; j < 128; ++j) {
                razerPart1.tessellateAll(tessellator, true);
                tessellator.addTranslation(0.0F, 0.0F, -1.0F);
            }
            tessellator.resetTranslation();
            razerPart0.tessellateAll(tessellator, true);
            tessellator.draw();
        }

        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glDepthMask(true);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GLHelper.enableLighting();

        GL11.glPopMatrix();
    }

    private static void setupPosAndRotation(LivingEntity entity) {
        Minecraft mc = NGTUtilClient.getMinecraft();
        if (entity == mc.player && mc.options.getCameraType().isFirstPerson()) {
            //FP視点
            GL11.glTranslatef(0.2F, 0.05F, -1.0F);
            GL11.glRotatef(180.0F, 0.0F, 1.0F, 0.0F);
        } else {
            GL11.glRotatef(-entity.getYRot(), 0.0F, 1.0F, 0.0F);
            //GL11.glTranslatef(0.0F, 1.25F - (float)entity.getYOffset(), 0.0F);
            GL11.glTranslatef(0.0F, entity.getEyeHeight(), 0.0F);
            GL11.glRotatef(entity.getXRot(), 1.0F, 0.0F, 0.0F);
            GL11.glTranslatef(-0.36F, -0.05F, 0.4F);
        }
    }

    // 1.12 setupPosAndRotation2 (@Deprecated, unused): not ported

    @Override
    public void doRender(EntityBullet par1, double par2, double par4, double par6, float par8, float par9) {
        this.renderBullet(par1, par2, par4, par6, par8, par9);
    }
}
