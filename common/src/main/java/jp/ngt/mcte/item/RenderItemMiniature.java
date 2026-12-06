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

package jp.ngt.mcte.item;

import com.mojang.blaze3d.vertex.PoseStack;
import jp.ngt.mcte.MCTE;
import jp.ngt.mcte.block.MiniatureBlockState;
import jp.ngt.mcte.block.RenderMiniature;
import jp.ngt.ngtlib.block.NGTObject;
import jp.ngt.ngtlib.renderer.GLHelper;
import jp.ngt.ngtlib.renderer.GLObject;
import jp.ngt.ngtlib.renderer.NGTObjectRenderer;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL11;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyGL;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.LegacyBlockRenderer;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.MinecraftForgeClient;
import jp.ngt.ngtlib.util.NGTUtil;
import jp.ngt.ngtlib.util.NGTUtilClient;
import jp.ngt.ngtlib.world.NGTWorld;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import tw.com.c_trec.rtmr.platform.client.RtmClientPlatform;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import tw.com.c_trec.rtmr.ngtlib.renderer.compat.GL12;

import java.util.HashMap;
import java.util.Map;

/**
 * 1.12 RenderItemMiniature (IItemRendererCustom through NGTLib's TileEntityItemStackRenderer). port: a Fabric
 * builtin item renderer (item_miniature.json is "builtin/entity" as in 1.12); the 1.12 GL code runs in a LegacyGL
 * section on the item pose.
 * Worn miniatures (ItemMiniature#isValidArmor: head or chest, see InventoryArmorSlotMixin): the head slot is drawn by
 * the vanilla head layer through this item renderer (1.12 LayerCustomHead, same transform); the chest slot by
 * {@link #renderWorn} (1.12 RenderPlayerEvent.Pre / RenderLivingEvent.Specials.Pre handlers), called from
 * MiniatureWornRenderMixin at the start of LivingEntityRenderer#render.
 */
@Environment(EnvType.CLIENT)
public class RenderItemMiniature implements RtmClientPlatform.DynamicItemRenderer {
    public final static RenderItemMiniature INSTANCE = new RenderItemMiniature();

    /** dev test counter (-PrtmGapstest): worn chest miniatures drawn */
    public static int WORN_RENDERS;
    /** dev test counter (-PrtmGapstest): miniatures drawn by the head layer (ItemDisplayContext.HEAD) */
    public static int HEAD_RENDERS;

    private Map<ItemStack, RenderProp> propMap = new HashMap<ItemStack, RenderProp>();

    private RenderItemMiniature() {
    }

    /** 1.12 ClientProxy#init: ItemRenderHandler.INSTANCE.register(MCTE.itemMiniature, this), event handlers */
    public void register() {
        RtmClientPlatform.registerItemRenderer(MCTE.itemMiniature, this);
    }

    @Override
    public void render(ItemStack stack, ItemDisplayContext mode, PoseStack matrices, MultiBufferSource vertexConsumers, int light, int overlay) {
        if (mode == ItemDisplayContext.HEAD) {
            ++HEAD_RENDERS;
        }
        LegacyGL.begin(matrices.last().pose(), matrices.last().normal());
        try {
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GLHelper.enableLighting();
            LegacyGL.setLightmapEnabled(true);
            GLHelper.setBrightness(light);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            this.renderItem(stack);
        } finally {
            LegacyGL.end();
            LegacyGL.restoreVanillaState();
        }
    }

    public void renderItem(ItemStack itemStack) {
        GL11.glPushMatrix();
        //json側での移動が適用されないので、こちで調整
        GL11.glRotatef(180.0F, 0.0F, 1.0F, 0.0F);
        GL11.glTranslatef(-0.5F, 0.0F, -0.5F);
        this.renderItem(itemStack, 0);
        GL11.glPopMatrix();
    }

