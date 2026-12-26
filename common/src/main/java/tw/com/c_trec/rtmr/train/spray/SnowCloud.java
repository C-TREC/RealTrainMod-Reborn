package tw.com.c_trec.rtmr.train.spray;

import com.mojang.blaze3d.vertex.VertexConsumer;
import jp.ngt.rtm.RTMCore;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.IntStream;

/**
 * All the snow in the air behind trains ({@link SnowSpray}) as one particle of the game: soft puffs over each other have to
 * be drawn from the back to the front, which the game does not do with particles of their own.
 */
@Environment(EnvType.CLIENT)
final class SnowCloud extends Particle {
    private static final int POWDERS = 4, FLAKES = 2;
    private static final Comparator<SnowPuff> FROM_THE_BACK = Comparator.comparingDouble(puff -> -puff.depth);
    /** puffs this close to the eye are not seen yet, and fully seen this much farther */
    private static final double NEAREST = 0.3D, NEAR = 1.2D;
    /** light from above: how bright the lower and the upper side of a puff are */
    private static final float SHADE_BELOW = 0.80F, SHADE_ABOVE = 1.0F;

    private final List<SnowPuff> puffs = new ArrayList<>();
    private final SnowQuad quad = new SnowQuad();
    /** the ticks of {@link SnowSpray} since the game ticked this last */
    int unticked;

    SnowCloud(ClientLevel level) {
        super(level, 0.0D, 0.0D, 0.0D);
    }

    int size() {
        return this.puffs.size();
    }

    List<SnowPuff> puffs() {
        return this.puffs;
    }

    void add(SnowPuff puff) {
        puff.readLight(this.level);
        this.puffs.add(puff);
    }

    /** once the cars have moved: they also drive into snow that other trains left in the air */
    void stayOutOfCars() {
        for (SnowPuff puff : this.puffs) {
            for (CarBody body : SnowSpray.bodiesNear(puff.x, puff.z)) puff.stayOutOf(body);
        }
        this.puffs.removeIf(puff -> puff.isGone);
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    @Override
    public void tick() {
        this.unticked = 0;
        double x0 = Double.MAX_VALUE, y0 = Double.MAX_VALUE, z0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, y1 = -Double.MAX_VALUE, z1 = -Double.MAX_VALUE;
        for (SnowPuff puff : this.puffs) {
            puff.tick(this.level);
            double r = 2.0D * puff.look.to();
            x0 = Math.min(x0, puff.x - r);
            y0 = Math.min(y0, puff.y - r);
            z0 = Math.min(z0, puff.z - r);
            x1 = Math.max(x1, puff.x + r);
            y1 = Math.max(y1, puff.y + r);
            z1 = Math.max(z1, puff.z + r);
        }
        this.puffs.removeIf(puff -> puff.isGone);
        if (this.puffs.isEmpty()) this.remove();
        // Forge leaves out particles whose box is not in the picture
        else this.setBoundingBox(new AABB(x0, y0, z0, x1, y1, z1));
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partialTick) {
        if (this.puffs.isEmpty()) return;
        Vec3 eye = camera.getPosition();
        Vector3f look = camera.getLookVector();
        for (SnowPuff puff : this.puffs) {
            puff.depth = (puff.x - eye.x) * look.x + (puff.y + puff.look.to() * 0.5D - eye.y) * look.y + (puff.z - eye.z) * look.z;
        }
        // stays nearly in order from frame to frame
        this.puffs.sort(FROM_THE_BACK);
        TextureAtlas atlas = (TextureAtlas) Minecraft.getInstance().getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES);
        List<TextureAtlasSprite> powders = sprites(atlas, "snow_powder_", POWDERS), flakes = sprites(atlas, "snow_flake_", FLAKES);
        List<CarBody> around = SnowSpray.carsAround(eye, partialTick);
        for (SnowPuff puff : this.puffs) {
            if (puff.depth < NEAREST) break;
            List<TextureAtlasSprite> sprites = puff.look.isFlake() ? flakes : powders;
            this.draw(buffer, camera, puff, partialTick, sprites.get((puff.variant & 7) % sprites.size()), around);
        }
    }

    private static List<TextureAtlasSprite> sprites(TextureAtlas atlas, String name, int count) {
        return IntStream.range(0, count).mapToObj(i -> atlas.getSprite(new ResourceLocation(RTMCore.MODID, name + i))).toList();
    }

    private void draw(VertexConsumer buffer, Camera camera, SnowPuff puff, float partialTick, TextureAtlasSprite sprite, List<CarBody> around) {
        float alpha = puff.alpha(partialTick) * (float) Math.min(1.0D, (puff.depth - NEAREST) / NEAR);
        if (alpha <= 0.1F) return;
        double half = puff.half(partialTick), roll = puff.roll(partialTick), cos = Math.cos(roll) * half, sin = Math.sin(roll) * half;
        Vec3 eye = camera.getPosition();
        double x = Mth.lerp(partialTick, puff.xo, puff.x) - eye.x, y = Mth.lerp(partialTick, puff.yo, puff.y) + half * 0.6D - eye.y, z = Mth.lerp(partialTick, puff.zo, puff.z) - eye.z;
        Vector3f left = camera.getLeftVector(), up = camera.getUpVector();
        boolean isMirrored = (puff.variant & 8) != 0;
        boolean isCut = !around.isEmpty();
        if (isCut) this.quad.begin();
        for (int i = 0; i < 4; ++i) {
            // this way round the front is towards the eye: the back of a particle is not drawn
            double a = i < 2 ? -1.0D : 1.0D, b = i == 0 || i == 3 ? -1.0D : 1.0D;
            double across = a * cos - b * sin, over = a * sin + b * cos;
            double cx = x + left.x * across + up.x * over, cy = y + left.y * across + up.y * over, cz = z + left.z * across + up.z * over;
            float u = a > 0.0D == isMirrored ? sprite.getU0() : sprite.getU1(), v = b > 0.0D ? sprite.getV0() : sprite.getV1();
            float shade = puff.look.isFlake() ? 1.0F : Mth.clamp(Mth.lerp((float) (over / half + 1.0D) / 2.0F, SHADE_BELOW, SHADE_ABOVE), SHADE_BELOW, SHADE_ABOVE);
            if (isCut) this.quad.corner(cx, cy, cz, u, v, shade);
            else SnowQuad.vertex(buffer, cx, cy, cz, u, v, shade, alpha, puff.light);
        }
        if (!isCut) return;
        for (CarBody body : around) {
            if (!this.stayOutside(body, x, y, z)) return;
        }
        this.quad.draw(buffer, alpha, puff.light);
    }

    /** cuts off what reaches into the car; false when all of it is inside. The places are seen from the camera */
    private boolean stayOutside(CarBody body, double x, double y, double z) {
        CarBody.Place place = body.place(x, y, z);
        double reach = body.half() + 2.0D * CarBody.ASIDE;
        if (Math.abs(place.along()) > reach || place.above() > body.floor() + 2.0D * CarBody.HEIGHT) return true;
        if (body.contains(place)) return false;
        double side = Math.signum(place.aside()), end = Math.signum(place.along());
        if (Math.abs(place.aside()) >= CarBody.ASIDE) this.quad.cut(body.at(0.0D, side * CarBody.ASIDE, 0.0D), body.right().scale(side));
        else if (Math.abs(place.along()) >= body.half()) this.quad.cut(body.at(end * body.half(), 0.0D, 0.0D), body.ahead().scale(end));
        else if (place.above() <= body.floor()) this.quad.cut(body.at(0.0D, 0.0D, body.floor()), body.up().scale(-1.0D));
        return true;
    }
}
