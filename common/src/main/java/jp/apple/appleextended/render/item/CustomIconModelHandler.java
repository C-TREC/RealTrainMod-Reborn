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
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 1.12 (ModelBakeEvent): the inventory model of every ItemWithModel was wrapped so that a stack whose model set has a
 * customIconTexture resolves (item overrides) to an empty built-in model, i.e. {@link CustomIconItemStackRenderer}
 * draws it; other stacks keep the original model.
 * port: mixin tw.com.c_trec.rtmr.appleextended.mixin.ItemRendererCustomIconMixin on ItemRenderer#getModel (the model every item
 * rendering resolves, overrides included) for the items of {@link ClientIconSetup} (1.12 RTMItem.MODEL_TO_ITEM: the
 * same items): the same result without wrapping baked models.
 * The built-in model keeps the display transforms of the item's own model (item/generated: the held angle in first /
 * third person, dropped, item frame, head), so a custom icon is held like the item's normal icon, as in 1.7.10.
 */
@Environment(EnvType.CLIENT)
public class CustomIconModelHandler {
    /** original model -> its built-in counterpart (weak: models are replaced on every resource reload) */
    private static final Map<BakedModel, BakedModel> BUILTIN = new WeakHashMap<>();

    /**
     * the model for {@code stack}: a built-in empty model with {@code original}'s transforms when its model set has a
     * customIconTexture (1.12: the wrapped model's item overrides), otherwise {@code original}. Called by
     * ItemRendererCustomIconMixin.
     */
    public static BakedModel getModel(ItemStack stack, BakedModel original) {
        if (stack.isEmpty() || !ClientIconSetup.ITEMS.contains(stack.getItem())) {
            return original;
        }
        ResourceLocation tex = ((ItemWithModel<?>) stack.getItem()).getCustomIconTexture(stack);
        return tex == null ? original : BUILTIN.computeIfAbsent(original, m -> new Builtin(m.getTransforms()));
    }

    /** holds the transforms only: a reference to the original model would keep the weak key alive */
    private record Builtin(ItemTransforms transforms) implements BakedModel {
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
            return this.transforms == null ? ItemTransforms.NO_TRANSFORMS : this.transforms;
        }
    }
}