    /**
     * @param item
     * @param renderType 1なら装備として描画
     */
    public void renderItem(ItemStack item, int renderType) {
        if (!item.hasTag()) {
            //MissingModel代わり
            // 1.12 BlockRendererDispatcher#renderBlockBrightness(STONE, player brightness): LegacyBlockRenderer draws it
            // as 1.12 BlockModelRenderer#renderModelBrightness did, including its rotate(90, Y). (The port drew it with
            // the 1.20 block renderer without that rotation: the cube sat 0.5 off on x and z, i.e. down-right of the
            // slot centre in the GUI and off in every other display context.)
            GL11.glPushMatrix();
            GL11.glEnable(GL12.GL_RESCALE_NORMAL);
            GL11.glTranslatef(0.0F, -0.425F, 0.0F);//-0.5
            LegacyBlockRenderer.renderBlockBrightness(Blocks.STONE.defaultBlockState(), playerBrightness());
            GL11.glPopMatrix();
            return;
        }

        GL11.glPushMatrix();
        GL11.glPushAttrib(8256);
        GL11.glEnable(GL12.GL_RESCALE_NORMAL);

        RenderProp prop = this.propMap.get(item);
        if (prop == null) {
            NGTObject ngto = ItemMiniature.getNGTObject(item.getTag());
            if (ngto == null) {
                // 1.12: return without popping the matrix / attributes (kept as a balanced return)
                GL11.glPopAttrib();
                GL11.glPopMatrix();
                return;
            }
            prop = new RenderProp(ngto, item);
            this.propMap.put(item, prop);
        }

        GL11.glTranslatef(prop.offsetX, prop.offsetY, prop.offsetZ);
        RenderMiniature.setupMotionAndScale(prop.mbState, 0.0F, prop.scale, prop.offsetX, prop.offsetY, prop.offsetZ, 0);
        GL11.glTranslatef(-prop.corX, 0.0F, -prop.corZ);

        int pass = MinecraftForgeClient.getRenderPass();
        if (pass >= 0 && renderType == 0) {
            this.renderWithProp(prop, pass);
        } else {
            //Item描画時
            //装備はpass=0のみ呼び出しのため、こちらで2pass処理
            MinecraftForgeClient.setRenderPass(0);
            this.renderWithProp(prop, 0);
            MinecraftForgeClient.setRenderPass(1);
            this.renderWithProp(prop, 1);
            MinecraftForgeClient.setRenderPass(pass);
        }

        GLHelper.setLightmapMaxBrightness();
        GL11.glPopAttrib();
        GL11.glPopMatrix();
    }

