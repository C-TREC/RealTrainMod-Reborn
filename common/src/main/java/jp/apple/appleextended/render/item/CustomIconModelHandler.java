/*
 *
 *  * AppleExtended
 *  *
 *  * Original code (c) 2020 anatawa12 and other contributors.
 *  * Modifications (c) 2026 Applepie.
 *  *
 *  * This file is part of AppleExtended, which is a derivative work of fixRTM.
 *  * Both are licensed under the GNU Lesser General Public License version 3.
 *  * See LICENSE.txt in the mod root for full license text.
 *
 *
 */

package jp.apple.appleextended.render.item;

import jp.ngt.rtm.item.ItemWithModel;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Collections;
import java.util.List;

/**
 * 1.12 (ModelBakeEvent): the inventory model of every ItemWithModel was wrapped so that a stack whose model set has a
 * customIconTexture resolves (item overrides) to an empty built-in model, i.e. {@link CustomIconItemStackRenderer}
 * draws it; other stacks keep the original model.
 * port: mixin tw.com.c_trec.rtmr.appleextended.mixin.ItemRendererCustomIconMixin on ItemRenderer#getModel (the model every item
 * rendering resolves, overrides included) for the items of {@link ClientIconSetup} (1.12 RTMItem.MODEL_TO_ITEM: the
 * same items): the same result without wrapping baked models.
 */
@Environment(EnvType.CLIENT)
public class CustomIconModelHandler {
    private static final BakedModel BUILTIN_EMPTY = new BakedModel() {
        @Override
        public List<BakedQuad> getQuads(BlockState s, Direction side, RandomSource rand) {
            return Collections.emptyList();
        }

        @Override
        public boolean useAmbientOcclusion() {
            return false;
        }

        @Override
        public boolean isGui3d() {
            return false;
        }

        @Override
        public boolean usesBlockLight() {
            return false;
        }

        @Override
        public boolean isCustomRenderer() {
            return true;
        }

        @Override
        public TextureAtlasSprite getParticleIcon() {
            return Minecraft.getInstance().getModelManager().getMissingModel().getParticleIcon();
        }

        @Override
        public ItemOverrides getOverrides() {
            return ItemOverrides.EMPTY;
        }

        @Override
        public ItemTransforms getTransforms() {
            return ItemTransforms.NO_TRANSFORMS;
        }
    };

    /**
     * the model for {@code stack}: the built-in empty model when its model set has a customIconTexture (1.12: the
     * wrapped model's item overrides), otherwise {@code original}. Called by ItemRendererCustomIconMixin.
     */
    public static BakedModel getModel(ItemStack stack, BakedModel original) {
        if (stack.isEmpty() || !ClientIconSetup.ITEMS.contains(stack.getItem())) {
            return original;
        }
        ResourceLocation tex = ((ItemWithModel<?>) stack.getItem()).getCustomIconTexture(stack);
        return tex == null ? original : BUILTIN_EMPTY;
    }
}
