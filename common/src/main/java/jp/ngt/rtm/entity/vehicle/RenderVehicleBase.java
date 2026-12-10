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

package jp.ngt.rtm.entity.vehicle;

import com.mojang.blaze3d.vertex.PoseStack;
import jp.apple.appleextended.config.AppleConfig;
import jp.ngt.ngtlib.math.NGTMath;
import jp.ngt.ngtlib.math.PooledVec3;
import jp.ngt.ngtlib.math.Vec3;
import jp.ngt.ngtlib.renderer.GLHelper;
import jp.ngt.ngtlib.renderer.NGTTessellator;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyTranslucentPass;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.MinecraftForgeClient;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.Vector3f;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.ngtlib.util.NGTUtilClient;
import jp.ngt.rtm.RTMCore;
import jp.ngt.rtm.RTMConfig;
import jp.ngt.rtm.entity.train.EntityTrainBase;
import jp.ngt.rtm.entity.train.util.TrainState;
import jp.ngt.rtm.entity.train.util.TrainState.TrainStateType;
import jp.ngt.rtm.modelpack.cfg.TrainConfig;
import jp.ngt.rtm.modelpack.cfg.VehicleBaseConfig.Light;
import jp.ngt.rtm.modelpack.cfg.VehicleBaseConfig.Rollsign;
import jp.ngt.rtm.modelpack.modelset.ModelSetVehicleBase;
import jp.ngt.rtm.render.PartsRenderer;
import jp.ngt.rtm.render.RenderPass;
import jp.ngt.rtm.util.RenderUtil;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import org.joml.Matrix4f;

/**
 * 1.12 RenderVehicleBase on a 1.20 {@link EntityRenderer}, drawing through {@link LegacyGL}.
 * <p>
 * port: in AppleExtended 1.12 the vehicle itself was not rendered by this renderer (shouldRender false); a
 * WeatherEffectDummy (rendered in both passes, no frustum / distance check) called {@link #renderVehicleBase} with
 * the interpolated vehicle position. Here the vehicle's own renderer does that: {@link #shouldRender} is always true,
 * and {@link #render} runs pass 0 with the GL state 1.12 entity rendering started with and hands pass 1 to
 * {@link LegacyTranslucentPass} (1.12 MinecraftForgeClient.getRenderPass(), see {@link MinecraftForgeClient}). The
 * lightmap is the entity's packed light (1.12 getBrightnessForRender: the light at the entity position, same packing).
 */
@Environment(EnvType.CLIENT)
public class RenderVehicleBase extends EntityRenderer<EntityVehicleBase> {
    protected static final int DAYLIGHT_LIMIT = 7;
    protected Vector3f lightVecF = new Vector3f();

