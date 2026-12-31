package tw.com.c_trec.rtmr.ngtlib.block;

import jp.ngt.ngtlib.block.BlockContainerCustom;

import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * Builder reproducing the 1.12.2 post-construction setters ({@code setHardness}, {@code setResistance},
 * {@code setLightLevel}, {@code setLightOpacity}, {@code setSoundType}, {@code setTickRandomly}) with the same
 * arithmetic, because 1.20.4 needs them in {@link BlockBehaviour.Properties} before the block is constructed.
 * Call the setters in the same order as the 1.12 constructor did.
 * <p>
 * {@link #opaqueCube()} / {@link #fullCube()} declare what the 1.12 class returned from {@code isOpaqueCube}
 * / {@code isFullCube} (per-class constants in RTM). They decide occlusion, the default light opacity
 * (1.12: {@code fullBlock ? 255 : 0}), redstone conduction ({@code isNormalCube}) and suffocation.
 * Tool effectiveness (1.12 harvest tool / pickaxe materials) is expressed by the {@code mineable/pickaxe} tag.
 */
public final class LegacyBlockProps {
    public final LegacyMaterial material;
    private float blockHardness;
    /** 1.12 internal Block.blockResistance (explosion resistance = blockResistance / 5) */
    private float blockResistance;
    private int lightValue;
    /** -1: 1.12 default (fullBlock ? 255 : 0) */
    private int lightOpacity = -1;
    private SoundType sound = SoundType.STONE;
    private boolean tickRandomly;
    private boolean opaqueCube;
    private boolean fullCube;
    /** null: 1.12 default (isNormalCube); else the 1.12 shouldCheckWeakPower override */
    private Boolean redstoneConductor;
    private boolean stopsRainAndSnow;

    private LegacyBlockProps(LegacyMaterial material) {
        this.material = material;
    }

    public static LegacyBlockProps of(LegacyMaterial material) {
        return new LegacyBlockProps(material);
    }

    /** Block#setHardness */
    public LegacyBlockProps hardness(float hardness) {
        this.blockHardness = hardness;
        if (this.blockResistance < hardness * 5.0F) {
            this.blockResistance = hardness * 5.0F;
        }
        return this;
    }

    /** Block#setResistance */
    public LegacyBlockProps resistance(float resistance) {
        this.blockResistance = resistance * 3.0F;
        return this;
    }

    /** Block#setLightLevel(float) */
    public LegacyBlockProps lightLevel(float value) {
        this.lightValue = (int) (15.0F * value);
        return this;
    }

    /** Block#setLightOpacity */
    public LegacyBlockProps lightOpacity(int opacity) {
        this.lightOpacity = opacity;
        return this;
    }

    /** Block#setSoundType */
    public LegacyBlockProps sound(SoundType sound) {
        this.sound = sound;
        return this;
    }

    /** Block#setTickRandomly */
    public LegacyBlockProps tickRandomly(boolean flag) {
        this.tickRandomly = flag;
        return this;
    }

    /** the 1.12 class returns true from isOpaqueCube (implies isFullCube for RTM blocks) */
    public LegacyBlockProps opaqueCube() {
        this.opaqueCube = true;
        this.fullCube = true;
        return this;
    }

    /** the 1.12 class overrides shouldCheckWeakPower (whether the block conducts power), constant per block */
    public LegacyBlockProps redstoneConductor(boolean conductor) {
        this.redstoneConductor = conductor;
        return this;
    }

    /**
     * rain and snow end on this block as they did in 1.12 on every block of a solid material; without it only an opaque
     * cube stops them
     */
    public LegacyBlockProps stopsRainAndSnow() {
        this.stopsRainAndSnow = true;
        return this;
    }

    /** the 1.12 class returns true from isFullCube (vanilla default; BlockContainerCustom returns false) */
    public LegacyBlockProps fullCube() {
        this.fullCube = true;
        return this;
    }

    public float getHardness() {
        return this.blockHardness;
    }

    public float getExplosionResistance() {
        return this.blockResistance / 5.0F;
    }

    /**
     * 1.12 Block#getAmbientOcclusionLightValue: 0.2 for isBlockNormalCube (material.blocksMovement && isFullCube), else 1.0.
     * 1.20 decides by the collision shape instead, so a pole / frame whose collision box is a full cube darkened the
     * ground around it (smooth lighting) although it never did in 1.12.
     */
    public float getShadeBrightness() {
        return this.material.blocksMovement && this.fullCube ? 0.2F : 1.0F;
    }

    public boolean isOpaqueCube() {
        return this.opaqueCube;
    }

    /** 1.12 Block.lightOpacity, clamped to the 1.20 range 0..15 */
    public int getLightBlock() {
        int opacity = this.lightOpacity >= 0 ? this.lightOpacity : (this.opaqueCube ? 255 : 0);
        return Math.min(opacity, 15);
    }

    public BlockBehaviour.Properties build() {
        BlockBehaviour.Properties p = BlockBehaviour.Properties.of()
                .mapColor(this.material.mapColor)
                .destroyTime(this.blockHardness)
                .explosionResistance(this.getExplosionResistance())
                .sound(this.sound)
                .pushReaction(this.material.pushReaction);
        if (!this.opaqueCube) {
            p.noOcclusion();
            // 1.12 queried the (mutable / tile-entity dependent) AABB on every call; 1.20 would otherwise cache
            // the collision shape per state, computed against an empty world
            p.dynamicShape();
        }
        if (this.stopsRainAndSnow) {
            p.forceSolidOn();
        }
        // 1.12 isNormalCube = material.isOpaque && isFullCube && !canProvidePower
        final boolean normal = this.material.opaque && this.fullCube;
        final Boolean conductor = this.redstoneConductor;
        p.isRedstoneConductor(conductor != null ? (state, level, pos) -> conductor : (state, level, pos) -> normal && !state.isSignalSource());
        // 1.12 causesSuffocation = material.blocksMovement && isFullCube
        final boolean suffocating = this.material.blocksMovement && this.fullCube;
        p.isSuffocating((state, level, pos) -> suffocating);
        p.isViewBlocking((state, level, pos) -> suffocating);
        if (this.material.requiresTool) {
            p.requiresCorrectToolForDrops();
        }
        if (this.material.replaceable) {
            p.replaceable();
        }
        if (this.material.liquid) {
            p.liquid();
        }
        if (this.tickRandomly) {
            p.randomTicks();
        }
        if (this.lightValue > 0) {
            final int lv = this.lightValue;
            p.lightLevel(state -> state.hasProperty(LegacyLight.LIGHT) ? state.getValue(LegacyLight.LIGHT) : lv);
        } else {
            // tile entity driven light (LegacyLight): 0 for blocks without the property
            p.lightLevel(state -> state.hasProperty(LegacyLight.LIGHT) ? state.getValue(LegacyLight.LIGHT) : 0);
        }
        return p;
    }
}