    /**
     * 1.12 {@code mc.player.getBrightness()} (Entity#getBrightness: World#getLightBrightness at the eye position, 0 when
     * that block is not loaded); 1.0 without a player (1.12 would have thrown)
     */
    private static float playerBrightness() {
        net.minecraft.client.player.LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return 1.0F;
        }
        net.minecraft.world.level.Level world = player.level();
        net.minecraft.core.BlockPos pos = net.minecraft.core.BlockPos.containing(player.getX(), player.getEyeY(), player.getZ());
        if (!world.hasChunkAt(pos)) {
            return 0.0F;
        }
        return net.minecraft.client.renderer.LightTexture.getBrightness(world.dimensionType(), world.getMaxLocalRawBrightness(pos));
    }

    private void renderWithProp(RenderProp prop, int pass) {
        NGTObjectRenderer.INSTANCE.renderTileEntities(prop.world, 0.0F, pass);
        NGTObjectRenderer.INSTANCE.renderEntities(prop.world, 0.0F, pass);
        this.renderBlocks(prop, 0.0F, pass);
    }

    //RenderMiniatureと統合すべし
    private void renderBlocks(RenderProp prop, float par3, int pass) {
        if (prop.glLists == null) {
            prop.glLists = new GLObject[2];
        }

        NGTUtilClient.bindTexture(TextureAtlas.LOCATION_BLOCKS);

        boolean smoothing = NGTUtilClient.getMinecraft().options.ambientOcclusion().get();
        if (smoothing) {
            GL11.glShadeModel(GL11.GL_SMOOTH);
        }

        if (!GLHelper.isValid(prop.glLists[pass])) {
            prop.glLists[pass] = GLHelper.generateGLList(prop.glLists[pass]);
            GLHelper.startCompile(prop.glLists[pass]);
            NGTObjectRenderer.INSTANCE.renderNGTObject(prop.world, prop.ngto, true, prop.mode, pass);
            GLHelper.endCompile();
        } else {
            GLHelper.callList(prop.glLists[pass]);
        }

        if (smoothing) {
            GL11.glShadeModel(GL11.GL_FLAT);
        }
        GLHelper.enableLighting();
        LegacyGL.setLightmapEnabled(true); // 1.12 EntityRenderer#enableLightmap
        GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);//明るさ戻す
    }

    private void renderArmor(ItemStack item) {
        if (item == null || item.isEmpty()) {
            return;
        }

        if (item.getItem() == MCTE.itemMiniature) {
            float f1 = 0.625F;
            GL11.glScalef(f1, f1, f1);
            this.renderItem(item, 1);
        }
    }

    //以下Eventハンドル/////////////////////////////////////////////////////////////////////////

    /**
     * 1.12 onRenderPlayer (RenderPlayerEvent.Pre, {@code mob} false) and onRenderLiving (RenderLivingEvent.Specials.Pre
     * for an EntityLiving drawn by a RenderBiped, {@code mob} true): the miniature in the chest slot.
     * {@code poseStack} is at the entity's render origin.
     * port: 1.12 drew the player's miniature in the frame of the event without translating to the player (the camera
     * position: the miniature followed the viewer, not the wearer); here it is drawn at the player, like the mob one.
     */
    public void renderWorn(net.minecraft.world.entity.LivingEntity living, boolean mob, PoseStack poseStack, int packedLight) {
        ItemStack chest = living.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);
        if (chest.isEmpty() || chest.getItem() != MCTE.itemMiniature) { // 1.12: a miniature without NBT is drawn as the missing-model stone too
            return;
        }

        ++WORN_RENDERS;
        LegacyGL.begin(poseStack.last().pose(), poseStack.last().normal());
        try {
            GL11.glEnable(GL11.GL_TEXTURE_2D);
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glEnable(GL11.GL_ALPHA_TEST);
            GL11.glAlphaFunc(GL11.GL_GREATER, 0.1F);
            GLHelper.enableLighting();
            LegacyGL.setLightmapEnabled(true);
            GLHelper.setBrightness(packedLight);
            GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);

            GL11.glPushMatrix();
            if (!mob) {
                GL11.glRotatef(-living.yBodyRot, 0.0F, 1.0F, 0.0F);//renderYawOffset->頭に追従
                if (living.isShiftKeyDown()) {
                    //スニーク時角度調整、基点が足元なので注意
                    GL11.glTranslatef(0.0F, 1.0F, 0.0F);
                    GL11.glRotatef(25.0F, 1.0F, 0.0F, 0.0F);
                    GL11.glTranslatef(0.0F, -1.0F, 0.0F);
                }

                GL11.glTranslatef(0.0F, 0.5F, 0.0F);//必須1.9
                this.renderArmor(chest);//Chest
            } else {
                /**RenderLivingEntity.doRender()*******************************************/
                float f2 = living.yBodyRot;
                float f3 = living.yHeadRot;
                if (living.isPassenger() && living.getVehicle() instanceof net.minecraft.world.entity.LivingEntity rider) {
                    f2 = rider.yBodyRot;
                    float f4 = jp.ngt.ngtlib.math.NGTMath.wrapAngle(f3 - f2);
                    f4 = f4 < -85.0F ? -85.0F : (f4 >= 85.0F ? 85.0F : f4);
                    f2 = f3 - f4;
                    if (f4 * f4 > 2500.0F) {
                        f2 += f4 * 0.2F;
                    }
                }
                //rotateCorpse
                GL11.glRotatef(-f2, 0.0F, 1.0F, 0.0F);
                if (living.deathTime > 0) {
                    float f33 = ((float) living.deathTime - 1.0F) / 20.0F * 1.6F;
                    f33 = (float) Math.sqrt(f33);
                    if (f33 > 1.0F) {
                        f33 = 1.0F;
                    }
                    GL11.glRotatef(f33 * 90.0F, 0.0F, 0.0F, 1.0F);
                }
                GL11.glEnable(GL12.GL_RESCALE_NORMAL);
                /************************************************************************/

                GL11.glPushMatrix();
                if (living.isShiftKeyDown()) {
                    GL11.glTranslatef(0.0F, 1.0F, 0.0F);
                    GL11.glRotatef(25.0F, 1.0F, 0.0F, 0.0F);
                    GL11.glTranslatef(0.0F, -1.0F, 0.0F);
                }
                GL11.glTranslatef(0.0F, 0.5F, 0.0F);
                this.renderArmor(chest);//Chest
                GL11.glPopMatrix();
            }
            GL11.glPopMatrix();
        } finally {
            LegacyGL.end();
            LegacyGL.restoreVanillaState();
        }
    }

    /// ////////////////////////////////////////////////////////////////////////

    @Environment(EnvType.CLIENT)
    private class RenderProp {
        public NGTObject ngto;
        public MiniatureBlockState mbState;
        public float offsetX, offsetY, offsetZ;
        public float scale;
        public int mode;
        public NGTWorld world;
        public GLObject[] glLists;
        public float corX, corZ;
        public float scaleInInventory;

        public RenderProp(NGTObject par1, ItemStack item) {
            this.ngto = par1;
            this.world = new NGTWorld(NGTUtil.getClientWorld(), par1);
            this.corX = (float) par1.xSize * 0.5F;
            this.corZ = (float) par1.zSize * 0.5F;
            CompoundTag nbt = item.getTag();
            this.mbState = ItemMiniature.getMiniatureBlockState(nbt, item);
            float[] fa = ItemMiniature.getOffset(nbt);
            this.offsetX = fa[0];
            this.offsetY = fa[1];
            this.offsetZ = fa[2];
            this.scale = ItemMiniature.getScale(nbt);
            this.mode = ItemMiniature.getMode(nbt).id;
            int i0 = par1.xSize > par1.ySize ? (par1.xSize > par1.zSize ? par1.xSize : par1.zSize) : (par1.ySize > par1.zSize ? par1.ySize : par1.zSize);
            this.scaleInInventory = 1.0F / (float) i0;
        }
    }
}