    public RenderVehicleBase(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(EntityVehicleBase vehicle, float entityYaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffers, int packedLight) {
        net.minecraft.world.phys.Vec3 cam = this.entityRenderDispatcher.camera.getPosition();
        double x = Mth.lerp(partialTicks, vehicle.xOld, vehicle.getX()) - cam.x;
        double y = Mth.lerp(partialTicks, vehicle.yOld, vehicle.getY()) - cam.y;
        double z = Mth.lerp(partialTicks, vehicle.zOld, vehicle.getZ()) - cam.z;
        // the dispatcher translated the pose to the entity; 1.12 renderers got the camera transform + x, y, z
        Matrix4f base = new Matrix4f(poseStack.last().pose()).translate((float) -x, (float) -y, (float) -z);

        if (DEBUG_LIGHT) this.debugLight(vehicle, packedLight, partialTicks);
        tw.com.c_trec.rtmr.ngtlib.renderer.compat.RenderProfiler.sectionBegin();
        LegacyGL.begin(base, true); // port (perf, C1): carries in the entity loop like a block entity section (LegacyGL#beginEntityPass)
        try {
            MinecraftForgeClient.setRenderPass(0);
            beginLegacyEntityState(packedLight);
            this.renderVehicleBase(vehicle, x, y, z, entityYaw, partialTicks);
        } finally {
            MinecraftForgeClient.setRenderPass(-1);
            // a light gradient left on by an exception in a model script must not reach the next renderer
            GLHelper.endLightGradientState();
            LegacyGL.endLightmapTexGen();
            LegacyGL.end();
            LegacyGL.restoreVanillaState();
            tw.com.c_trec.rtmr.ngtlib.renderer.compat.RenderProfiler.sectionEnd();
        }
        // port: pass 1 (AlphaBlend parts, light effect) in the 1.12 pass-1 slot, after block entities and translucent
        // terrain, without depth writes (see LegacyTranslucentPass); 1.12 vehicles were weather effects (GLOBAL group)
        LegacyTranslucentPass.renderOrDefer(LegacyTranslucentPass.Group.GLOBAL, base, packedLight,
                () -> this.renderVehicleBase(vehicle, x, y, z, entityYaw, partialTicks));
    }

    // debug (-Drtm.debug.vehicleLight=true): light values used for a vehicle body, once per 200 frames per vehicle
    private static final boolean DEBUG_LIGHT = Boolean.getBoolean("rtm.debug.vehicleLight");
    private static final java.util.Map<Integer, Integer> DEBUG_FRAMES = new java.util.HashMap<>();

    private void debugLight(EntityVehicleBase vehicle, int packedLight, float partialTicks) {
        int n = DEBUG_FRAMES.merge(vehicle.getId(), 1, Integer::sum);
        if (n % 200 != 1) return;
        Level w = vehicle.level();
        BlockPos eye = BlockPos.containing(vehicle.getLightProbePosition(partialTicks));
        BlockPos rail = BlockPos.containing(vehicle.getX(), vehicle.getY() + 0.5D, vehicle.getZ());
        String name = vehicle.getResourceState().getResourceSet() instanceof ModelSetVehicleBase ms ? ms.getConfig().getName() : "?";
        String front = "", interior = "";
        if (vehicle.getResourceState().getResourceSet() instanceof ModelSetVehicleBase ms) {
            interior = "interiorLights=" + (ms.getConfig().interiorLights != null) + " state=" + vehicle.getVehicleState(TrainStateType.InteriorLight)
                    + " useShader=" + ms.modelObj.useShader;
            if (ms.getConfig() instanceof TrainConfig tc) {
                double half = tc.trainDistance;
                double yaw = Math.toRadians(vehicle.getYRot());
                BlockPos f = BlockPos.containing(vehicle.getX() + Math.sin(yaw) * half, rail.getY(), vehicle.getZ() + Math.cos(yaw) * half);
                BlockPos r = BlockPos.containing(vehicle.getX() - Math.sin(yaw) * half, rail.getY(), vehicle.getZ() - Math.cos(yaw) * half);
                front = String.format(" front %s b%d s%d rear %s b%d s%d", f.toShortString(), w.getBrightness(LightLayer.BLOCK, f), w.getBrightness(LightLayer.SKY, f),
                        r.toShortString(), w.getBrightness(LightLayer.BLOCK, r), w.getBrightness(LightLayer.SKY, r));
            }
        }
        RTMCore.LOGGER.info("[vehlight] {} {} pos {} {} {} packed b{} s{} eye {} b{} s{} rail {} b{} s{} lightValue {} {}{}",
                vehicle.getId(), name, vehicle.getX(), vehicle.getY(), vehicle.getZ(), (packedLight & 0xFFFF) >> 4, packedLight >> 20,
                eye.toShortString(), w.getBrightness(LightLayer.BLOCK, eye), w.getBrightness(LightLayer.SKY, eye),
                rail.toShortString(), w.getBrightness(LightLayer.BLOCK, rail), w.getBrightness(LightLayer.SKY, rail),
                this.getLightValue(vehicle), interior, front);
    }

    /**
     * GL state of 1.12 entity rendering (RenderGlobal#renderEntities after enableStandardItemLighting, lightmap of
     * the entity brightness)
     */
    public static void beginLegacyEntityState(int packedLight) {
        LegacyGL.setLightmapEnabled(true); // 1.12 EntityRenderer#enableLightmap before entity rendering
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GL11.glEnable(GL11.GL_DEPTH_TEST);
        GL11.glEnable(GL11.GL_CULL_FACE);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDepthMask(true);
        GLHelper.enableLighting();
        GLHelper.setBrightness(packedLight);
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    protected void renderVehicleBase(EntityVehicleBase vehicle, double par2, double par4, double par6, float par8, float par9) {
        GL11.glPushMatrix();
        GL11.glEnable(32826);
        // KaizPatchX behavior (user decision 2026-11-11): K renders at posY with no extra offset, but a 1.7.10 train's
        // posY already includes yOffset = TRAIN_HEIGHT (K EntityBogie: py = railHeight + yOffset), while the 1.12 port
        // keeps posY at rail height and adds getVehicleYOffset() (= TRAIN_HEIGHT) here. Removing it would sink every
        // train by 1.1875 blocks, so this line is what reproduces K's on-screen position and is kept.
        // port addition: getRenderYOffset = getVehicleYOffset + the interpolated add-on lift offset of trains (0 = as before)
        GL11.glTranslated(par2, par4 + vehicle.getRenderYOffset(par9), par6);

        float f = vehicle.yRotO + NGTMath.wrapAngle(vehicle.getYRot() - vehicle.yRotO) * par9;
        GL11.glRotatef(f, 0.0F, 1.0F, 0.0F);
        float f1 = vehicle.xRotO + (vehicle.getXRot() - vehicle.xRotO) * par9;
        GL11.glRotatef(-f1, 1.0F, 0.0F, 0.0F);
        float f2 = vehicle.prevRotationRoll + (vehicle.rotationRoll - vehicle.prevRotationRoll) * par9;
        GL11.glRotatef(f2, 0.0F, 0.0F, 1.0F);
        // KaizPatchX behavior (user decision 2026-11-11): no car body sway (AppleExtended TrainBodySway, removed 2026-11-28;
        // K RenderVehicleBase.renderVehicleBase only applies yaw, pitch, roll and the config offset)
        if (Minecraft.getInstance().getEntityRenderDispatcher().shouldRenderHitBoxes()) {
            this.debugCollision(vehicle);
        }

        VehicleNGTO vehiclengto = vehicle.getNGTO();
        if (vehiclengto != null) {
            this.renderVehicleNGTO(vehicle, vehiclengto, par9);
        } else {
            ModelSetVehicleBase modelSet = (ModelSetVehicleBase) vehicle.getResourceState().getResourceSet();
            if (modelSet != null) {
                float[] fa = modelSet.getConfig().offset;
                GL11.glTranslated(fa[0], fa[1], fa[2]);
                this.renderVehicleMain(vehicle, modelSet, par9);
            } else {
                RTMCore.proxy.renderMissingModel();
            }
        }

        GL11.glPopMatrix();
    }

    protected void renderVehicleMain(EntityVehicleBase vehicle, ModelSetVehicleBase modelSet, float par4) {
        int pass = MinecraftForgeClient.getRenderPass();
        boolean smoothing = modelSet.getConfig().smoothing;
        boolean culling = modelSet.getConfig().doCulling;

        if (smoothing) {
            GL11.glShadeModel(GL11.GL_SMOOTH);
        }
        if (!culling) {
            GL11.glDisable(GL11.GL_CULL_FACE);
        }

        // KaizPatchX behavior (user decision 2026-11-11): K's pass split (K RenderVehicleBase.renderVehicleMain).
        // Main pass (pass != 1): body, then the light parts (passes 2/3/4 via renderBodyLight), then (after culling and
        // smoothing are restored) the rollsign. Translucent pass (pass 1): transparent parts only, then the light
        // volume effect. OUTLINE (253) is never passed to scripts.
        if (pass != 1) {
            this.renderBodyNormal(vehicle, modelSet, par4);
            if (modelSet.modelObj.light) {
                this.renderBodyLight(vehicle, modelSet, par4);
            }
        } else {
            if (modelSet.modelObj.alphaBlend) {
                this.renderBodyTransparent(vehicle, modelSet, par4);
            }
        }

        if (!culling) {
            GL11.glEnable(GL11.GL_CULL_FACE);
        }
        if (smoothing) {
            GL11.glShadeModel(GL11.GL_FLAT);
        }

        if (pass != 1) {
            if (modelSet.rollsignTexture != null) {
                this.renderRollsign(vehicle, modelSet);
            }
        } else {
            if (!NGTUtilClient.usingShader()) {
                GL11.glDisable(GL11.GL_CULL_FACE);
                this.renderLightEffect(vehicle, modelSet);
                GL11.glEnable(GL11.GL_CULL_FACE);
            }
        }
    }

    private void preRenderBody(ModelSetVehicleBase modelSet, byte lightState, boolean useInteriorLighting, boolean customLighting) {
        Light[] lights = modelSet.getConfig().interiorLights;
        if (lightState > 0 && useInteriorLighting) {
            GLHelper.setLightmapMaxBrightness();
            float r = (lightState == TrainState.InteriorLight_On.data) ? 1.0F : -1.0F;
            for (int k = 0; k < lights.length; ++k) {
                float[] pos = lights[k].pos;
                RenderUtil.enableCustomLighting(k, pos[0], pos[1], pos[2], r, 1.0F, 1.0F);
            }
        } else if (customLighting) {
            GLHelper.setLightmapMaxBrightness();
            RenderUtil.enableCustomLighting(3, 128.0F, 256.0F, 128.0F, 1.0F, 1.0F, 1.0F);
        }
    }

    private void postRenderBody(ModelSetVehicleBase modelSet, boolean useInteriorLighting, boolean customLighting) {
        Light[] lights = modelSet.getConfig().interiorLights;
        if (useInteriorLighting) {
            for (int k = 0; k < lights.length; ++k) {
                RenderUtil.disableCustomLighting(k);
            }
            GLHelper.enableLighting();
        } else if (customLighting) {
            RenderUtil.disableCustomLighting(3);
            GLHelper.enableLighting();
        }
    }

    private void renderBody(EntityVehicleBase vehicle, ModelSetVehicleBase modelSet, RenderPass pass, float par4) {
        modelSet.modelObj.preRender();
        // port (perf, user decision 2026-12-01): drawn from a record when that draws the same (VehicleRenderCache)
        tw.com.c_trec.rtmr.render.VehicleRenderCache.render(vehicle, modelSet.modelObj.renderer, pass, () -> modelSet.modelObj.renderWithTexture(vehicle, pass, par4));
        modelSet.modelObj.postRender();
    }

    private void renderBodyNormal(EntityVehicleBase vehicle, ModelSetVehicleBase modelSet, float par4) {
        GL11.glAlphaFunc(GL11.GL_EQUAL, 1.0F);

        int value = this.getLightValue(vehicle);
        byte state = vehicle.getVehicleState(TrainStateType.InteriorLight);
        boolean useInteriorLighting = modelSet.getConfig().interiorLights != null && value < DAYLIGHT_LIMIT;
        boolean customLighting = modelSet.modelObj.useShader;

        this.preRenderBody(modelSet, state, useInteriorLighting, customLighting);

        // per-car light gradient: AppleExtended only with RTMConfig.vehicleLightGradient (default on since user decision
        // 2026-11-12; off = KaizPatchX, which has none)
        boolean maxBright = (state > 0 && useInteriorLighting) || customLighting;
        boolean gradient = !maxBright && this.beginLightGradient(vehicle, modelSet, par4);

        boolean canUseColor = (modelSet.getConfig().useCustomColor);
        if (canUseColor) {
            GLHelper.setColor(vehicle.getResourceState().color, 0xFF);
        }

        this.renderBody(vehicle, modelSet, RenderPass.NORMAL, par4);
        if (gradient) {
            this.endLightGradient();
        }

        if (canUseColor) {
            GLHelper.setColor(0xFFFFFF, 0xFF);
        }

        this.postRenderBody(modelSet, useInteriorLighting, customLighting);

        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
    }

    private void renderBodyLight(EntityVehicleBase vehicle, ModelSetVehicleBase modelSet, float par4) {
        boolean isTrain = vehicle instanceof EntityTrainBase;
        int dir = 0;
        byte mode = 0;
        boolean isFrontEmpty = false;
        boolean isBackEmpty = false;

        if (isTrain) {
            EntityTrainBase train = (EntityTrainBase) vehicle;
            dir = train.getTrainDirection();
            mode = train.getVehicleState(TrainStateType.Light);
            isFrontEmpty = train.getConnectedTrain(dir) == null;
            isBackEmpty = train.getConnectedTrain(1 - dir) == null;
        }

        for (int i = 0; i < 3; ++i) {
            boolean doRender = false;
            if (isTrain && ((TrainConfig) modelSet.getConfig()).isSingleTrain && isFrontEmpty && isBackEmpty) {
                switch (i) {
                    case 0:
                        doRender = (mode == 0 || mode == 1);
                        break;
                    case 1:
                        doRender = (mode == 1 && dir == 0) || mode == 2;
                        break;
                    case 2:
                        doRender = (mode == 1 && dir == 1) || mode == 2;
                        break;
                }
            } else {
                switch (i) {
                    case 0:
                        doRender = (mode == 0 || mode == 1);
                        break;
                    case 1:
                        doRender = (mode == 1 && isFrontEmpty) || mode == 2;
                        break;
                    case 2:
                        doRender = (mode == 1 && !isFrontEmpty && isBackEmpty) || mode == 2;
                        break;
                }
            }

            if (doRender) {
                boolean isLightON = (i > 0);

                if (isLightON) {
                    GLHelper.disableLighting();
                    GL11.glEnable(GL11.GL_BLEND);
                    GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
                    GL11.glColor4f(1.0F, 1.0F, 1.0F, 0.8F);
                    GLHelper.setLightmapMaxBrightness();
                }

                RenderPass pass;
                switch (i) {
                    case 1:
                        pass = RenderPass.LIGHT_FRONT;
                        break;
                    case 2:
                        pass = RenderPass.LIGHT_BACK;
                        break;
                    default:
                        pass = RenderPass.LIGHT;
                }
                // AppleExtended light gradient on the unlit light pass, only with RTMConfig.vehicleLightGradient (K: none)
                boolean gradient = !isLightON && this.beginLightGradient(vehicle, modelSet, par4);
                this.renderBody(vehicle, modelSet, pass, par4);
                if (gradient) {
                    this.endLightGradient();
                }

                if (isLightON) {
                    GL11.glDisable(GL11.GL_BLEND);
                    GL11.glEnable(GL11.GL_ALPHA_TEST);
                    GLHelper.enableLighting();
                    GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
                }
            }
        }
        // KaizPatchX behavior (user decision 2026-11-11): no OUTLINE (253) pass (K renderLight ends here)
    }

    private void renderBodyTransparent(EntityVehicleBase vehicle, ModelSetVehicleBase modelSet, float par4) {
        GL11.glAlphaFunc(GL11.GL_LESS, 1.0F);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        // port (user decision 2026-12-05, differs from 1.12): the car's own translucent parts are drawn with depth
        // writes, so a part drawn after a window and behind it (material order) stays behind it: CR400AF-2001's cab
        // labels (material after the 90 % black windscreen) had their semi-transparent edges drawn over the glass,
        // undimmed, as bright specks. The rest of pass 1 keeps the 1.12 state (no depth writes)
        if (tw.com.c_trec.rtmr.render.RenderDiag.vehicleTranslucentDepth) GL11.glDepthMask(true);
        this.renderBody(vehicle, modelSet, RenderPass.TRANSPARENT, par4);
        GL11.glDepthMask(false);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
    }

    protected void renderRollsign(EntityVehicleBase vehicle, ModelSetVehicleBase modelset) {
        GL11.glPushMatrix();
        NGTUtilClient.bindTexture(modelset.rollsignTexture);

        for (int i = 0; i < modelset.getConfig().rollsigns.length; ++i) {
            Rollsign rollsign = modelset.getConfig().rollsigns[i];
            if (!rollsign.disableLighting) {
                GLHelper.disableLighting();
                GLHelper.setLightmapMaxBrightness();
            }

            float f0 = (rollsign.uv[3] - rollsign.uv[2]) / modelset.getConfig().rollsignNames.length;
            float uMin = rollsign.uv[0];
            float uMax = rollsign.uv[1];
            float f1 = 0.0F;
            if (vehicle instanceof EntityTrainBase) {
                EntityTrainBase train = (EntityTrainBase) vehicle;
                f1 = rollsign.doAnimation ? train.getRollsignAnimation() : train.getVehicleState(TrainStateType.Destination);
            }
            float vMin = rollsign.uv[2] + f0 * f1;
            float vMax = rollsign.uv[2] + f0 * (f1 + 1.0F);

            NGTTessellator tessellator = NGTTessellator.instance;
            tessellator.startDrawingQuads();
            for (int j = 0; j < modelset.getConfig().rollsigns[i].pos.length; ++j) {
                tessellator.addVertexWithUV(rollsign.pos[j][3][0], rollsign.pos[j][3][1], rollsign.pos[j][3][2], uMin, vMin);
                tessellator.addVertexWithUV(rollsign.pos[j][2][0], rollsign.pos[j][2][1], rollsign.pos[j][2][2], uMin, vMax);
                tessellator.addVertexWithUV(rollsign.pos[j][1][0], rollsign.pos[j][1][1], rollsign.pos[j][1][2], uMax, vMax);
                tessellator.addVertexWithUV(rollsign.pos[j][0][0], rollsign.pos[j][0][1], rollsign.pos[j][0][2], uMax, vMin);
            }
            tessellator.draw();

            if (!rollsign.disableLighting) {
                GLHelper.enableLighting();
            }
        }

        GL11.glPopMatrix();
    }

    private int getLightValue(EntityVehicleBase vehicle) {
        Level world = NGTUtil.getClientWorld();
        int x = NGTMath.floor(vehicle.getX());
        int y = NGTMath.floor(vehicle.getY() + 0.5D);
        int z = NGTMath.floor(vehicle.getZ());
        BlockPos pos = new BlockPos(x, y, z);
        // 1.12 World#getSunBrightness(1.0F) = 1.20 ClientLevel#getSkyDarken (same formula)
        int skyLight1 = NGTMath.floor(((ClientLevel) world).getSkyDarken(1.0F) * 15.0F);
        int skyLight2 = world.getBrightness(LightLayer.SKY, pos);
        int skyLight = skyLight1 * skyLight2 / 15;
        int blockLight = world.getBrightness(LightLayer.BLOCK, pos);
        return skyLight > blockLight ? skyLight : blockLight;
    }

    /**
     * AppleExtended per-car light gradient (A of K/A item 3): the lightmap coordinates of the body follow the light
     * along the car instead of the single entity brightness. AppleExtended sampled the two bogies only (a light beside
     * the middle of the car was missed); the port samples up to {@link LegacyGL#LIGHT_TABLE_MAX} points from end to
     * end, linear in between (lightmap table texgen). Only with the config option
     * {@link RTMConfig#vehicleLightGradient} (default on since user decision 2026-11-12; off = KaizPatchX).
     */
    private boolean beginLightGradient(EntityVehicleBase vehicle, ModelSetVehicleBase modelSet, float partialTick) {
        if (!RTMConfig.vehicleLightGradient) {
            return false;
        }
        if (NGTUtilClient.usingShader() || !(modelSet.getConfig() instanceof TrainConfig)
                || this.isBodyMaxBright(vehicle, modelSet)) {
            return false;
        }
        double half = ((TrainConfig) modelSet.getConfig()).trainDistance;
        if (half < 0.5D) {
            return false;
        }

        double cx = vehicle.xOld + (vehicle.getX() - vehicle.xOld) * partialTick;
        double cy = vehicle.yOld + (vehicle.getY() - vehicle.yOld) * partialTick;
        double cz = vehicle.zOld + (vehicle.getZ() - vehicle.zOld) * partialTick;
        float yawDeg = vehicle.yRotO + NGTMath.wrapAngle(vehicle.getYRot() - vehicle.yRotO) * partialTick;
        double yaw = Math.toRadians(yawDeg);
        double sinYaw = Math.sin(yaw);
        double cosYaw = Math.cos(yaw);
        int y = NGTMath.floor(cy + 0.5D);

        // port (user decision 2026-11-22): sampled along the whole car, not only at the two bogies (AppleExtended),
        // so a light beside the middle of the car lights the middle; between samples the light is linear, beyond the
        // last sample at each end it stays at that sample. The car runs a little past its bogies (no length in the
        // config): the samples cover the bogie distance plus 40 %.
        double reach = half * 1.4D + 0.5D;
        int n = Math.max(2, Math.min(LegacyGL.LIGHT_TABLE_MAX, (int) Math.ceil(2.0D * reach / 1.5D) + 1));
        double step = 2.0D * reach / (n - 1);

        Level world = vehicle.level();
        float[] us = new float[n];
        float[] vs = new float[n];
        boolean uniform = true;
        for (int i = 0; i < n; ++i) {
            double s = -reach + step * i;
            double px = cx + sinYaw * s;
            double pz = cz + cosYaw * s;
            if (AppleConfig.enableSmoothLight) {
                double fx = px - 0.5D;
                double fz = pz - 0.5D;
                int x0 = NGTMath.floor(fx);
                int z0 = NGTMath.floor(fz);
                float tx = (float) (fx - x0);
                float tz = (float) (fz - z0);
                for (int k = 0; k < 4; ++k) {
                    int ox = k & 1;
                    int oz = k >> 1;
                    BlockPos p = new BlockPos(x0 + ox, y, z0 + oz);
                    if (!world.hasChunkAt(p)) {
                        return false;
                    }
                    float w = (ox == 0 ? 1.0F - tx : tx) * (oz == 0 ? 1.0F - tz : tz);
                    int l = getCombinedLight(world, p);
                    us[i] += (l & 0xFFFF) * w;
                    vs[i] += (l >> 16) * w;
                }
            } else {
                BlockPos p = new BlockPos(NGTMath.floor(px), y, NGTMath.floor(pz));
                if (!world.hasChunkAt(p)) {
                    return false;
                }
                int l = getCombinedLight(world, p);
                us[i] = l & 0xFFFF;
                vs[i] = l >> 16;
            }
            if (i > 0 && (us[i] != us[0] || vs[i] != vs[0])) {
                uniform = false;
            }
        }
        if (uniform) {
            return false;
        }

        // table position = (body z + config offset z + reach) / step (the body is drawn after the config offset)
        float offsetZ = modelSet.getConfig().offset[2];
        GLHelper.beginLightGradientState();
        LegacyGL.lightmapTexGenTable(0.0F, 0.0F, (float) (1.0D / step), (float) ((offsetZ + reach) / step), us, vs, n);
        return true;
    }

    /** 1.12 World#getCombinedLight(pos, 0): sky << 20 | block << 4 (raw sky light, no sky darkening) */
    private static int getCombinedLight(Level world, BlockPos pos) {
        int sky = world.getBrightness(LightLayer.SKY, pos);
        int block = world.getBrightness(LightLayer.BLOCK, pos);
        return sky << 20 | block << 4;
    }

    private boolean isBodyMaxBright(EntityVehicleBase vehicle, ModelSetVehicleBase modelSet) {
        byte state = vehicle.getVehicleState(TrainStateType.InteriorLight);
        boolean useInteriorLighting = modelSet.getConfig().interiorLights != null
                && this.getLightValue(vehicle) < DAYLIGHT_LIMIT;
        return (state > 0 && useInteriorLighting) || modelSet.modelObj.useShader;
    }

    private void endLightGradient() {
        GLHelper.endLightGradientState();
        LegacyGL.endLightmapTexGen();
    }

    private void renderLightEffect(EntityVehicleBase vehicle, ModelSetVehicleBase modelset) {
        boolean isTrain = vehicle instanceof EntityTrainBase;
        int dir = 0;
        byte mode = vehicle.getVehicleState(TrainStateType.Light);
        boolean b0 = false;
        boolean b1 = false;

        if (isTrain) {
            EntityTrainBase train = (EntityTrainBase) vehicle;
            dir = train.getTrainDirection();
            b0 = train.getConnectedTrain(dir) == null;
            b1 = train.getConnectedTrain(1 - dir) == null;
        } else {
            b0 = b1 = true;
        }

        if (modelset.getConfig().headLights == null || modelset.getConfig().tailLights == null || mode <= 0) {
            return;
        }

        GL11.glPushMatrix();
        GLHelper.disableLighting();
        GLHelper.setLightmapMaxBrightness();
        GL11.glDisable(GL11.GL_TEXTURE_2D);
        GL11.glShadeModel(GL11.GL_SMOOTH);
        GL11.glDisable(GL11.GL_ALPHA_TEST);

        int value = this.getLightValue(vehicle);

        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        GL11.glDepthMask(false);

        int renderModeHead = -1;
        int renderModeTail = -1;
        boolean b2 = isTrain && ((TrainConfig) modelset.getConfig()).isSingleTrain && b0 && b1;
        if (b2) {
            renderModeHead = (mode == 1) ? dir : (mode == 2 ? 2 : -1);
            renderModeTail = (mode == 1) ? 1 - dir : (mode == 2 ? 2 : -1);
        } else {
            renderModeHead = ((mode == 1 && b0) || mode == 2) ? 0 : -1;
            renderModeTail = ((mode == 1 && !b0 && b1) || mode == 2) ? 0 : -1;
        }

        Vec3 vec = PooledVec3.create(0.0D, 0.0D, 1.0D);
        vec = vec.rotateAroundY(vehicle.getYRot());
        vec = vec.rotateAroundZ(vehicle.getXRot());
        this.lightVecF.set((float) vec.getX(), (float) vec.getY(), (float) vec.getZ());

        if (renderModeHead >= 0) {
            for (Light light : modelset.getConfig().headLights) {
                if (light.type == 1 && value > DAYLIGHT_LIMIT) {
                    continue;
                }
                this.renderLightEffect(vehicle, this.lightVecF, light, renderModeHead);
            }
        }

        if (renderModeTail >= 0) {
            for (Light light : modelset.getConfig().headLights) {
                if (light.type == 1 && value > DAYLIGHT_LIMIT) {
                    continue;
                }
                this.renderLightEffect(vehicle, this.lightVecF, light, renderModeTail);
            }
        }

        GL11.glDepthMask(true);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glShadeModel(GL11.GL_FLAT);
        GL11.glEnable(GL11.GL_ALPHA_TEST);
        GL11.glEnable(GL11.GL_TEXTURE_2D);
        GLHelper.enableLighting();
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
        GL11.glPopMatrix();
    }

    private void renderLightEffect(EntityVehicleBase vehicle, Vector3f normal, Light light, int mode) {
        if (mode == 2) {
            this.renderLightEffect(vehicle, normal, light, 0);
            this.renderLightEffect(vehicle, normal, light, 1);
            return;
        }

        Vec3 vec = PooledVec3.create(light.pos[0], light.pos[1], light.pos[2]);
        vec = vec.rotateAroundY(vehicle.getYRot());
        vec = vec.rotateAroundZ(vehicle.getXRot());
        vec = vec.add(vehicle.getX(), vehicle.getY(), vehicle.getZ());

        GL11.glPushMatrix();
        GL11.glTranslatef(light.pos[0], light.pos[1], mode == 0 ? light.pos[2] : -light.pos[2]);
        if (mode == 1) {
            GL11.glScalef(1.0F, 1.0F, -1.0F);
        }

        PartsRenderer.renderLightEffectS(normal, vec.getX(), vec.getY(), vec.getZ(),
                light.r, 0.0625F, 16.0F, light.color, light.type, (mode == 1));

        if (mode == 1) {
            GL11.glScalef(1.0F, 1.0F, -1.0F);
        }

        GL11.glPopMatrix();
    }

    /**
     * 1.12 NGTO vehicle (a moving machine's captured blocks): compiled per render pass into a display list, which is
     * drawn from the next frame on (1.12 compiled with GL_COMPILE and did not draw in the compiling frame).
     * only vehicles built by the moving machine (TileEntityMovingMachine) have an NGTO.
     */
    protected void renderVehicleNGTO(EntityVehicleBase vehicle, VehicleNGTO vngto, float par4) {
        GL11.glScalef(vngto.scale, vngto.scale, vngto.scale);
        GL11.glTranslatef(vngto.offsetX, vngto.offsetY, vngto.offsetZ);

        int pass = MinecraftForgeClient.getRenderPass();
        if (pass < 0 || pass > 1) {
            return;
        }

        if (vngto.glLists == null) {
            vngto.glLists = new jp.ngt.ngtlib.renderer.GLObject[2];
        }

        GLHelper.disableLighting();
        GLHelper.setLightmapMaxBrightness();

        NGTUtilClient.bindTexture(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS);

        boolean smoothing = NGTUtilClient.getMinecraft().options.ambientOcclusion().get();
        if (smoothing) {
            GL11.glShadeModel(GL11.GL_SMOOTH);
        }

        if (!GLHelper.isValid(vngto.glLists[pass])) {
            vngto.glLists[pass] = GLHelper.generateGLList(vngto.glLists[pass]);
            GLHelper.startCompile(vngto.glLists[pass]);
            jp.ngt.ngtlib.world.NGTWorld world = new jp.ngt.ngtlib.world.NGTWorld(vehicle.level(), vngto.ngto);
            jp.ngt.ngtlib.renderer.NGTObjectRenderer.INSTANCE.renderNGTObject(world, vngto.ngto, false, 0, pass);
            GLHelper.endCompile();
        } else {
            GLHelper.callList(vngto.glLists[pass]);
        }

        if (smoothing) {
            GL11.glShadeModel(GL11.GL_FLAT);
        }
        GLHelper.enableLighting();
        LegacyGL.setLightmapEnabled(true); // 1.12 EntityRenderer#enableLightmap
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
    }

    @Override
    public ResourceLocation getTextureLocation(EntityVehicleBase par1) {
        return null;
    }

    /**
     * port: 1.12 rendered vehicles through the always-visible WeatherEffectDummy (no frustum / distance check)
     */
    @Override
    public boolean shouldRender(EntityVehicleBase entity, Frustum camera, double camX, double camY, double camZ) {
        return true;
    }

    private void debugCollision(EntityVehicleBase vehicle) {
        if (MinecraftForgeClient.getRenderPass() == 1) {
            ModelSetVehicleBase modelSet = (ModelSetVehicleBase) vehicle.getResourceState().getResourceSet();
            if (modelSet != null) {
                if (modelSet.getCollisionObj() != null) {
                    modelSet.getCollisionObj().checkAndRenderCollision(
                            Minecraft.getInstance().player, vehicle, vehicle.getResourceState().exclusionParts);
                }
            }
        }
    }
}
