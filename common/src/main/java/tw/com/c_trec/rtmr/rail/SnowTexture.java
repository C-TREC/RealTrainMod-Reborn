package tw.com.c_trec.rtmr.rail;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;

/** the snow texture in the block atlas, drawn in by as much as block models are: the sprites beside it do not show at the edges */
@Environment(EnvType.CLIENT)
record SnowTexture(float u0, float u1, float v0, float v1) {
    static SnowTexture get() {
        TextureAtlasSprite sprite = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper().getParticleIcon(Blocks.SNOW.defaultBlockState());
        float shrink = sprite.uvShrinkRatio(), u = (sprite.getU0() + sprite.getU1()) / 2.0F, v = (sprite.getV0() + sprite.getV1()) / 2.0F;
        return new SnowTexture(Mth.lerp(shrink, sprite.getU0(), u), Mth.lerp(shrink, sprite.getU1(), u), Mth.lerp(shrink, sprite.getV0(), v), Mth.lerp(shrink, sprite.getV1(), v));
    }

    /** at a part of a block, 0 to 1 */
    float u(float part) {
        return Mth.clampedLerp(this.u0, this.u1, part);
    }

    float v(float part) {
        return Mth.clampedLerp(this.v0, this.v1, part);
    }
}
